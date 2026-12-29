package org.nayagram.mirahai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nayagram.mirahai.audio.SpeechSpeedPolicy
import org.nayagram.mirahai.data.BrandTypography
import org.nayagram.mirahai.data.JarvisConstants
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.live.VoicePreviewPlayer
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Monochrome picker for the 8 Gemini Live voices with live audio preview per row.
 */
@Composable
fun VoicePickerScreen(
    prefs: JarvisPreferences,
    selectedVoice: String,
    onSelectVoice: (String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val previewPlayer = remember { VoicePreviewPlayer(context, prefs) }

    val speechRate by prefs.speechRateFlow.collectAsState()
    var playingVoice by remember { mutableStateOf<String?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { previewPlayer.stop() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        SettingsTopBar(title = "voice", backLabel = "back", onBack = onBack)
        Spacer(modifier = Modifier.height(10.dp))
        Column(modifier = Modifier.fillMaxWidth().background(palette.surface, RoundedCornerShape(20.dp)).border(1.dp, palette.divider, RoundedCornerShape(20.dp)).padding(16.dp)) {
            Text("VOICE STUDIO", style = JarvisTypography.statusMono.copy(fontSize = 11.sp), color = palette.cyan)
            Spacer(modifier = Modifier.height(7.dp))
            Text("Choose how ${BrandTypography.formatDisplayName(prefs.getPersona().displayName)} sounds.", style = JarvisTypography.titleLight, color = palette.primary)
            Spacer(modifier = Modifier.height(5.dp))
            Text("Current character: ${prefs.getPersona().roleLabel.lowercase()}. Select a voice or play a short preview. Your choice is saved for Live Voice.", style = JarvisTypography.bodyLight.copy(fontSize = 13.sp), color = palette.secondary)
        }
        Spacer(modifier = Modifier.height(12.dp))
        // Compact Speech Speed selector (default 0.95x natural pitch-preserving pace)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface, RoundedCornerShape(16.dp))
                .border(1.dp, palette.divider, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SPEECH SPEED", style = JarvisTypography.statusMono.copy(fontSize = 11.sp), color = palette.cyan)
                Text(SpeechSpeedPolicy.labelFor(speechRate), style = JarvisTypography.statusMono.copy(fontSize = 11.sp), color = palette.emerald)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpeechSpeedPolicy.PRESETS.forEach { preset ->
                    val selected = kotlin.math.abs(speechRate - preset) < 0.01f
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (selected) palette.accent.copy(alpha = if (palette.isDark) 0.24f else 0.12f) else palette.background,
                                RoundedCornerShape(12.dp)
                            )
                            .border(
                                1.dp,
                                if (selected) palette.accent else palette.divider,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { prefs.setSpeechRate(preset) }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = SpeechSpeedPolicy.formatRate(preset),
                            style = JarvisTypography.statusMono.copy(fontSize = 12.sp),
                            color = if (selected) palette.accent else palette.secondary
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text("AVAILABLE VOICES", style = JarvisTypography.statusMono.copy(fontSize = 11.sp), color = palette.cyan)
        if (!previewError.isNullOrBlank()) {
            Text(
                text = previewError.orEmpty(),
                style = JarvisTypography.statusMono,
                color = palette.error,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        } else {
            Spacer(modifier = Modifier.height(12.dp))
        }

        HairlineDivider()

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(JarvisConstants.ALL_VOICES) { voice ->
                val isSelected = voice.equals(selectedVoice, ignoreCase = true)
                val isPlaying = playingVoice == voice

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .background(if (isSelected) palette.accent.copy(alpha = if (palette.isDark) 0.12f else 0.06f) else palette.surface, RoundedCornerShape(16.dp))
                        .border(1.dp, if (isSelected) palette.accent else palette.divider, RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            onSelectVoice(voice)
                        }
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = voice.replaceFirstChar { it.uppercase() },
                            style = JarvisTypography.bodyLight,
                            color = if (isSelected) palette.primary else palette.secondary
                        )
                        if (isSelected) {
                            Text(
                                text = "selected",
                                style = JarvisTypography.statusMono,
                                color = palette.secondary
                            )
                        }
                    }

                    Text(
                        text = if (isPlaying) "STOP" else "PREVIEW",
                        style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
                        color = if (isPlaying) palette.cyan else palette.accent,
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                previewError = null
                                if (isPlaying) {
                                    previewPlayer.stop()
                                    playingVoice = null
                                } else {
                                    onSelectVoice(voice)
                                    previewPlayer.playPreview(
                                        voiceName = voice,
                                        onState = { playingVoice = it },
                                        onError = { previewError = it }
                                    )
                                }
                            }
                            .semantics {
                                contentDescription = if (isPlaying) "Stop previewing $voice voice" else "Preview $voice voice"
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }
                HairlineDivider()
            }
        }
    }
}
