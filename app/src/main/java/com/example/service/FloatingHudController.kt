package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.data.GameKeyProfile
import com.example.data.KeyBindingNode
import com.example.data.MappingType
import kotlin.math.abs

/**
 * Manages two separate TYPE_ACCESSIBILITY_OVERLAY windows over the active game:
 *  1. Full-screen pass-through HUD badge layer (FLAG_NOT_TOUCHABLE | FLAG_LAYOUT_NO_LIMITS)
 *     so all mouse clicks pass straight through into Free Fire.
 *  2. Compact draggable floating control pill (touchable with mouse/air-mouse/pointer)
 *     showing live engine status, last key received diagnostic, Pause/Resume, HUD toggle,
 *     Arrows=WASD toggle, quick Test-Fire tap, and Home button.
 */
class FloatingHudController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onTogglePause: () -> Unit,
    private val onToggleHud: () -> Unit,
    private val onToggleArrowsAsWasd: () -> Unit,
    private val onTestFireTap: () -> Unit,
    private val onReturnToApp: () -> Unit
) {
    private var hudOverlayView: KeyMapHudOverlayView? = null
    private var miniToolbarView: LinearLayout? = null
    private var miniToolbarParams: WindowManager.LayoutParams? = null

    private var statusDotView: View? = null
    private var diagTextView: TextView? = null
    private var pauseBtnView: TextView? = null
    private var hudBtnView: TextView? = null
    private var arrowBtnView: TextView? = null

    private var isShowing = false

    fun showOrUpdate(profile: GameKeyProfile, bindings: List<KeyBindingNode>) {
        if (!isShowing) {
            attachFullScreenBadges()
            attachMiniToolbar()
            isShowing = true
        }
        hudOverlayView?.updateData(profile, bindings)
        refreshToolbarState()
    }

    fun invalidateHud() {
        hudOverlayView?.invalidate()
        refreshToolbarState()
    }

    fun hideAll() {
        hudOverlayView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        hudOverlayView = null
        miniToolbarView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        miniToolbarView = null
        miniToolbarParams = null
        isShowing = false
    }

    private fun attachFullScreenBadges() {
        if (hudOverlayView != null) return
        val view = KeyMapHudOverlayView(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        runCatching {
            windowManager.addView(view, params)
            hudOverlayView = view
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachMiniToolbar() {
        if (miniToolbarView != null) return

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.argb(228, 12, 16, 24))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.rgb(0, 229, 255))
            }
        }

        // Drag handle + live status dot + diagnostic text
        val dot = View(context).apply {
            val lp = LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                marginEnd = dp(6)
            }
            layoutParams = lp
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(34, 197, 94))
            }
        }
        statusDotView = dot

        val diag = TextView(context).apply {
            text = "FIREKEY • ON"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(0, 0, dp(8), 0)
            maxLines = 1
        }
        diagTextView = diag

        val pauseBtn = makePillButton("ON", Color.rgb(34, 197, 94)) {
            onTogglePause()
            refreshToolbarState()
        }
        pauseBtnView = pauseBtn

        val hudBtn = makePillButton("HUD", Color.rgb(0, 229, 255)) {
            onToggleHud()
            hudOverlayView?.invalidate()
            refreshToolbarState()
        }
        hudBtnView = hudBtn

        val arrowBtn = makePillButton("↑=W", Color.rgb(255, 107, 26)) {
            onToggleArrowsAsWasd()
            refreshToolbarState()
        }
        arrowBtnView = arrowBtn

        val fireBtn = makePillButton("TAP", Color.rgb(255, 107, 26)) {
            onTestFireTap()
        }

        val homeBtn = makePillButton("APP", Color.rgb(155, 168, 190)) {
            onReturnToApp()
        }

        container.addView(dot)
        container.addView(diag)
        container.addView(pauseBtn)
        container.addView(hudBtn)
        container.addView(arrowBtn)
        container.addView(fireBtn)
        container.addView(homeBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(10)
        }

        // Allow dragging the mini toolbar out of the way using mouse or touch
        val dragListener = object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var dragged = false

            override fun onTouch(v: View?, event: MotionEvent?): Boolean {
                val e = event ?: return false
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = e.rawX
                        touchY = e.rawY
                        dragged = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - touchX).toInt()
                        val dy = (e.rawY - touchY).toInt()
                        if (abs(dx) > 6 || abs(dy) > 6) {
                            dragged = true
                            params.x = startX + dx
                            params.y = (startY + dy).coerceAtLeast(0)
                            runCatching { windowManager.updateViewLayout(container, params) }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> return dragged
                }
                return false
            }
        }
        diag.setOnTouchListener(dragListener)
        dot.setOnTouchListener(dragListener)

        runCatching {
            windowManager.addView(container, params)
            miniToolbarView = container
            miniToolbarParams = params
        }
    }

    private fun refreshToolbarState() {
        val paused = KeyMapperRuntimeBridge.isPaused.value
        val showHud = KeyMapperRuntimeBridge.showHudBadges.value
        val arrowsOn = KeyMapperRuntimeBridge.arrowsActAsWasd.value
        val diagText = KeyMapperRuntimeBridge.lastKeyDiagnostic.value
        val aimOn = KeyMapperRuntimeBridge.isAimModeActive.value

        statusDotView?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(
                if (paused) Color.rgb(239, 68, 68) else Color.rgb(34, 197, 94)
            )
        }

        diagTextView?.text = buildString {
            if (paused) {
                append("PAUSED")
            } else {
                if (aimOn) append("AIM • ")
                append(diagText.take(22))
            }
        }

        updatePillColors(pauseBtnView, if (paused) "OFF" else "ON", if (paused) Color.rgb(239, 68, 68) else Color.rgb(34, 197, 94))
        updatePillColors(hudBtnView, if (showHud) "HUD" else "HIDE", if (showHud) Color.rgb(0, 229, 255) else Color.rgb(105, 118, 141))
        updatePillColors(arrowBtnView, if (arrowsOn) "↑=W" else "↑OFF", if (arrowsOn) Color.rgb(255, 107, 26) else Color.rgb(105, 118, 141))
    }

    private fun makePillButton(text: String, accentColor: Int, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(4)
            }
            background = GradientDrawable().apply {
                setColor(Color.argb(65, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), accentColor)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun updatePillColors(button: TextView?, label: String, accentColor: Int) {
        button ?: return
        button.text = label
        button.background = GradientDrawable().apply {
            setColor(Color.argb(65, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), accentColor)
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
}

private class KeyMapHudOverlayView(context: Context) : View(context) {
    private var profile: GameKeyProfile? = null
    private var bindings: List<KeyBindingNode> = emptyList()

    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 22f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    fun updateData(profile: GameKeyProfile, bindings: List<KeyBindingNode>) {
        this.profile = profile
        this.bindings = bindings
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = profile ?: return
        if (KeyMapperRuntimeBridge.isPaused.value || !KeyMapperRuntimeBridge.showHudBadges.value) {
            return
        }

        val alphaInt = (p.hudOpacity.coerceIn(0.2f, 1f) * 255).toInt()
        val pressed = KeyMapperRuntimeBridge.pressedKeyCodes.value
        val w = width.toFloat()
        val h = height.toFloat()
        val minDim = w.coerceAtMost(h)

        for (node in bindings) {
            val cx = node.xPercent * w
            val cy = node.yPercent * h
            val isPressed = pressed.contains(node.keyCode) ||
                node.secondaryKeyCodes.any { pressed.contains(it) }

            if (node.type == MappingType.JOYSTICK_4WAY) {
                val radius = node.radiusPercent * minDim * 1.45f
                badgeBgPaint.color = Color.argb((alphaInt * 0.38f).toInt(), 18, 23, 34)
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
                val pillW = (badgeTextPaint.measureText(label) + 26f).coerceAtLeast(48f)
                val pillH = 34f
                val rect = RectF(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)

                badgeBgPaint.color = if (isPressed) {
                    Color.argb(alphaInt, 255, 107, 26)
                } else {
                    Color.argb((alphaInt * 0.68f).toInt(), 20, 26, 38)
                }
                badgeBorderPaint.color = when {
                    isPressed -> Color.argb(255, 255, 210, 128)
                    node.type == MappingType.AIM_CROSSHAIR -> Color.argb(alphaInt, 0, 229, 255)
                    else -> Color.argb((alphaInt * 0.85f).toInt(), 255, 107, 26)
                }

                canvas.drawRoundRect(rect, 11f, 11f, badgeBgPaint)
                canvas.drawRoundRect(rect, 11f, 11f, badgeBorderPaint)
                badgeTextPaint.alpha = alphaInt
                canvas.drawText(label, cx, cy + 7f, badgeTextPaint)
            }
        }
    }
}
