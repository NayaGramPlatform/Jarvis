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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.live.GeminiLiveClient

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
    val scope = rememberCoroutineScope()
    var keyDraft by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }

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
            Text("API VAULT", color = Color(0xFF7DD3FC), fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0D2548))
                    .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .clickable { onOpenSecurityCenter() }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (vaultLockEnabled) "Locked" else "Protect", color = Color(0xFF6EE7B7), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF071A34))
                .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Android Keystore AES-256-GCM Storage", color = Color(0xFF34D399), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Full API keys are never shown, logged, backed up, or saved in plain SharedPreferences.", color = Color(0xFF94A3B8), fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Text("Stored Gemini Key: ${if (hasApiKey) maskedApiKey else "Not set"}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF071A34))
                .border(1.dp, Color(0xFF1E3A5F), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Active AI Voice Provider", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProviderOption(
                    title = "Firebase AI Logic",
                    selected = useFirebaseLiveVoice,
                    onClick = { prefs.setUseFirebaseLiveVoice(true) },
                    modifier = Modifier.weight(1f)
                )
                ProviderOption(
                    title = "Direct Gemini Key",
                    selected = !useFirebaseLiveVoice,
                    onClick = { prefs.setUseFirebaseLiveVoice(false) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF071A34))
                .border(1.dp, Color(0xFF1E3A5F), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Add or Replace Gemini API Key", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = keyDraft,
                onValueChange = { keyDraft = it.trim(); statusBanner = null },
                label = { Text("Paste Gemini API key") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF22D3EE),
                    unfocusedBorderColor = Color(0xFF334155),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = Color(0xFF7DD3FC),
                    unfocusedLabelColor = Color(0xFF94A3B8)
                )
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                VaultActionButton(
                    label = "Save Key",
                    gradient = listOf(Color(0xFF0284C7), Color(0xFF06B6D4)),
                    modifier = Modifier.weight(1f)
                ) {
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
                VaultActionButton(
                    label = if (testing) "Testing..." else "Test HTTPS",
                    gradient = listOf(Color(0xFF059669), Color(0xFF10B981)),
                    modifier = Modifier.weight(1f)
                ) {
                    val activeKey = if (keyDraft.isNotBlank()) keyDraft else prefs.getApiKey().orEmpty()
                    if (activeKey.isBlank()) {
                        statusBanner = "No API key stored to test."
                        isError = true
                    } else if (!testing) {
                        testing = true
                        statusBanner = "Checking Gemini Live TLS connection..."
                        isError = false
                        scope.launch {
                            val result = GeminiLiveClient.testConnectionDetailed(activeKey)
                            testing = false
                            statusBanner = if (result.ok) "Connection verified." else "Failed: ${result.message}"
                            isError = !result.ok
                        }
                    }
                }
            }
            if (hasApiKey) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF3F1D2B))
                        .border(1.dp, Color(0xFFF87171).copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .clickable {
                            prefs.clearApiKey()
                            keyDraft = ""
                            statusBanner = "Stored API key securely deleted."
                            isError = false
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Delete Stored API Key", color = Color(0xFFFCA5A5), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (statusBanner != null) {
                Text(
                    statusBanner.orEmpty(),
                    color = if (isError) Color(0xFFFCA5A5) else Color(0xFF34D399),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ProviderOption(title: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color(0xFF0C3B66) else Color(0xFF0B203E))
            .border(1.2.dp, if (selected) Color(0xFF22D3EE) else Color(0xFF334155), RoundedCornerShape(14.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            title,
            color = if (selected) Color(0xFFE0F2FE) else Color(0xFF94A3B8),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun VaultActionButton(
    label: String,
    gradient: List<Color>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(gradient))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
