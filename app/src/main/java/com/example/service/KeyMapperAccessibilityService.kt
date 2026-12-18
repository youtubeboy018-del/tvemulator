package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.example.data.AppDatabase
import com.example.data.GameKeyProfile
import com.example.data.KeyBindingNode
import com.example.data.MappingType
import com.example.data.PresetLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.hypot

class KeyMapperAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var profilesByPackage: Map<String, GameKeyProfile> = emptyMap()
    private var profilesJob: Job? = null

    private var windowManager: WindowManager? = null
    private var hudOverlayView: KeyMapHudOverlayView? = null

    private val pressedKeys = mutableSetOf<Int>()
    private var holdLoopRunnable: Runnable? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        KeyMapperRuntimeBridge.setServiceConnected(true)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val dao = AppDatabase.getInstance(applicationContext).gameProfileDao()
        profilesJob?.cancel()
        profilesJob = serviceScope.launch {
            dao.observeAllProfiles().collectLatest { list ->
                profilesByPackage = list.associateBy { it.packageName }
                val fg = KeyMapperRuntimeBridge.foregroundPackage.value
                if (fg != null) {
                    syncActiveProfileForPackage(fg)
                } else {
                    val currentActive = KeyMapperRuntimeBridge.activeProfile.value
                    if (currentActive != null) {
                        profilesByPackage[currentActive.packageName]?.let { updated ->
                            KeyMapperRuntimeBridge.setActiveProfile(updated)
                            refreshHudOverlay()
                        }
                    }
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: return
            if (pkg == "com.android.systemui" || pkg == "android") return
            KeyMapperRuntimeBridge.setForegroundPackage(pkg)
            syncActiveProfileForPackage(pkg)
        }
    }

    private fun syncActiveProfileForPackage(pkg: String) {
        if (pkg == packageName) {
            // Inside FireKey TV itself: keep any manually armed profile data, hide external HUD
            removeHudOverlay()
            releaseAllInputs()
            return
        }

        val matchingProfile = profilesByPackage[pkg]
        if (matchingProfile != null && matchingProfile.autoActivateOnLaunch) {
            KeyMapperRuntimeBridge.setActiveProfile(matchingProfile)
            if (matchingProfile.showHudOverlay) {
                showOrUpdateHudOverlay(matchingProfile)
            } else {
                removeHudOverlay()
            }
        } else {
            // Left mapped game (e.g. returned to TV Home launcher)
            if (KeyMapperRuntimeBridge.activeProfile.value?.packageName != pkg) {
                KeyMapperRuntimeBridge.setActiveProfile(null)
                removeHudOverlay()
                releaseAllInputs()
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        val fgPkg = KeyMapperRuntimeBridge.foregroundPackage.value
        val activeProfile = KeyMapperRuntimeBridge.activeProfile.value

        // Only intercept keys when a mapped game is actually in the foreground
        if (fgPkg == null || fgPkg == packageName || activeProfile == null || fgPkg != activeProfile.packageName) {
            return false
        }

        val keyCode = event.keyCode

        // Never trap Home, Power, Volume, or TV Back exit
        if (keyCode == KeyEvent.KEYCODE_HOME ||
            keyCode == KeyEvent.KEYCODE_POWER ||
            keyCode == KeyEvent.KEYCODE_BACK
        ) {
            return false
        }

        // Toggle pause with F12
        if (keyCode == KeyEvent.KEYCODE_F12 && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            KeyMapperRuntimeBridge.togglePaused()
            hudOverlayView?.invalidate()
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
                hudOverlayView?.invalidate()
            }
            return true
        }

        // Check Joystick 4-way binding
        val joystickNode = bindings.firstOrNull {
            it.type == MappingType.JOYSTICK_4WAY &&
                (it.secondaryKeyCodes.contains(keyCode) || it.keyCode == keyCode)
        }
        if (joystickNode != null) {
            handleJoystickKey(event, joystickNode)
            return true
        }

        // Check standard Tap / Hold / Swipe Macro bindings
        val matchedNode = bindings.firstOrNull {
            it.type != MappingType.JOYSTICK_4WAY &&
                (it.keyCode == keyCode || it.secondaryKeyCodes.contains(keyCode))
        } ?: return false

        if (event.action == KeyEvent.ACTION_DOWN) {
            val isFirstPress = event.repeatCount == 0
            pressedKeys.add(keyCode)
            KeyMapperRuntimeBridge.updatePressedKeys(pressedKeys.toSet())
            hudOverlayView?.invalidate()

            if (isFirstPress) {
                KeyMapperRuntimeBridge.emitTriggeredAction(matchedNode)
                when (matchedNode.type) {
                    MappingType.TAP -> dispatchNormalizedTap(
                        matchedNode.xPercent,
                        matchedNode.yPercent,
                        durationMs = if (matchedNode.holdMode) 180L else 55L
                    )
                    MappingType.DOUBLE_TAP -> {
                        dispatchNormalizedTap(matchedNode.xPercent, matchedNode.yPercent, 45L)
                        mainHandler.postDelayed({
                            dispatchNormalizedTap(matchedNode.xPercent, matchedNode.yPercent, 45L)
                        }, 90L)
                    }
                    MappingType.SWIPE_MACRO -> {
                        val endX = matchedNode.swipeEndXPercent ?: matchedNode.xPercent
                        val endY = matchedNode.swipeEndYPercent ?: (matchedNode.yPercent - 0.12f).coerceAtLeast(0.05f)
                        dispatchNormalizedSwipe(
                            matchedNode.xPercent,
                            matchedNode.yPercent,
                            endX,
                            endY,
                            durationMs = 130L
                        )
                    }
                    else -> Unit
                }
                if (matchedNode.holdMode) {
                    ensureHoldLoopRunning()
                }
            }
            return true
        } else if (event.action == KeyEvent.ACTION_UP) {
            pressedKeys.remove(keyCode)
            KeyMapperRuntimeBridge.updatePressedKeys(pressedKeys.toSet())
            hudOverlayView?.invalidate()
            return true
        }

        return false
    }

    private fun handleJoystickKey(event: KeyEvent, joystickNode: KeyBindingNode) {
        val keyCode = event.keyCode
        if (event.action == KeyEvent.ACTION_DOWN) {
            val added = pressedKeys.add(keyCode)
            KeyMapperRuntimeBridge.updatePressedKeys(pressedKeys.toSet())
            hudOverlayView?.invalidate()
            if (added || event.repeatCount == 0) {
                KeyMapperRuntimeBridge.emitTriggeredAction(joystickNode)
                dispatchJoystickVector(joystickNode)
                ensureHoldLoopRunning()
            }
        } else if (event.action == KeyEvent.ACTION_UP) {
            pressedKeys.remove(keyCode)
            KeyMapperRuntimeBridge.updatePressedKeys(pressedKeys.toSet())
            hudOverlayView?.invalidate()
            if (hasActiveJoystickKeys(joystickNode)) {
                dispatchJoystickVector(joystickNode)
            }
        }
    }

    private fun hasActiveJoystickKeys(node: KeyBindingNode): Boolean =
        node.secondaryKeyCodes.any { pressedKeys.contains(it) }

    private fun ensureHoldLoopRunning() {
        if (holdLoopRunnable != null) return
        val runnable = object : Runnable {
            override fun run() {
                if (pressedKeys.isEmpty() || KeyMapperRuntimeBridge.isPaused.value) {
                    holdLoopRunnable = null
                    return
                }
                val bindings = KeyMapperRuntimeBridge.activeBindings.value
                val joystick = bindings.firstOrNull {
                    it.type == MappingType.JOYSTICK_4WAY && hasActiveJoystickKeys(it)
                }
                if (joystick != null) {
                    dispatchJoystickVector(joystick)
                }
                bindings.filter {
                    it.type == MappingType.TAP && it.holdMode && pressedKeys.contains(it.keyCode)
                }.forEach { heldButton ->
                    dispatchNormalizedTap(heldButton.xPercent, heldButton.yPercent, durationMs = 130L)
                }
                mainHandler.postDelayed(this, 145L)
            }
        }
        holdLoopRunnable = runnable
        mainHandler.postDelayed(runnable, 145L)
    }

    private fun dispatchJoystickVector(node: KeyBindingNode) {
        val dirs = node.secondaryKeyCodes
        if (dirs.size < 4) return
        val up = pressedKeys.contains(dirs[0])
        val down = pressedKeys.contains(dirs[1])
        val left = pressedKeys.contains(dirs[2])
        val right = pressedKeys.contains(dirs[3])

        var dx = 0f
        var dy = 0f
        if (up) dy -= 1f
        if (down) dy += 1f
        if (left) dx -= 1f
        if (right) dx += 1f
        if (dx == 0f && dy == 0f) return

        val mag = hypot(dx, dy)
        val nx = dx / mag
        val ny = dy / mag
        val endX = (node.xPercent + nx * node.radiusPercent).coerceIn(0.02f, 0.98f)
        val endY = (node.yPercent + ny * node.radiusPercent * 1.4f).coerceIn(0.02f, 0.98f)
        dispatchNormalizedSwipe(node.xPercent, node.yPercent, endX, endY, durationMs = 135L)
    }

    private fun dispatchNormalizedTap(xPercent: Float, yPercent: Float, durationMs: Long) {
        val (w, h) = getScreenDimensions()
        val x = (xPercent * w).coerceIn(1f, w - 1f)
        val y = (yPercent * h).coerceIn(1f, h - 1f)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun dispatchNormalizedSwipe(
        startXPercent: Float,
        startYPercent: Float,
        endXPercent: Float,
        endYPercent: Float,
        durationMs: Long
    ) {
        val (w, h) = getScreenDimensions()
        val sx = (startXPercent * w).coerceIn(1f, w - 1f)
        val sy = (startYPercent * h).coerceIn(1f, h - 1f)
        val ex = (endXPercent * w).coerceIn(1f, w - 1f)
        val ey = (endYPercent * h).coerceIn(1f, h - 1f)
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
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

    private fun showOrUpdateHudOverlay(profile: GameKeyProfile) {
        val wm = windowManager ?: return
        val bindings = PresetLibrary.deserializeBindings(profile.bindingsJson).filter { it.enabled }

        if (hudOverlayView == null) {
            val view = KeyMapHudOverlayView(this)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            runCatching {
                wm.addView(view, params)
                hudOverlayView = view
            }
        }
        hudOverlayView?.updateData(profile, bindings)
    }

    private fun refreshHudOverlay() {
        val active = KeyMapperRuntimeBridge.activeProfile.value ?: return
        if (active.showHudOverlay && KeyMapperRuntimeBridge.foregroundPackage.value == active.packageName) {
            showOrUpdateHudOverlay(active)
        } else {
            removeHudOverlay()
        }
    }

    private fun removeHudOverlay() {
        val view = hudOverlayView ?: return
        runCatching { windowManager?.removeViewImmediate(view) }
        hudOverlayView = null
    }

    private fun releaseAllInputs() {
        pressedKeys.clear()
        KeyMapperRuntimeBridge.updatePressedKeys(emptySet())
        holdLoopRunnable?.let { mainHandler.removeCallbacks(it) }
        holdLoopRunnable = null
    }

    override fun onInterrupt() {
        releaseAllInputs()
        removeHudOverlay()
    }

    override fun onDestroy() {
        super.onDestroy()
        releaseAllInputs()
        removeHudOverlay()
        profilesJob?.cancel()
        serviceScope.cancel()
        KeyMapperRuntimeBridge.setServiceConnected(false)
    }
}

private class KeyMapHudOverlayView(context: Context) : View(context) {
    private var profile: GameKeyProfile? = null
    private var bindings: List<KeyBindingNode> = emptyList()

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 24f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 11, 14, 20)
        style = Paint.Style.FILL
    }
    private val bannerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 138, 66)
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    fun updateData(profile: GameKeyProfile, bindings: List<KeyBindingNode>) {
        this.profile = profile
        this.bindings = bindings
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = profile ?: return
        val alphaInt = (p.hudOpacity.coerceIn(0.15f, 1f) * 255).toInt()
        val pressed = KeyMapperRuntimeBridge.pressedKeyCodes.value
        val paused = KeyMapperRuntimeBridge.isPaused.value
        val aimOn = KeyMapperRuntimeBridge.isAimModeActive.value

        // Top subtle status pill
        val statusText = buildString {
            append("FIREKEY TV • ")
            append(if (paused) "PAUSED (F12)" else "ACTIVE")
            if (aimOn && !paused) append(" • AIM LOCK ON")
        }
        val pillWidth = bannerTextPaint.measureText(statusText) + 48f
        val pillRect = RectF(28f, 22f, 28f + pillWidth, 64f)
        canvas.drawRoundRect(pillRect, 20f, 20f, bannerPaint)
        bannerTextPaint.color = if (paused) Color.rgb(239, 68, 68) else Color.rgb(0, 229, 255)
        canvas.drawText(statusText, 52f, 50f, bannerTextPaint)

        if (paused) return

        val w = width.toFloat()
        val h = height.toFloat()

        for (node in bindings) {
            val cx = node.xPercent * w
            val cy = node.yPercent * h
            val isPressed = pressed.contains(node.keyCode) ||
                node.secondaryKeyCodes.any { pressed.contains(it) }

            if (node.type == MappingType.JOYSTICK_4WAY) {
                val radius = node.radiusPercent * w.coerceAtLeast(h) * 0.55f
                badgeBgPaint.color = Color.argb((alphaInt * 0.45f).toInt(), 18, 23, 34)
                badgeBorderPaint.color = if (isPressed) {
                    Color.argb(alphaInt, 255, 107, 26)
                } else {
                    Color.argb(alphaInt, 0, 229, 255)
                }
                canvas.drawCircle(cx, cy, radius, badgeBgPaint)
                canvas.drawCircle(cx, cy, radius, badgeBorderPaint)
                badgeTextPaint.alpha = alphaInt
                canvas.drawText(node.keyDisplay, cx, cy + 8f, badgeTextPaint)
            } else {
                val label = node.keyDisplay
                val pillW = (badgeTextPaint.measureText(label) + 28f).coerceAtLeast(52f)
                val pillH = 38f
                val rect = RectF(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)

                badgeBgPaint.color = if (isPressed) {
                    Color.argb(alphaInt, 255, 107, 26)
                } else {
                    Color.argb((alphaInt * 0.72f).toInt(), 20, 26, 38)
                }
                badgeBorderPaint.color = if (isPressed) {
                    Color.argb(255, 255, 210, 128)
                } else if (node.type == MappingType.AIM_CROSSHAIR) {
                    Color.argb(alphaInt, 0, 229, 255)
                } else {
                    Color.argb((alphaInt * 0.85f).toInt(), 255, 107, 26)
                }

                canvas.drawRoundRect(rect, 12f, 12f, badgeBgPaint)
                canvas.drawRoundRect(rect, 12f, 12f, badgeBorderPaint)
                badgeTextPaint.alpha = alphaInt
                canvas.drawText(label, cx, cy + 8f, badgeTextPaint)
            }
        }
    }
}
