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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Authorized, touch-passthrough Mirah AirMouse & AI Action Cursor rendered via
 * [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY] ONLY while the user
 * has explicitly enabled Mirah AI's Accessibility Service and Floating Cursor.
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

    private var theme: AirMousePolicy.SparkleTheme = AirMousePolicy.SparkleTheme.STARLIGHT_CYAN
    private var cursorSize: AirMousePolicy.CursorSize = AirMousePolicy.CursorSize.STANDARD
    private var sparkleEnabled: Boolean = true

    fun applyStyle(
        theme: AirMousePolicy.SparkleTheme,
        size: AirMousePolicy.CursorSize,
        sparkleEnabled: Boolean
    ) {
        mainHandler.post {
            this.theme = theme
            this.cursorSize = size
            this.sparkleEnabled = sparkleEnabled
            cursorView?.updateStyle(theme, size, sparkleEnabled)
        }
    }

    fun showEvent(event: ActionCursorEvent) {
        mainHandler.post {
            val wm = windowManager ?: return@post
            if (event.state == CursorState.IDLE) {
                fadeOutAndDetach()
                return@post
            }
            mainHandler.removeCallbacks(hideRunnable)
            val view = cursorView ?: PointerCanvasView(context).also {
                it.updateStyle(theme, cursorSize, sparkleEnabled)
                cursorView = it
            }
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

        private var sparkleTheme: AirMousePolicy.SparkleTheme = AirMousePolicy.SparkleTheme.STARLIGHT_CYAN
        private var cursorScale: Float = AirMousePolicy.CursorSize.STANDARD.scaleFactor
        private var sparkleEnabled: Boolean = true

        private var moveAnimator: ValueAnimator? = null
        private var rippleAnimator: ValueAnimator? = null

        private val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 2.0f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 3.2f * density
        }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.2f * density
        }
        private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(226, 255, 255, 255)
        }
        private val badgeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
        }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 11.5f * density
            isFakeBoldText = true
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pointerPath = Path()
        private val sparkPath = Path()
        private val badgeRect = RectF()

        fun updateStyle(
            theme: AirMousePolicy.SparkleTheme,
            size: AirMousePolicy.CursorSize,
            sparkleEnabled: Boolean
        ) {
            this.sparkleTheme = theme
            this.cursorScale = size.scaleFactor
            this.sparkleEnabled = sparkleEnabled
            invalidate()
        }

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
            val fastFollow = event.actionType == "hand_pointer"
            animateTo(
                nx = nextX.coerceIn(20f, w - 20f),
                ny = nextY.coerceIn(40f, h - 40f),
                fastFollow = fastFollow
            )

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

        private fun animateTo(nx: Float, ny: Float, fastFollow: Boolean) {
            moveAnimator?.cancel()
            trailStartX = currentX
            trailStartY = currentY
            targetX = nx
            targetY = ny
            val sx = currentX
            val sy = currentY
            val dur = when {
                fastFollow -> 60L
                state == CursorState.CLICKING -> 120L
                else -> 260L
            }
            moveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = dur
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
            rippleProgress = 0.04f
            rippleAnimator = ValueAnimator.ofFloat(0.04f, 1f).apply {
                duration = if (sparkleEnabled) 520L else 360L
                interpolator = DecelerateInterpolator(1.25f)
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

        private fun drawDiamondStar(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
            val inner = radius * 0.34f
            sparkPath.reset()
            sparkPath.moveTo(cx, cy - radius)
            sparkPath.lineTo(cx + inner, cy - inner)
            sparkPath.lineTo(cx + radius, cy)
            sparkPath.lineTo(cx + inner, cy + inner)
            sparkPath.lineTo(cx, cy + radius)
            sparkPath.lineTo(cx - inner, cy + inner)
            sparkPath.lineTo(cx - radius, cy)
            sparkPath.lineTo(cx - inner, cy - inner)
            sparkPath.close()
            sparklePaint.color = color
            canvas.drawPath(sparkPath, sparklePaint)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (state == CursorState.IDLE) return

            val primaryColor = sparkleTheme.primaryRgb.toInt()
            val secondaryColor = sparkleTheme.secondaryRgb.toInt()
            val sparkleColor = sparkleTheme.sparkleRgb.toInt()

            val accent = when (state) {
                CursorState.COMPLETED -> Color.rgb(16, 185, 129)
                CursorState.FAILED -> Color.rgb(239, 68, 68)
                CursorState.WAITING -> Color.rgb(245, 158, 11)
                CursorState.CANCELLED -> Color.rgb(148, 163, 184)
                else -> primaryColor
            }

            // Luminous motion trail
            if (trailStartX != currentX || trailStartY != currentY) {
                trailPaint.shader = LinearGradient(
                    trailStartX, trailStartY, currentX, currentY,
                    Color.argb(0, Color.red(secondaryColor), Color.green(secondaryColor), Color.blue(secondaryColor)),
                    Color.argb(150, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    Shader.TileMode.CLAMP
                )
                canvas.drawLine(trailStartX, trailStartY, currentX, currentY, trailPaint)
            }

            // Bright sparkling click starburst + double luminous shockwave
            if (rippleProgress in 0.01f..0.99f) {
                val p = rippleProgress
                val fade = (1f - p).coerceIn(0f, 1f)
                val outerRadius = (10f + p * 44f) * density
                val outerAlpha = (fade * 235f).toInt().coerceIn(0, 235)
                ripplePaint.strokeWidth = (3.4f * fade + 1.2f) * density
                ripplePaint.color = Color.argb(outerAlpha, Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawCircle(currentX, currentY, outerRadius, ripplePaint)

                if (sparkleEnabled) {
                    // Inner white-hot glowing ring
                    val innerRadius = (6f + p * 26f) * density
                    val innerAlpha = (fade * 245f).toInt().coerceIn(0, 245)
                    ripplePaint.strokeWidth = (2.4f * fade + 0.8f) * density
                    ripplePaint.color = Color.argb(innerAlpha, Color.red(sparkleColor), Color.green(sparkleColor), Color.blue(sparkleColor))
                    canvas.drawCircle(currentX, currentY, innerRadius, ripplePaint)

                    // Bright impact flash core
                    if (p < 0.45f) {
                        val coreFade = 1f - (p / 0.45f)
                        sparklePaint.color = Color.argb((coreFade * 230f).toInt(), 255, 255, 255)
                        canvas.drawCircle(currentX, currentY, (8f + p * 12f) * density, sparklePaint)
                    }

                    // 8 radiating diamond starburst sparkles
                    val rayCount = 8
                    val rayDist = (14f + p * 46f) * density
                    for (i in 0 until rayCount) {
                        val angle = (i * (2.0 * PI / rayCount)) + (p * 0.45)
                        val distMult = if (i % 2 == 0) 1.0 else 0.72
                        val sx = currentX + (cos(angle) * rayDist * distMult).toFloat()
                        val sy = currentY + (sin(angle) * rayDist * distMult).toFloat()
                        val sr = (if (i % 2 == 0) 7.5f else 5.2f) * (0.4f + fade * 0.8f) * density
                        val col = if (i % 2 == 0) {
                            Color.argb((fade * 255f).toInt(), Color.red(sparkleColor), Color.green(sparkleColor), Color.blue(sparkleColor))
                        } else {
                            Color.argb((fade * 240f).toInt(), Color.red(accent), Color.green(accent), Color.blue(accent))
                        }
                        drawDiamondStar(canvas, sx, sy, sr, col)
                    }
                }
            }

            // Scaled Mirah AirMouse luminous pointer arrow
            val s = cursorScale * density
            pointerPath.reset()
            pointerPath.moveTo(currentX, currentY)
            pointerPath.lineTo(currentX, currentY + 24f * s)
            pointerPath.lineTo(currentX + 6.5f * s, currentY + 18.2f * s)
            pointerPath.lineTo(currentX + 11.2f * s, currentY + 26.8f * s)
            pointerPath.lineTo(currentX + 14.8f * s, currentY + 25.0f * s)
            pointerPath.lineTo(currentX + 10.2f * s, currentY + 16.5f * s)
            pointerPath.lineTo(currentX + 18.5f * s, currentY + 16.0f * s)
            pointerPath.close()

            // Outer glowing halo
            canvas.save()
            canvas.translate(2f * density, 3f * density)
            shadowPaint.color = Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent))
            canvas.drawPath(pointerPath, shadowPaint)
            canvas.restore()

            pointerPaint.shader = LinearGradient(
                currentX, currentY, currentX + 18f * s, currentY + 26f * s,
                secondaryColor,
                accent,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(pointerPath, pointerPaint)
            canvas.drawPath(pointerPath, strokePaint)

            // Tiny bright sparkle tip highlight
            if (sparkleEnabled) {
                sparklePaint.color = Color.argb(235, 255, 255, 255)
                canvas.drawCircle(currentX, currentY, 2.8f * density, sparklePaint)
            }

            // Compact frosted light glass badge pill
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
                badgeBorderPaint.color = Color.argb(195, Color.red(accent), Color.green(accent), Color.blue(accent))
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
