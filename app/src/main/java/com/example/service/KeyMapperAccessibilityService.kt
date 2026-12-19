package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.example.MainActivity
import com.example.data.AppDatabase
import com.example.data.GameKeyProfile
import com.example.data.KeyBindingNode
import com.example.data.KeyCodeTranslator
import com.example.data.MappingType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class KeyMapperAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var profilesByPackage: Map<String, GameKeyProfile> = emptyMap()
    private var profilesJob: Job? = null
    private var armedObserverJob: Job? = null

    private var windowManager: WindowManager? = null
    private var gestureEngine: GestureDispatcherEngine? = null
    private var hudController: FloatingHudController? = null

    private val pressedKeys = mutableSetOf<Int>()
    private var holdTapLoopRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        KeyMapperRuntimeBridge.setServiceConnected(true)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        gestureEngine = GestureDispatcherEngine(
            service = this,
            screenSizeProvider = ::getScreenDimensions
        )
        hudController = FloatingHudController(
            context = this,
            windowManager = windowManager!!,
            onTogglePause = {
                KeyMapperRuntimeBridge.togglePaused()
                if (KeyMapperRuntimeBridge.isPaused.value) {
                    releaseAllInputs()
                }
                hudController?.invalidateHud()
            },
            onToggleHud = {
                KeyMapperRuntimeBridge.toggleShowHudBadges()
                hudController?.invalidateHud()
            },
            onToggleArrowsAsWasd = {
                KeyMapperRuntimeBridge.toggleArrowsActAsWasd()
                KeyMapperRuntimeBridge.updateDiagnostic(
                    if (KeyMapperRuntimeBridge.arrowsActAsWasd.value) "Arrows → WASD ON" else "Arrows → WASD OFF"
                )
                hudController?.invalidateHud()
            },
            onTestFireTap = {
                val fire = KeyMapperRuntimeBridge.activeBindings.value.firstOrNull {
                    it.id.contains("fire") || it.actionLabel.contains("fire", ignoreCase = true)
                }
                if (fire != null) {
                    gestureEngine?.dispatchTap(fire.xPercent, fire.yPercent, 90L)
                    KeyMapperRuntimeBridge.updateDiagnostic("TAP → ${fire.actionLabel}", incrementMapped = true)
                } else {
                    gestureEngine?.dispatchTap(0.85f, 0.72f, 90L)
                    KeyMapperRuntimeBridge.updateDiagnostic("TAP → Fire (default)", incrementMapped = true)
                }
                hudController?.invalidateHud()
            },
            onReturnToApp = {
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { startActivity(intent) }
            }
        )

        val dao = AppDatabase.getInstance(applicationContext).gameProfileDao()
        profilesJob?.cancel()
        profilesJob = serviceScope.launch {
            dao.observeAllProfiles().collectLatest { list ->
                profilesByPackage = list.associateBy { it.packageName }
                reEvaluateForegroundGame()
            }
        }

        // Immediately show floating bar as soon as user clicks Play on a mapped game!
        armedObserverJob?.cancel()
        armedObserverJob = serviceScope.launch {
            KeyMapperRuntimeBridge.armedPackageName.collectLatest { armedPkg ->
                if (armedPkg != null) {
                    val profile = profilesByPackage[armedPkg] ?: KeyMapperRuntimeBridge.activeProfile.value
                    if (profile != null) {
                        activateGameOverlay(profile)
                    }
                }
            }
        }

        // Check immediately in case a game is already open when user turns on Accessibility!
        reEvaluateForegroundGame()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val pkg = event.packageName?.toString().orEmpty()
                if (pkg.isBlank() || isTransientSystemOrInputPackage(pkg)) {
                    // NEVER deactivate the mapped game when an IME keyboard, virtual mouse overlay,
                    // volume dialog, toast, or system popup flashes on screen!
                    return
                }
                handleRealForegroundPackage(pkg)
            }
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                reEvaluateForegroundGame()
            }
        }
    }

    private fun reEvaluateForegroundGame() {
        val detectedPkg = findTopApplicationPackage() ?: return
        if (isTransientSystemOrInputPackage(detectedPkg)) return
        handleRealForegroundPackage(detectedPkg)
    }

    private fun handleRealForegroundPackage(pkg: String) {
        KeyMapperRuntimeBridge.setForegroundPackage(pkg)

        if (pkg == packageName) {
            val armedAt = KeyMapperRuntimeBridge.armedTimestamp.value
            val justArmed = armedAt > 0L && (System.currentTimeMillis() - armedAt) < 4000L
            if (!justArmed) {
                // User returned to FireKey TV UI; hide external game HUD so it doesn't clutter the editor
                hudController?.hideAll()
                releaseAllInputs()
            }
            return
        }

        val matchingProfile = profilesByPackage[pkg]
        if (matchingProfile != null && matchingProfile.autoActivateOnLaunch) {
            activateGameOverlay(matchingProfile)
            return
        }

        // Check if we recently armed this game from FireKey TV (covers launcher/splash handoff)
        val armedPkg = KeyMapperRuntimeBridge.armedPackageName.value
        val armedAt = KeyMapperRuntimeBridge.armedTimestamp.value
        val withinLaunchGrace = armedPkg != null && (System.currentTimeMillis() - armedAt) < 12000L
        if (withinLaunchGrace && armedPkg == pkg) {
            val armedProfile = KeyMapperRuntimeBridge.activeProfile.value ?: profilesByPackage[armedPkg]
            if (armedProfile != null) {
                activateGameOverlay(armedProfile)
                return
            }
        }

        // Check if the user genuinely switched to another app / Home launcher
        val currentActive = KeyMapperRuntimeBridge.activeProfile.value
        if (currentActive != null && pkg != currentActive.packageName && !withinLaunchGrace) {
            // Double check via active interactive windows before dropping the game
            val confirmedApp = findTopApplicationPackage()
            if (confirmedApp == currentActive.packageName) {
                return
            }
            if (confirmedApp != null && isTransientSystemOrInputPackage(confirmedApp)) {
                return
            }
            Log.d(TAG, "Left game ${currentActive.packageName} -> $pkg")
            KeyMapperRuntimeBridge.clearArmedGame()
            KeyMapperRuntimeBridge.setActiveProfile(null)
            hudController?.hideAll()
            releaseAllInputs()
        }
    }

    private fun activateGameOverlay(profile: GameKeyProfile) {
        KeyMapperRuntimeBridge.setActiveProfile(profile)
        val bindings = KeyMapperRuntimeBridge.activeBindings.value
        hudController?.showOrUpdate(profile, bindings)
    }

    /**
     * Inspects TYPE_APPLICATION windows to reliably identify the fullscreen game behind
     * any floating virtual mouse cursor, soft keyboard, or TV notification overlay.
     */
    private fun findTopApplicationPackage(): String? {
        runCatching {
            val appWindows = windows?.filter {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION
            }.orEmpty()

            // Prefer active/focused application window that isn't transient
            val focused = appWindows.firstOrNull { it.isActive || it.isFocused }
                ?.root?.packageName?.toString()
            if (!focused.isNullOrBlank() && !isTransientSystemOrInputPackage(focused)) {
                return focused
            }

            // Otherwise take the highest-layer non-transient application window
            val top = appWindows.sortedByDescending { it.layer }
                .firstNotNullOfOrNull { win ->
                    val pkg = win.root?.packageName?.toString()
                    if (!pkg.isNullOrBlank() && !isTransientSystemOrInputPackage(pkg)) pkg else null
                }
            if (top != null) return top
        }
        return runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
    }

    /**
     * Skips system overlays, IMEs, and mobile virtual-keyboard/mouse helper packages so they
     * never accidentally turn off keymapping while Free Fire is running underneath.
     */
    private fun isTransientSystemOrInputPackage(pkg: String): Boolean {
        if (pkg == "android" || pkg == "com.android.systemui") return true
        val lower = pkg.lowercase()
        val ignoredTokens = listOf(
            "inputmethod",
            "gboard",
            "keyboard",
            ".ime",
            "permissioncontroller",
            "packageinstaller",
            "android.tv.settings.overlay",
            "volume",
            "virtualmouse",
            "remotemouse",
            "zank",
            "cetusplay",
            "mouse4tv"
        )
        return ignoredTokens.any { lower.contains(it) }
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false

        val activeProfile = KeyMapperRuntimeBridge.activeProfile.value ?: return false
        val fgPkg = KeyMapperRuntimeBridge.foregroundPackage.value
        val armedPkg = KeyMapperRuntimeBridge.armedPackageName.value

        // Never intercept inside FireKey TV's own editor/dashboard
        if (fgPkg == packageName) return false

        // Allow mapping if foreground matches active game OR matches the armed game waiting on splash
        val isGameActive = fgPkg == activeProfile.packageName ||
            (armedPkg == activeProfile.packageName) ||
            (fgPkg != null && isTransientSystemOrInputPackage(fgPkg))

        if (!isGameActive) return false

        val keyCode = event.keyCode
        val keyLabel = KeyCodeTranslator.formatKeyCode(keyCode)

        // Never swallow Home, Power, Volume, or Back so user is never trapped
        if (keyCode == KeyEvent.KEYCODE_HOME ||
            keyCode == KeyEvent.KEYCODE_POWER ||
            keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_MUTE ||
            keyCode == KeyEvent.KEYCODE_BACK
        ) {
            return false
        }

        // Toggle Pause with F12
        if (keyCode == KeyEvent.KEYCODE_F12 && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            KeyMapperRuntimeBridge.togglePaused()
            if (KeyMapperRuntimeBridge.isPaused.value) {
                releaseAllInputs()
            }
            hudController?.invalidateHud()
            return true
        }

        if (KeyMapperRuntimeBridge.isPaused.value) {
            return false
        }

        val bindings = KeyMapperRuntimeBridge.activeBindings.value
        if (bindings.isEmpty()) return false

        // Check Aim Mode toggle (F1 or Left Ctrl)
        val aimNode = bindings.firstOrNull { it.type == MappingType.AIM_CROSSHAIR }
        if (aimNode != null && (keyCode == aimNode.keyCode || aimNode.secondaryKeyCodes.contains(keyCode))) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                KeyMapperRuntimeBridge.toggleAimMode()
                KeyMapperRuntimeBridge.emitTriggeredAction(aimNode)
                KeyMapperRuntimeBridge.updateDiagnostic(
                    "$keyLabel → AIM ${if (KeyMapperRuntimeBridge.isAimModeActive.value) "ON" else "OFF"}",
                    incrementMapped = true
                )
                hudController?.invalidateHud()
            }
            return true
        }

        // Check Joystick 4-way binding (WASD + optional Arrow Keys fallback!)
        val joystickNode = bindings.firstOrNull { it.type == MappingType.JOYSTICK_4WAY }
        if (joystickNode != null) {
            val isDirectJoystickKey = joystickNode.secondaryKeyCodes.contains(keyCode) ||
                joystickNode.keyCode == keyCode
            val isArrowFallback = KeyMapperRuntimeBridge.arrowsActAsWasd.value && keyCode in ARROW_KEYS
            if (isDirectJoystickKey || isArrowFallback) {
                handleJoystickKey(event, joystickNode, keyLabel)
                return true
            }
        }

        // Check standard Tap / Hold / Double Tap / Swipe Macro bindings
        val matchedNode = bindings.firstOrNull {
            it.type != MappingType.JOYSTICK_4WAY &&
                (it.keyCode == keyCode || it.secondaryKeyCodes.contains(keyCode))
        }

        if (matchedNode == null) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                KeyMapperRuntimeBridge.updateDiagnostic("$keyLabel (unmapped)")
                hudController?.invalidateHud()
            }
            return false
        }

        if (event.action == KeyEvent.ACTION_DOWN) {
            val newlyAdded = pressedKeys.add(keyCode)
            KeyMapperRuntimeBridge.updatePressedKeys(pressedKeys.toSet())
            hudController?.invalidateHud()

            if (newlyAdded || event.repeatCount == 0) {
                KeyMapperRuntimeBridge.emitTriggeredAction(matchedNode)
                KeyMapperRuntimeBridge.updateDiagnostic(
                    "$keyLabel → ${matchedNode.actionLabel.substringBefore(" /")}",
                    incrementMapped = true
                )
                when (matchedNode.type) {
                    MappingType.TAP -> gestureEngine?.dispatchTap(
                        matchedNode.xPercent,
                        matchedNode.yPercent,
                        durationMs = if (matchedNode.holdMode) 150L else 55L
                    )
                    MappingType.DOUBLE_TAP -> gestureEngine?.dispatchDoubleTap(
                        matchedNode.xPercent,
                        matchedNode.yPercent
                    )
                    MappingType.SWIPE_MACRO -> {
                        val endX = matchedNode.swipeEndXPercent ?: matchedNode.xPercent
                        val endY = matchedNode.swipeEndYPercent
                            ?: (matchedNode.yPercent - 0.14f).coerceAtLeast(0.05f)
                        gestureEngine?.dispatchSwipe(
                            matchedNode.xPercent,
                            matchedNode.yPercent,
                            endX,
                            endY,
                            durationMs = 125L
                        )
                    }
                    else -> Unit
                }
                if (matchedNode.holdMode) {
                    ensureHoldTapLoopRunning()
                }
                hudController?.invalidateHud()
            }
            return true
        } else if (event.action == KeyEvent.ACTION_UP) {
            pressedKeys.remove(keyCode)
            KeyMapperRuntimeBridge.updatePressedKeys(pressedKeys.toSet())
            hudController?.invalidateHud()
            return true
        }

        return false
    }

    private fun handleJoystickKey(event: KeyEvent, node: KeyBindingNode, keyLabel: String) {
        val keyCode = event.keyCode
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                val added = pressedKeys.add(keyCode)
                KeyMapperRuntimeBridge.updatePressedKeys(pressedKeys.toSet())
                if (added || event.repeatCount == 0) {
                    KeyMapperRuntimeBridge.emitTriggeredAction(node)
                    KeyMapperRuntimeBridge.updateDiagnostic("$keyLabel → MOVE", incrementMapped = true)
                }
                pushJoystickVector(node)
                hudController?.invalidateHud()
            }
            KeyEvent.ACTION_UP -> {
                pressedKeys.remove(keyCode)
                KeyMapperRuntimeBridge.updatePressedKeys(pressedKeys.toSet())
                pushJoystickVector(node)
                hudController?.invalidateHud()
            }
        }
    }

    private fun pushJoystickVector(node: KeyBindingNode) {
        val dirs = node.secondaryKeyCodes
        val arrowsFallback = KeyMapperRuntimeBridge.arrowsActAsWasd.value

        val up = (dirs.size >= 1 && pressedKeys.contains(dirs[0])) ||
            (arrowsFallback && pressedKeys.contains(KeyEvent.KEYCODE_DPAD_UP))
        val down = (dirs.size >= 2 && pressedKeys.contains(dirs[1])) ||
            (arrowsFallback && pressedKeys.contains(KeyEvent.KEYCODE_DPAD_DOWN))
        val left = (dirs.size >= 3 && pressedKeys.contains(dirs[2])) ||
            (arrowsFallback && pressedKeys.contains(KeyEvent.KEYCODE_DPAD_LEFT))
        val right = (dirs.size >= 4 && pressedKeys.contains(dirs[3])) ||
            (arrowsFallback && pressedKeys.contains(KeyEvent.KEYCODE_DPAD_RIGHT))

        var dx = 0f
        var dy = 0f
        if (up) dy -= 1f
        if (down) dy += 1f
        if (left) dx -= 1f
        if (right) dx += 1f

        gestureEngine?.updateJoystickDirection(node, dx, dy)
    }

    private fun ensureHoldTapLoopRunning() {
        if (holdTapLoopRunnable != null) return
        val runnable = object : Runnable {
            override fun run() {
                if (pressedKeys.isEmpty() || KeyMapperRuntimeBridge.isPaused.value) {
                    holdTapLoopRunnable = null
                    return
                }
                val heldButtons = KeyMapperRuntimeBridge.activeBindings.value.filter {
                    it.type == MappingType.TAP && it.holdMode && pressedKeys.contains(it.keyCode)
                }
                if (heldButtons.isEmpty()) {
                    holdTapLoopRunnable = null
                    return
                }
                heldButtons.forEach { btn ->
                    gestureEngine?.dispatchTap(btn.xPercent, btn.yPercent, durationMs = 110L)
                }
                mainHandler.postDelayed(this, 130L)
            }
        }
        holdTapLoopRunnable = runnable
        mainHandler.postDelayed(runnable, 130L)
    }

    private fun getScreenDimensions(): Pair<Float, Float> {
        val wm = windowManager ?: return 1920f to 1080f
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().toFloat() to bounds.height().toFloat()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
        }
    }

    private fun releaseAllInputs() {
        pressedKeys.clear()
        KeyMapperRuntimeBridge.updatePressedKeys(emptySet())
        holdTapLoopRunnable?.let { mainHandler.removeCallbacks(it) }
        holdTapLoopRunnable = null
        gestureEngine?.releaseAll()
    }

    override fun onInterrupt() {
        releaseAllInputs()
        hudController?.hideAll()
    }

    override fun onDestroy() {
        super.onDestroy()
        releaseAllInputs()
        hudController?.hideAll()
        profilesJob?.cancel()
        armedObserverJob?.cancel()
        serviceScope.cancel()
        KeyMapperRuntimeBridge.setServiceConnected(false)
    }

    companion object {
        private const val TAG = "FireKeyService"
        private val ARROW_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT
        )
    }
}
