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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
    val context = LocalContext.current
    val bioCap = remember(context) { BiometricHelper.checkCapability(context) }

    var pinDraft by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var pinMessage by remember { mutableStateOf<String?>(null) }
    var pinIsError by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF06152B), Color(0xFF030B18))))
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0D2548))
                    .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .clickable { onBack() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("← Back", color = Color(0xFFE0F2FE), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Text("SECURITY CENTER", color = Color(0xFF6EE7B7), fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.padding(horizontal = 24.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF071A34))
                .border(1.dp, Color(0xFF10B981).copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (hasPin) "Change Salted Security PIN" else "Set Security PIN (4–6 digits)", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Stored with PBKDF2-HMAC-SHA256 + unique 16-byte random salt inside Android Keystore.", color = Color(0xFF94A3B8), fontSize = 12.sp)
            OutlinedTextField(
                value = pinDraft,
                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinDraft = it },
                label = { Text("New PIN (4–6 digits)") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF10B981),
                    unfocusedBorderColor = Color(0xFF334155),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )
            OutlinedTextField(
                value = pinConfirm,
                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinConfirm = it },
                label = { Text("Confirm PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF10B981),
                    unfocusedBorderColor = Color(0xFF334155),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF059669), Color(0xFF10B981))))
                        .clickable {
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
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (hasPin) "Update PIN" else "Save PIN", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                if (hasPin) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF3F1D2B))
                            .border(1.dp, Color(0xFFF87171).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .clickable {
                                prefs.clearPin()
                                prefs.setAppLockEnabled(false)
                                prefs.setVaultLockEnabled(false)
                                prefs.setMirahSectionLocked(false)
                                pinMessage = "PIN removed and locks disabled."
                                pinIsError = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Remove PIN", color = Color(0xFFFCA5A5), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (pinMessage != null) {
                Text(pinMessage.orEmpty(), color = if (pinIsError) Color(0xFFFCA5A5) else Color(0xFF34D399), fontSize = 12.sp)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF071A34))
                .border(1.dp, Color(0xFF1E3A5F), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Protection Controls", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            SecurityToggleRow(
                title = "App Lock",
                subtitle = if (hasPin || (biometricLockEnabled && bioCap.isUsable)) "Require authentication on launch / resume" else "Set a PIN or enable biometrics first",
                checked = appLockEnabled,
                enabled = hasPin || (biometricLockEnabled && bioCap.isUsable),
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
                subtitle = "Extra verification before viewing API Vault",
                checked = vaultLockEnabled,
                enabled = hasPin || (biometricLockEnabled && bioCap.isUsable),
                onCheckedChange = { prefs.setVaultLockEnabled(it) }
            )
            SecurityToggleRow(
                title = "Mirah AI Section Lock",
                subtitle = "Locks the integrated Mirah AI Chat section inside this app only (cannot lock separate external Android apps)",
                checked = mirahSectionLocked,
                enabled = hasPin || (biometricLockEnabled && bioCap.isUsable),
                onCheckedChange = { prefs.setMirahSectionLocked(it) }
            )
            Text("Auto-Relock Timeout", color = Color(0xFFBAE6FD), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Now", 30 to "30s", 60 to "1m", 300 to "5m").forEach { (sec, label) ->
                    val selected = lockTimeoutSeconds == sec
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(0xFF0C3B66) else Color(0xFF0D203D))
                            .border(1.dp, if (selected) Color(0xFF22D3EE) else Color(0xFF334155), RoundedCornerShape(12.dp))
                            .clickable { prefs.setLockTimeoutSeconds(sec) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (selected) Color.White else Color(0xFF94A3B8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF071A34))
                .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Voice Action Approval Policy", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            SecurityToggleRow(
                title = "Hands-Free Voice Send",
                subtitle = "Run spoken routine Send/Submit taps directly without repeated pop-ups. Payments, transfers, deletes, orders & calls always stay protected.",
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
        Spacer(Modifier.height(16.dp))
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = if (enabled) Color.White else Color(0xFF64748B), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFF94A3B8), fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}
