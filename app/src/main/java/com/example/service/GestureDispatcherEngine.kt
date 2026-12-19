package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.data.KeyBindingNode
import kotlin.math.hypot
import kotlin.math.min

/**
 * Multi-touch gesture engine built on AccessibilityService.dispatchGesture().
 *
 * Uses continuous strokes (willContinue = true / continueStroke) on API 26+ so
 * holding WASD keeps the virtual thumb glued to Free Fire's joystick instead of
 * repeatedly lifting and re-tapping every frame, and lets simultaneous taps
 * (Jump / Crouch / Fire / Gloo Wall) execute without cancelling movement.
 */
class GestureDispatcherEngine(
    private val service: AccessibilityService,
    private val screenSizeProvider: () -> Pair<Float, Float>
) {
    private val handler = Handler(Looper.getMainLooper())
    private var joystickActiveStroke: GestureDescription.StrokeDescription? = null
    private var joystickCurrentX = 0f
    private var joystickCurrentY = 0f
    private var joystickCenterX = 0f
    private var joystickCenterY = 0f
    private var joystickHoldNode: KeyBindingNode? = null

    private var activeDx = 0f
    private var activeDy = 0f
    private var lastJoystickInputMs = 0L
    private var joystickLoopRunning = false
    private var isJoystickDispatchInFlight = false
    private var pendingJoystickRelease = false

    private val joystickTick = object : Runnable {
        override fun run() {
            val node = joystickHoldNode
            val timedOut = lastJoystickInputMs > 0L &&
                (System.currentTimeMillis() - lastJoystickInputMs) > STUCK_KEY_WATCHDOG_MS
            if (node == null || (activeDx == 0f && activeDy == 0f) || timedOut) {
                finishJoystickStroke()
                return
            }
            if (!isJoystickDispatchInFlight) {
                stepJoystickStroke(node)
            }
            handler.postDelayed(this, HOLD_STEP_MS)
        }
    }

    fun updateJoystickDirection(node: KeyBindingNode, dx: Float, dy: Float) {
        if (dx == 0f && dy == 0f) {
            releaseJoystick()
            return
        }
        lastJoystickInputMs = System.currentTimeMillis()
        val wasInactive = joystickHoldNode == null || (activeDx == 0f && activeDy == 0f)
        joystickHoldNode = node
        activeDx = dx
        activeDy = dy
        pendingJoystickRelease = false

        if (wasInactive) {
            startJoystickLoop()
        } else if (!isJoystickDispatchInFlight) {
            stepJoystickStroke(node)
        }
    }

    fun releaseJoystick() {
        activeDx = 0f
        activeDy = 0f
        if (joystickActiveStroke != null) {
            pendingJoystickRelease = true
            if (!isJoystickDispatchInFlight) {
                finishJoystickStroke()
            }
        } else {
            joystickHoldNode = null
            joystickLoopRunning = false
            handler.removeCallbacks(joystickTick)
        }
    }

    fun releaseAll() {
        handler.removeCallbacks(joystickTick)
        joystickLoopRunning = false
        activeDx = 0f
        activeDy = 0f
        pendingJoystickRelease = false
        if (joystickActiveStroke != null && !isJoystickDispatchInFlight) {
            finishJoystickStroke()
        } else {
            joystickActiveStroke = null
            joystickHoldNode = null
            isJoystickDispatchInFlight = false
        }
    }

    fun dispatchTap(xPercent: Float, yPercent: Float, durationMs: Long = 55L) {
        val (w, h) = screenSizeProvider()
        val x = (xPercent * w).coerceIn(1f, w - 1f)
        val y = (yPercent * h).coerceIn(1f, h - 1f)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(25L))
        dispatchWithCurrentJoystickIfNeeded(stroke)
    }

    fun dispatchDoubleTap(xPercent: Float, yPercent: Float) {
        dispatchTap(xPercent, yPercent, 45L)
        handler.postDelayed({
            dispatchTap(xPercent, yPercent, 45L)
        }, 85L)
    }

    fun dispatchSwipe(
        startXPercent: Float,
        startYPercent: Float,
        endXPercent: Float,
        endYPercent: Float,
        durationMs: Long = 135L
    ) {
        val (w, h) = screenSizeProvider()
        val sx = (startXPercent * w).coerceIn(1f, w - 1f)
        val sy = (startYPercent * h).coerceIn(1f, h - 1f)
        val ex = (endXPercent * w).coerceIn(1f, w - 1f)
        val ey = (endYPercent * h).coerceIn(1f, h - 1f)
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(35L))
        dispatchWithCurrentJoystickIfNeeded(stroke)
    }

    /**
     * Combines an action tap/swipe with an active joystick hold on API 26+ so pressing
     * Jump / Crouch / Fire while holding W does NOT kill your movement thumb!
     */
    private fun dispatchWithCurrentJoystickIfNeeded(actionStroke: GestureDescription.StrokeDescription) {
        val builder = GestureDescription.Builder()
        val node = joystickHoldNode

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            node != null &&
            joystickActiveStroke != null &&
            (activeDx != 0f || activeDy != 0f)
        ) {
            val prev = joystickActiveStroke!!
            val (tx, ty) = computeJoystickTargetPx(node)
            val holdPath = Path().apply {
                moveTo(joystickCurrentX, joystickCurrentY)
                if (hypot(tx - joystickCurrentX, ty - joystickCurrentY) >= 1f) {
                    lineTo(tx, ty)
                }
            }
            val continued = runCatching {
                prev.continueStroke(holdPath, 0L, HOLD_STEP_MS, true)
            }.getOrNull()

            if (continued != null) {
                builder.addStroke(continued)
                builder.addStroke(actionStroke)
                joystickActiveStroke = continued
                joystickCurrentX = tx
                joystickCurrentY = ty
                dispatchGestureInternal(builder.build(), isJoystickUpdate = true)
                return
            }
        }

        builder.addStroke(actionStroke)
        val ok = runCatching {
            service.dispatchGesture(builder.build(), null, null)
        }.getOrDefault(false)
        if (!ok) {
            Log.w(TAG, "dispatchGesture returned false for action stroke")
        }
    }

    private fun startJoystickLoop() {
        val node = joystickHoldNode ?: return
        if (!joystickLoopRunning) {
            joystickLoopRunning = true
            if (!isJoystickDispatchInFlight) {
                stepJoystickStroke(node)
            }
            handler.postDelayed(joystickTick, HOLD_STEP_MS)
        }
    }

    private fun stepJoystickStroke(node: KeyBindingNode) {
        val (w, h) = screenSizeProvider()
        val cx = (node.xPercent * w).coerceIn(2f, w - 2f)
        val cy = (node.yPercent * h).coerceIn(2f, h - 2f)
        val (tx, ty) = computeJoystickTargetPx(node)

        val builder = GestureDescription.Builder()
        val stroke: GestureDescription.StrokeDescription? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val existing = joystickActiveStroke
                if (existing == null || hypot(cx - joystickCenterX, cy - joystickCenterY) > 4f) {
                    // Initial touch at joystick center dragging out to directional rim
                    joystickCenterX = cx
                    joystickCenterY = cy
                    val initPath = Path().apply {
                        moveTo(cx, cy)
                        lineTo(tx, ty)
                    }
                    GestureDescription.StrokeDescription(initPath, 0L, HOLD_STEP_MS, true)
                } else {
                    // Keep thumb continuously pressed and smoothly steer to new angle
                    val movePath = Path().apply {
                        moveTo(joystickCurrentX, joystickCurrentY)
                        if (hypot(tx - joystickCurrentX, ty - joystickCurrentY) >= 1f) {
                            lineTo(tx, ty)
                        }
                    }
                    runCatching {
                        existing.continueStroke(movePath, 0L, HOLD_STEP_MS, true)
                    }.getOrElse {
                        val fallback = Path().apply {
                            moveTo(cx, cy)
                            lineTo(tx, ty)
                        }
                        GestureDescription.StrokeDescription(fallback, 0L, HOLD_STEP_MS, true)
                    }
                }
            } else {
                val legacyPath = Path().apply {
                    moveTo(cx, cy)
                    lineTo(tx, ty)
                }
                GestureDescription.StrokeDescription(legacyPath, 0L, HOLD_STEP_MS)
            }

        if (stroke == null) return
        builder.addStroke(stroke)
        joystickActiveStroke = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) stroke else null
        joystickCurrentX = tx
        joystickCurrentY = ty
        dispatchGestureInternal(builder.build(), isJoystickUpdate = true)
    }

    private fun finishJoystickStroke() {
        handler.removeCallbacks(joystickTick)
        joystickLoopRunning = false
        pendingJoystickRelease = false

        val existing = joystickActiveStroke
        joystickActiveStroke = null
        joystickHoldNode = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && existing != null) {
            val endPath = Path().apply {
                moveTo(joystickCurrentX, joystickCurrentY)
                lineTo(joystickCenterX, joystickCenterY)
            }
            val liftStroke = runCatching {
                existing.continueStroke(endPath, 0L, 40L, false)
            }.getOrNull()
            if (liftStroke != null) {
                dispatchGestureInternal(
                    GestureDescription.Builder().addStroke(liftStroke).build(),
                    isJoystickUpdate = false
                )
            }
        }
    }

    private fun dispatchGestureInternal(
        description: GestureDescription,
        isJoystickUpdate: Boolean
    ) {
        if (isJoystickUpdate) {
            isJoystickDispatchInFlight = true
        }
        val dispatched = runCatching {
            service.dispatchGesture(
                description,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (isJoystickUpdate) {
                            isJoystickDispatchInFlight = false
                            if (pendingJoystickRelease || (activeDx == 0f && activeDy == 0f)) {
                                finishJoystickStroke()
                            }
                        }
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (isJoystickUpdate) {
                            isJoystickDispatchInFlight = false
                            joystickActiveStroke = null
                            if (pendingJoystickRelease || (activeDx == 0f && activeDy == 0f)) {
                                joystickHoldNode = null
                                joystickLoopRunning = false
                                handler.removeCallbacks(joystickTick)
                            }
                        }
                    }
                },
                handler
            )
        }.getOrDefault(false)

        if (!dispatched && isJoystickUpdate) {
            isJoystickDispatchInFlight = false
            joystickActiveStroke = null
            Log.w(TAG, "Joystick dispatchGesture returned false")
        }
    }

    private fun computeJoystickTargetPx(node: KeyBindingNode): Pair<Float, Float> {
        val (w, h) = screenSizeProvider()
        val cx = (node.xPercent * w).coerceIn(2f, w - 2f)
        val cy = (node.yPercent * h).coerceIn(2f, h - 2f)
        val mag = hypot(activeDx, activeDy).coerceAtLeast(1f)
        val nx = activeDx / mag
        val ny = activeDy / mag
        // True circular pixel radius calibrated for 16:9 Free Fire joystick rim
        val radiusPx = node.radiusPercent * min(w, h) * 1.65f
        val tx = (cx + nx * radiusPx).coerceIn(2f, w - 2f)
        val ty = (cy + ny * radiusPx).coerceIn(2f, h - 2f)
        return tx to ty
    }

    companion object {
        private const val TAG = "GestureDispatcher"
        private const val HOLD_STEP_MS = 105L
        private const val STUCK_KEY_WATCHDOG_MS = 1400L
    }
}
