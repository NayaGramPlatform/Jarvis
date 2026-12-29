package org.nayagram.mirahai.ui.security

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.nayagram.mirahai.R
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

private const val MAX_PIN_ATTEMPTS = 5
private const val LOCKOUT_SECONDS = 30

@Composable
fun AppLockOverlay(
    title: String = "Mirah AI Protected",
    subtitle: String = "Verify your identity to continue",
    hasPin: Boolean,
    biometricAvailable: Boolean,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: () -> Unit,
    onUnlocked: () -> Unit,
    onCancel: (() -> Unit)? = null
) {
    val palette = LocalJarvisPalette.current
    var entered by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var cooldownSeconds by remember { mutableIntStateOf(0) }

    LaunchedEffect(biometricAvailable) {
        if (biometricAvailable) onRequestBiometric()
    }

    LaunchedEffect(cooldownSeconds) {
        if (cooldownSeconds > 0) {
            delay(1_000L)
            cooldownSeconds -= 1
            if (cooldownSeconds == 0) {
                failedAttempts = 0
                errorMsg = null
            }
        }
    }

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(R.drawable.mirah_logo),
                    contentDescription = "Mirah AI",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(2.dp, palette.accent, CircleShape)
                )
                Text(
                    text = title,
                    color = palette.primary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    color = palette.secondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )

                if (hasPin) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        repeat(6) { idx ->
                            val filled = idx < entered.length
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) palette.accent else palette.surfaceElevated)
                                    .border(1.2.dp, if (filled) palette.accent else palette.divider, CircleShape)
                            )
                        }
                    }

                    val statusText = when {
                        cooldownSeconds > 0 -> "Too many attempts. Try again in ${cooldownSeconds}s."
                        errorMsg != null -> errorMsg.orEmpty()
                        else -> null
                    }
                    if (statusText != null) {
                        Text(
                            text = statusText,
                            color = palette.error,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }

                    val lockedOut = cooldownSeconds > 0
                    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("C", "0", "OK"))
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { key ->
                                val isOk = key == "OK"
                                Box(
                                    modifier = Modifier
                                        .size(width = 78.dp, height = 58.dp)
                                        .clip(RoundedCornerShape(JarvisRadii.md))
                                        .background(
                                            when {
                                                isOk && !lockedOut -> Brush.horizontalGradient(listOf(palette.accent, palette.cyan))
                                                else -> Brush.horizontalGradient(listOf(palette.glassSurface, palette.surfaceElevated))
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            if (isOk && !lockedOut) palette.cyan.copy(alpha = 0.6f) else palette.glassBorder,
                                            RoundedCornerShape(JarvisRadii.md)
                                        )
                                        .clickable(enabled = !lockedOut, role = Role.Button) {
                                            errorMsg = null
                                            when (key) {
                                                "C" -> entered = entered.dropLast(1)
                                                "OK" -> {
                                                    if (onVerifyPin(entered)) {
                                                        entered = ""
                                                        failedAttempts = 0
                                                        onUnlocked()
                                                    } else {
                                                        entered = ""
                                                        failedAttempts += 1
                                                        if (failedAttempts >= MAX_PIN_ATTEMPTS) {
                                                            cooldownSeconds = LOCKOUT_SECONDS
                                                        } else {
                                                            val left = MAX_PIN_ATTEMPTS - failedAttempts
                                                            errorMsg = "Incorrect PIN. $left attempt(s) left before cooldown."
                                                        }
                                                    }
                                                }
                                                else -> if (entered.length < 6) entered += key
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = key,
                                        color = when {
                                            lockedOut -> palette.muted
                                            isOk -> Color.White
                                            else -> palette.primary
                                        },
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                if (biometricAvailable) {
                    MirahPrimaryButton(
                        text = "Use Biometrics",
                        accentStart = palette.emerald,
                        accentEnd = Color(0xFF059669),
                        modifier = Modifier.fillMaxWidth(0.82f),
                        onClick = onRequestBiometric
                    )
                }
                if (onCancel != null) {
                    MirahSecondaryButton(
                        text = "Cancel",
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = onCancel
                    )
                }
            }
        }
    }
}
