package org.nayagram.mirahai.ui.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.graphics.Matrix
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nayagram.mirahai.cursor.ActionCursorEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.collectAsState
import org.nayagram.mirahai.cursor.AirMousePolicy
import org.nayagram.mirahai.cursor.CursorState
import org.nayagram.mirahai.ui.components.drawAirMouseSparkleBurst
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.firebase.DirectGeminiChatClient
import org.nayagram.mirahai.firebase.GeminiApiException
import org.nayagram.mirahai.firebase.GeminiModelPolicy
import org.nayagram.mirahai.handtracking.HandLandmarkerEngine
import org.nayagram.mirahai.handtracking.HandTrackingPolicy
import org.nayagram.mirahai.service.JarvisAccessibilityService
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette
import org.nayagram.mirahai.vision.CameraVisionPolicy
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Real-Time Camera Vision + Optional On-Device Hand Tracking Screen (Phases 13 & 20).
 *
 * Strictly privacy-first:
 * - Requests explicit runtime CAMERA permission with clear rationale.
 * - Shows a visible green "Active · Stop" indicator & instant Stop button.
 * - Captures & uploads a single compressed JPEG ONLY when the user taps Ask/Quick Prompt.
 * - Hand Tracking runs 100% on-device via MediaPipe only when the user enables Hand Mouse.
 * - System Pointer overlay forwards only through user-enabled AccessibilityService (never hidden APIs).
 */
@Composable
fun CameraVisionScreen(
    prefs: JarvisPreferences,
    selectedPersona: AssistantPersona,
    hasApiKey: Boolean,
    onOpenApiKey: () -> Unit,
    onBack: () -> Unit,
    onActivityEvent: ((title: String, detail: String, isError: Boolean) -> Unit)? = null,
    onCameraObservation: ((question: String, summary: String, lensLabel: String) -> Unit)? = null,
    onRegisterVoiceBridge: (((String) -> Boolean) -> Unit)? = null,
    onUnregisterVoiceBridge: (() -> Unit)? = null,
    onPlayClickSound: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()
    val preferBengali = prefs.getLanguage().startsWith("bn", ignoreCase = true)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraActive by remember { mutableStateOf(true) }
    var useFrontCamera by remember { mutableStateOf(prefs.isCameraUseFrontDefault()) }
    var flashEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }

    var customQuery by remember { mutableStateOf("") }
    var lastSubmittedQuery by remember { mutableStateOf<String?>(null) }
    var analyzing by remember { mutableStateOf(false) }
    var activeAnalysisJob by remember { mutableStateOf<Job?>(null) }
    var answerText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }
    var diagnosticDetail by remember { mutableStateOf("") }
    var lastModelUsed by remember { mutableStateOf("") }
    var lastRequestMeta by remember { mutableStateOf<CameraVisionPolicy.VisionRequestMeta?>(null) }
    val clipboardManager = LocalClipboardManager.current
    val visionTraceLog = remember { CameraVisionPolicy.VisionTraceLog(20) }
    fun logVisionTrace(entry: CameraVisionPolicy.VisionTraceEntry) {
        val safe = visionTraceLog.record(entry)
        Log.i("MirahVision", safe.toSafeLogLine())
    }
    var handDiagnostics by remember { mutableStateOf(HandTrackingPolicy.HandTrackingDiagnostics()) }
    var captureSeqId by remember { mutableStateOf(0L) }
    var analyzedCaptureSeqId by remember { mutableStateOf(0L) }
    var visionStatus by remember {
        mutableStateOf(
            if (hasCameraPermission) CameraVisionPolicy.VisionStatus.INITIALIZING
            else CameraVisionPolicy.VisionStatus.PERMISSION_NEEDED
        )
    }

    // On-device Hand Tracking & Pointer states (off by default to save battery)
    var handTrackingEnabled by remember { mutableStateOf(false) }
    var handEngine by remember { mutableStateOf<HandLandmarkerEngine?>(null) }
    var handFrame by remember { mutableStateOf<HandTrackingPolicy.HandTrackingFrame?>(null) }
    var handStatus by remember { mutableStateOf(HandTrackingPolicy.TrackingStatus.STOPPED) }
    var handError by remember { mutableStateOf("") }
    val airMouseThemeId by prefs.airMouseSparkleThemeFlow.collectAsState()
    val airMouseSizeId by prefs.airMouseCursorSizeFlow.collectAsState()
    val airMouseSparkleEnabled by prefs.airMouseSparkleEffectsFlow.collectAsState()
    val airMouseGesturesEnabled by prefs.airMouseGesturesEnabledFlow.collectAsState()
    val airMouseSoundEnabled by prefs.cursorSoundEnabledFlow.collectAsState()
    val airMouseTheme = remember(airMouseThemeId) { AirMousePolicy.SparkleTheme.fromId(airMouseThemeId) }
    val airMouseSize = remember(airMouseSizeId) { AirMousePolicy.CursorSize.fromId(airMouseSizeId) }
    var smoothingPreset by remember {
        mutableStateOf(
            runCatching {
                HandTrackingPolicy.PointerSmoothingPreset.valueOf(prefs.getAirMouseSmoothingPreset())
            }.getOrDefault(HandTrackingPolicy.PointerSmoothingPreset.BALANCED)
        )
    }
    var systemPointerEnabled by remember { mutableStateOf(false) }
    var lastRealTapMs by remember { mutableStateOf(0L) }
    val pinchSparkleAnim = remember { Animatable(0f) }
    var pointerNotice by remember { mutableStateOf("") }
    var lastSystemClickMs by remember { mutableStateOf(0L) }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            errorText = if (preferBengali) {
                "লাইভ ক্যামেরা ভিশনের জন্য ক্যামেরা অনুমতি প্রয়োজন।"
            } else {
                "Camera permission is required for live vision preview."
            }
            onActivityEvent?.invoke("Camera permission needed", "Grant camera access to use live vision", true)
        } else {
            errorText = ""
            cameraActive = true
            onActivityEvent?.invoke("Camera permission granted", "Live vision ready", false)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun cancelActiveAnalysis() {
        activeAnalysisJob?.cancel()
        activeAnalysisJob = null
        analyzing = false
    }

    fun releaseHandEngineSafely() {
        runCatching { handEngine?.close() }
        handEngine = null
        handFrame = null
        handDiagnostics = HandTrackingPolicy.HandTrackingDiagnostics()
        if (!handTrackingEnabled) {
            handStatus = HandTrackingPolicy.TrackingStatus.STOPPED
            handError = ""
        }
        runCatching { JarvisAccessibilityService.instance?.hideCursor() }
    }

    fun unbindCameraSafely() {
        cancelActiveAnalysis()
        releaseHandEngineSafely()
        runCatching {
            boundCamera?.cameraControl?.enableTorch(false)
            cameraProvider?.unbindAll()
        }
        boundCamera = null
        imageCapture = null
        hasFlashUnit = false
        flashEnabled = false
    }

    // Bind/unbind CameraX cleanly based on permission, active toggle, lens, and hand-tracking toggle.
    DisposableEffect(hasCameraPermission, cameraActive, useFrontCamera, handTrackingEnabled, lifecycleOwner) {
        if (!hasCameraPermission || !cameraActive) {
            unbindCameraSafely()
            return@DisposableEffect onDispose { }
        }
        var disposed = false
        var localEngine: HandLandmarkerEngine? = null
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (disposed || !cameraActive || !hasCameraPermission) return@addListener
            runCatching {
                val provider = future.get()
                if (disposed) return@addListener
                cameraProvider = provider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                provider.unbindAll()
                val cam = if (handTrackingEnabled) {
                    val engine = HandLandmarkerEngine(
                        context = context,
                        isFrontCamera = { useFrontCamera },
                        onResult = { frame, status, err ->
                            mainExecutor.execute {
                                if (disposed) return@execute
                                handFrame = frame
                                handStatus = status
                                handError = err
                                if (frame != null && status == HandTrackingPolicy.TrackingStatus.TRACKING && frame.clickTriggered) {
                                    if (airMouseSoundEnabled) {
                                        onPlayClickSound?.invoke()
                                    }
                                    scope.launch {
                                        pinchSparkleAnim.snapTo(0.04f)
                                        pinchSparkleAnim.animateTo(
                                            1f,
                                            tween(if (airMouseSparkleEnabled) 520 else 320, easing = FastOutSlowInEasing)
                                        )
                                    }
                                }
                                if (systemPointerEnabled && frame != null && status == HandTrackingPolicy.TrackingStatus.TRACKING) {
                                    val service = JarvisAccessibilityService.instance
                                    if (service != null) {
                                        val isClick = frame.clickTriggered
                                        if (isClick) {
                                            lastSystemClickMs = frame.timestampMs
                                            if (AirMousePolicy.isGestureDispatchAllowed(
                                                    accessibilityEnabled = true,
                                                    systemGesturesEnabled = airMouseGesturesEnabled,
                                                    isUserPaused = false,
                                                    lastTapMs = lastRealTapMs,
                                                    nowMs = frame.timestampMs
                                                )
                                            ) {
                                                lastRealTapMs = frame.timestampMs
                                                localEngine?.recordGestureRequested()
                                                val accepted = service.dispatchAirMouseTap(
                                                    normX = frame.smoothedPointer.x,
                                                    normY = frame.smoothedPointer.y,
                                                    onComplete = { completed ->
                                                        localEngine?.recordDispatchOutcome(completed)
                                                    }
                                                )
                                                localEngine?.recordDispatchResult(accepted)
                                            }
                                        }
                                        val state = when {
                                            isClick || (frame.timestampMs - lastSystemClickMs in 0L..220L) -> CursorState.CLICKING
                                            frame.isDragging -> CursorState.EXECUTING
                                            else -> CursorState.MOVING
                                        }
                                        service.applyAirMouseStyle(airMouseTheme, airMouseSize, airMouseSparkleEnabled)
                                        service.showCursorEvent(
                                            ActionCursorEvent(
                                                targetApp = AirMousePolicy.BRAND_NAME,
                                                targetDescription = frame.gesture.label,
                                                actionType = "hand_pointer",
                                                state = state,
                                                timestampMs = frame.timestampMs,
                                                normalizedX = frame.smoothedPointer.x,
                                                normalizedY = frame.smoothedPointer.y
                                            )
                                        )
                                    } else {
                                        systemPointerEnabled = false
                                        pointerNotice = if (preferBengali) {
                                            "Mirah AirMouse চালু করতে Android Settings থেকে Mirah AI Accessibility সার্ভিস অন করুন।"
                                        } else {
                                            "Enable Mirah AI Accessibility in Android Settings to show Mirah AirMouse over other apps."
                                        }
                                    }
                                } else if (status != HandTrackingPolicy.TrackingStatus.TRACKING) {
                                    runCatching { JarvisAccessibilityService.instance?.hideCursor() }
                                }
                            }
                        },
                        onDiagnostics = { diag ->
                            mainExecutor.execute {
                                if (!disposed) handDiagnostics = diag
                            }
                        }
                    ).also {
                        it.setSmoothingPreset(smoothingPreset)
                    }
                    localEngine = engine
                    handEngine = engine
                    handStatus = HandTrackingPolicy.TrackingStatus.INITIALIZING
                    handError = ""
                    val analysisRes = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(640, 480),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()
                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(analysisRes)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { ia -> ia.setAnalyzer(engine.executor, engine) }
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
                } else {
                    releaseHandEngineSafely()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                }

                imageCapture = capture
                boundCamera = cam
                hasFlashUnit = cam.cameraInfo.hasFlashUnit() && !useFrontCamera
                if (!hasFlashUnit) flashEnabled = false
                errorText = ""
                diagnosticDetail = ""
                visionStatus = CameraVisionPolicy.VisionStatus.PREVIEW_READY
            }.onFailure { err ->
                val msg = err.message ?: "unavailable"
                errorText = "Could not start camera: $msg"
                onActivityEvent?.invoke("Camera failed to start", msg.take(60), true)
            }
        }, mainExecutor)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                disposed = true
                runCatching { localEngine?.close() }
                unbindCameraSafely()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            disposed = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { localEngine?.close() }
            if (handEngine === localEngine) handEngine = null
            unbindCameraSafely()
        }
    }

    LaunchedEffect(useFrontCamera, cameraActive) {
        if (!cameraActive) {
            captureSeqId += 1L
            activeAnalysisJob?.cancel()
            activeAnalysisJob = null
            analyzing = false
            visionStatus = CameraVisionPolicy.VisionStatus.PAUSED
        } else {
            // Switching lenses invalidates prior capture context so old photos are never mixed.
            captureSeqId += 1L
            analyzedCaptureSeqId = 0L
            lastModelUsed = ""
            lastRequestMeta = null
            answerText = ""
            diagnosticDetail = ""
            visionStatus = if (hasCameraPermission) {
                CameraVisionPolicy.VisionStatus.INITIALIZING
            } else {
                CameraVisionPolicy.VisionStatus.PERMISSION_NEEDED
            }
        }
    }

    LaunchedEffect(smoothingPreset) {
        handEngine?.setSmoothingPreset(smoothingPreset)
    }

    LaunchedEffect(systemPointerEnabled) {
        if (!systemPointerEnabled) {
            runCatching { JarvisAccessibilityService.instance?.hideCursor() }
        }
    }

    fun captureAndAnalyze(queryOverride: String? = null) {
        if (!hasCameraPermission || !cameraActive) {
            errorText = if (preferBengali) {
                "ছবি বিশ্লেষণের আগে ক্যামেরা চালু করুন।"
            } else {
                "Start the camera first to capture a snapshot."
            }
            return
        }
        val apiKey = prefs.getApiKey()
        if (apiKey.isNullOrBlank()) {
            errorText = if (preferBengali) {
                "ছবি বিশ্লেষণ করতে Settings থেকে Gemini API key যোগ করুন।"
            } else {
                "Add your Gemini API key in Settings to analyze camera snapshots."
            }
            return
        }
        val capture = imageCapture
        if (capture == null) {
            errorText = if (preferBengali) {
                "ক্যামেরা প্রস্তুত হচ্ছে। এক মুহূর্ত পর আবার চেষ্টা করুন।"
            } else {
                "Camera is still initializing. Please try again in a moment."
            }
            return
        }
        if (analyzing) return
        if (!isNetworkAvailable(context)) {
            visionStatus = CameraVisionPolicy.VisionStatus.NETWORK_UNAVAILABLE
            errorText = if (preferBengali) {
                "ইন্টারনেট সংযোগ পাওয়া যায়নি। Wi-Fi বা মোবাইল ডেটা চালু করে আবার চেষ্টা করুন।"
            } else {
                "Network unavailable. Connect to Wi-Fi or mobile data and retry."
            }
            diagnosticDetail = "NETWORK UNAVAILABLE · no validated internet connection"
            logVisionTrace(
                CameraVisionPolicy.VisionTraceEntry(
                    requestId = "cam-${captureSeqId + 1L}",
                    timestampMs = System.currentTimeMillis(),
                    requestStage = CameraVisionPolicy.VisionStage.NETWORK_BLOCKED,
                    sanitizedError = "No validated network connection"
                )
            )
            onActivityEvent?.invoke("Camera analysis offline", "No network connection", true)
            return
        }
        val thisSeq = captureSeqId + 1L
        val captureTimestampMs = System.currentTimeMillis()
        captureSeqId = thisSeq
        val effectiveQuery = CameraVisionPolicy.normalizeUserQuery(
            raw = queryOverride ?: customQuery,
            preferBengali = preferBengali
        )
        lastSubmittedQuery = effectiveQuery
        analyzing = true
        answerText = ""
        errorText = ""
        diagnosticDetail = ""
        lastModelUsed = ""
        lastRequestMeta = null
        val reqId = "cam-$thisSeq"
        logVisionTrace(
            CameraVisionPolicy.VisionTraceEntry(
                requestId = reqId,
                timestampMs = captureTimestampMs,
                requestStage = CameraVisionPolicy.VisionStage.CAPTURE_START
            )
        )
        visionStatus = CameraVisionPolicy.VisionStatus.CAPTURING
        val executor = ContextCompat.getMainExecutor(context)
        capture.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val lensLabel = if (useFrontCamera) "Front" else "Rear"
                    visionStatus = CameraVisionPolicy.VisionStatus.IMAGE_CAPTURED
                    onActivityEvent?.invoke("Analyzing camera image", "$lensLabel lens · capture #$thisSeq", false)
                    activeAnalysisJob = scope.launch {
                        var capturedMeta = CameraVisionPolicy.VisionRequestMeta(
                            captureSeqId = thisSeq,
                            timestampMs = captureTimestampMs,
                            lensLabel = lensLabel,
                            mimeType = "image/jpeg"
                        )
                        try {
                            val encoded = try {
                                withContext(Dispatchers.Default) {
                                    imageProxyToCompressedJpeg(image)
                                }
                            } finally {
                                runCatching { image.close() }
                            }
                            if (CameraVisionPolicy.isStaleCaptureResult(captureSeqId, thisSeq, cameraActive)) {
                                return@launch
                            }
                            if (encoded == null || encoded.bytes.isEmpty()) {
                                visionStatus = CameraVisionPolicy.VisionStatus.NO_USABLE_IMAGE
                                errorText = if (preferBengali) {
                                    "ক্যামেরার ছবি পড়া যায়নি। আবার চেষ্টা করুন।"
                                } else {
                                    "Could not read camera frame. Try again."
                                }
                                diagnosticDetail = "Capture #$thisSeq produced no decodable JPEG bytes"
                                logVisionTrace(
                                    CameraVisionPolicy.VisionTraceEntry(
                                        requestId = reqId,
                                        timestampMs = System.currentTimeMillis(),
                                        requestStage = CameraVisionPolicy.VisionStage.NO_USABLE_IMAGE,
                                        sanitizedError = "No decodable JPEG bytes"
                                    )
                                )
                                onActivityEvent?.invoke("Camera frame unreadable", "Try capturing again", true)
                                return@launch
                            }
                            capturedMeta = capturedMeta.copy(
                                widthPx = encoded.widthPx,
                                heightPx = encoded.heightPx,
                                imageBytes = encoded.bytes.size
                            )
                            lastRequestMeta = capturedMeta
                            logVisionTrace(
                                CameraVisionPolicy.VisionTraceEntry(
                                    requestId = reqId,
                                    timestampMs = System.currentTimeMillis(),
                                    requestStage = CameraVisionPolicy.VisionStage.REQUEST_SENDING,
                                    imageBytes = encoded.bytes.size,
                                    mimeType = "image/jpeg"
                                )
                            )
                            visionStatus = CameraVisionPolicy.VisionStatus.SENDING
                            // Immediately advance to ANALYZING once payload bytes are encoded and dispatched.
                            val resultJob = scope.launch(Dispatchers.Main) {
                                kotlinx.coroutines.delay(180L)
                                if (thisSeq == captureSeqId && analyzing && visionStatus == CameraVisionPolicy.VisionStatus.SENDING) {
                                    visionStatus = CameraVisionPolicy.VisionStatus.ANALYZING
                                }
                            }
                            val result = try {
                                DirectGeminiChatClient.generateReplyWithMeta(
                                    apiKey = apiKey,
                                    systemPrompt = CameraVisionPolicy.buildSystemPrompt(selectedPersona),
                                    history = emptyList(),
                                    prompt = effectiveQuery,
                                    attachmentBytes = encoded.bytes,
                                    attachmentMimeType = "image/jpeg"
                                )
                            } finally {
                                resultJob.cancel()
                            }
                            if (CameraVisionPolicy.isStaleCaptureResult(captureSeqId, thisSeq, cameraActive)) {
                                return@launch
                            }
                            val safeAnswer = CameraVisionPolicy.sanitizeVisionResponse(result.text)
                            answerText = safeAnswer
                            lastModelUsed = result.modelUsed
                            lastRequestMeta = capturedMeta.copy(
                                modelUsed = result.modelUsed,
                                httpCode = result.httpCode,
                                latencyMs = result.latencyMs,
                                triedModels = result.triedModels
                            )
                            analyzedCaptureSeqId = thisSeq
                            visionStatus = CameraVisionPolicy.VisionStatus.ANALYSIS_COMPLETED
                            logVisionTrace(
                                CameraVisionPolicy.VisionTraceEntry(
                                    requestId = reqId,
                                    timestampMs = System.currentTimeMillis(),
                                    model = result.modelUsed,
                                    httpStatus = result.httpCode,
                                    requestStage = CameraVisionPolicy.VisionStage.REQUEST_SENDING,
                                    responseStage = CameraVisionPolicy.VisionStage.RESPONSE_RECEIVED,
                                    imageBytes = encoded.bytes.size,
                                    mimeType = "image/jpeg",
                                    latencyMs = result.latencyMs
                                )
                            )
                            onCameraObservation?.invoke(effectiveQuery, safeAnswer.take(200), lensLabel)
                            onActivityEvent?.invoke(
                                "Camera analysis completed",
                                "$lensLabel lens · ${result.modelUsed} · #${thisSeq} · ${result.latencyMs}ms",
                                false
                            )
                        } catch (ce: CancellationException) {
                            logVisionTrace(
                                CameraVisionPolicy.VisionTraceEntry(
                                    requestId = reqId,
                                    timestampMs = System.currentTimeMillis(),
                                    requestStage = CameraVisionPolicy.VisionStage.CANCELLED,
                                    responseStage = CameraVisionPolicy.VisionStage.CANCELLED
                                )
                            )
                            if (thisSeq == captureSeqId && cameraActive) {
                                visionStatus = CameraVisionPolicy.VisionStatus.PREVIEW_READY
                            }
                            throw ce
                        } catch (ge: GeminiApiException) {
                            if (CameraVisionPolicy.isStaleCaptureResult(captureSeqId, thisSeq, cameraActive)) {
                                return@launch
                            }
                            visionStatus = CameraVisionPolicy.VisionStatus.ANALYSIS_FAILED
                            lastRequestMeta = capturedMeta.copy(
                                httpCode = ge.httpCode,
                                triedModels = ge.triedModels
                            )
                            errorText = GeminiModelPolicy.formatFriendlyError(
                                httpCode = ge.httpCode,
                                apiMessage = ge.apiMessage,
                                preferBengali = preferBengali
                            )
                            diagnosticDetail = GeminiModelPolicy.formatDiagnosticSummary(
                                httpCode = ge.httpCode,
                                triedModels = ge.triedModels,
                                apiMessage = ge.apiMessage
                            )
                            logVisionTrace(
                                CameraVisionPolicy.VisionTraceEntry(
                                    requestId = reqId,
                                    timestampMs = System.currentTimeMillis(),
                                    model = ge.triedModels.joinToString(","),
                                    httpStatus = ge.httpCode,
                                    requestStage = CameraVisionPolicy.VisionStage.REQUEST_SENDING,
                                    responseStage = CameraVisionPolicy.VisionStage.REQUEST_FAILED,
                                    imageBytes = capturedMeta.imageBytes,
                                    mimeType = "image/jpeg",
                                    sanitizedError = ge.apiMessage
                                )
                            )
                            onActivityEvent?.invoke(
                                "Camera analysis failed",
                                "HTTP ${ge.httpCode} · ${ge.triedModels.joinToString(",")}".take(80),
                                true
                            )
                        } catch (e: Exception) {
                            if (CameraVisionPolicy.isStaleCaptureResult(captureSeqId, thisSeq, cameraActive)) {
                                return@launch
                            }
                            visionStatus = CameraVisionPolicy.VisionStatus.ANALYSIS_FAILED
                            val msg = GeminiModelPolicy.redactSecrets(e.message.orEmpty())
                            errorText = GeminiModelPolicy.formatFriendlyError(
                                httpCode = null,
                                apiMessage = msg,
                                preferBengali = preferBengali
                            )
                            diagnosticDetail = GeminiModelPolicy.formatDiagnosticSummary(
                                httpCode = null,
                                triedModels = emptyList(),
                                apiMessage = msg
                            )
                            onActivityEvent?.invoke("Camera analysis failed", msg.take(60).ifBlank { "network error" }, true)
                        } finally {
                            if (thisSeq == captureSeqId) {
                                analyzing = false
                                activeAnalysisJob = null
                            }
                        }
                    }
                }
                override fun onError(exception: ImageCaptureException) {
                    if (thisSeq == captureSeqId) {
                        analyzing = false
                        visionStatus = CameraVisionPolicy.VisionStatus.NO_USABLE_IMAGE
                    }
                    val msg = exception.message ?: "camera busy"
                    errorText = if (preferBengali) {
                        "ছবি তোলা যায়নি: $msg"
                    } else {
                        "Snapshot failed: $msg"
                    }
                    onActivityEvent?.invoke("Snapshot failed", msg.take(60), true)
                }
            }
        )
    }

    val latestVoiceCaptureTrigger by rememberUpdatedState(newValue = { query: String ->
        val canTrigger = hasCameraPermission && cameraActive && imageCapture != null && !analyzing
        if (canTrigger) {
            scope.launch { captureAndAnalyze(query.ifBlank { null }) }
        }
        canTrigger
    })
    DisposableEffect(onRegisterVoiceBridge, onUnregisterVoiceBridge) {
        onRegisterVoiceBridge?.invoke { query -> latestVoiceCaptureTrigger(query) }
        onDispose {
            onUnregisterVoiceBridge?.invoke()
        }
    }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top bar with Back, Title, Active Indicator & instant Stop
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MirahGlassCard(
                    shape = RoundedCornerShape(JarvisRadii.pill),
                    contentPadding = 0.dp,
                    elevation = 4.dp,
                    onClick = {
                        unbindCameraSafely()
                        onBack()
                    }
                ) {
                    Text(
                        text = "← Back",
                        color = palette.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                Text(
                    text = "Camera Vision",
                    color = palette.primary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(JarvisRadii.pill))
                        .background(
                            if (hasCameraPermission && cameraActive) Color(0x2610B981)
                            else palette.surfaceElevated
                        )
                        .border(
                            1.dp,
                            if (hasCameraPermission && cameraActive) Color(0xFF10B981)
                            else palette.divider,
                            RoundedCornerShape(JarvisRadii.pill)
                        )
                        .clickable(role = Role.Button) {
                            cameraActive = !cameraActive
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasCameraPermission && cameraActive) Color(0xFF10B981)
                                else Color(0xFF94A3B8)
                            )
                    )
                    Text(
                        text = if (hasCameraPermission && cameraActive) CameraVisionPolicy.formatStatusLabel(visionStatus, analyzedCaptureSeqId, preferBengali) else "Paused",
                        color = if (hasCameraPermission && cameraActive) Color(0xFF047857) else palette.secondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Camera Preview Surface + Optional On-Device Hand Skeleton & Pointer Overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0B1220))
                    .border(
                        1.5.dp,
                        if (cameraActive && hasCameraPermission) palette.cyan.copy(alpha = 0.65f)
                        else palette.divider,
                        RoundedCornerShape(22.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    !hasCameraPermission -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = "Camera permission needed",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = CameraVisionPolicy.PRIVACY_NOTICE,
                                color = Color(0xCCFFFFFF),
                                fontSize = 12.sp
                            )
                            MirahPrimaryButton(
                                text = "Allow Camera",
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }
                            )
                        }
                    }

                    !cameraActive -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Text(
                                text = "Camera Stopped",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Preview is paused and camera hardware is released.",
                                color = Color(0xCCFFFFFF),
                                fontSize = 12.sp
                            )
                            MirahPrimaryButton(
                                text = "Start Camera",
                                onClick = { cameraActive = true }
                            )
                        }
                    }

                    else -> {
                        AndroidView(
                            factory = { previewView },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (handTrackingEnabled && handFrame != null) {
                            HandLandmarkOverlay(
                                frame = handFrame!!,
                                accentCyan = Color(airMouseTheme.primaryRgb),
                                accentEmerald = Color(airMouseTheme.sparkleRgb),
                                sparkleProgress = pinchSparkleAnim.value,
                                sparkleEnabled = airMouseSparkleEnabled,
                                pointerScale = airMouseSize.scaleFactor,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp, start = 12.dp, end = 12.dp)
                                .clip(RoundedCornerShape(JarvisRadii.pill))
                                .background(Color(0xB30F172A))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            val badgeText = if (handTrackingEnabled) {
                                val stLabel = HandTrackingPolicy.formatPhase23Status(handStatus, preferBengali)
                                val g = handFrame?.gesture?.label ?: "—"
                                "Hand Mouse: $stLabel · $g"
                            } else {
                                "On-device preview · Sends snapshot only when you tap Ask"
                            }
                            Text(
                                text = badgeText,
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CameraControlPill(
                                label = if (useFrontCamera) "Rear" else "Front",
                                active = false,
                                onClick = { useFrontCamera = !useFrontCamera }
                            )
                            CameraControlPill(
                                label = if (handTrackingEnabled) "Hand ON" else "Hand Mouse",
                                active = handTrackingEnabled,
                                onClick = {
                                    handTrackingEnabled = !handTrackingEnabled
                                    pointerNotice = ""
                                    if (!handTrackingEnabled) {
                                        systemPointerEnabled = false
                                        releaseHandEngineSafely()
                                    }
                                }
                            )
                            if (hasFlashUnit) {
                                CameraControlPill(
                                    label = if (flashEnabled) "Flash ON" else "Flash",
                                    active = flashEnabled,
                                    onClick = {
                                        val next = !flashEnabled
                                        flashEnabled = next
                                        runCatching { boundCamera?.cameraControl?.enableTorch(next) }
                                    }
                                )
                            }
                            CameraControlPill(
                                label = "Stop",
                                active = false,
                                onClick = { cameraActive = false }
                            )
                        }
                    }
                }
            }

            // Hand Mouse Controls Row (visible only while Hand Mouse is active)
            AnimatedVisibility(visible = handTrackingEnabled && cameraActive && hasCameraPermission) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isUserPaused = handStatus == HandTrackingPolicy.TrackingStatus.PAUSED_BY_USER
                        HandActionChip(
                            label = if (isUserPaused) "Resume" else "Pause",
                            active = isUserPaused,
                            onClick = {
                                if (isUserPaused) handEngine?.resumeByUser()
                                else handEngine?.pauseByUser()
                            }
                        )
                        HandActionChip(
                            label = "Calibrate",
                            active = false,
                            onClick = {
                                val ok = handEngine?.calibrateToCurrentHand() == true
                                pointerNotice = if (ok) {
                                    if (preferBengali) "পয়েন্টার সেন্টার ক্যালিব্রেট হয়েছে।" else "Pointer center calibrated to current hand."
                                } else {
                                    if (preferBengali) "ক্যালিব্রেট করতে হাত ক্যামেরার সামনে রাখুন।" else "Hold your hand in view to calibrate center."
                                }
                            }
                        )
                        HandActionChip(
                            label = smoothingPreset.label,
                            active = false,
                            onClick = {
                                val values = HandTrackingPolicy.PointerSmoothingPreset.entries
                                val nextIdx = (values.indexOf(smoothingPreset) + 1) % values.size
                                smoothingPreset = values[nextIdx]
                                prefs.setAirMouseSmoothingPreset(values[nextIdx].name)
                            }
                        )
                        HandActionChip(
                            label = if (systemPointerEnabled) "System Pointer ON" else "System Pointer",
                            active = systemPointerEnabled,
                            onClick = {
                                if (!systemPointerEnabled) {
                                    val service = JarvisAccessibilityService.instance
                                    if (service == null) {
                                        pointerNotice = if (preferBengali) {
                                            "অন্য অ্যাপের ওপর পয়েন্টার দেখাতে Android Settings থেকে Mirah AI Accessibility চালু করুন।"
                                        } else {
                                            "Enable Mirah AI Accessibility in Android Settings for the system pointer overlay."
                                        }
                                    } else {
                                        systemPointerEnabled = true
                                        pointerNotice = if (preferBengali) {
                                            "সিস্টেম পয়েন্টার চালু (শুধু ভিজ্যুয়াল ওভারলে; নিরাপদ মোড)।"
                                        } else {
                                            "System pointer overlay active (visual cursor via Accessibility)."
                                        }
                                    }
                                } else {
                                    systemPointerEnabled = false
                                    pointerNotice = ""
                                }
                            }
                        )
                    }
                    Text(
                        text = handDiagnostics.formatSummaryLine(),
                        color = palette.muted,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    val note = handError.ifBlank { pointerNotice }
                    if (note.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = note,
                                color = if (handError.isNotBlank()) Color(0xFFDC2626) else palette.secondary,
                                fontSize = 11.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (handError.isNotBlank()) {
                                Text(
                                    text = if (preferBengali) "কপি" else "Copy",
                                    color = palette.cyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.cyan.copy(alpha = 0.14f))
                                        .clickable {
                                            clipboardManager.setText(
                                                AnnotatedString(
                                                    note + "\n" + handDiagnostics.formatSummaryLine()
                                                )
                                            )
                                        }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Bengali & English prompt pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CameraVisionPolicy.QUICK_PROMPTS.forEach { qp ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(palette.surfaceElevated)
                            .border(
                                1.dp,
                                if (qp.isBengali) palette.emerald.copy(alpha = 0.45f)
                                else palette.cyan.copy(alpha = 0.45f),
                                RoundedCornerShape(JarvisRadii.pill)
                            )
                            .clickable(enabled = !analyzing, role = Role.Button) {
                                customQuery = qp.query
                                captureAndAnalyze(qp.query)
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = qp.label,
                            color = palette.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Custom Question + Capture & Ask button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customQuery,
                    onValueChange = { customQuery = it },
                    placeholder = {
                        Text(
                            "Ask in বাংলা or English…",
                            fontSize = 13.sp,
                            color = palette.muted
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.cyan,
                        unfocusedBorderColor = palette.divider,
                        focusedTextColor = palette.primary,
                        unfocusedTextColor = palette.primary
                    ),
                    modifier = Modifier.weight(1f)
                )
                MirahPrimaryButton(
                    text = if (analyzing) "…" else "Ask",
                    onClick = { captureAndAnalyze() }
                )
            }

            // Loading, API key notice, error (+ Retry), or AI response card
            AnimatedVisibility(visible = analyzing || errorText.isNotBlank() || answerText.isNotBlank() || !hasApiKey) {
                MirahGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = 12.dp,
                    elevation = 6.dp,
                    accentBorder = if (errorText.isNotBlank()) Color(0x88DC2626) else palette.cyan.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        when {
                            analyzing -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = palette.cyan
                                    )
                                    Text(
                                        text = CameraVisionPolicy.formatStatusLabel(visionStatus, captureSeqId, preferBengali),
                                        color = palette.primary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (preferBengali) "বাতিল" else "Cancel",
                                        color = Color(0xFFDC2626),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(JarvisRadii.pill))
                                            .background(Color(0x1ADC2626))
                                            .clickable(role = Role.Button) {
                                                cancelActiveAnalysis()
                                                visionStatus = CameraVisionPolicy.VisionStatus.PREVIEW_READY
                                            }
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                lastRequestMeta?.formatCompactSummary()?.takeIf { it.isNotBlank() }?.let { meta ->
                                    Text(
                                        text = meta,
                                        color = palette.muted,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }

                            errorText.isNotBlank() -> {
                                Text(
                                    text = errorText,
                                    color = Color(0xFFDC2626),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (diagnosticDetail.isNotBlank()) {
                                    Text(
                                        text = diagnosticDetail,
                                        color = palette.muted,
                                        fontSize = 10.5.sp
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!hasApiKey) {
                                        MirahSecondaryButton(
                                            text = "Add Gemini API Key",
                                            textColor = palette.accent,
                                            onClick = {
                                                unbindCameraSafely()
                                                onOpenApiKey()
                                            }
                                        )
                                    } else {
                                        MirahSecondaryButton(
                                            text = if (preferBengali) "আবার চেষ্টা" else "Retry",
                                            textColor = palette.accent,
                                            onClick = { captureAndAnalyze(lastSubmittedQuery) }
                                        )
                                    }
                                }
                            }

                            answerText.isNotBlank() -> {
                                Text(
                                    text = buildString {
                                        append("${selectedPersona.displayName} Vision")
                                        if (analyzedCaptureSeqId > 0L) append(" · #$analyzedCaptureSeqId")
                                        if (lastModelUsed.isNotBlank()) append(" · $lastModelUsed")
                                    },
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = answerText,
                                    color = palette.primary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                )
                                lastRequestMeta?.formatCompactSummary()?.takeIf { it.isNotBlank() }?.let { meta ->
                                    Text(
                                        text = meta,
                                        color = palette.muted,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }

                            !hasApiKey -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Add your Gemini API key to enable image analysis.",
                                        color = palette.secondary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    MirahSecondaryButton(
                                        text = "Setup",
                                        textColor = palette.accent,
                                        onClick = {
                                            unbindCameraSafely()
                                            onOpenApiKey()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HandLandmarkOverlay(
    frame: HandTrackingPolicy.HandTrackingFrame,
    accentCyan: Color,
    accentEmerald: Color,
    sparkleProgress: Float,
    sparkleEnabled: Boolean,
    pointerScale: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val pts = frame.landmarks
        if (pts.size < HandTrackingPolicy.LANDMARK_COUNT) return@Canvas
        for ((fromIdx, toIdx) in HandTrackingPolicy.SKELETON_CONNECTIONS) {
            val a = pts[fromIdx]
            val b = pts[toIdx]
            drawLine(
                color = accentCyan.copy(alpha = 0.72f),
                start = Offset(a.x * size.width, a.y * size.height),
                end = Offset(b.x * size.width, b.y * size.height),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }
        pts.forEachIndexed { idx, p ->
            drawCircle(
                color = if (idx == HandTrackingPolicy.INDEX_TIP) accentEmerald else Color.White.copy(alpha = 0.85f),
                radius = if (idx == HandTrackingPolicy.INDEX_TIP) 7f else 4f,
                center = Offset(p.x * size.width, p.y * size.height)
            )
        }
        val pointer = Offset(frame.smoothedPointer.x * size.width, frame.smoothedPointer.y * size.height)
        val pointerColor = if (frame.isDragging || frame.clickTriggered) accentEmerald else accentCyan
        if (sparkleProgress in 0.01f..0.99f) {
            drawAirMouseSparkleBurst(
                center = pointer,
                progress = sparkleProgress,
                accent = accentCyan,
                sparkleColor = accentEmerald,
                sparkleEnabled = sparkleEnabled
            )
        }
        drawCircle(
            color = pointerColor.copy(alpha = if (frame.clickTriggered) 0.45f else 0.28f),
            radius = (if (frame.clickTriggered || frame.isDragging) 26f else 18f) * pointerScale,
            center = pointer
        )
        drawCircle(
            color = Color.White,
            radius = 11f * pointerScale,
            center = pointer,
            style = Stroke(width = 3f)
        )
        drawCircle(
            color = pointerColor,
            radius = 6.5f * pointerScale,
            center = pointer
        )
    }
}

@Composable
private fun CameraControlPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(JarvisRadii.pill))
            .background(if (active) Color(0xFF06B6D4) else Color(0xB80F172A))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(JarvisRadii.pill))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun HandActionChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(JarvisRadii.pill))
            .background(if (active) palette.cyan.copy(alpha = 0.22f) else palette.surfaceElevated)
            .border(
                1.dp,
                if (active) palette.cyan else palette.divider,
                RoundedCornerShape(JarvisRadii.pill)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (active) palette.accent else palette.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

private data class EncodedSnapshot(
    val bytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int
)

private fun isNetworkAvailable(context: Context): Boolean = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}.getOrDefault(true)

/** Stride-aware YUV_420_888 -> NV21 conversion safe on padded Xiaomi/Samsung/Pixel camera buffers. */
private fun yuv420ToNv21(image: ImageProxy): ByteArray? {
    if (image.planes.size < 3) return null
    val width = image.width
    val height = image.height
    val ySize = width * height
    val uvSize = width * height / 2
    val nv21 = ByteArray(ySize + uvSize)

    val yPlane = image.planes[0]
    val uPlane = image.planes[1]
    val vPlane = image.planes[2]
    val yBuf = yPlane.buffer.duplicate().apply { rewind() }
    val uBuf = uPlane.buffer.duplicate().apply { rewind() }
    val vBuf = vPlane.buffer.duplicate().apply { rewind() }

    val yRowStride = yPlane.rowStride
    val yPixelStride = yPlane.pixelStride
    var pos = 0
    for (row in 0 until height) {
        val rowOffset = row * yRowStride
        if (yPixelStride == 1 && rowOffset + width <= yBuf.limit()) {
            yBuf.position(rowOffset)
            yBuf.get(nv21, pos, width)
            pos += width
        } else {
            for (col in 0 until width) {
                val idx = rowOffset + col * yPixelStride
                nv21[pos++] = if (idx < yBuf.limit()) yBuf.get(idx) else 0
            }
        }
    }

    val chromaWidth = width / 2
    val chromaHeight = height / 2
    val vRowStride = vPlane.rowStride
    val vPixelStride = vPlane.pixelStride
    val uRowStride = uPlane.rowStride
    val uPixelStride = uPlane.pixelStride
    var uvPos = ySize
    for (row in 0 until chromaHeight) {
        for (col in 0 until chromaWidth) {
            val vIdx = row * vRowStride + col * vPixelStride
            val uIdx = row * uRowStride + col * uPixelStride
            if (uvPos + 1 < nv21.size) {
                nv21[uvPos++] = if (vIdx < vBuf.limit()) vBuf.get(vIdx) else 128.toByte()
                nv21[uvPos++] = if (uIdx < uBuf.limit()) uBuf.get(uIdx) else 128.toByte()
            }
        }
    }
    return nv21
}

private fun imageProxyToCompressedJpeg(image: ImageProxy): EncodedSnapshot? {
    val decoded = runCatching {
        image.toBitmap()
    }.getOrNull() ?: when (image.format) {
        ImageFormat.JPEG -> {
            val buffer = image.planes.firstOrNull()?.buffer?.duplicate() ?: return null
            buffer.rewind()
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
        ImageFormat.YUV_420_888 -> {
            val nv21 = yuv420ToNv21(image) ?: return null
            val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
            val tmp = ByteArrayOutputStream()
            val ok = yuv.compressToJpeg(Rect(0, 0, image.width, image.height), 90, tmp)
            if (!ok) null else BitmapFactory.decodeByteArray(tmp.toByteArray(), 0, tmp.size())
        }
        else -> {
            val buffer = image.planes.firstOrNull()?.buffer?.duplicate() ?: return null
            buffer.rewind()
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    } ?: return null

    val rotation = image.imageInfo.rotationDegrees
    val rotated = if (rotation != 0) {
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
            if (it !== decoded) decoded.recycle()
        }
    } else {
        decoded
    }
    val maxSide = max(rotated.width, rotated.height)
    val scaled = if (maxSide > CameraVisionPolicy.MAX_IMAGE_DIMENSION_PX) {
        val ratio = CameraVisionPolicy.MAX_IMAGE_DIMENSION_PX.toFloat() / maxSide.toFloat()
        val w = (rotated.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (rotated.height * ratio).roundToInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(rotated, w, h, true).also {
            if (it !== rotated) rotated.recycle()
        }
    } else {
        rotated
    }
    val finalW = scaled.width
    val finalH = scaled.height
    return ByteArrayOutputStream().use { out ->
        val ok = scaled.compress(Bitmap.CompressFormat.JPEG, CameraVisionPolicy.JPEG_QUALITY, out)
        scaled.recycle()
        if (!ok) null else EncodedSnapshot(out.toByteArray(), finalW, finalH)
    }
}
