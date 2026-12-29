package org.nayagram.mirahai.ui.profile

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.R
import org.nayagram.mirahai.data.AssistantIdentity
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.data.MirahSceneTheme
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
import org.nayagram.mirahai.ui.home.drawableResOrNull

@Composable
fun ProfileOverviewScreen(
    selectedPersona: AssistantPersona,
    sceneTheme: MirahSceneTheme,
    userName: String,
    assistantAlias: String,
    profileGreeting: String,
    userSkillsContext: String,
    useFirebaseLiveVoice: Boolean,
    hasApiKey: Boolean,
    maskedApiKey: String,
    appLockEnabled: Boolean,
    vaultLockEnabled: Boolean,
    handsFreeSendEnabled: Boolean,
    onSaveProfile: (userName: String, alias: String, greeting: String, skillsContext: String) -> Unit,
    onDeleteProfileData: () -> Unit = {},
    onOpenApiVault: () -> Unit,
    onOpenSecurityCenter: () -> Unit,
    onOpenDashboardCustomize: () -> Unit,
    onOpenPersonaPicker: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenNeuralBrain: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    var draftUserName by remember(userName) { mutableStateOf(userName) }
    var draftAlias by remember(assistantAlias) { mutableStateOf(assistantAlias) }
    var draftGreeting by remember(profileGreeting) { mutableStateOf(profileGreeting) }
    var draftSkills by remember(userSkillsContext) { mutableStateOf(userSkillsContext) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val portraitRes = sceneTheme.drawableResOrNull() ?: R.drawable.theme_mirah_studio
    val providerLabel = if (useFirebaseLiveVoice) "Firebase AI Logic (Gemini)" else "Direct Gemini API"
    val apiStatus = when {
        useFirebaseLiveVoice -> "Managed Firebase"
        hasApiKey -> "Key Ready ($maskedApiKey)"
        else -> "Not Configured"
    }
    val securityLabel = when {
        appLockEnabled && vaultLockEnabled -> "App + Vault Locked"
        appLockEnabled -> "App Lock Active"
        vaultLockEnabled -> "Vault Lock Active"
        else -> "Standard Protection"
    }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Color(0xFF22D3EE),
        unfocusedBorderColor = Color(0xFF334155),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color(0xFFE2E8F0),
        focusedLabelColor = Color(0xFF7DD3FC),
        unfocusedLabelColor = Color(0xFF94A3B8),
        cursorColor = Color(0xFF22D3EE)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF06152B), Color(0xFF040D1C), Color(0xFF020712))
                )
            )
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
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
            Text("PROFILE & SKILLS", color = Color(0xFF7DD3FC), fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0D2548))
                    .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable { onOpenSettings() }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Settings", color = Color(0xFFBAE6FD), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Identity Card with Selected Persona Avatar/Logo & Theme Portrait
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF0B2A55), Color(0xFF081B38))))
                .border(1.2.dp, Color(0xFF22D3EE).copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Image(
                        painter = painterResource(portraitRes),
                        contentDescription = selectedPersona.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(82.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(22.dp))
                    )
                    PersonaAvatarBadge(
                        persona = selectedPersona,
                        size = 32.dp,
                        modifier = Modifier.border(1.5.dp, Color(0xFF0B2A55), CircleShape)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = draftAlias.ifBlank { selectedPersona.displayName },
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (draftUserName.isNotBlank()) {
                        Text(
                            text = "User: $draftUserName",
                            color = Color(0xFF6EE7B7),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${selectedPersona.displayName} · ${AssistantIdentity.DEFAULT.brandName}",
                        color = Color(0xFF7DD3FC),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "ID: ${AssistantIdentity.DEFAULT.packageName} v${AssistantIdentity.DEFAULT.versionName}",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Live Status Grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProfileStatCard("AI Provider", providerLabel, Color(0xFF38BDF8), Modifier.weight(1f))
            ProfileStatCard("API Status", apiStatus, if (useFirebaseLiveVoice || hasApiKey) Color(0xFF34D399) else Color(0xFFFBBF24), Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProfileStatCard("Security", securityLabel, Color(0xFF22D3EE), Modifier.weight(1f))
            ProfileStatCard("Voice Send", if (handsFreeSendEnabled) "Hands-Free ON" else "Ask Approval", Color(0xFF10B981), Modifier.weight(1f))
        }

        // Personal Profile & Identity Editor
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF071A34))
                .border(1.dp, Color(0xFF1E3A5F), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Personal Profile & Display Alias", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                "আপনার নাম ও পছন্দমতো Assistant নাম/সম্ভাষণ দিন। মূল সিস্টেম পরিচয় (${AssistantIdentity.DEFAULT.packageName}) নিরাপদে অপরিবর্তিত থাকে।",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
            OutlinedTextField(
                value = draftUserName,
                onValueChange = { draftUserName = it.take(MemoryPolicy.MAX_USER_NAME_CHARS); saveMessage = null; saveError = null },
                label = { Text("Your Name (আপনার নাম)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = textFieldColors
            )
            OutlinedTextField(
                value = draftAlias,
                onValueChange = { draftAlias = it.take(32); saveMessage = null; saveError = null },
                label = { Text("Assistant Display Alias") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = textFieldColors
            )
            OutlinedTextField(
                value = draftGreeting,
                onValueChange = { draftGreeting = it.take(80); saveMessage = null; saveError = null },
                label = { Text("Custom Greeting Line") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = textFieldColors
            )
        }

        // NEW: AI Skill Improvement, Identity & Habits Box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF082346), Color(0xFF061B36))))
                .border(1.2.dp, Color(0xFF10B981).copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("AI Skill & Habits Box", color = Color(0xFF6EE7B7), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${draftSkills.length}/800", color = Color(0xFF94A3B8), fontSize = 12.sp)
            }
            Text(
                "এখানে আপনার পরিচয়, দৈনন্দিন অভ্যাস, পছন্দের ভাষা বা AI কীভাবে আরও ভালো সাহায্য করবে তা লিখুন। এটি Chat ও Live Voice উভয়েই কাজ করে। কখনো পাসওয়ার্ড, OTP বা API Key এখানে লিখবেন না।",
                color = Color(0xFFCBD5E1),
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            OutlinedTextField(
                value = draftSkills,
                onValueChange = {
                    draftSkills = it.take(800)
                    saveMessage = null
                    saveError = null
                },
                label = { Text("Identity, Habits & AI Instructions") },
                placeholder = { Text("যেমন: আমি বাংলায় কথা বলি, গল্প পুরোটা শেষ করে বলবে, কাজের সময় সংক্ষেপে উত্তর দেবে...") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
                colors = textFieldColors
            )
            if (saveError != null) {
                Text(saveError.orEmpty(), color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF0284C7), Color(0xFF059669))))
                    .clickable {
                        if (draftSkills.isNotBlank() && MemoryPolicy.containsLikelySensitiveData(draftSkills)) {
                            saveError = "নিরাপত্তার জন্য পাসওয়ার্ড, OTP, কার্ড বা API Key এই বক্সে সেভ করা যাবে না।"
                            saveMessage = null
                        } else {
                            onSaveProfile(
                                draftUserName.trim(),
                                draftAlias.trim(),
                                draftGreeting.trim(),
                                draftSkills.trim()
                            )
                            saveError = null
                            saveMessage = "Profile ও AI Skills সফলভাবে সেভ হয়েছে ✓"
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Save Profile & AI Skills", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                "গোপনীয়তা নোট: প্রোফাইলের সব তথ্য ঐচ্ছিক এবং শুধু আপনার ডিভাইসে লোকালভাবে সংরক্ষিত থাকে। Assistant (${selectedPersona.displayName}) কখনোই আপনার নাম অনুমান করবে না।",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF3B1222).copy(alpha = 0.65f))
                    .border(1.dp, Color(0xFFF87171).copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .clickable {
                        draftUserName = ""
                        draftAlias = ""
                        draftGreeting = ""
                        draftSkills = ""
                        onDeleteProfileData()
                        saveError = null
                        saveMessage = "সংরক্ষিত প্রোফাইল তথ্য মুছে ফেলা হয়েছে ✓"
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("Delete Profile Data", color = Color(0xFFFECACA), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            if (saveMessage != null) {
                Text(saveMessage.orEmpty(), color = Color(0xFF34D399), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Shortcuts
        ProfileNavTile("API Vault & Provider Setup", "Manage encrypted Gemini API key & connection test", Color(0xFF0EA5E9), onOpenApiVault)
        ProfileNavTile("Security Center", "Salted PIN, biometric unlock, vault lock & voice send policy", Color(0xFF10B981), onOpenSecurityCenter)
        ProfileNavTile("3D Neural Brain & Live Connections", "Natural 3D brain mesh with real active tool & memory feed", Color(0xFF22D3EE), onOpenNeuralBrain)
        ProfileNavTile("Customize Home Dashboard", "Drag-and-drop modules, visibility & compact cards", Color(0xFF38BDF8), onOpenDashboardCustomize)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0D2548))
                    .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .clickable { onOpenPersonaPicker() },
                contentAlignment = Alignment.Center
            ) {
                Text("Characters", color = Color(0xFFE0F2FE), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0D2548))
                    .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .clickable { onOpenThemePicker() },
                contentAlignment = Alignment.Center
            ) {
                Text("Scene Themes", color = Color(0xFFE0F2FE), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ProfileStatCard(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF071A34))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.Medium)
        Text(value, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProfileNavTile(title: String, subtitle: String, accent: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF071A34))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF94A3B8), fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Text("→", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}
