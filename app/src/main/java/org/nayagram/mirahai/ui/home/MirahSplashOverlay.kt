package org.nayagram.mirahai.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.nayagram.mirahai.R
import org.nayagram.mirahai.ui.theme.JarvisTypography

/**
 * Sleek Jarvis-inspired animated launch overlay using the real Mirah AI logo,
 * dual rotating orbital rings, radial energy bloom, and smooth cross-fade into Home.
 */
@Composable
fun MirahSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit
) {
    val logoScale = remember { Animatable(0.68f) }
    val logoAlpha = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }
    val spinAngle = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        launch {
            logoScale.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
        }
        launch {
            logoAlpha.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
        }
        launch {
            spinAngle.animateTo(320f, tween(1450, easing = LinearEasing))
        }
        launch {
            progress.animateTo(1f, tween(1250, easing = FastOutSlowInEasing))
        }
        delay(1380)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(420, easing = FastOutSlowInEasing))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF0A2448),
                            Color(0xFF040E21),
                            Color(0xFF020712)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier.size(188.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerR = size.minDimension * 0.46f
                        val innerR = size.minDimension * 0.37f
                        val angle = spinAngle.value

                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF22D3EE).copy(alpha = 0.28f),
                                    Color(0xFF3B82F6).copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = outerR * 1.15f
                            ),
                            radius = outerR * 1.15f,
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = Color(0xFF22D3EE).copy(alpha = 0.20f),
                            radius = outerR,
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.4f)
                        )
                        drawArc(
                            color = Color(0xFF22D3EE).copy(alpha = 0.90f),
                            startAngle = angle,
                            sweepAngle = 78f,
                            useCenter = false,
                            topLeft = Offset(cx - outerR, cy - outerR),
                            size = Size(outerR * 2f, outerR * 2f),
                            style = Stroke(width = 3.0f, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = Color(0xFF38BDF8).copy(alpha = 0.72f),
                            startAngle = (angle + 180f) % 360f,
                            sweepAngle = 56f,
                            useCenter = false,
                            topLeft = Offset(cx - outerR, cy - outerR),
                            size = Size(outerR * 2f, outerR * 2f),
                            style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = Color(0xFF60A5FA).copy(alpha = 0.65f),
                            startAngle = (360f - angle * 1.3f) % 360f,
                            sweepAngle = 92f,
                            useCenter = false,
                            topLeft = Offset(cx - innerR, cy - innerR),
                            size = Size(innerR * 2f, innerR * 2f),
                            style = Stroke(width = 2.0f, cap = StrokeCap.Round)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .graphicsLayer {
                                scaleX = logoScale.value
                                scaleY = logoScale.value
                                alpha = logoAlpha.value
                            }
                            .clip(CircleShape)
                            .border(2.dp, Color(0xFF22D3EE).copy(alpha = 0.9f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.mirah_logo),
                            contentDescription = "Mirah AI",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = "MIRAH AI",
                    style = JarvisTypography.titleLight.copy(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 4.0.sp
                    ),
                    color = Color(0xFFEFF6FF),
                    modifier = Modifier.graphicsLayer { alpha = logoAlpha.value }
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    text = "INITIALIZING NEURAL HUD",
                    style = JarvisTypography.statusMono.copy(
                        fontSize = 9.sp,
                        letterSpacing = 2.0.sp
                    ),
                    color = Color(0xFF22D3EE).copy(alpha = 0.85f),
                    modifier = Modifier.graphicsLayer { alpha = logoAlpha.value }
                )

                Spacer(Modifier.height(22.dp))

                Box(
                    modifier = Modifier
                        .width(156.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF102A4C))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                            .height(3.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF2563EB), Color(0xFF22D3EE))
                                )
                            )
                    )
                }
            }
        }
    }
}
