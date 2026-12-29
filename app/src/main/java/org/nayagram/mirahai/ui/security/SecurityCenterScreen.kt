package org.nayagram.mirahai.ui.security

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.security.BiometricHelper
import org.nayagram.mirahai.security.PinHasher
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.components.MirahSectionHeader
import org.nayagram.mirahai.ui.components.MirahSwitch
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

@Composable
fun SecurityCenterScreen(
    prefs: JarvisPreferences,
    hasPin: Boolean,
    appLockEnabled: Boolean,
    biometricLockEnabled: Boolean,
    vaultLockEnabled: Boolean,
    mirahSectionLocked: Boolean,
    lockTimeoutSeconds: Int,
    handsFreeSendEnabled: Boolean,
    confirmRoutineActions: Boolean,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val bioCap = remember(context) { BiometricHelper.checkCapability(context) }
    var pinDraft by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pinMessage by remember { mutableStateOf<String?>(null) }
    var pinIsError by remember { mutableStateOf(false) }

    val authReady = hasPin || (biometricLockEnabled && bioCap.isUsable)
    val warningColor = if (palette.isDark) Color(0xFFF59E0B) else Color(0xFFD97706)
    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.divider,
        focusedTextColor = palette.primary,
        unfocusedTextColor = palette.primary,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.muted,
        cursorColor = palette.accent
    )

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MirahSecondaryButton(text = "← Back", onClick = onBack)
                Text(
                    text = "Security Center",
                    style = JarvisTypography.titleLight.copy(fontSize = 18.sp),
                    color = palette.primary
                )
                Spacer(Modifier.height(1.dp))
            }

            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 18.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (authReady) "Protection Ready" else "Set Up a Lock Method",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (authReady) palette.emerald else warningColor
                    )
                    Text(
                        text = "PINs are hashed with salted PBKDF2-HMAC-SHA256 inside Keystore-backed storage. Screenshots are blocked on this screen and in the API Vault.",
                        style = JarvisTypography.bodyMuted.copy(fontSize = 13.sp, lineHeight = 19.sp),
                        color = palette.secondary
                    )
                }
            }

            MirahSectionHeader(title = if (hasPin) "Change App PIN" else "Create App PIN")
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 18.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pinDraft,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinDraft = it; pinMessage = null },
                        label = { Text("New PIN (4–6 digits)", fontSize = 13.sp) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = textFieldColors
                    )
                    OutlinedTextField(
                        value = pinConfirm,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinConfirm = it; pinMessage = null },
                        label = { Text("Confirm PIN", fontSize = 13.sp) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = textFieldColors
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MirahPrimaryButton(
                            text = if (hasPin) "Update PIN" else "Save PIN",
                            modifier = Modifier.weight(1f),
                            accentStart = palette.emerald,
                            accentEnd = Color(0xFF059669),
                            onClick = {
                                when {
                                    !PinHasher.isValidPinFormat(pinDraft) -> {
                                        pinMessage = "PIN must be 4 to 6 numeric digits."
                                        pinIsError = true
                                    }
                                    pinDraft != pinConfirm -> {
                                        pinMessage = "PIN entries do not match."
                                        pinIsError = true
                                    }
                                    else -> {
                                        prefs.setPin(pinDraft)
                                        pinDraft = ""
                                        pinConfirm = ""
                                        pinMessage = "Salted PIN saved securely."
                                        pinIsError = false
                                    }
                                }
                            }
                        )
                        if (hasPin) {
                            MirahSecondaryButton(
                                text = "Remove PIN",
                                textColor = palette.error,
                                borderColor = palette.error.copy(alpha = 0.45f),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    prefs.clearPin()
                                    prefs.setAppLockEnabled(false)
                                    prefs.setVaultLockEnabled(false)
                                    prefs.setMirahSectionLocked(false)
                                    pinMessage = "PIN removed and locks disabled."
                                    pinIsError = false
                                }
                            )
                        }
                    }
                    if (pinMessage != null) {
                        val tone = if (pinIsError) palette.error else palette.emerald
                        Text(
                            text = pinMessage.orEmpty(),
                            color = tone,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            MirahSectionHeader(title = "Protection Controls")
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SecurityToggleRow(
                        title = "App Lock",
                        subtitle = if (authReady) "Require authentication on launch and resume" else "Set a PIN or enable biometrics first",
                        checked = appLockEnabled,
                        enabled = authReady,
                        onCheckedChange = { prefs.setAppLockEnabled(it) }
                    )
                    SecurityToggleRow(
                        title = "Biometric Unlock",
                        subtitle = bioCap.label,
                        checked = biometricLockEnabled,
                        enabled = bioCap.isUsable,
                        onCheckedChange = { prefs.setBiometricLockEnabled(it) }
                    )
                    SecurityToggleRow(
                        title = "API Vault Lock",
                        subtitle = "Extra verification before opening API Vault",
                        checked = vaultLockEnabled,
                        enabled = authReady,
                        onCheckedChange = { prefs.setVaultLockEnabled(it) }
                    )
                    SecurityToggleRow(
                        title = "Mirah AI Section Lock",
                        subtitle = "Locks Chat inside this app only (cannot lock separate external Android apps)",
                        checked = mirahSectionLocked,
                        enabled = authReady,
                        onCheckedChange = { prefs.setMirahSectionLocked(it) }
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Auto-Relock Timeout",
                            color = palette.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0 to "Now", 30 to "30s", 60 to "1m", 300 to "5m").forEach { (sec, label) ->
                                val selected = lockTimeoutSeconds == sec
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(JarvisRadii.sm))
                                        .background(if (selected) palette.accent.copy(alpha = if (palette.isDark) 0.24f else 0.14f) else palette.surfaceElevated)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) palette.accent else palette.divider,
                                            shape = RoundedCornerShape(JarvisRadii.sm)
                                        )
                                        .clickable { prefs.setLockTimeoutSeconds(sec) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) palette.accent else palette.secondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            MirahSectionHeader(
                title = "Voice Action Approval Policy",
                subtitle = "Control confirmation friction without weakening safety."
            )
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SecurityToggleRow(
                        title = "Hands-Free Voice Send",
                        subtitle = "ON by default: spoken commands, message/comment drafts & routine Send taps run without pop-ups. Real phone calls, payments, transfers, deletes & orders always stay protected.",
                        checked = handsFreeSendEnabled,
                        enabled = !confirmRoutineActions,
                        onCheckedChange = { prefs.setHandsFreeSendEnabled(it) }
                    )
                    SecurityToggleRow(
                        title = "Strict Mode (Confirm Every Action)",
                        subtitle = "Ask confirmation before all phone-changing actions including Send taps.",
                        checked = confirmRoutineActions,
                        enabled = true,
                        onCheckedChange = { prefs.setConfirmRoutineActionsEnabled(it) }
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SecurityToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = if (enabled) palette.primary else palette.muted,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = palette.secondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        MirahSwitch(
            checked = checked,
            onCheckedChange = { if (enabled) onCheckedChange(it) }
        )
    }
}
