package org.nayagram.mirahai.ui.profile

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.live.GeminiLiveClient
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.components.MirahSectionHeader
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

@Composable
fun ApiVaultScreen(
    prefs: JarvisPreferences,
    hasApiKey: Boolean,
    maskedApiKey: String,
    useFirebaseLiveVoice: Boolean,
    vaultLockEnabled: Boolean,
    onBack: () -> Unit,
    onOpenSecurityCenter: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()
    var keyDraft by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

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
                    text = "API Vault",
                    style = JarvisTypography.titleLight.copy(fontSize = 18.sp),
                    color = palette.primary
                )
                MirahSecondaryButton(
                    text = if (vaultLockEnabled) "Locked" else "Protect",
                    textColor = if (vaultLockEnabled) palette.emerald else palette.accent,
                    borderColor = (if (vaultLockEnabled) palette.emerald else palette.accent).copy(alpha = 0.45f),
                    onClick = onOpenSecurityCenter
                )
            }

            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 18.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Android Keystore AES-256-GCM",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.emerald
                    )
                    Text(
                        text = "Full API keys are never shown, logged, backed up, or saved in plain SharedPreferences. Screenshots are blocked while this vault is open.",
                        style = JarvisTypography.bodyMuted.copy(fontSize = 13.sp, lineHeight = 19.sp),
                        color = palette.secondary
                    )
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(JarvisRadii.sm))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.glassBorder, RoundedCornerShape(JarvisRadii.sm))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Stored Gemini Key",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.muted
                            )
                            Text(
                                text = if (hasApiKey) maskedApiKey else "Not configured yet",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.primary
                            )
                        }
                    }
                }
            }

            MirahSectionHeader(
                title = "Active AI Voice Provider",
                subtitle = "Choose how Mirah connects for live voice and conversations."
            )
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.lg),
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ProviderOption(
                        title = "Firebase AI Logic",
                        subtitle = "No key needed",
                        selected = useFirebaseLiveVoice,
                        onClick = { prefs.setUseFirebaseLiveVoice(true) },
                        modifier = Modifier.weight(1f)
                    )
                    ProviderOption(
                        title = "Direct Gemini Key",
                        subtitle = "Uses vault key",
                        selected = !useFirebaseLiveVoice,
                        onClick = { prefs.setUseFirebaseLiveVoice(false) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            MirahSectionHeader(
                title = "Add or Replace Gemini API Key",
                subtitle = "Encrypted directly inside Android Keystore on save."
            )
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 18.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it.trim(); statusBanner = null },
                        label = { Text("Paste Gemini API key", fontSize = 13.sp) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.divider,
                            focusedTextColor = palette.primary,
                            unfocusedTextColor = palette.primary,
                            focusedLabelColor = palette.accent,
                            unfocusedLabelColor = palette.muted,
                            cursorColor = palette.accent
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MirahPrimaryButton(
                            text = "Save Key",
                            modifier = Modifier.weight(1f),
                            accentStart = palette.accent,
                            accentEnd = palette.cyan,
                            onClick = {
                                if (keyDraft.length < 16) {
                                    statusBanner = "Please paste a valid Gemini API key."
                                    isError = true
                                } else {
                                    prefs.setApiKey(keyDraft)
                                    keyDraft = ""
                                    statusBanner = "Key encrypted and saved in Keystore."
                                    isError = false
                                }
                            }
                        )
                        MirahPrimaryButton(
                            text = if (testing) "Testing…" else "Test TLS",
                            modifier = Modifier.weight(1f),
                            enabled = !testing,
                            accentStart = palette.emerald,
                            accentEnd = Color(0xFF059669),
                            onClick = {
                                val activeKey = if (keyDraft.isNotBlank()) keyDraft else prefs.getApiKey().orEmpty()
                                if (activeKey.isBlank()) {
                                    statusBanner = "No API key stored to test."
                                    isError = true
                                } else {
                                    testing = true
                                    statusBanner = "Checking Gemini Live TLS connection…"
                                    isError = false
                                    scope.launch {
                                        val result = GeminiLiveClient.testConnectionDetailed(activeKey)
                                        testing = false
                                        statusBanner = if (result.ok) "Connection verified." else "Failed: ${result.status}"
                                        isError = !result.ok
                                    }
                                }
                            }
                        )
                    }
                    if (hasApiKey) {
                        MirahSecondaryButton(
                            text = "Delete Stored API Key",
                            textColor = palette.error,
                            borderColor = palette.error.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                prefs.clearApiKey()
                                keyDraft = ""
                                statusBanner = "Stored API key securely deleted."
                                isError = false
                            }
                        )
                    }
                    if (statusBanner != null) {
                        val tone = if (isError) palette.error else palette.emerald
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(JarvisRadii.sm))
                                .background(tone.copy(alpha = 0.12f))
                                .border(1.dp, tone.copy(alpha = 0.35f), RoundedCornerShape(JarvisRadii.sm))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = statusBanner.orEmpty(),
                                color = tone,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ProviderOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = modifier
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(JarvisRadii.md))
            .background(if (selected) palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f) else palette.surfaceElevated)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) palette.accent else palette.divider,
                shape = RoundedCornerShape(JarvisRadii.md)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = if (selected) palette.accent else palette.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            color = palette.muted,
            fontSize = 11.sp
        )
    }
}
