package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.example.MainActivity
import com.example.ai.AiHudAutoMapper
import com.example.data.ActiveInputMode
import com.example.data.AppDatabase
import com.example.data.GameKeyProfile
import com.example.data.InputSourceType
import com.example.data.KeyBindingNode
import com.example.data.KeyCodeTranslator
import com.example.data.MappingType
import com.example.data.PresetLibrary
import com.example.data.PresetStyle
import kotlinx.coroutines.CancellationException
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
        val dao = AppDatabase.getInstance(applicationContext).gameProfileDao()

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
                    KeyMapperRuntimeBridge.updateDiagnostic("SHOP / MOUSE")
                } else {
                    KeyMapperRuntimeBridge.updateDiagnostic("PLAY ACTIVE")
                }
                hudController?.invalidateHud()
            },
            onToggleHud = {
                KeyMapperRuntimeBridge.toggleShowHudBadges()
                hudController?.invalidateHud()
            },
            onAiAutoMap = {
                triggerLiveAiAutoMap(dao)
            },
            onToggleEditMode = { editEnabled ->
                if (editEnabled) {
                    releaseAllInputs()
                    KeyMapperRuntimeBridge.updateDiagnostic("DRAG KEYS")
                } else {
                    KeyMapperRuntimeBridge.updateDiagnostic("SAVED!")
                }
                hudController?.invalidateHud()
            },
            onSaveEditedBindings = { editedBindings ->
                KeyMapperRuntimeBridge.updateActiveBindingsInMemory(editedBindings)
                val active = KeyMapperRuntimeBridge.activeProfile.value ?: return@FloatingHudController
                val updatedProfile = active.copy(
                    presetStyle = PresetStyle.CUSTOM,
                    bindingsJson = PresetLibrary.serializeBindings(editedBindings)
                )
                serviceScope.launch {
                    dao.upsertProfile(updatedProfile)
                    KeyMapperRuntimeBridge.setActiveProfile(updatedProfile)
                }
                KeyMapperRuntimeBridge.updateDiagnostic("SAVED HUD!")
            },
            onReturnToApp = {
                KeyMapperRuntimeBridge.setEditOverlayMode(false)
                val intent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { startActivity(intent) }
            }
        )

        profilesJob?.cancel()
        profilesJob = serviceScope.launch {
            dao.observeAllProfiles().collectLatest { list ->
                profilesByPackage = list.associateBy { it.packageName }
                reEvaluateForegroundGame()
            }
        }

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

        reEvaluateForegroundGame()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val pkg = event.packageName?.toString().orEmpty()
                if (pkg.isBlank() || isTransientSystemOrInputPackage(pkg)) {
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
                KeyMapperRuntimeBridge.setEditOverlayMode(false)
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

        val currentActive = KeyMapperRuntimeBridge.activeProfile.value
        if (currentActive != null && pkg != currentActive.packageName && !withinLaunchGrace) {
            val confirmedApp = findTopApplicationPackage()
            if (confirmedApp == currentActive.packageName) return
            if (confirmedApp != null && isTransientSystemOrInputPackage(confirmedApp)) return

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

    private fun triggerLiveAiAutoMap(dao: com.example.data.GameProfileDao) {
        val activeProfile = KeyMapperRuntimeBridge.activeProfile.value ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            KeyMapperRuntimeBridge.updateDiagnostic("Use App Screenshot")
            hudController?.invalidateHud()
            return
        }

        releaseAllInputs()
        KeyMapperRuntimeBridge.updateDiagnostic("AI SCANNING…")
        hudController?.invalidateHud()
        hudController?.setOverlaysTemporarilyHidden(true)

        mainHandler.postDelayed({
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        hudController?.setOverlaysTemporarilyHidden(false)
                        val wrapped = Bitmap.wrapHardwareBuffer(
                            screenshot.hardwareBuffer,
                            screenshot.colorSpace
                        )
                        val softwareBitmap = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                        screenshot.hardwareBuffer.close()

                        if (softwareBitmap == null) {
                            KeyMapperRuntimeBridge.updateDiagnostic("AI IMG FAIL")
                            hudController?.invalidateHud()
                            return
                        }

                        serviceScope.launch {
                            try {
                                val (_, detectedNodes) = AiHudAutoMapper.detectHudBindings(
                                    screenshot = softwareBitmap,
                                    gameName = activeProfile.gameName,
                                    inputMode = KeyMapperRuntimeBridge.activeInputMode.value
                                )
                                val updated = activeProfile.copy(
                                    presetStyle = PresetStyle.CUSTOM,
                                    bindingsJson = PresetLibrary.serializeBindings(detectedNodes)
                                )
                                dao.upsertProfile(updated)
                                KeyMapperRuntimeBridge.setActiveProfile(updated)
                                KeyMapperRuntimeBridge.updateDiagnostic("AI: ${detectedNodes.size} KEYS!")
                                hudController?.showOrUpdate(updated, detectedNodes)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.e(TAG, "Live AI HUD auto-map failed", e)
                                KeyMapperRuntimeBridge.updateDiagnostic("AI ERR")
                                hudController?.invalidateHud()
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        hudController?.setOverlaysTemporarilyHidden(false)
                        Log.e(TAG, "takeScreenshot failed with code $errorCode")
                        KeyMapperRuntimeBridge.updateDiagnostic("SHOT ERR $errorCode")
                        hudController?.invalidateHud()
                    }
                }
            )
        }, 120L)
    }

    private fun findTopApplicationPackage(): String? {
        runCatching {
            val appWindows = windows?.filter {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION
            }.orEmpty()

            val focused = appWindows.firstOrNull { it.isActive || it.isFocused }
                ?.root?.packageName?.toString()
            if (!focused.isNullOrBlank() && !isTransientSystemOrInputPackage(focused)) {
                return focused
            }

            val top = appWindows.sortedByDescending { it.layer }
                .firstNotNullOfOrNull { win ->
                    val pkg = win.root?.packageName?.toString()
                    if (!pkg.isNullOrBlank() && !isTransientSystemOrInputPackage(pkg)) pkg else null
                }
            if (top != null) return top
        }
        return runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
    }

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

        if (fgPkg == packageName) return false
        if (KeyMapperRuntimeBridge.isEditOverlayMode.value) return false

        val isGameActive = fgPkg == activeProfile.packageName ||
            (armedPkg == activeProfile.packageName) ||
            (fgPkg != null && isTransientSystemOrInputPackage(fgPkg))

        if (!isGameActive) return false

        val keyCode = event.keyCode
        val keyLabel = KeyCodeTranslator.formatKeyCode(keyCode)

        // Dynamically detect virtual phone keyboard/mouse app sending real alphabetic keys
        val detectedSource = KeyCodeTranslator.detectSource(event)
        if (detectedSource == InputSourceType.KEYBOARD && keyCode in KEYBOARD_ALPHA_HINT_KEYS) {
            KeyMapperRuntimeBridge.markExternalKeyboardDetected()
        }

        val activeMode = KeyMapperRuntimeBridge.activeInputMode.value

        // Never swallow Home, Power, Volume, Back, or Enter (so CS Rank shop clicking/confirming always works!)
        if (keyCode == KeyEvent.KEYCODE_HOME ||
            keyCode == KeyEvent.KEYCODE_POWER ||
            keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_MUTE ||
            keyCode == KeyEvent.KEYCODE_BACK ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        ) {
            return false
        }

        // Toggle SHOP / Mouse Safe Mode with F12 or ESC (lifts ALL phantom touches immediately!)
        if ((keyCode == KeyEvent.KEYCODE_F12 || keyCode == KeyEvent.KEYCODE_ESCAPE) &&
            event.action == KeyEvent.ACTION_DOWN &&
            event.repeatCount == 0
        ) {
            KeyMapperRuntimeBridge.togglePaused()
            if (KeyMapperRuntimeBridge.isPaused.value) {
                releaseAllInputs()
                KeyMapperRuntimeBridge.updateDiagnostic("SHOP MODE")
            } else {
                KeyMapperRuntimeBridge.updateDiagnostic("PLAY ACTIVE")
            }
            hudController?.invalidateHud()
            return true
        }

        if (KeyMapperRuntimeBridge.isPaused.value) {
            return false
        }

        // STRICT INPUT PRIORITY:
        // When Keyboard/Mouse or Gamepad is connected, NEVER let TV Remote keys hijack gameplay!
        if (activeMode != ActiveInputMode.TV_REMOTE && keyCode in TV_REMOTE_ONLY_KEYS) {
            return false
        }

        val bindings = KeyMapperRuntimeBridge.activeBindings.value
        if (bindings.isEmpty()) return false

        // Aim mode toggle (F1 or Ctrl)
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

        // Joystick 4-way movement
        val joystickNode = bindings.firstOrNull { it.type == MappingType.JOYSTICK_4WAY }
        if (joystickNode != null) {
            val isDirectJoystickKey = joystickNode.secondaryKeyCodes.contains(keyCode) ||
                joystickNode.keyCode == keyCode
            // Arrow keys move when in TV_REMOTE mode OR when Arrows=WASD is enabled
            val allowArrows = activeMode == ActiveInputMode.TV_REMOTE ||
                KeyMapperRuntimeBridge.arrowsActAsWasd.value
            val isArrowMove = allowArrows && keyCode in ARROW_KEYS

            if (isDirectJoystickKey || isArrowMove) {
                handleJoystickKey(event, joystickNode, keyLabel)
                return true
            }
        }

        // Standard Tap / Hold / Double Tap / Swipe Macro bindings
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
                        durationMs = if (matchedNode.holdMode) 140L else 55L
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
        val allowArrows = KeyMapperRuntimeBridge.activeInputMode.value == ActiveInputMode.TV_REMOTE ||
            KeyMapperRuntimeBridge.arrowsActAsWasd.value

        val up = (dirs.size >= 1 && pressedKeys.contains(dirs[0])) ||
            (allowArrows && pressedKeys.contains(KeyEvent.KEYCODE_DPAD_UP))
        val down = (dirs.size >= 2 && pressedKeys.contains(dirs[1])) ||
            (allowArrows && pressedKeys.contains(KeyEvent.KEYCODE_DPAD_DOWN))
        val left = (dirs.size >= 3 && pressedKeys.contains(dirs[2])) ||
            (allowArrows && pressedKeys.contains(KeyEvent.KEYCODE_DPAD_LEFT))
        val right = (dirs.size >= 4 && pressedKeys.contains(dirs[3])) ||
            (allowArrows && pressedKeys.contains(KeyEvent.KEYCODE_DPAD_RIGHT))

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
                    gestureEngine?.dispatchTap(btn.xPercent, btn.yPercent, durationMs = 105L)
                }
                mainHandler.postDelayed(this, 125L)
            }
        }
        holdTapLoopRunnable = runnable
        mainHandler.postDelayed(runnable, 125L)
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
        private val TV_REMOTE_ONLY_KEYS = setOf(
            KeyEvent.KEYCODE_CHANNEL_UP,
            KeyEvent.KEYCODE_CHANNEL_DOWN,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_MENU
        )
        private val KEYBOARD_ALPHA_HINT_KEYS = setOf(
            KeyEvent.KEYCODE_W,
            KeyEvent.KEYCODE_A,
            KeyEvent.KEYCODE_S,
            KeyEvent.KEYCODE_D,
            KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_C,
            KeyEvent.KEYCODE_Z,
            KeyEvent.KEYCODE_R,
            KeyEvent.KEYCODE_F,
            KeyEvent.KEYCODE_G,
            KeyEvent.KEYCODE_K,
            KeyEvent.KEYCODE_L
        )
    }
}
