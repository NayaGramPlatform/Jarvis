package org.nayagram.mirahai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nayagram.mirahai.data.ChatHistoryStore
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.data.MemoryPolicy
import org.nayagram.mirahai.data.MirahMemoryStore
import org.nayagram.mirahai.ui.theme.JarvisTypography
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette

/** User-controlled local memory, language preference, and privacy controls. */
@Composable
fun MemoryPrivacyScreen(
    prefs: JarvisPreferences,
    memoryStore: MirahMemoryStore,
    historyStore: ChatHistoryStore,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()
    val memoryEnabled by memoryStore.memoryEnabledFlow.collectAsState()
    val notes by memoryStore.notesFlow.collectAsState()
    val currentLanguage by prefs.languageFlow.collectAsState()
    val savedName by prefs.userNameFlow.collectAsState()

    var nameDraft by remember(savedName) { mutableStateOf(savedName) }
    var noteDraft by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var pendingSensitiveNote by remember { mutableStateOf<String?>(null) }
    var confirmClearMemory by remember { mutableStateOf(false) }
    var confirmClearChats by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsTopBar(title = "memory & privacy", backLabel = "back", onBack = onBack)

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Personalization",
                        style = JarvisTypography.titleLight,
                        color = palette.primary
                    )
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        label = { Text("Your name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MemoryPolicy.SUPPORTED_LANGUAGES.forEach { code ->
                            val selected = currentLanguage == code
                            val label = MemoryPolicy.languageDisplayLabel(code)
                            if (selected) {
                                Button(
                                    onClick = { prefs.setLanguage(code) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Text(label, maxLines = 1, softWrap = false)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { prefs.setLanguage(code) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Text(label, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                    Button(
                        onClick = {
                            prefs.setUserName(nameDraft)
                            statusMessage = "Profile saved locally."
                            errorMessage = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save profile", maxLines = 1, softWrap = false)
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.divider, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "On-device memory",
                                style = JarvisTypography.titleLight,
                                color = palette.primary
                            )
                            Text(
                                text = "Stored only on this device. Sensitive data is blocked unless you explicitly approve.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondary
                            )
                        }
                        Switch(
                            checked = memoryEnabled,
                            onCheckedChange = {
                                memoryStore.setMemoryEnabled(it)
                                statusMessage = if (it) "Memory enabled." else "Memory paused."
                                errorMessage = null
                            }
                        )
                    }
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        enabled = memoryEnabled,
                        label = { Text("Add a preference or note") },
                        placeholder = { Text("e.g., Reply briefly in Bengali") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = memoryEnabled && noteDraft.isNotBlank(),
                        onClick = {
                            when (val result = memoryStore.addNote(noteDraft)) {
                                is MemoryPolicy.SaveResult.Allowed -> {
                                    noteDraft = ""
                                    errorMessage = null
                                    statusMessage = "Memory note saved."
                                }
                                MemoryPolicy.SaveResult.SensitiveBlocked -> {
                                    pendingSensitiveNote = noteDraft
                                }
                                MemoryPolicy.SaveResult.LimitReached -> {
                                    errorMessage = "Memory limit reached (${MemoryPolicy.MAX_MEMORY_NOTES} notes)."
                                }
                                MemoryPolicy.SaveResult.MemoryDisabled -> {
                                    errorMessage = "Enable on-device memory first."
                                }
                                MemoryPolicy.SaveResult.Blank -> Unit
                            }
                        }
                    ) {
                        Text("Save memory note")
                    }
                    statusMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = palette.cyan)
                    }
                    errorMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = palette.error)
                    }
                }
            }

            if (notes.isNotEmpty()) {
                item {
                    Text(
                        text = "Saved notes (${notes.size})",
                        style = JarvisTypography.statusMono,
                        color = palette.secondary
                    )
                }
                items(notes, key = { it.id }) { note ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = note.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.primary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { memoryStore.deleteNote(note.id) }) {
                            Text("Delete")
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Privacy controls",
                        style = JarvisTypography.statusMono,
                        color = palette.secondary
                    )
                    OutlinedButton(
                        onClick = { confirmClearMemory = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear all memory notes")
                    }
                    OutlinedButton(
                        onClick = { confirmClearChats = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete all saved conversations")
                    }
                }
            }
        }
    }

    pendingSensitiveNote?.let { draft ->
        AlertDialog(
            onDismissRequest = { pendingSensitiveNote = null },
            title = { Text("Possible sensitive information") },
            text = {
                Text("This note may contain sensitive details (such as a password, PIN, OTP, API key, or card number). Mirah AI never stores sensitive data without your explicit consent.")
            },
            confirmButton = {
                TextButton(onClick = {
                    memoryStore.addNote(draft, explicitSensitiveConsent = true)
                    noteDraft = ""
                    pendingSensitiveNote = null
                    statusMessage = "Saved with your explicit consent."
                }) { Text("Save anyway") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSensitiveNote = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmClearMemory) {
        AlertDialog(
            onDismissRequest = { confirmClearMemory = false },
            title = { Text("Clear all memory?") },
            text = { Text("All saved on-device memory notes will be permanently deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    memoryStore.clearAll()
                    confirmClearMemory = false
                    statusMessage = "All memory notes deleted."
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearMemory = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmClearChats) {
        AlertDialog(
            onDismissRequest = { confirmClearChats = false },
            title = { Text("Delete all conversations?") },
            text = { Text("Every locally archived chat conversation will be permanently deleted from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        historyStore.deleteAllConversations()
                        confirmClearChats = false
                        statusMessage = "All saved conversations deleted."
                    }
                }) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearChats = false }) { Text("Cancel") }
            }
        )
    }
}
