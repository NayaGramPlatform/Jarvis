package org.nayagram.mirahai.cursor

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Real, system-wide Mirah AirMouse overlay hosted by [JarvisAccessibilityService]
 * via [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY].
 *
 * Interaction model (Android-compliant, zero full-screen touch hijacking):
 * 1. Pointer Layer: MATCH_PARENT, FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE — never blocks normal touches.
 *    Stays visible over supported apps while active and sparkles in place on every click.
 * 2. Compact Handle: small ~52dp draggable edge bubble to open/close the floating trackpad.
 * 3. Floating Trackpad Panel: frosted glass controller to steer the pointer smoothly,
 *    click in place (with sparkle FX + sound), long-press, swipe/drag, scroll, pause/resume, or stop.
 */
class FloatingAirMouseOverlay(
    private val context: Context,
    private val onDispatchTap: (normX: Float, normY: Float, onResult: (Boolean) -> Unit) -> Boolean,
    private val onDispatchLongPress: (normX: Float, normY: Float, onResult: (Boolean) -> Unit) -> Boolean,
    private val onDispatchSwipe: (
        fromNormX: Float,
        fromNormY: Float,
        toNormX: Float,
        toNormY: Float,
        durationMs: Long,
        onResult: (Boolean) -> Unit
    ) -> Boolean,
    private val onPlayClickSound: () -> Unit,
    private val onRequestPauseChanged: (Boolean) -> Unit,
    private val onPerformBack: () -> Boolean = { false },
    private val onPerformHome: () -> Boolean = { false },
    private val onSnapshotChanged: ((OverlaySnapshot) -> Unit)? = null
) {
    data class OverlaySnapshot(
        val active: Boolean = false,
        val panelExpanded: Boolean = false,
        val paused: Boolean = false,
        val dragMode: Boolean = false,
        val gestureRunning: Boolean = false,
        val lastActionFailed: Boolean = false,
        val pointerNormX: Float = 0.5f,
        val pointerNormY: Float = 0.45f,
        val statusText: String = "READY",
        val lastActionResult: String = "",
        val updatedAtMs: Long = 0L
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private val _snapshot = MutableStateFlow(OverlaySnapshot())
    val snapshotFlow: StateFlow<OverlaySnapshot> = _snapshot.asStateFlow()

    private var theme: AirMousePolicy.SparkleTheme = AirMousePolicy.SparkleTheme.STARLIGHT_CYAN
    private var cursorSize: AirMousePolicy.CursorSize = AirMousePolicy.CursorSize.STANDARD
    private var sensitivity: AirMousePolicy.Sensitivity = AirMousePolicy.Sensitivity.BALANCED
    private var sparkleEnabled: Boolean = true
    private var soundEnabled: Boolean = true
    private var systemGesturesEnabled: Boolean = true

    private var pointerView: PersistentPointerView? = null
    private var pointerAttached = false

    private var handleView: View? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var handleAttached = false

    private var panelView: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var panelAttached = false
    private var statusBadge: TextView? = null
    private var feedbackLabel: TextView? = null
    private var dragBtn: TextView? = null
    private var pauseBtn: TextView? = null

    private var dragAnchorNorm: Pair<Float, Float>? = null
    private var lastTapMs: Long = 0L
    private var active = false
    private var paused = false
    private var dragMode = false
    private var gestureRunning = false
    private var lastFailed = false
    private var normX = 0.5f
    private var normY = 0.45f
    private var lastAttachError: String = ""
    private var gestureWatchdog: Runnable? = null

    private fun armGestureWatchdog(label: String) {
        cancelGestureWatchdog()
        val r = Runnable {
            if (gestureRunning) {
                gestureRunning = false
                lastFailed = true
                publishSnapshot(
                    AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel,
                    "$label timed out — ready"
                )
            }
        }
        gestureWatchdog = r
        mainHandler.postDelayed(r, AirMousePolicy.GESTURE_WATCHDOG_TIMEOUT_MS)
    }

    private fun cancelGestureWatchdog() {
        gestureWatchdog?.let { mainHandler.removeCallbacks(it) }
        gestureWatchdog = null
    }

    fun applyConfig(
        theme: AirMousePolicy.SparkleTheme,
        size: AirMousePolicy.CursorSize,
        sensitivity: AirMousePolicy.Sensitivity,
        sparkleEnabled: Boolean,
        soundEnabled: Boolean,
        systemGesturesEnabled: Boolean
    ) {
        mainHandler.post {
            this.theme = theme
            this.cursorSize = size
            this.sensitivity = sensitivity
            this.sparkleEnabled = sparkleEnabled
            this.soundEnabled = soundEnabled
            this.systemGesturesEnabled = systemGesturesEnabled
            pointerView?.applyStyle(theme, size, sparkleEnabled)
            refreshHandleVisual()
        }
    }

    fun start(expandTrackpad: Boolean = true): Boolean {
        val action: () -> Boolean = {
            val wm = windowManager
            if (wm == null) {
                lastAttachError = "WindowManager unavailable"
                lastFailed = true
                publishSnapshot(AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel, lastAttachError)
                false
            } else {
                active = true
                paused = false
                gestureRunning = false
                lastFailed = false
                lastAttachError = ""
                cancelGestureWatchdog()
                dragAnchorNorm = null
                ensurePointerAttached(wm)
                ensureHandleAttached(wm)
                val attached = pointerAttached && handleAttached
                if (!attached) {
                    active = false
                    lastFailed = true
                    publishSnapshot(
                        AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel,
                        lastAttachError.ifBlank { "Overlay blocked by system" }
                    )
                    false
                } else {
                    pointerView?.setPosition(normX, normY)
                    pointerView?.setPaused(false)
                    if (expandTrackpad) {
                        showPanel(wm)
                    }
                    publishSnapshot(
                        statusText = AirMousePolicy.AirMouseState.POINTER_ACTIVE.displayLabel,
                        result = if (systemGesturesEnabled) {
                            "Live over apps · Slide & tap to click"
                        } else {
                            "Cursor live · Turn ON Touch Control to click"
                        }
                    )
                    true
                }
            }
        }
        return if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post { action() }
            true
        }
    }

    fun stop() {
        mainHandler.post {
            active = false
            paused = false
            dragMode = false
            gestureRunning = false
            cancelGestureWatchdog()
            dragAnchorNorm = null
            detachPanel()
            detachHandle()
            detachPointer()
            publishSnapshot(
                statusText = AirMousePolicy.AirMouseState.READY.displayLabel,
                result = "AirMouse stopped"
            )
        }
    }

    fun setPaused(pause: Boolean) {
        mainHandler.post {
            if (!active) return@post
            paused = pause
            dragAnchorNorm = null
            pointerView?.setPaused(pause)
            refreshPanelButtons()
            onRequestPauseChanged(pause)
            publishSnapshot(
                statusText = if (pause) AirMousePolicy.AirMouseState.PAUSED.displayLabel
                else AirMousePolicy.AirMouseState.POINTER_ACTIVE.displayLabel,
                result = if (pause) "Pointer paused" else "Pointer active"
            )
        }
    }

    fun onConfigurationChanged() {
        mainHandler.post {
            if (!active) return@post
            val (w, h) = resolveScreenSizePx()
            normX = AirMousePolicy.clampNormalized(normX)
            normY = AirMousePolicy.clampNormalized(normY)
            pointerView?.setPosition(normX, normY)
            handleParams?.let { p ->
                p.x = p.x.coerceIn(dp(6), (w - dp(60)).coerceAtLeast(dp(6)))
                p.y = p.y.coerceIn(dp(36), (h - dp(100)).coerceAtLeast(dp(36)))
                if (handleAttached && handleView != null) {
                    runCatching { windowManager?.updateViewLayout(handleView, p) }
                }
            }
            panelParams?.let { p ->
                p.x = p.x.coerceIn(dp(8), (w - dp(250)).coerceAtLeast(dp(8)))
                p.y = p.y.coerceIn(dp(48), (h - dp(260)).coerceAtLeast(dp(48)))
                if (panelAttached && panelView != null) {
                    runCatching { windowManager?.updateViewLayout(panelView, p) }
                }
            }
            publishSnapshot(
                statusText = currentStateLabel(),
                result = "Screen rotated — bounds updated"
            )
        }
    }

    private fun currentStateLabel(): String = when {
        paused -> AirMousePolicy.AirMouseState.PAUSED.displayLabel
        gestureRunning -> AirMousePolicy.AirMouseState.GESTURE_RUNNING.displayLabel
        lastFailed -> AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel
        active -> AirMousePolicy.AirMouseState.POINTER_ACTIVE.displayLabel
        else -> AirMousePolicy.AirMouseState.READY.displayLabel
    }

    private fun publishSnapshot(statusText: String, result: String) {
        val snap = OverlaySnapshot(
            active = active,
            panelExpanded = panelAttached,
            paused = paused,
            dragMode = dragMode,
            gestureRunning = gestureRunning,
            lastActionFailed = lastFailed,
            pointerNormX = normX,
            pointerNormY = normY,
            statusText = statusText,
            lastActionResult = result,
            updatedAtMs = System.currentTimeMillis()
        )
        _snapshot.value = snap
        onSnapshotChanged?.invoke(snap)
        statusBadge?.text = statusText
        statusBadge?.setTextColor(
            when {
                paused -> Color.rgb(180, 83, 9)
                lastFailed -> Color.rgb(220, 38, 38)
                gestureRunning -> Color.rgb(37, 99, 235)
                else -> Color.rgb(4, 120, 87)
            }
        )
        if (result.isNotBlank()) {
            feedbackLabel?.text = result
        }
    }

    private fun ensurePointerAttached(wm: WindowManager) {
        val view = pointerView ?: PersistentPointerView(context).also {
            it.applyStyle(theme, cursorSize, sparkleEnabled)
            pointerView = it
        }
        if (pointerAttached) return
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching { wm.addView(view, params) }
            .onSuccess { pointerAttached = true }
            .onFailure { err ->
                lastAttachError = "Pointer overlay error: ${err.message?.take(48) ?: err::class.java.simpleName}"
            }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureHandleAttached(wm: WindowManager) {
        if (handleAttached) {
            refreshHandleVisual()
            return
        }
        val (screenW, screenH) = resolveScreenSizePx()
        val sizePx = dp(52)
        val bubble = FrameLayout(context).apply {
            background = buildHandleDrawable()
            elevation = dp(8).toFloat()
            val label = TextView(context).apply {
                text = "⌖"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }
            addView(label, FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER))
            contentDescription = "Mirah AirMouse floating handle"
        }
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenW - sizePx - dp(12)).coerceAtLeast(dp(8))
            y = (screenH * 0.42f).roundToInt().coerceIn(dp(64), (screenH - sizePx - dp(80)).coerceAtLeast(dp(64)))
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        bubble.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        dragged = true
                        val (w, h) = resolveScreenSizePx()
                        params.x = (startX + dx).roundToInt().coerceIn(dp(4), (w - sizePx - dp(4)).coerceAtLeast(dp(4)))
                        params.y = (startY + dy).roundToInt().coerceIn(dp(28), (h - sizePx - dp(28)).coerceAtLeast(dp(28)))
                        runCatching { wm.updateViewLayout(bubble, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        if (panelAttached) detachPanel() else showPanel(wm)
                        publishSnapshot(currentStateLabel(), if (panelAttached) "Trackpad open" else "Trackpad hidden")
                    }
                    true
                }
                else -> false
            }
        }
        handleView = bubble
        handleParams = params
        runCatching { wm.addView(bubble, params) }
            .onSuccess { handleAttached = true }
            .onFailure { err ->
                lastAttachError = "Handle overlay error: ${err.message?.take(48) ?: err::class.java.simpleName}"
            }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showPanel(wm: WindowManager) {
        if (panelAttached) return
        val (screenW, screenH) = resolveScreenSizePx()
        val panelW = dp(248)
        val panelBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(22).toFloat()
            setColor(Color.argb(242, 248, 251, 255))
            setStroke(dp(1), Color.argb(190, 37, 99, 235))
        }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBg
            elevation = dp(12).toFloat()
            setPadding(dp(12), dp(10), dp(12), dp(12))
        }

        // Draggable header bar
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(8))
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        titleCol.addView(TextView(context).apply {
            text = "Mirah AirMouse"
            setTextColor(Color.rgb(14, 32, 60))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
        })
        val status = TextView(context).apply {
            text = currentStateLabel()
            setTextColor(Color.rgb(4, 120, 87))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.DEFAULT_BOLD
        }
        statusBadge = status
        titleCol.addView(status)
        header.addView(titleCol)
        header.addView(buildChipButton("—", Color.rgb(67, 91, 125), Color.rgb(226, 236, 249)) {
            detachPanel()
            publishSnapshot(currentStateLabel(), "Trackpad minimized")
        })
        header.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(5), 1) })
        header.addView(buildChipButton("✕", Color.rgb(220, 38, 38), Color.rgb(254, 226, 226)) {
            stop()
        })
        root.addView(header)

        // Smooth Trackpad Surface
        val padBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            colors = intArrayOf(Color.rgb(232, 243, 255), Color.rgb(239, 235, 255))
            orientation = GradientDrawable.Orientation.TL_BR
            setStroke(dp(1), Color.argb(120, 6, 182, 212))
        }
        val pad = FrameLayout(context).apply {
            background = padBg
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(116)
            )
            addView(
                TextView(context).apply {
                    text = "Slide to move · Tap to click"
                    setTextColor(Color.argb(150, 30, 58, 138))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                },
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        }
        var padDownX = 0f
        var padDownY = 0f
        var lastMoveX = 0f
        var lastMoveY = 0f
        var moved = false
        pad.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    padDownX = event.x
                    padDownY = event.y
                    lastMoveX = event.x
                    lastMoveY = event.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - lastMoveX
                    val dy = event.y - lastMoveY
                    lastMoveX = event.x
                    lastMoveY = event.y
                    if (!moved && (abs(event.x - padDownX) > touchSlop * 0.6f || abs(event.y - padDownY) > touchSlop * 0.6f)) {
                        moved = true
                    }
                    if (moved) {
                        val (nx, ny) = AirMousePolicy.applyRelativeDelta(
                            currentNormX = normX,
                            currentNormY = normY,
                            deltaPxX = dx,
                            deltaPxY = dy,
                            trackpadWidthPx = v.width.toFloat(),
                            trackpadHeightPx = v.height.toFloat(),
                            sensitivity = sensitivity
                        )
                        normX = nx
                        normY = ny
                        pointerView?.setPosition(normX, normY)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        performClickInPlace()
                    } else if (dragMode) {
                        handleDragStepOrCommit()
                    } else {
                        publishSnapshot(currentStateLabel(), "Pointer ready at ${(normX * 100).roundToInt()}%, ${(normY * 100).roundToInt()}%")
                    }
                    true
                }
                else -> false
            }
        }
        root.addView(pad)

        // Feedback line
        val fb = TextView(context).apply {
            text = "Tap pad or Click button"
            setTextColor(Color.rgb(67, 91, 125))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setPadding(dp(2), dp(6), dp(2), dp(6))
            maxLines = 1
        }
        feedbackLabel = fb
        root.addView(fb)

        // Primary Action Row: Click | Long | Drag
        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        row1.addView(buildActionButton("Click", Color.WHITE, Color.rgb(37, 99, 235)) {
            performClickInPlace()
        })
        row1.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(5), 1) })
        row1.addView(buildActionButton("Long", Color.rgb(14, 32, 60), Color.rgb(224, 242, 254)) {
            performLongPressInPlace()
        })
        row1.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(5), 1) })
        val dBtn = buildActionButton(if (dragMode) "Drop" else "Drag", Color.rgb(14, 32, 60), Color.rgb(237, 233, 254)) {
            toggleDragMode()
        }
        dragBtn = dBtn
        row1.addView(dBtn)
        root.addView(row1)

        root.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(1, dp(6)) })

        // Secondary Row: ▲ Scroll | ▼ Scroll | Pause/Resume
        val row2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        row2.addView(buildActionButton("▲ Up", Color.rgb(14, 32, 60), Color.rgb(241, 245, 249)) {
            performScroll(scrollDown = false)
        })
        row2.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(5), 1) })
        row2.addView(buildActionButton("▼ Down", Color.rgb(14, 32, 60), Color.rgb(241, 245, 249)) {
            performScroll(scrollDown = true)
        })
        row2.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(5), 1) })
        val pBtn = buildActionButton(if (paused) "Resume" else "Pause", Color.rgb(180, 83, 9), Color.rgb(254, 243, 199)) {
            setPaused(!paused)
        }
        pauseBtn = pBtn
        row2.addView(pBtn)
        root.addView(row2)

        root.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(1, dp(6)) })

        // System Navigation Row: ◁ Back | ⌂ Home (authorized Accessibility global actions)
        val row3 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        row3.addView(buildActionButton("◁ Back", Color.rgb(14, 32, 60), Color.rgb(226, 232, 240)) {
            val ok = onPerformBack()
            publishSnapshot(currentStateLabel(), if (ok) "Back pressed" else "Back unavailable")
        })
        row3.addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(dp(5), 1) })
        row3.addView(buildActionButton("⌂ Home", Color.rgb(14, 32, 60), Color.rgb(226, 232, 240)) {
            val ok = onPerformHome()
            publishSnapshot(currentStateLabel(), if (ok) "Home pressed" else "Home unavailable")
        })
        root.addView(row3)

        val params = WindowManager.LayoutParams(
            panelW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            x = ((screenW - panelW) / 2).coerceAtLeast(dp(8))
            y = (screenH - dp(342)).coerceAtLeast(dp(64))
        }

        // Allow moving the trackpad panel via its header strip.
        var hDownX = 0f
        var hDownY = 0f
        var hStartX = 0
        var hStartY = 0
        header.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    hDownX = event.rawX
                    hDownY = event.rawY
                    hStartX = params.x
                    hStartY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val (w, h) = resolveScreenSizePx()
                    params.x = (hStartX + (event.rawX - hDownX)).roundToInt().coerceIn(dp(6), (w - panelW - dp(6)).coerceAtLeast(dp(6)))
                    params.y = (hStartY + (event.rawY - hDownY)).roundToInt().coerceIn(dp(32), (h - dp(120)).coerceAtLeast(dp(32)))
                    runCatching { wm.updateViewLayout(root, params) }
                    true
                }
                else -> false
            }
        }

        panelView = root
        panelParams = params
        if (runCatching { wm.addView(root, params) }.isSuccess) {
            panelAttached = true
            refreshPanelButtons()
        }
    }

    private fun performClickInPlace() {
        val now = System.currentTimeMillis()
        if (!AirMousePolicy.isGestureDispatchAllowed(
                accessibilityEnabled = true,
                systemGesturesEnabled = systemGesturesEnabled,
                isUserPaused = paused,
                lastTapMs = lastTapMs,
                nowMs = now
            )
        ) {
            val why = when {
                paused -> "Paused — tap Resume first"
                !systemGesturesEnabled -> "Enable System Touch Control in AirMouse settings"
                else -> "Cooling down…"
            }
            publishSnapshot(currentStateLabel(), why)
            return
        }
        lastTapMs = now
        lastFailed = false
        gestureRunning = true
        pointerView?.triggerClickBurst(normX, normY)
        if (soundEnabled) {
            runCatching { onPlayClickSound() }
        }
        armGestureWatchdog("Click")
        publishSnapshot(AirMousePolicy.AirMouseState.GESTURE_RUNNING.displayLabel, "Clicking…")
        runWithPanelClearedAt(normX, normY) {
            val accepted = onDispatchTap(normX, normY) { ok ->
                mainHandler.post {
                    cancelGestureWatchdog()
                    gestureRunning = false
                    lastFailed = !ok
                    publishSnapshot(
                        if (ok) AirMousePolicy.AirMouseState.POINTER_ACTIVE.displayLabel
                        else AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel,
                        if (ok) "Click dispatched" else "Click cancelled by system"
                    )
                }
            }
            if (!accepted) {
                cancelGestureWatchdog()
                gestureRunning = false
                lastFailed = true
                publishSnapshot(AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel, "Gesture dispatch rejected")
            }
        }
    }

    private fun performLongPressInPlace() {
        if (!AirMousePolicy.isLongPressDispatchAllowed(true, systemGesturesEnabled, paused, gestureRunning)) {
            publishSnapshot(
                currentStateLabel(),
                if (paused) "Paused — tap Resume" else if (!systemGesturesEnabled) "System Touch Control is OFF" else "Gesture busy…"
            )
            return
        }
        lastFailed = false
        gestureRunning = true
        pointerView?.triggerClickBurst(normX, normY)
        if (soundEnabled) runCatching { onPlayClickSound() }
        armGestureWatchdog("Long-press")
        publishSnapshot(AirMousePolicy.AirMouseState.GESTURE_RUNNING.displayLabel, "Long-pressing…")
        runWithPanelClearedAt(normX, normY) {
            val accepted = onDispatchLongPress(normX, normY) { ok ->
                mainHandler.post {
                    cancelGestureWatchdog()
                    gestureRunning = false
                    lastFailed = !ok
                    publishSnapshot(
                        if (ok) AirMousePolicy.AirMouseState.POINTER_ACTIVE.displayLabel
                        else AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel,
                        if (ok) "Long-press done" else "Long-press cancelled"
                    )
                }
            }
            if (!accepted) {
                cancelGestureWatchdog()
                gestureRunning = false
                lastFailed = true
                publishSnapshot(AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel, "Long-press rejected")
            }
        }
    }

    private fun toggleDragMode() {
        if (!AirMousePolicy.isDragDispatchAllowed(true, systemGesturesEnabled, paused)) {
            publishSnapshot(currentStateLabel(), if (paused) "Paused" else "System Touch Control is OFF")
            return
        }
        if (!dragMode) {
            dragMode = true
            dragAnchorNorm = normX to normY
            refreshPanelButtons()
            publishSnapshot(currentStateLabel(), "Move pointer to target, tap Drop")
        } else {
            handleDragStepOrCommit()
        }
    }

    private fun handleDragStepOrCommit() {
        val anchor = dragAnchorNorm ?: (normX to normY)
        dragMode = false
        dragAnchorNorm = null
        refreshPanelButtons()
        lastFailed = false
        gestureRunning = true
        armGestureWatchdog("Drag")
        publishSnapshot(AirMousePolicy.AirMouseState.GESTURE_RUNNING.displayLabel, "Dragging…")
        val targetX = normX
        val targetY = normY
        runWithPanelClearedAt(anchor.first, anchor.second) {
            val accepted = onDispatchSwipe(
                anchor.first,
                anchor.second,
                targetX,
                targetY,
                AirMousePolicy.DEFAULT_SWIPE_DURATION_MS + 100L
            ) { ok ->
                mainHandler.post {
                    cancelGestureWatchdog()
                    gestureRunning = false
                    lastFailed = !ok
                    publishSnapshot(
                        if (ok) AirMousePolicy.AirMouseState.POINTER_ACTIVE.displayLabel
                        else AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel,
                        if (ok) "Drag completed" else "Drag cancelled"
                    )
                }
            }
            if (!accepted) {
                cancelGestureWatchdog()
                gestureRunning = false
                lastFailed = true
                publishSnapshot(AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel, "Drag rejected")
            }
        }
    }

    private fun performScroll(scrollDown: Boolean) {
        if (!AirMousePolicy.isScrollDispatchAllowed(true, systemGesturesEnabled, paused, gestureRunning)) {
            publishSnapshot(
                currentStateLabel(),
                if (paused) "Paused — tap Resume" else if (!systemGesturesEnabled) "System Touch Control is OFF" else "Gesture busy…"
            )
            return
        }
        val (from, to) = AirMousePolicy.computeScrollEndpoints(normX, normY, scrollDown)
        lastFailed = false
        gestureRunning = true
        armGestureWatchdog("Scroll")
        publishSnapshot(
            AirMousePolicy.AirMouseState.GESTURE_RUNNING.displayLabel,
            if (scrollDown) "Scrolling down…" else "Scrolling up…"
        )
        runWithPanelClearedAt(from.first, from.second) {
            val accepted = onDispatchSwipe(
                from.first,
                from.second,
                to.first,
                to.second,
                AirMousePolicy.SCROLL_DURATION_MS
            ) { ok ->
                mainHandler.post {
                    cancelGestureWatchdog()
                    gestureRunning = false
                    lastFailed = !ok
                    publishSnapshot(
                        if (ok) AirMousePolicy.AirMouseState.POINTER_ACTIVE.displayLabel
                        else AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel,
                        if (ok) (if (scrollDown) "Scrolled down" else "Scrolled up") else "Scroll cancelled"
                    )
                }
            }
            if (!accepted) {
                cancelGestureWatchdog()
                gestureRunning = false
                lastFailed = true
                publishSnapshot(AirMousePolicy.AirMouseState.ACTION_FAILED.displayLabel, "Scroll rejected")
            }
        }
    }

    /**
     * If the pointer happens to sit behind the floating trackpad panel itself, temporarily
     * mark the panel invisible & non-touchable during the single gesture dispatch so the tap
     * lands genuinely on the underlying app instead of hitting our own controller.
     */
    private fun runWithPanelClearedAt(targetNormX: Float, targetNormY: Float, block: () -> Unit) {
        val wm = windowManager
        val (sw, sh) = resolveScreenSizePx()
        val (px, py) = AirMousePolicy.resolveClickPixels(targetNormX, targetNormY, sw.toFloat(), sh.toFloat())
        val pad = AirMousePolicy.OVERLAY_HIT_PADDING_PX
        val loc = IntArray(2)

        val pv = panelView
        val pp = panelParams
        val overlapsPanel = if (pv != null && pp != null && panelAttached) {
            pv.getLocationOnScreen(loc)
            val left = if (pv.width > 0) loc[0] else pp.x
            val top = if (pv.height > 0) loc[1] else pp.y
            val w = pv.width.coerceAtLeast(dp(220))
            val h = pv.height.coerceAtLeast(dp(260))
            AirMousePolicy.isPointInsideRect(px, py, left, top, left + w, top + h, paddingPx = pad)
        } else false

        val hv = handleView
        val hp = handleParams
        val overlapsHandle = if (hv != null && hp != null && handleAttached) {
            hv.getLocationOnScreen(loc)
            val left = if (hv.width > 0) loc[0] else hp.x
            val top = if (hv.height > 0) loc[1] else hp.y
            val w = hv.width.coerceAtLeast(dp(52))
            val h = hv.height.coerceAtLeast(dp(52))
            AirMousePolicy.isPointInsideRect(px, py, left, top, left + w, top + h, paddingPx = pad)
        } else false

        if ((overlapsPanel || overlapsHandle) && wm != null) {
            val oldPanelFlags = pp?.flags ?: 0
            val oldHandleFlags = hp?.flags ?: 0
            if (overlapsPanel && pv != null && pp != null) {
                pv.visibility = View.INVISIBLE
                pp.flags = oldPanelFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                runCatching { wm.updateViewLayout(pv, pp) }
            }
            if (overlapsHandle && hv != null && hp != null) {
                hv.visibility = View.INVISIBLE
                hp.flags = oldHandleFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                runCatching { wm.updateViewLayout(hv, hp) }
            }
            mainHandler.postDelayed({
                block()
                mainHandler.postDelayed({
                    if (overlapsPanel && panelAttached && pv != null && panelView === pv && pp != null) {
                        pp.flags = oldPanelFlags
                        pv.visibility = View.VISIBLE
                        runCatching { wm.updateViewLayout(pv, pp) }
                    }
                    if (overlapsHandle && handleAttached && hv != null && handleView === hv && hp != null) {
                        hp.flags = oldHandleFlags
                        hv.visibility = View.VISIBLE
                        runCatching { wm.updateViewLayout(hv, hp) }
                    }
                }, AirMousePolicy.PANEL_RESTORE_DELAY_MS)
            }, AirMousePolicy.PANEL_CLEAR_DELAY_MS)
        } else {
            block()
        }
    }

    private fun refreshHandleVisual() {
        handleView?.background = buildHandleDrawable()
    }

    private fun refreshPanelButtons() {
        dragBtn?.text = if (dragMode) "Drop" else "Drag"
        pauseBtn?.text = if (paused) "Resume" else "Pause"
    }

    private fun buildHandleDrawable(): GradientDrawable = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(theme.secondaryRgb.toInt(), theme.primaryRgb.toInt())
    ).apply {
        shape = GradientDrawable.OVAL
        setStroke(dp(2), Color.WHITE)
    }

    private fun buildChipButton(label: String, fg: Int, bg: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(bg)
            }
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { onClick() }
        }

    private fun buildActionButton(label: String, fg: Int, bg: Int, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1f)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(bg)
            }
            setOnClickListener { onClick() }
        }

    private fun detachPanel() {
        val wm = windowManager
        val pv = panelView
        if (panelAttached && wm != null && pv != null) {
            runCatching { wm.removeViewImmediate(pv) }
        }
        panelAttached = false
        panelView = null
        panelParams = null
        statusBadge = null
        feedbackLabel = null
        dragBtn = null
        pauseBtn = null
    }

    private fun detachHandle() {
        val wm = windowManager
        val hv = handleView
        if (handleAttached && wm != null && hv != null) {
            runCatching { wm.removeViewImmediate(hv) }
        }
        handleAttached = false
        handleView = null
        handleParams = null
    }

    private fun detachPointer() {
        val wm = windowManager
        val pv = pointerView
        if (pointerAttached && wm != null && pv != null) {
            runCatching { wm.removeViewImmediate(pv) }
        }
        pv?.cancelAnimations()
        pointerAttached = false
        pointerView = null
    }

    private fun resolveScreenSizePx(): Pair<Int, Int> {
        val wm = windowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val b = wm.maximumWindowMetrics.bounds
            b.width().coerceAtLeast(1) to b.height().coerceAtLeast(1)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            runCatching { wm?.defaultDisplay?.getRealMetrics(dm) }
            val w = if (dm.widthPixels > 0) dm.widthPixels else context.resources.displayMetrics.widthPixels
            val h = if (dm.heightPixels > 0) dm.heightPixels else context.resources.displayMetrics.heightPixels
            w.coerceAtLeast(1) to h.coerceAtLeast(1)
        }
    }

    private fun dp(value: Int): Int = (value * density).roundToInt()

    private class PersistentPointerView(context: Context) : View(context) {
        private val density = context.resources.displayMetrics.density
        private var normX = 0.5f
        private var normY = 0.45f
        private var paused = false
        private var rippleProgress = 0f
        private var rippleAnimator: ValueAnimator? = null
        private var theme = AirMousePolicy.SparkleTheme.STARLIGHT_CYAN
        private var cursorScale = AirMousePolicy.CursorSize.STANDARD.scaleFactor
        private var sparkleEnabled = true

        private val pointerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 2.4f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val outerHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(185, 10, 18, 34)
            strokeWidth = 4.6f * density
            strokeJoin = Paint.Join.ROUND
        }
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val pointerPath = Path()
        private val sparkPath = Path()

        fun applyStyle(
            theme: AirMousePolicy.SparkleTheme,
            size: AirMousePolicy.CursorSize,
            sparkleEnabled: Boolean
        ) {
            this.theme = theme
            this.cursorScale = size.scaleFactor
            this.sparkleEnabled = sparkleEnabled
            invalidate()
        }

        fun setPosition(nx: Float, ny: Float) {
            normX = AirMousePolicy.clampNormalized(nx)
            normY = AirMousePolicy.clampNormalized(ny)
            invalidate()
        }

        fun setPaused(paused: Boolean) {
            this.paused = paused
            invalidate()
        }

        fun triggerClickBurst(nx: Float, ny: Float) {
            normX = AirMousePolicy.clampNormalized(nx)
            normY = AirMousePolicy.clampNormalized(ny)
            rippleAnimator?.cancel()
            rippleProgress = 0.04f
            rippleAnimator = ValueAnimator.ofFloat(0.04f, 1f).apply {
                duration = if (sparkleEnabled) 520L else 340L
                interpolator = DecelerateInterpolator(1.25f)
                addUpdateListener { anim ->
                    rippleProgress = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun cancelAnimations() {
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
            val w = width.toFloat().coerceAtLeast(1f)
            val h = height.toFloat().coerceAtLeast(1f)
            val (px, py) = AirMousePolicy.resolveClickPixels(normX, normY, w, h)
            val primaryColor = if (paused) Color.rgb(245, 158, 11) else theme.primaryRgb.toInt()
            val secondaryColor = if (paused) Color.rgb(217, 119, 6) else theme.secondaryRgb.toInt()
            val sparkleColor = theme.sparkleRgb.toInt()

            if (rippleProgress in 0.01f..0.99f) {
                val p = rippleProgress
                val fade = (1f - p).coerceIn(0f, 1f)
                ripplePaint.strokeWidth = (3.4f * fade + 1.2f) * density
                ripplePaint.color = Color.argb((fade * 235f).toInt(), Color.red(primaryColor), Color.green(primaryColor), Color.blue(primaryColor))
                canvas.drawCircle(px, py, (10f + p * 44f) * density, ripplePaint)
                if (sparkleEnabled) {
                    ripplePaint.strokeWidth = (2.2f * fade + 0.8f) * density
                    ripplePaint.color = Color.argb((fade * 245f).toInt(), Color.red(sparkleColor), Color.green(sparkleColor), Color.blue(sparkleColor))
                    canvas.drawCircle(px, py, (6f + p * 26f) * density, ripplePaint)
                    if (p < 0.45f) {
                        val coreFade = 1f - (p / 0.45f)
                        sparklePaint.color = Color.argb((coreFade * 235f).toInt(), 255, 255, 255)
                        canvas.drawCircle(px, py, (8f + p * 12f) * density, sparklePaint)
                    }
                    val rayDist = (14f + p * 46f) * density
                    for (i in 0 until 8) {
                        val angle = (i * (2.0 * PI / 8)) + (p * 0.45)
                        val distMult = if (i % 2 == 0) 1.0 else 0.72
                        val sx = px + (cos(angle) * rayDist * distMult).toFloat()
                        val sy = py + (sin(angle) * rayDist * distMult).toFloat()
                        val sr = (if (i % 2 == 0) 7.5f else 5.0f) * (0.4f + fade * 0.8f) * density
                        val col = if (i % 2 == 0) {
                            Color.argb((fade * 255f).toInt(), Color.red(sparkleColor), Color.green(sparkleColor), Color.blue(sparkleColor))
                        } else {
                            Color.argb((fade * 240f).toInt(), Color.red(primaryColor), Color.green(primaryColor), Color.blue(primaryColor))
                        }
                        drawDiamondStar(canvas, sx, sy, sr, col)
                    }
                }
            }

            // Crisp pointer arrow with exact click tip at (px, py)
            val s = cursorScale * density
            pointerPath.reset()
            pointerPath.moveTo(px, py)
            pointerPath.lineTo(px, py + 24f * s)
            pointerPath.lineTo(px + 6.5f * s, py + 18.2f * s)
            pointerPath.lineTo(px + 11.2f * s, py + 26.8f * s)
            pointerPath.lineTo(px + 14.8f * s, py + 25.0f * s)
            pointerPath.lineTo(px + 10.2f * s, py + 16.5f * s)
            pointerPath.lineTo(px + 18.5f * s, py + 16.0f * s)
            pointerPath.close()

            canvas.save()
            canvas.translate(2f * density, 3f * density)
            shadowPaint.color = Color.argb(120, Color.red(primaryColor), Color.green(primaryColor), Color.blue(primaryColor))
            canvas.drawPath(pointerPath, shadowPaint)
            canvas.restore()

            pointerPaint.shader = LinearGradient(
                px, py, px + 18f * s, py + 26f * s,
                secondaryColor,
                primaryColor,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(pointerPath, pointerPaint)
            canvas.drawPath(pointerPath, outerHaloPaint)
            canvas.drawPath(pointerPath, strokePaint)
            if (sparkleEnabled) {
                sparklePaint.color = Color.argb(245, 255, 255, 255)
                canvas.drawCircle(px, py, 2.8f * density, sparklePaint)
            }
        }
    }
}
