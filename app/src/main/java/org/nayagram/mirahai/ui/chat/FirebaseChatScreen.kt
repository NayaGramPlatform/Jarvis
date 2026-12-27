package org.nayagram.mirahai.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.nayagram.mirahai.data.ChatHistoryStore
import org.nayagram.mirahai.firebase.FirebaseChatSession
import org.nayagram.mirahai.firebase.FirebaseGeminiClient

private data class ChatLine(val id: Long, val isUser: Boolean, val text: String)

/** Streaming Firebase AI Logic chat. Turns remain in the active in-memory SDK session. */
@Composable
fun FirebaseChatScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val client = remember(context) { FirebaseGeminiClient.create(context) }
    val historyStore = remember(context) { ChatHistoryStore(context) }
    val messages = remember { mutableStateListOf<ChatLine>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var session by remember(client) { mutableStateOf<FirebaseChatSession?>(client?.newConversation()) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var nextId by remember { mutableStateOf(1L) }
    var conversationId by remember { mutableStateOf<String?>(null) }
    var historyReady by remember { mutableStateOf(false) }

    LaunchedEffect(historyStore) {
        val restoredId = historyStore.latestConversationId()
        val selectedId = restoredId ?: historyStore.newConversationId()
        conversationId = selectedId
        val saved = historyStore.loadMessages(selectedId)
        messages.clear()
        saved.forEach { item ->
            messages.add(
                ChatLine(
                    id = nextId++,
                    isUser = item.role == ChatHistoryStore.ROLE_USER,
                    text = item.content
                )
            )
        }
        historyReady = true
    }

    fun send() {
        val prompt = input.trim()
        val activeSession = session
        val activeConversationId = conversationId
        if (prompt.isBlank() || busy || activeSession == null || activeConversationId == null || !historyReady) return
        input = ""
        error = null
        messages.add(ChatLine(nextId++, true, prompt))
        val answerId = nextId++
        messages.add(ChatLine(answerId, false, ""))
        busy = true
        activeJob = scope.launch {
            val response = StringBuilder()
            try {
                historyStore.saveMessage(activeConversationId, ChatHistoryStore.ROLE_USER, prompt)
                activeSession.streamMessage(prompt).collect { chunk ->
                    response.append(chunk)
                    val index = messages.indexOfFirst { it.id == answerId }
                    if (index >= 0) messages[index] = ChatLine(answerId, false, response.toString())
                    if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                }
                if (response.isNotEmpty()) {
                    historyStore.saveMessage(activeConversationId, ChatHistoryStore.ROLE_ASSISTANT, response.toString())
                }
                if (response.isEmpty()) {
                    val index = messages.indexOfFirst { it.id == answerId }
                    if (index >= 0) messages[index] = ChatLine(answerId, false, "No text response was returned.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message?.take(180) ?: "The request could not be completed."
                val index = messages.indexOfFirst { it.id == answerId }
                if (index >= 0 && response.isEmpty()) messages.removeAt(index)
            } finally {
                busy = false
                activeJob = null
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Button(onClick = onBack, enabled = !busy) { Text("Back") }
            Text("Mirah AI · Chat", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = {
                    activeJob?.cancel()
                    activeJob = null
                    busy = false
                    messages.clear()
                    error = null
                    messages.clear()
                    session = client?.newConversation()
                    scope.launch {
                        conversationId = historyStore.newConversationId()
                        historyReady = true
                    }
                },
                enabled = !busy && historyReady
            ) { Text("New") }
        }

        if (client == null) {
            Text(
                "Firebase is not configured. Check app/google-services.json and Firebase App Check setup.",
                color = MaterialTheme.colorScheme.error
            )
        } else {
            Text(
                "Streaming · Bengali and English · saved on this device",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (item.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Card(modifier = Modifier.fillMaxWidth(0.88f)) {
                        Text(
                            text = item.text.ifBlank { if (busy && !item.isUser) "…" else "" },
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }

        Text(
            "Saved locally on this device. Starting a restored chat creates a fresh AI context.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (busy) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator()
                Button(onClick = { activeJob?.cancel() }) { Text("Stop") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                enabled = client != null && !busy && historyReady,
                placeholder = { Text("Message in Bangla or English…") },
                maxLines = 4
            )
            Button(
                onClick = { send() },
                enabled = client != null && !busy && historyReady && input.isNotBlank()
            ) { Text("Send") }
        }
    }
}
