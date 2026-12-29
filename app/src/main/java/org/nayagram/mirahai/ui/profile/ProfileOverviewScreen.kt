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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.R
import org.nayagram.mirahai.data.AssistantIdentity
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.BrandTypography
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.data.MirahSceneTheme
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahIconCircleButton
import org.nayagram.mirahai.ui.components.MirahNavTile
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.components.MirahSectionHeader
import org.nayagram.mirahai.ui.components.PersonaAvatarBadge
import org.nayagram.mirahai.ui.home.drawableResOrNull
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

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
    val palette = LocalJarvisPalette.current
    var draftUserName by remember(userName) { mutableStateOf(userName) }
    var draftAlias by remember(assistantAlias) { mutableStateOf(assistantAlias) }
    var draftGreeting by remember(profileGreeting) { mutableStateOf(profileGreeting) }
    var draftSkills by remember(userSkillsContext) { mutableStateOf(userSkillsContext) }
    var saveMessage by remember { mutableStateOf<String?>(null) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val portraitRes = sceneTheme.drawableResOrNull() ?: R.drawable.theme_mirah_studio
    val providerLabel = if (useFirebaseLiveVoice) "Firebase AI Logic" else "Direct Gemini API"
    val apiStatus = when {
        useFirebaseLiveVoice -> "Managed Firebase"
        hasApiKey -> "Ready ($maskedApiKey)"
        else -> "Not configured"
    }
    val securityLabel = when {
        appLockEnabled && vaultLockEnabled -> "App + Vault Locked"
        appLockEnabled -> "App Lock Active"
        vaultLockEnabled -> "Vault Lock Active"
        else -> "Standard"
    }

    val fieldContainer = if (palette.isDark) palette.background else Color(0xFFF3F8FF)
    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.divider,
        focusedContainerColor = fieldContainer,
        unfocusedContainerColor = fieldContainer,
        focusedTextColor = palette.primary,
        unfocusedTextColor = palette.primary,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.secondary,
        cursorColor = palette.accent
    )

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MirahIconCircleButton(label = "←", size = 44.dp, tint = palette.primary, onClick = onBack)
                Text("Profile", style = JarvisTypography.titleLight, color = palette.primary)
                MirahSecondaryButton(
                    text = "Settings",
                    modifier = Modifier.heightIn(min = 42.dp),
                    onClick = onOpenSettings
                )
            }

            // Hero Identity Card
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 18.dp,
                elevation = 10.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        Image(
                            painter = painterResource(id = portraitRes),
                            contentDescription = "${selectedPersona.displayName} portrait",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(84.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .border(2.dp, Brush.linearGradient(listOf(palette.accent, palette.cyan)), RoundedCornerShape(22.dp))
                        )
                        PersonaAvatarBadge(
                            persona = selectedPersona,
                            size = 30.dp,
                            modifier = Modifier.border(2.dp, palette.surface, CircleShape)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = draftAlias.ifBlank { BrandTypography.formatDisplayName(selectedPersona.displayName) },
                            style = JarvisTypography.titleLight.copy(fontSize = 22.sp),
                            color = palette.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (draftUserName.isNotBlank()) {
                            Text(
                                text = "Hello, $draftUserName",
                                color = palette.emerald,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "${BrandTypography.formatDisplayName(selectedPersona.displayName)} · ${AssistantIdentity.DEFAULT.brandName}",
                            color = palette.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "v${AssistantIdentity.DEFAULT.versionName} · ${AssistantIdentity.DEFAULT.packageName}",
                            color = palette.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Live Status 2x2 Grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileStatCard("AI Provider", providerLabel, palette.accent, Modifier.weight(1f))
                ProfileStatCard(
                    "API Status",
                    apiStatus,
                    if (useFirebaseLiveVoice || hasApiKey) palette.emerald else Color(0xFFD97706),
                    Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfileStatCard("Security", securityLabel, palette.cyan, Modifier.weight(1f))
                ProfileStatCard(
                    "Voice Send",
                    if (handsFreeSendEnabled) "Hands-Free ON" else "Ask Approval",
                    palette.lavender,
                    Modifier.weight(1f)
                )
            }

            // Section 1: Personal Identity
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 18.dp,
                elevation = 8.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MirahSectionHeader(
                        title = "Personal Identity",
                        subtitle = "Optional local profile — Mirah never guesses your name."
                    )
                    OutlinedTextField(
                        value = draftUserName,
                        onValueChange = {
                            draftUserName = it.take(MemoryPolicy.MAX_USER_NAME_CHARS)
                            saveMessage = null
                            saveError = null
                        },
                        label = { Text("Your Name (আপনার নাম)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = textFieldColors
                    )
                    OutlinedTextField(
                        value = draftGreeting,
                        onValueChange = {
                            draftGreeting = it.take(80)
                            saveMessage = null
                            saveError = null
                        },
                        label = { Text("Custom Greeting Line") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = textFieldColors
                    )
                }
            }

            // Section 2: Assistant Identity
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 18.dp,
                elevation = 8.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MirahSectionHeader(
                        title = "Assistant Identity",
                        subtitle = "Set a display alias while keeping system ID ${AssistantIdentity.DEFAULT.packageName} safe."
                    )
                    OutlinedTextField(
                        value = draftAlias,
                        onValueChange = {
                            draftAlias = it.take(32)
                            saveMessage = null
                            saveError = null
                        },
                        label = { Text("Assistant Display Alias") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = textFieldColors
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MirahSecondaryButton(
                            text = "Characters",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenPersonaPicker
                        )
                        MirahSecondaryButton(
                            text = "Scene Themes",
                            modifier = Modifier.weight(1f),
                            onClick = onOpenThemePicker
                        )
                    }
                }
            }

            // Section 3: AI Skills & Habits + Save/Delete
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 18.dp,
                elevation = 8.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("AI Skills & Habits", style = JarvisTypography.sectionTitle, color = palette.primary)
                        Text("${draftSkills.length}/800", color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        text = "আপনার পছন্দ, ভাষা বা AI কীভাবে সাহায্য করবে তা লিখুন। এটি Chat ও Live Voice উভয়েই কাজ করে। কখনো পাসওয়ার্ড, OTP বা API Key এখানে লিখবেন না।",
                        color = palette.secondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    OutlinedTextField(
                        value = draftSkills,
                        onValueChange = {
                            draftSkills = it.take(800)
                            saveMessage = null
                            saveError = null
                        },
                        label = { Text("Instructions, habits & preferences") },
                        placeholder = { Text("যেমন: বাংলায় কথা বলো, সংক্ষেপে পরিষ্কার উত্তর দাও…") },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = textFieldColors
                    )

                    if (saveError != null) {
                        Text(saveError.orEmpty(), color = palette.error, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (saveMessage != null) {
                        Text(saveMessage.orEmpty(), color = palette.emerald, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }

                    MirahPrimaryButton(
                        text = "Save Profile & AI Skills",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (draftSkills.isNotBlank() && MemoryPolicy.containsLikelySensitiveData(draftSkills)) {
                                saveError = "নিরাপত্তার জন্য পাসওয়ার্ড, OTP, কার্ড বা API Key এখানে সেভ করা যাবে না।"
                                saveMessage = null
                            } else {
                                onSaveProfile(
                                    draftUserName.trim(),
                                    draftAlias.trim(),
                                    draftGreeting.trim(),
                                    draftSkills.trim()
                                )
                                saveError = null
                                saveMessage = "Profile ও AI Skills সেভ হয়েছে ✓"
                            }
                        }
                    )

                    Text(
                        text = "Privacy: Your profile data is optional and stored locally on this device only.",
                        color = palette.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp)
                            .clip(RoundedCornerShape(JarvisRadii.md))
                            .background(palette.errorSurface)
                            .border(1.dp, palette.error.copy(alpha = 0.5f), RoundedCornerShape(JarvisRadii.md))
                            .clickable(role = Role.Button) {
                                draftUserName = ""
                                draftAlias = ""
                                draftGreeting = ""
                                draftSkills = ""
                                onDeleteProfileData()
                                saveError = null
                                saveMessage = "সংরক্ষিত প্রোফাইল তথ্য মুছে ফেলা হয়েছে ✓"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Delete Profile Data", color = palette.error, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Navigation Shortcuts
            MirahSectionHeader(title = "Workspace & Security")
            MirahNavTile(
                title = "API Vault & Provider",
                subtitle = "Manage encrypted Gemini API key & connection check",
                badgeText = "◈",
                accent = palette.accent,
                onClick = onOpenApiVault
            )
            MirahNavTile(
                title = "Security Center",
                subtitle = "Salted PIN, biometric unlock, vault lock & voice send policy",
                badgeText = "✦",
                accent = palette.emerald,
                onClick = onOpenSecurityCenter
            )
            MirahNavTile(
                title = "Neural Core",
                subtitle = "Natural organic brain visualization & live system activity",
                badgeText = "◎",
                accent = palette.cyan,
                onClick = onOpenNeuralBrain
            )
            MirahNavTile(
                title = "Customize Home",
                subtitle = "Reorder modules, visibility & quick deck cards",
                badgeText = "⊞",
                accent = palette.lavender,
                onClick = onOpenDashboardCustomize
            )

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ProfileStatCard(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val palette = LocalJarvisPalette.current
    MirahGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(JarvisRadii.md),
        contentPadding = 13.dp,
        elevation = 4.dp
    ) {
        Text(title, color = palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text(value, color = accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
