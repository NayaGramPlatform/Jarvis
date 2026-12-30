package org.nayagram.mirahai.cursor

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import kotlin.math.max

/**
 * Authorized, touch-passthrough computer-style AI Action Cursor rendered via
 * [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY] ONLY while the user
 * has explicitly enabled Mirah AI's Accessibility Service and the Floating
 * Cursor Overlay setting.
 *
 * Security & privacy guarantees:
 * - FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE: never intercepts user touches or keys.
 * - Does not capture screen pixels, text fields, passwords, or notifications.
 * - Automatically detaches cleanly on interrupt, destroy, idle, or blocked apps.
 */
class AccessibilityActionCursorOverlay(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private var cursorView: PointerCanvasView? = null
    private var attached = false
    private val hideRunnable = Runnable { fadeOutAndDetach() }

    fun showEvent(event: ActionCursorEvent) {
        mainHandler.post {
            val wm = windowManager ?: return@post
            if (event.state == CursorState.IDLE) {
                fadeOutAndDetach()
                return@post
            }
            mainHandler.removeCallbacks(hideRunnable)
            val view = cursorView ?: PointerCanvasView(context).also { cursorView = it }
            if (!attached) {
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                val ok = runCatching { wm.addView(view, params) }.isSuccess
                if (!ok) return@post
                attached = true
            }
            view.alpha = 1f
            view.applyEvent(event)
            if (event.state.isTerminal) {
                val delayMs = when (event.state) {
                    CursorState.COMPLETED -> 950L
                    CursorState.FAILED -> 850L
                    else -> 750L
                }
                mainHandler.postDelayed(hideRunnable, delayMs)
            }
        }
    }

    fun hide() {
        mainHandler.post {
            mainHandler.removeCallbacks(hideRunnable)
            detachNow()
        }
    }

    private fun fadeOutAndDetach() {
        val view = cursorView ?: return
        if (!attached) return
        view.animate()
            .alpha(0f)
            .setDuration(260L)
            .withEndAction { detachNow() }
            .start()
    }

    private fun detachNow() {
        val wm = windowManager
        val view = cursorView
        if (attached && wm != null && view != null) {
            runCatching { wm.removeViewImmediate(view) }
        }
        attached = false
        view?.cancelAnimations()
    }

    private class PointerCanvasView(context: Context) : View(context) {
        private val density = context.resources.displayMetrics.density
        private var currentX = context.resources.displayMetrics.widthPixels * 0.5f
        private var currentY = context.resources.displayMetrics.heightPixels * 0.62f
        private var targetX = currentX
        private var targetY = currentY
        private var trailStartX = currentX
        private var trailStartY = currentY
        private var state: CursorState = CursorState.IDLE
        private var badgeLabel: String = ""
        private var rippleProgress: Float = 0f

        private var moveAnimator: ValueAnimator? = null
        private var rippleAnimator: ValueAnimator? = null

        private val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 1.8f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(95, 6, 182, 212)
        }
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 2.6f * density
        }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.8f * density
        }
        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(212, 255, 255, 255)
        }
        private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
        }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 11.5f * density
            isFakeBoldText = true
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pointerPath = Path()
        private val badgeRect = RectF()

        fun applyEvent(event: ActionCursorEvent) {
            state = event.state
            val dm = android.util.DisplayMetrics()
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val (realW, realH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
                val b = wm.currentWindowMetrics.bounds
                b.width().toFloat() to b.height().toFloat()
            } else {
                @Suppress("DEPRECATION")
                runCatching { wm?.defaultDisplay?.getRealMetrics(dm) }
                dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
            }
            val w = max(width.toFloat(), max(realW, context.resources.displayMetrics.widthPixels.toFloat())).coerceAtLeast(1f)
            val h = max(height.toFloat(), max(realH, context.resources.displayMetrics.heightPixels.toFloat())).coerceAtLeast(1f)
            val loc = IntArray(2)
            getLocationOnScreen(loc)
            val nextX = event.screenX?.takeIf { it > 0f }?.minus(loc[0]) ?: (event.normalizedX * w)
            val nextY = event.screenY?.takeIf { it > 0f }?.minus(loc[1]) ?: (event.normalizedY * h)

            badgeLabel = buildBadgeLabel(event)
            animateTo(nextX.coerceIn(24f, w - 24f), nextY.coerceIn(48f, h - 48f))

            if (event.state == CursorState.CLICKING || event.state == CursorState.COMPLETED) {
                triggerRipple()
            } else {
                invalidate()
            }
        }

        private fun buildBadgeLabel(event: ActionCursorEvent): String = when (event.state) {
            CursorState.PREPARING -> event.targetDescription.ifBlank { "Preparing" }
            CursorState.MOVING, CursorState.HOVERING -> event.targetDescription.ifBlank { event.actionType }
            CursorState.CLICKING -> event.targetDescription.ifBlank { "Tap" }
            CursorState.EXECUTING -> event.targetDescription.ifBlank { "Executing" }
            CursorState.WAITING -> "Confirm"
            CursorState.COMPLETED -> event.targetDescription.ifBlank { "Done" }
            CursorState.FAILED -> "Failed"
            CursorState.CANCELLED -> "Cancelled"
            CursorState.IDLE -> ""
        }

        private fun animateTo(nx: Float, ny: Float) {
            moveAnimator?.cancel()
            trailStartX = currentX
            trailStartY = currentY
            targetX = nx
            targetY = ny
            val sx = currentX
            val sy = currentY
            moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (state == CursorState.CLICKING) 140L else 280L
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener { anim ->
                    val t = anim.animatedValue as Float
                    currentX = sx + (targetX - sx) * t
                    currentY = sy + (targetY - sy) * t
                    invalidate()
                }
                start()
            }
        }

        private fun triggerRipple() {
            rippleAnimator?.cancel()
            rippleProgress = 0.05f
            rippleAnimator = ValueAnimator.ofFloat(0.05f, 1f).apply {
                duration = 380L
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    rippleProgress = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun cancelAnimations() {
            moveAnimator?.cancel()
            rippleAnimator?.cancel()
            rippleProgress = 0f
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (state == CursorState.IDLE) return

            val accent = when (state) {
                CursorState.COMPLETED -> Color.rgb(16, 185, 129) // Emerald
                CursorState.FAILED -> Color.rgb(239, 68, 68)     // Coral Red
                CursorState.WAITING -> Color.rgb(245, 158, 11)   // Amber
                CursorState.CANCELLED -> Color.rgb(148, 163, 184)
                else -> Color.rgb(6, 182, 212)                   // Neon Cyan
            }

            // Subtle motion trail
            if (trailStartX != currentX || trailStartY != currentY) {
                trailPaint.shader = LinearGradient(
                    trailStartX, trailStartY, currentX, currentY,
                    Color.argb(0, 37, 99, 235),
                    Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    Shader.TileMode.CLAMP
                )
                canvas.drawLine(trailStartX, trailStartY, currentX, currentY, trailPaint)
            }

            // Click / completion ripple ring
            if (rippleProgress in 0.01f..0.99f) {
                val radius = (10f + rippleProgress * 30f) * density
                val alpha = ((1f - rippleProgress) * 210f).toInt().coerceIn(0, 210)
                ripplePaint.color = Color.argb(alpha, Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawCircle(currentX, currentY, radius, ripplePaint)
            }

            // Computer-style pointer arrow (Royal Blue -> Neon Cyan gradient)
            val s = 1.05f * density
            pointerPath.reset()
            pointerPath.moveTo(currentX, currentY)
            pointerPath.lineTo(currentX + 0f, currentY + 24f * s)
            pointerPath.lineTo(currentX + 6.5f * s, currentY + 18.2f * s)
            pointerPath.lineTo(currentX + 11.2f * s, currentY + 26.8f * s)
            pointerPath.lineTo(currentX + 14.8f * s, currentY + 25.0f * s)
            pointerPath.lineTo(currentX + 10.2f * s, currentY + 16.5f * s)
            pointerPath.lineTo(currentX + 18.5f * s, currentY + 16.0f * s)
            pointerPath.close()

            // Soft outer glow
            canvas.save()
            canvas.translate(2f * density, 3f * density)
            shadowPaint.color = Color.argb(95, Color.red(accent), Color.green(accent), Color.blue(accent))
            canvas.drawPath(pointerPath, shadowPaint)
            canvas.restore()

            pointerPaint.shader = LinearGradient(
                currentX, currentY, currentX + 18f * s, currentY + 26f * s,
                Color.rgb(37, 99, 235),
                accent,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(pointerPath, pointerPaint)
            canvas.drawPath(pointerPath, strokePaint)

            // Compact action badge pill
            if (badgeLabel.isNotBlank()) {
                val textW = badgeTextPaint.measureText(badgeLabel)
                val pillW = textW + 24f * density
                val pillH = 24f * density
                val left = (currentX + 16f * density).coerceAtMost(width - pillW - 12f * density)
                    .coerceAtLeast(12f * density)
                val top = (currentY + 22f * density).coerceAtMost(height - pillH - 12f * density)
                badgeRect.set(left, top, left + pillW, top + pillH)
                val r = pillH / 2f
                canvas.drawRoundRect(badgeRect, r, r, badgeBgPaint)
                badgeBorderPaint.color = Color.argb(180, Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawRoundRect(badgeRect, r, r, badgeBorderPaint)

                dotPaint.color = accent
                canvas.drawCircle(left + 10f * density, top + pillH / 2f, 3.2f * density, dotPaint)
                badgeTextPaint.color = when (state) {
                    CursorState.FAILED -> Color.rgb(220, 38, 38)
                    CursorState.COMPLETED -> Color.rgb(4, 120, 87)
                    CursorState.WAITING -> Color.rgb(180, 83, 9)
                    else -> Color.rgb(15, 23, 42)
                }
                canvas.drawText(
                    badgeLabel,
                    left + 18f * density,
                    top + pillH / 2f + 4f * density,
                    badgeTextPaint
                )
            }
        }
    }
}
