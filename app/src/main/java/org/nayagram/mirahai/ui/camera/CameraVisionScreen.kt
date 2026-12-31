package org.nayagram.mirahai.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.firebase.DirectGeminiChatClient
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
 * Phase 13 Real-Time Camera Vision Screen (CameraX + Gemini Multimodal REST).
 *
 * Strictly privacy-first:
 * - Requests explicit runtime CAMERA permission with clear rationale.
 * - Shows a visible green "Camera Active" indicator & instant Stop button.
 * - Captures & uploads a single compressed JPEG ONLY when the user taps Capture & Ask.
 * - Cleanly unbinds CameraX on Stop, ON_STOP, and disposal.
 */
@Composable
fun CameraVisionScreen(
    prefs: JarvisPreferences,
    selectedPersona: AssistantPersona,
    hasApiKey: Boolean,
    onOpenApiKey: () -> Unit,
    onBack: () -> Unit,
    onActivityEvent: ((title: String, detail: String, isError: Boolean) -> Unit)? = null,
    onCameraObservation: ((question: String, summary: String, lensLabel: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()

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
    var analyzing by remember { mutableStateOf(false) }
    var answerText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }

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
            errorText = "Camera permission is required for live vision preview."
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

    fun unbindCameraSafely() {
        runCatching {
            boundCamera?.cameraControl?.enableTorch(false)
            cameraProvider?.unbindAll()
        }
        boundCamera = null
        hasFlashUnit = false
        flashEnabled = false
    }

    // Bind/unbind CameraX cleanly based on permission, active toggle, and lens selection.
    DisposableEffect(hasCameraPermission, cameraActive, useFrontCamera, lifecycleOwner) {
        if (!hasCameraPermission || !cameraActive) {
            unbindCameraSafely()
            return@DisposableEffect onDispose { }
        }
        var disposed = false
        val executor = ContextCompat.getMainExecutor(context)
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
                val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                imageCapture = capture
                boundCamera = cam
                hasFlashUnit = cam.cameraInfo.hasFlashUnit() && !useFrontCamera
                if (!hasFlashUnit) flashEnabled = false
                errorText = ""
            }.onFailure { err ->
                val msg = err.message ?: "unavailable"
                errorText = "Could not start camera: $msg"
                onActivityEvent?.invoke("Camera failed to start", msg.take(60), true)
            }
        }, executor)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                disposed = true
                unbindCameraSafely()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            disposed = true
            lifecycleOwner.lifecycle.removeObserver(observer)
            unbindCameraSafely()
        }
    }

    fun captureAndAnalyze(queryOverride: String? = null) {
        if (!hasCameraPermission || !cameraActive) {
            errorText = "Start the camera first to capture a snapshot."
            return
        }
        val apiKey = prefs.getApiKey()
        if (apiKey.isNullOrBlank()) {
            errorText = "Add your Gemini API key in Settings to analyze camera snapshots."
            return
        }
        val capture = imageCapture
        if (capture == null) {
            errorText = "Camera is still initializing. Please try again in a moment."
            return
        }
        if (analyzing) return
        val effectiveQuery = CameraVisionPolicy.normalizeUserQuery(
            raw = queryOverride ?: customQuery,
            preferBengali = prefs.getLanguage().startsWith("bn", ignoreCase = true)
        )
        analyzing = true
        errorText = ""
        val executor = ContextCompat.getMainExecutor(context)
        capture.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val lensLabel = if (useFrontCamera) "Front" else "Rear"
                    onActivityEvent?.invoke("Analyzing camera image", "$lensLabel lens · single capture", false)
                    scope.launch {
                        try {
                            val jpegBytes = try {
                                withContext(Dispatchers.Default) {
                                    imageProxyToCompressedJpeg(image)
                                }
                            } finally {
                                runCatching { image.close() }
                            }
                            if (jpegBytes == null || jpegBytes.isEmpty()) {
                                errorText = "Could not read camera frame. Try again."
                                onActivityEvent?.invoke("Camera frame unreadable", "Try capturing again", true)
                                return@launch
                            }
                            val reply = DirectGeminiChatClient.generateReply(
                                apiKey = apiKey,
                                systemPrompt = CameraVisionPolicy.buildSystemPrompt(selectedPersona),
                                history = emptyList(),
                                prompt = effectiveQuery,
                                attachmentBytes = jpegBytes,
                                attachmentMimeType = "image/jpeg"
                            )
                            val safeAnswer = CameraVisionPolicy.sanitizeVisionResponse(reply)
                            answerText = safeAnswer
                            onCameraObservation?.invoke(effectiveQuery, safeAnswer.take(160), lensLabel)
                            onActivityEvent?.invoke("Camera analysis completed", "$lensLabel lens", false)
                        } catch (e: Exception) {
                            val msg = e.message ?: "network or API error"
                            errorText = "Vision analysis failed: $msg"
                            onActivityEvent?.invoke("Camera analysis failed", msg.take(60), true)
                        } finally {
                            analyzing = false
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    analyzing = false
                    val msg = exception.message ?: "camera busy"
                    errorText = "Snapshot failed: $msg"
                    onActivityEvent?.invoke("Snapshot failed", msg.take(60), true)
                }
            }
        )
    }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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

                // Visible Active Indicator + quick Stop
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
                        text = if (hasCameraPermission && cameraActive) "Active · Stop" else "Paused",
                        color = if (hasCameraPermission && cameraActive) Color(0xFF047857) else palette.secondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Camera Preview Surface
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
                        // Subtle top overlay badge explaining privacy rule
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp, start = 12.dp, end = 12.dp)
                                .clip(RoundedCornerShape(JarvisRadii.pill))
                                .background(Color(0xB30F172A))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "On-device preview · Sends snapshot only when you tap Ask",
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        // Floating Flip & Flash controls
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CameraControlPill(
                                label = if (useFrontCamera) "Rear" else "Front",
                                active = false,
                                onClick = { useFrontCamera = !useFrontCamera }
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

            // Loading, API key notice, error, or AI response card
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
                                        text = "Analyzing snapshot with Gemini Vision…",
                                        color = palette.primary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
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
                                if (!hasApiKey) {
                                    MirahSecondaryButton(
                                        text = "Add Gemini API Key",
                                        textColor = palette.accent,
                                        onClick = {
                                            unbindCameraSafely()
                                            onOpenApiKey()
                                        }
                                    )
                                }
                            }

                            answerText.isNotBlank() -> {
                                Text(
                                    text = "${selectedPersona.displayName} Vision",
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
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun imageProxyToCompressedJpeg(image: ImageProxy): ByteArray? {
    val buffer = image.planes.firstOrNull()?.buffer ?: return null
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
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
    return ByteArrayOutputStream().use { out ->
        scaled.compress(Bitmap.CompressFormat.JPEG, CameraVisionPolicy.JPEG_QUALITY, out)
        scaled.recycle()
        out.toByteArray()
    }
}
