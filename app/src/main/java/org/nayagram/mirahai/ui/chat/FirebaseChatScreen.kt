package org.nayagram.mirahai.ui.chat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.ByteArrayOutputStream
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import org.nayagram.mirahai.R
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nayagram.mirahai.chat.AttachmentValidator
import org.nayagram.mirahai.chat.ChatErrorFormatter
import org.nayagram.mirahai.chat.LanguageDetector
import org.nayagram.mirahai.chat.MarkdownBlock
import org.nayagram.mirahai.chat.MarkdownBlockParser
import org.nayagram.mirahai.data.ChatHistoryStore
import org.nayagram.mirahai.data.AssistantPersona
import org.nayagram.mirahai.data.JarvisPreferences
import org.nayagram.mirahai.data.MirahMemoryStore
import org.nayagram.mirahai.firebase.DirectGeminiChatClient
import org.nayagram.mirahai.firebase.FirebaseChatSession
import org.nayagram.mirahai.ui.components.Jarvis3DButton
import org.nayagram.mirahai.ui.components.Jarvis3DPill
import org.nayagram.mirahai.ui.components.Jarvis3DStyles
import androidx.compose.material3.OutlinedTextFieldDefaults
import org.nayagram.mirahai.firebase.FirebaseGeminiClient
import org.nayagram.mirahai.ui.theme.JarvisTypography
import androidx.compose.runtime.CompositionLocalProvider
import org.nayagram.mirahai.ui.theme.DarkJarvisPalette
import org.nayagram.mirahai.ui.theme.LocalJarvisPalette
import java.util.Locale

private data class ChatLine(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val attachmentLabel: String? = null
)

private data class PendingAttachment(
    val displayName: String,
    val mimeType: String,
    val bytes: ByteArray,
    val isImage: Boolean
)

/**
 * Advanced Mirah AI chat backed by Firebase AI Logic:
 * streaming, multi-turn restored context, rename/delete history, copy/share/regenerate,
 * Markdown & code blocks, image/PDF/screenshot analysis, and bilingual voice controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirebaseChatScreen(
    prefs: JarvisPreferences,
    memoryStore: MirahMemoryStore,
    historyStore: ChatHistoryStore,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val palette = LocalJarvisPalette.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val preferredLanguage by prefs.languageFlow.collectAsState()
    val selectedPersona by prefs.personaFlow.collectAsState()
    val userName by prefs.userNameFlow.collectAsState()
    val memoryEnabled by memoryStore.memoryEnabledFlow.collectAsState()
    val memoryNotes by memoryStore.notesFlow.collectAsState()

    val systemPrompt = remember(userName, preferredLanguage, memoryEnabled, memoryNotes, selectedPersona) {
        FirebaseGeminiClient.buildChatSystemPrompt(
            userName = userName,
            languagePreference = preferredLanguage,
            memoryContext = if (memoryEnabled) memoryStore.buildPromptContext() else "",
            persona = selectedPersona
        )
    }
    val client = remember(context, systemPrompt) {
        FirebaseGeminiClient.create(context, systemPrompt = systemPrompt)
    }

    val messages = remember { mutableStateListOf<ChatLine>() }
    var session by remember(client) { mutableStateOf<FirebaseChatSession?>(client?.newConversation()) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var nextId by remember { mutableStateOf(1L) }
    var conversationId by remember { mutableStateOf<String?>(null) }
    var historyReady by remember { mutableStateOf(false) }
    var historyItems by remember { mutableStateOf<List<ChatHistoryStore.ConversationSummary>>(emptyList()) }
    var showHistory by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    var renameTarget by remember { mutableStateOf<ChatHistoryStore.ConversationSummary?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var lastFailedPrompt by remember { mutableStateOf<String?>(null) }
    var lastFailedAttachment by remember { mutableStateOf<PendingAttachment?>(null) }
    var pendingAttachment by remember { mutableStateOf<PendingAttachment?>(null) }
    var listeningVoice by remember { mutableStateOf(false) }
    var speakingMessageId by remember { mutableStateOf<Long?>(null) }
    var ttsReady by remember { mutableStateOf(false) }

    // Android TTS for bilingual read-aloud with interruption support.
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val ttsHolder = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        lateinit var tts: TextToSpeech
        tts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                ttsReady = (status == TextToSpeech.SUCCESS)
                if (ttsReady) {
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            mainHandler.post { speakingMessageId = null }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post { speakingMessageId = null }
                        }
                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.post { speakingMessageId = null }
                        }
                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            mainHandler.post { speakingMessageId = null }
                        }
                    })
                }
            }
        }
        ttsHolder.value = tts
        onDispose {
            ttsReady = false
            speakingMessageId = null
            runCatching { tts.stop() }
            runCatching { tts.shutdown() }
            ttsHolder.value = null
        }
    }

    // Android SpeechRecognizer for Bengali / English voice input.
    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }
    DisposableEffect(speechRecognizer) {
        onDispose {
            runCatching { speechRecognizer?.cancel() }
            runCatching { speechRecognizer?.destroy() }
        }
    }

    fun startVoiceInput() {
        val recognizer = speechRecognizer ?: run {
            error = "Speech input is unavailable on this device."
            return
        }
        if (listeningVoice) {
            recognizer.cancel()
            listeningVoice = false
            return
        }
        ttsHolder.value?.stop()
        speakingMessageId = null
        val localeTag = LanguageDetector.detectLocaleTag(input, preferredLanguage)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listeningVoice = true
                error = null
            }
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { listeningVoice = false; statusNotice = null }
            override fun onError(errCode: Int) {
                listeningVoice = false
                statusNotice = null
                if (errCode != SpeechRecognizer.ERROR_CLIENT && errCode != SpeechRecognizer.ERROR_NO_MATCH) {
                    error = if (localeTag.startsWith("bn")) "ভয়েস শনাক্ত করা যায়নি। আবার চেষ্টা করুন।"
                    else "Could not recognize speech. Please try again."
                }
            }
            override fun onResults(results: Bundle?) {
                listeningVoice = false
                statusNotice = null
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    input = if (input.isBlank()) spoken else "$input $spoken"
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    statusNotice = "Listening: ${partial.take(60)}"
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        runCatching { recognizer.startListening(intent) }
            .onFailure {
                listeningVoice = false
                error = "Could not start voice recognition."
            }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceInput() else error = "Microphone permission is required for voice input."
    }

    val attachmentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val mime = context.contentResolver.getType(uri)
                var name = "attachment"
                var size = -1L
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                        if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                    }
                }
                val normalizedMime = mime?.trim()?.lowercase().orEmpty()
                val maxAllowed = if (normalizedMime in AttachmentValidator.IMAGE_MIME_TYPES) {
                    AttachmentValidator.MAX_IMAGE_BYTES
                } else {
                    AttachmentValidator.MAX_DOCUMENT_BYTES
                }
                val bytes = if (normalizedMime !in AttachmentValidator.ALLOWED_MIME_TYPES || size > maxAllowed.toLong()) {
                    ByteArray(0)
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val buffer = ByteArray(16 * 1024)
                        val out = ByteArrayOutputStream()
                        val hardCap = maxAllowed + 1
                        while (out.size() < hardCap) {
                            val read = stream.read(buffer, 0, minOf(buffer.size, hardCap - out.size()))
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                        out.toByteArray()
                    } ?: ByteArray(0)
                }
                val finalSize = if (size > 0L) size else bytes.size.toLong()
                Triple(name, mime, Pair(finalSize, bytes))
            }
            val (name, mime, sizeAndBytes) = loaded
            when (val result = AttachmentValidator.validate(name, mime, sizeAndBytes.first)) {
                is AttachmentValidator.Result.Valid -> {
                    pendingAttachment = PendingAttachment(
                        displayName = result.displayName,
                        mimeType = result.mimeType,
                        bytes = sizeAndBytes.second,
                        isImage = result.isImage
                    )
                    error = null
                    statusNotice = "Attached: ${result.displayName}"
                }
                is AttachmentValidator.Result.Invalid -> {
                    pendingAttachment = null
                    val lang = LanguageDetector.detectLocaleTag("", preferredLanguage)
                    error = if (lang.startsWith("bn")) result.messageBn else result.messageEn
                }
            }
        }
    }

    fun speakMessage(item: ChatLine) {
        val tts = ttsHolder.value
        if (tts == null || !ttsReady) {
            error = "Text-to-speech is not ready on this device."
            return
        }
        if (speakingMessageId == item.id) {
            tts.stop()
            speakingMessageId = null
            return
        }
        val localeTag = LanguageDetector.detectLocaleTag(item.text, preferredLanguage)
        val langResult = tts.setLanguage(Locale.forLanguageTag(localeTag))
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            statusNotice = if (localeTag.startsWith("bn")) {
                "বাংলা ভয়েস ডেটা ইনস্টল করা নেই—ডিফল্ট ভয়েস ব্যবহার করা হচ্ছে।"
            } else {
                "Selected voice pack unavailable; using device default voice."
            }
        }
        speakingMessageId = item.id
        tts.speak(item.text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "mirah-${item.id}")
    }

    fun restoreConversation(targetId: String) {
        scope.launch {
            historyReady = false
            val saved = historyStore.loadMessages(targetId)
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
            val seedHistory = saved.map {
                it.role to it.content
            }
            session = client?.newConversation(seedHistory)
            conversationId = targetId
            historyReady = true
            error = null
        }
    }

    LaunchedEffect(historyStore, client) {
        historyItems = historyStore.listConversations()
        val restoredId = historyStore.latestConversationId()
        if (restoredId != null) {
            restoreConversation(restoredId)
        } else {
            conversationId = historyStore.newConversationId()
            session = client?.newConversation()
            historyReady = true
        }
    }

    fun executeStream(prompt: String, attachment: PendingAttachment?, appendUserBubble: Boolean) {
        val activeSession = session
        val activeConversationId = conversationId
        val fallbackApiKey = prefs.getApiKey().orEmpty()
        if (busy || activeConversationId == null || !historyReady) return
        if (activeSession == null && fallbackApiKey.isBlank()) return
        if (prompt.isBlank() && attachment == null) return

        val effectivePrompt = prompt.trim().ifBlank {
            "Analyze this attachment clearly."
        }
        val localeTag = LanguageDetector.detectLocaleTag(effectivePrompt, preferredLanguage)
        error = null
        statusNotice = null
        lastFailedPrompt = null
        lastFailedAttachment = null

        if (appendUserBubble) {
            messages.add(
                ChatLine(
                    id = nextId++,
                    isUser = true,
                    text = effectivePrompt,
                    attachmentLabel = attachment?.displayName
                )
            )
        }
        val answerId = nextId++
        messages.add(ChatLine(answerId, false, ""))
        busy = true

        activeJob = scope.launch {
            val response = StringBuilder()
            try {
                if (appendUserBubble) {
                    val savedText = if (attachment != null) {
                        "[${attachment.displayName}] $effectivePrompt"
                    } else effectivePrompt
                    historyStore.saveMessage(activeConversationId, ChatHistoryStore.ROLE_USER, savedText)
                }
                var firebaseError: Exception? = null
                if (activeSession != null) {
                    try {
                        val stream = if (attachment != null) {
                            activeSession.streamAttachment(effectivePrompt, attachment.bytes, attachment.mimeType)
                        } else {
                            activeSession.streamMessage(effectivePrompt)
                        }
                        stream.collect { chunk ->
                            response.append(chunk)
                            val index = messages.indexOfFirst { it.id == answerId }
                            if (index >= 0) messages[index] = ChatLine(answerId, false, response.toString())
                            if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        firebaseError = e
                    }
                }
                if (response.isEmpty() && fallbackApiKey.isNotBlank()) {
                    val priorTurns = messages
                        .filter { it.id != answerId && it.text.isNotBlank() }
                        .dropLast(if (appendUserBubble) 1 else 0)
                        .map { DirectGeminiChatClient.Turn(isUser = it.isUser, text = it.text) }
                    val fallbackText = DirectGeminiChatClient.generateReply(
                        apiKey = fallbackApiKey,
                        systemPrompt = systemPrompt,
                        history = priorTurns,
                        prompt = effectivePrompt,
                        attachmentBytes = attachment?.bytes,
                        attachmentMimeType = attachment?.mimeType
                    )
                    if (fallbackText.isNotBlank()) {
                        response.append(fallbackText)
                        val index = messages.indexOfFirst { it.id == answerId }
                        if (index >= 0) messages[index] = ChatLine(answerId, false, response.toString())
                        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                    } else if (firebaseError != null) {
                        throw firebaseError
                    }
                } else if (firebaseError != null && response.isEmpty()) {
                    throw firebaseError
                }
                if (response.isNotEmpty()) {
                    historyStore.saveMessage(activeConversationId, ChatHistoryStore.ROLE_ASSISTANT, response.toString())
                    historyItems = historyStore.listConversations()
                } else {
                    val index = messages.indexOfFirst { it.id == answerId }
                    if (index >= 0) {
                        messages[index] = ChatLine(
                            answerId,
                            false,
                            if (localeTag.startsWith("bn")) "কোনো উত্তর পাওয়া যায়নি।" else "No text response was returned."
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                statusNotice = if (localeTag.startsWith("bn")) "উত্তর থামানো হয়েছে।" else "Response stopped."
                throw cancelled
            } catch (failure: Exception) {
                lastFailedPrompt = effectivePrompt
                lastFailedAttachment = attachment
                error = ChatErrorFormatter.format(failure, localeTag)
                val index = messages.indexOfFirst { it.id == answerId }
                if (index >= 0 && response.isEmpty()) messages.removeAt(index)
            } finally {
                busy = false
                activeJob = null
            }
        }
    }

    fun send() {
        val currentAttachment = pendingAttachment
        val currentPrompt = input.trim()
        if (currentPrompt.isBlank() && currentAttachment == null) return
        input = ""
        pendingAttachment = null
        executeStream(currentPrompt, currentAttachment, appendUserBubble = true)
    }

    fun regenerateLast() {
        if (busy) return
        val lastUserIdx = messages.indexOfLast { it.isUser }
        if (lastUserIdx < 0) return
        val prompt = messages[lastUserIdx].text
        while (messages.size > lastUserIdx + 1) {
            messages.removeAt(messages.lastIndex)
        }
        executeStream(prompt, null, appendUserBubble = false)
    }

    CompositionLocalProvider(LocalJarvisPalette provides DarkJarvisPalette) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF030A18), Color(0xFF07162E), Color(0xFF020711))
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF071933).copy(alpha = 0.88f))
                .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.mirah_logo),
                        contentDescription = "Mirah AI logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .border(1.5.dp, Color(0xFF22D3EE), androidx.compose.foundation.shape.CircleShape)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${selectedPersona.displayName}", style = JarvisTypography.titleLight.copy(fontSize = 18.sp), color = Color(0xFFEFF6FF))
                        Text("NEURAL CHAT  ·  LIVE SYNC", style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 1.0.sp), color = Color(0xFF22D3EE))
                    }
                }
                Text("বাংলা · EN", style = JarvisTypography.statusMono.copy(fontSize = 9.sp, letterSpacing = 0.8.sp), color = Color(0xFF94A3B8))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Jarvis3DPill(
                    text = "← Back",
                    style = Jarvis3DStyles.NavyGlass,
                    enabled = !busy,
                    fontSize = 12.sp,
                    onClick = {
                        ttsHolder.value?.stop()
                        speechRecognizer?.cancel()
                        onBack()
                    },
                    modifier = Modifier.weight(0.9f)
                )
                Jarvis3DPill(
                    text = "History",
                    style = Jarvis3DStyles.NavyGlass,
                    enabled = !busy && historyReady,
                    fontSize = 12.sp,
                    onClick = {
                        scope.launch {
                            historyItems = historyStore.listConversations()
                            showHistory = true
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                Jarvis3DPill(
                    text = "＋ New",
                    style = Jarvis3DStyles.CyanPrimary,
                    enabled = !busy && historyReady,
                    fontSize = 12.sp,
                    onClick = {
                        activeJob?.cancel()
                        activeJob = null
                        busy = false
                        ttsHolder.value?.stop()
                        messages.clear()
                        input = ""
                        pendingAttachment = null
                        error = null
                        lastFailedPrompt = null
                        lastFailedAttachment = null
                        historyReady = false
                        session = client?.newConversation()
                        scope.launch {
                            conversationId = historyStore.newConversationId()
                            historyItems = historyStore.listConversations()
                            historyReady = true
                        }
                    },
                    modifier = Modifier.weight(1.05f)
                )
            }
        }

        if (client == null && prefs.getApiKey().isNullOrBlank()) {
            Text(
                "Firebase বা Gemini API Key কনফিগার করা হয়নি। Settings → API key থেকে কী যোগ করুন।",
                color = Color(0xFFFCA5A5),
                style = MaterialTheme.typography.bodySmall
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF0A2242), Color(0xFF0D2E57), Color(0xFF06162B))
                                )
                            )
                            .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.42f), RoundedCornerShape(24.dp))
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("✦  READY WHEN YOU ARE", style = JarvisTypography.statusMono.copy(fontSize = 10.sp), color = Color(0xFF22D3EE))
                        Text(
                            "Mirah AI প্রস্তুত আছে",
                            style = JarvisTypography.titleLight.copy(fontSize = 23.sp),
                            color = Color(0xFFEFF6FF)
                        )
                        Text(
                            "বাংলা বা ইংরেজিতে কথা শুরু করুন। চাইলে ভয়েস ব্যবহার করুন, অথবা ছবি, স্ক্রিনশট ও PDF যুক্ত করে প্রশ্ন করুন।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
            items(messages, key = { it.id }) { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (item.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.90f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (item.isUser) Color(0xFF1D4ED8)
                                else Color(0xFF091D38).copy(alpha = 0.94f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (item.isUser) Color(0xFF60A5FA) else Color(0xFF22D3EE).copy(alpha = 0.36f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item.attachmentLabel?.let { label ->
                            Text(
                                text = "Attached: $label",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.isUser) palette.onAccent else palette.cyan
                            )
                        }
                        if (item.text.isBlank() && busy && !item.isUser) {
                            Text("Thinking…", color = palette.secondary)
                        } else if (item.isUser) {
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White
                            )
                        } else {
                            MarkdownMessageContent(item.text)
                        }
                        if (item.text.isNotBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    clipboard.setText(AnnotatedString(item.text))
                                    statusNotice = "Copied to clipboard."
                                }) {
                                    Text(
                                        "Copy",
                                        color = if (item.isUser) palette.onAccent else palette.cyan
                                    )
                                }
                                TextButton(onClick = {
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, item.text)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(sendIntent, "Share via")) }.onFailure { error = "No app available to share text." }
                                }) {
                                    Text(
                                        "Share",
                                        color = if (item.isUser) palette.onAccent else palette.secondary
                                    )
                                }
                                if (!item.isUser) {
                                    TextButton(onClick = { speakMessage(item) }) {
                                        Text(
                                            if (speakingMessageId == item.id) "Stop Voice" else "Listen",
                                            color = palette.accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        pendingAttachment?.let { att ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.cyan, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${if (att.isImage) "Image" else "Document"}: ${att.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.primary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { pendingAttachment = null }) { Text("Remove") }
            }
        }

        statusNotice?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = palette.cyan)
        }
        error?.let { errText ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    errText,
                    color = palette.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                lastFailedPrompt?.let { retryPrompt ->
                    TextButton(onClick = { executeStream(retryPrompt, lastFailedAttachment, appendUserBubble = false) }) {
                        Text("Retry")
                    }
                }
            }
        }

        if (busy) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                OutlinedButton(onClick = { activeJob?.cancel() }) { Text("Stop") }
            }
        } else if (messages.any { it.isUser }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { regenerateLast() }) { Text("Regenerate") }
            }
        }

        val canSend = (client != null || !prefs.getApiKey().isNullOrBlank()) && !busy && historyReady
        Column(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF071933).copy(alpha = 0.94f))
                .border(1.dp, Color(0xFF22D3EE).copy(alpha = 0.38f), RoundedCornerShape(22.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                enabled = canSend,
                shape = RoundedCornerShape(16.dp),
                placeholder = {
                    Text(
                        "বাংলা বা English লিখুন…",
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color(0xFFEFF6FF),
                    unfocusedTextColor = Color(0xFFEFF6FF),
                    focusedContainerColor = Color(0xFF041022),
                    unfocusedContainerColor = Color(0xFF041022),
                    focusedBorderColor = Color(0xFF22D3EE),
                    unfocusedBorderColor = Color(0xFF1E3A5F),
                    cursorColor = Color(0xFF22D3EE)
                ),
                maxLines = 4
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Jarvis3DPill(
                    text = "＋ Attach",
                    style = Jarvis3DStyles.NavyGlass,
                    enabled = canSend,
                    fontSize = 12.sp,
                    onClick = {
                        attachmentLauncher.launch(
                            arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf", "text/plain")
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                Jarvis3DPill(
                    text = if (listeningVoice) "■ Stop" else "Mic",
                    style = if (listeningVoice) Jarvis3DStyles.CrimsonStop else Jarvis3DStyles.EmeraldActive,
                    enabled = !busy,
                    fontSize = 12.sp,
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) startVoiceInput()
                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.weight(0.9f)
                )
                Jarvis3DPill(
                    text = "Send ✦",
                    style = Jarvis3DStyles.CyanPrimary,
                    enabled = canSend && (input.isNotBlank() || pendingAttachment != null),
                    fontSize = 13.sp,
                    onClick = { send() },
                    modifier = Modifier.weight(1.25f)
                )
            }
        }
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("Chat history") },
            text = {
                Column(modifier = Modifier.heightIn(max = 420.dp)) {
                    if (historyItems.isEmpty()) {
                        Text("No saved conversations yet.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(historyItems, key = { it.id }) { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.surface)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.primary,
                                        maxLines = 2
                                    )
                                    Text(
                                        "${item.messageCount} messages",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.secondary
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = {
                                            showHistory = false
                                            restoreConversation(item.id)
                                        }) { Text("Open") }
                                        TextButton(onClick = {
                                            renameTarget = item
                                            renameDraft = item.title
                                            showHistory = false
                                        }) { Text("Rename") }
                                        TextButton(onClick = {
                                            pendingDeleteId = item.id
                                            showHistory = false
                                        }) { Text("Delete") }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) { Text("Close") }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename conversation") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Title") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        historyStore.renameConversation(target.id, renameDraft)
                        historyItems = historyStore.listConversations()
                        renameTarget = null
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    pendingDeleteId?.let { deleteId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("Delete conversation?") },
            text = { Text("This permanently removes the selected conversation from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        historyStore.deleteConversation(deleteId)
                        historyItems = historyStore.listConversations()
                        if (conversationId == deleteId) {
                            historyReady = false
                            messages.clear()
                            session = client?.newConversation()
                            conversationId = historyStore.newConversationId()
                            historyReady = true
                        }
                        pendingDeleteId = null
                    }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text("Cancel") }
            }
        )
    }
}

    }

@Composable
private fun MarkdownMessageContent(rawText: String) {
    val palette = LocalJarvisPalette.current
    val blocks = remember(rawText) { MarkdownBlockParser.parse(rawText) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> Text(
                    text = block.text,
                    style = if (block.level == 1) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.primary
                )
                is MarkdownBlock.BulletItem -> Text(
                    text = "• ${block.text}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.primary
                )
                is MarkdownBlock.Paragraph -> Text(
                    text = block.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.primary
                )
                is MarkdownBlock.CodeBlock -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.background)
                        .border(1.dp, palette.divider, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (block.language.isNotBlank()) {
                        Text(
                            text = block.language,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.cyan
                        )
                    }
                    Text(
                        text = block.code,
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.primary,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}
