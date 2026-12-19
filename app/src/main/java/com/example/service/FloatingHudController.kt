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
import kotlin.math.hypot

/**
 * Manages two TYPE_ACCESSIBILITY_OVERLAY layers over the active game:
 *  1. Full-screen HUD badge layer:
 *       - Normal Play Mode: FLAG_NOT_TOUCHABLE so real mouse clicks pass straight into Free Fire & CS Rank shop!
 *       - Live Edit Mode: TOUCHABLE so the user can drag ANY key badge (WASD, Fire, Scope, Jump, C, Z, G, Bag...)
 *         directly onto the exact button on the real TV game screen, just like BlueStacks!
 *  2. Compact draggable floating toolbar pinned cleanly to TOP-RIGHT so it never overlaps Free Fire's HUD 3 editor bar.
 */
class FloatingHudController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onTogglePause: () -> Unit,
    private val onToggleHud: () -> Unit,
    private val onAiAutoMap: () -> Unit,
    private val onToggleEditMode: (Boolean) -> Unit,
    private val onSaveEditedBindings: (List<KeyBindingNode>) -> Unit,
    private val onReturnToApp: () -> Unit
) {
    private var hudOverlayView: KeyMapHudOverlayView? = null
    private var hudOverlayParams: WindowManager.LayoutParams? = null
    private var miniToolbarView: LinearLayout? = null
    private var miniToolbarParams: WindowManager.LayoutParams? = null

    private var statusDotView: View? = null
    private var diagTextView: TextView? = null
    private var modeChipView: TextView? = null
    private var pauseBtnView: TextView? = null
    private var editBtnView: TextView? = null
    private var hudBtnView: TextView? = null

    private var currentBindings: MutableList<KeyBindingNode> = mutableListOf()
    private var isShowing = false
    private var currentEditMode = false

    fun showOrUpdate(profile: GameKeyProfile, bindings: List<KeyBindingNode>) {
        currentBindings = bindings.toMutableList()
        if (!isShowing) {
            attachFullScreenBadges()
            attachMiniToolbar()
            isShowing = true
        }
        hudOverlayView?.updateData(profile, currentBindings)
        updateHudWindowTouchability(KeyMapperRuntimeBridge.isEditOverlayMode.value)
        refreshToolbarState()
    }

    fun invalidateHud() {
        updateHudWindowTouchability(KeyMapperRuntimeBridge.isEditOverlayMode.value)
        hudOverlayView?.invalidate()
        refreshToolbarState()
    }

    fun hideAll() {
        hudOverlayView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        hudOverlayView = null
        hudOverlayParams = null
        miniToolbarView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        miniToolbarView = null
        miniToolbarParams = null
        currentEditMode = false
        isShowing = false
    }

    fun setOverlaysTemporarilyHidden(hidden: Boolean) {
        val visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        hudOverlayView?.visibility = visibility
        miniToolbarView?.visibility = visibility
    }

    private fun updateHudWindowTouchability(editMode: Boolean) {
        if (currentEditMode == editMode) return
        currentEditMode = editMode
        val view = hudOverlayView ?: return
        val params = hudOverlayParams ?: return
        params.flags = if (editMode) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        }
        runCatching { windowManager.updateViewLayout(view, params) }
        view.invalidate()
    }

    private fun attachFullScreenBadges() {
        if (hudOverlayView != null) return
        val view = KeyMapHudOverlayView(
            context = context,
            onNodeMoved = { nodeId, newX, newY ->
                val idx = currentBindings.indexOfFirst { it.id == nodeId }
                if (idx >= 0) {
                    currentBindings[idx] = currentBindings[idx].copy(
                        xPercent = newX.coerceIn(0.03f, 0.97f),
                        yPercent = newY.coerceIn(0.05f, 0.95f)
                    )
                    hudOverlayView?.updateBindingsOnly(currentBindings)
                }
            }
        )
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
            hudOverlayParams = params
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachMiniToolbar() {
        if (miniToolbarView != null) return

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.argb(232, 11, 15, 23))
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.rgb(0, 229, 255))
            }
        }

        val dot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(5) }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(34, 197, 94))
            }
        }
        statusDotView = dot

        val modeChip = TextView(context).apply {
            text = "KB/M"
            setTextColor(Color.rgb(0, 229, 255))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(0, 0, dp(6), 0)
            maxLines = 1
        }
        modeChipView = modeChip

        val diag = TextView(context).apply {
            text = "READY"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(0, 0, dp(6), 0)
            maxLines = 1
        }
        diagTextView = diag

        val pauseBtn = makePillButton("SHOP", Color.rgb(34, 197, 94)) {
            onTogglePause()
            refreshToolbarState()
        }
        pauseBtnView = pauseBtn

        val aiBtn = makePillButton("AI", Color.rgb(168, 85, 247)) {
            onAiAutoMap()
        }

        val editBtn = makePillButton("EDIT", Color.rgb(255, 107, 26)) {
            val next = !KeyMapperRuntimeBridge.isEditOverlayMode.value
            if (!next) {
                onSaveEditedBindings(currentBindings.toList())
            }
            KeyMapperRuntimeBridge.setEditOverlayMode(next)
            updateHudWindowTouchability(next)
            onToggleEditMode(next)
            refreshToolbarState()
        }
        editBtnView = editBtn

        val hudBtn = makePillButton("HUD", Color.rgb(0, 229, 255)) {
            onToggleHud()
            hudOverlayView?.invalidate()
            refreshToolbarState()
        }
        hudBtnView = hudBtn

        val homeBtn = makePillButton("APP", Color.rgb(155, 168, 190)) {
            onReturnToApp()
        }

        container.addView(dot)
        container.addView(modeChip)
        container.addView(diag)
        container.addView(pauseBtn)
        container.addView(aiBtn)
        container.addView(editBtn)
        container.addView(hudBtn)
        container.addView(homeBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            // Dock cleanly at TOP-RIGHT so it never overlaps Free Fire's HUD 3 center bar
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(8)
        }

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
                        if (abs(dx) > 5 || abs(dy) > 5) {
                            dragged = true
                            // END gravity moves left when x increases
                            params.x = (startX - dx).coerceAtLeast(0)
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
        modeChip.setOnTouchListener(dragListener)
        dot.setOnTouchListener(dragListener)

        runCatching {
            windowManager.addView(container, params)
            miniToolbarView = container
            miniToolbarParams = params
        }
    }

    private fun refreshToolbarState() {
        val paused = KeyMapperRuntimeBridge.isPaused.value
        val editMode = KeyMapperRuntimeBridge.isEditOverlayMode.value
        val showHud = KeyMapperRuntimeBridge.showHudBadges.value
        val mode = KeyMapperRuntimeBridge.activeInputMode.value
        val diagText = KeyMapperRuntimeBridge.lastKeyDiagnostic.value

        statusDotView?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(
                when {
                    editMode -> Color.rgb(255, 107, 26)
                    paused -> Color.rgb(239, 68, 68)
                    else -> Color.rgb(34, 197, 94)
                }
            )
        }

        modeChipView?.text = mode.shortLabel
        diagTextView?.text = when {
            editMode -> "DRAG KEYS"
            paused -> "SHOP MODE"
            else -> diagText.take(16)
        }

        updatePillColors(
            pauseBtnView,
            if (paused) "PLAY" else "SHOP",
            if (paused) Color.rgb(239, 68, 68) else Color.rgb(34, 197, 94)
        )
        updatePillColors(
            editBtnView,
            if (editMode) "SAVE" else "EDIT",
            if (editMode) Color.rgb(34, 197, 94) else Color.rgb(255, 107, 26)
        )
        updatePillColors(
            hudBtnView,
            if (showHud) "HUD" else "SHOW",
            if (showHud) Color.rgb(0, 229, 255) else Color.rgb(105, 118, 141)
        )
    }

    private fun makePillButton(text: String, accentColor: Int, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(7), dp(3), dp(7), dp(3))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(4)
            }
            background = GradientDrawable().apply {
                setColor(Color.argb(72, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
                cornerRadius = dp(9).toFloat()
                setStroke(dp(1), accentColor)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun updatePillColors(button: TextView?, label: String, accentColor: Int) {
        button ?: return
        button.text = label
        button.background = GradientDrawable().apply {
            setColor(Color.argb(72, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
            cornerRadius = dp(9).toFloat()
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

private class KeyMapHudOverlayView(
    context: Context,
    private val onNodeMoved: (nodeId: String, xPercent: Float, yPercent: Float) -> Unit
) : View(context) {
    private var profile: GameKeyProfile? = null
    private var bindings: List<KeyBindingNode> = emptyList()
    private var draggingNodeId: String? = null

    private val editScrimPaint = Paint().apply {
        color = Color.argb(75, 5, 8, 14)
        style = Paint.Style.FILL
    }
    private val editBannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 107, 26)
        textSize = 26f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 21f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    fun updateData(profile: GameKeyProfile, bindings: List<KeyBindingNode>) {
        this.profile = profile
        this.bindings = bindings
        invalidate()
    }

    fun updateBindingsOnly(bindings: List<KeyBindingNode>) {
        this.bindings = bindings
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!KeyMapperRuntimeBridge.isEditOverlayMode.value) return false
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                var bestId: String? = null
                var bestDist = 90f
                for (node in bindings) {
                    val cx = node.xPercent * w
                    val cy = node.yPercent * h
                    val d = hypot(event.x - cx, event.y - cy)
                    val hitRadius = if (node.type == MappingType.JOYSTICK_4WAY) 130f else 85f
                    if (d < hitRadius && d < bestDist) {
                        bestDist = d
                        bestId = node.id
                    }
                }
                draggingNodeId = bestId
                invalidate()
                return bestId != null
            }
            MotionEvent.ACTION_MOVE -> {
                val id = draggingNodeId ?: return false
                onNodeMoved(id, event.x / w, event.y / h)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                draggingNodeId = null
                invalidate()
                return true
            }
        }
        return false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val p = profile ?: return
        val editMode = KeyMapperRuntimeBridge.isEditOverlayMode.value
        if (!editMode && (KeyMapperRuntimeBridge.isPaused.value || !KeyMapperRuntimeBridge.showHudBadges.value)) {
            return
        }

        val w = width.toFloat()
        val h = height.toFloat()
        val minDim = w.coerceAtMost(h)

        if (editMode) {
            canvas.drawRect(0f, 0f, w, h, editScrimPaint)
            canvas.drawText(
                "EDIT MODE: DRAG ANY KEY ONTO FREE FIRE BUTTON • TAP 'SAVE' WHEN DONE",
                w / 2f,
                h - 46f,
                editBannerPaint
            )
        }

        val alphaInt = if (editMode) 245 else (p.hudOpacity.coerceIn(0.2f, 1f) * 255).toInt()
        val pressed = KeyMapperRuntimeBridge.pressedKeyCodes.value

        for (node in bindings) {
            val cx = node.xPercent * w
            val cy = node.yPercent * h
            val isDragging = node.id == draggingNodeId
            val isPressed = isDragging ||
                pressed.contains(node.keyCode) ||
                node.secondaryKeyCodes.any { pressed.contains(it) }

            if (node.type == MappingType.JOYSTICK_4WAY) {
                val radius = node.radiusPercent * minDim * 1.45f
                badgeBgPaint.color = Color.argb((alphaInt * 0.35f).toInt(), 18, 23, 34)
                badgeBorderPaint.color = if (isPressed) {
                    Color.argb(alphaInt, 255, 107, 26)
                } else {
                    Color.argb(alphaInt, 0, 229, 255)
                }
                canvas.drawCircle(cx, cy, radius, badgeBgPaint)
                canvas.drawCircle(cx, cy, radius, badgeBorderPaint)
                badgeTextPaint.alpha = alphaInt
                canvas.drawText(node.keyDisplay, cx, cy + 7f, badgeTextPaint)
            } else {
                val label = node.keyDisplay
                val pillW = (badgeTextPaint.measureText(label) + 22f).coerceAtLeast(44f)
                val pillH = 32f
                val rect = RectF(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)

                badgeBgPaint.color = if (isPressed) {
                    Color.argb(alphaInt, 255, 107, 26)
                } else {
                    Color.argb((alphaInt * 0.72f).toInt(), 18, 24, 36)
                }
                badgeBorderPaint.color = when {
                    isPressed -> Color.argb(255, 255, 220, 140)
                    node.type == MappingType.AIM_CROSSHAIR -> Color.argb(alphaInt, 0, 229, 255)
                    else -> Color.argb((alphaInt * 0.9f).toInt(), 255, 107, 26)
                }

                canvas.drawRoundRect(rect, 10f, 10f, badgeBgPaint)
                canvas.drawRoundRect(rect, 10f, 10f, badgeBorderPaint)
                badgeTextPaint.alpha = alphaInt
                canvas.drawText(label, cx, cy + 7f, badgeTextPaint)
            }
        }
    }
}
