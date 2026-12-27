package org.nayagram.mirahai.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.nayagram.mirahai.ui.orb.JarvisOrb
import org.nayagram.mirahai.ui.orb.OrbState
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/**
 * Calm Mirah AI home screen: centered voice orb, clear branding, accessible chat and settings controls.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    orbState: OrbState,
    audioLevel: Float,
    hasApiKey: Boolean,
    transientError: String?,
    onOrbTap: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChat: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    var debugVisible by remember { mutableStateOf(false) }
    var debugState by remember { mutableStateOf<OrbState?>(null) }
    var debugAudio by remember { mutableFloatStateOf(0.4f) }
    var pulseEnabled by remember { mutableStateOf(true) }

    val effectiveState = debugState ?: orbState
    val effectiveAudio = if (debugState != null) debugAudio else audioLevel

    val statusText = when {
        !transientError.isNullOrBlank() -> transientError
        debugState != null -> effectiveState.statusLabel()
        !hasApiKey -> "tap chat · or add live voice key in settings"
        else -> effectiveState.statusLabel()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Mirah AI",
                style = JarvisTypography.titleLight,
                color = palette.primary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "chat",
                    style = JarvisTypography.statusMono,
                    color = palette.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.divider, RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenChat
                        )
                        .semantics { contentDescription = "Open Mirah AI chat" }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                )
                Text(
                    text = "settings",
                    style = JarvisTypography.statusMono,
                    color = palette.secondary,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenSettings
                        )
                        .semantics { contentDescription = "Open settings" }
                        .padding(horizontal = 8.dp, vertical = 12.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.align(Alignment.Center)
        ) {
            JarvisOrb(
                state = effectiveState,
                audioLevel = effectiveAudio,
                pulseEnabled = pulseEnabled,
                onClick = onOrbTap,
                modifier = Modifier.semantics {
                    contentDescription = "Tap to start or stop Mirah AI live voice session"
                }
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = statusText,
                style = JarvisTypography.statusMono,
                color = if (!transientError.isNullOrBlank()) palette.error else palette.secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                        onLongClick = {
                            debugVisible = !debugVisible
                            if (!debugVisible) debugState = null
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        Text(
            text = "বাংলা · English · Firebase AI",
            style = JarvisTypography.statusMono,
            color = palette.cyan.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (debugVisible) 88.dp else 8.dp)
        )

        if (debugVisible) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OrbState.entries.forEach { stateOption ->
                        val selected = effectiveState == stateOption
                        Text(
                            text = stateOption.statusLabel(),
                            style = JarvisTypography.statusMono,
                            color = if (selected) palette.accent else palette.secondary,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    debugState = if (debugState == stateOption) null else stateOption
                                }
                                .padding(vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Slider(
                        value = debugAudio,
                        onValueChange = { debugAudio = it },
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = palette.divider
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (pulseEnabled) "pulse:on" else "pulse:off",
                        style = JarvisTypography.statusMono,
                        color = palette.cyan,
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                pulseEnabled = !pulseEnabled
                            }
                            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp)
                    )
                }
            }
        }
    }
}
