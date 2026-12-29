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
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
    val attachmentLabel: String? = null,
    val sourceLabel: String? = null,
    val actionDetail: String? = null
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

    val userSkillsContext by prefs.userSkillsContextFlow.collectAsState()
    val systemPrompt = remember(userName, preferredLanguage, memoryEnabled, memoryNotes, selectedPersona, userSkillsContext) {
        FirebaseGeminiClient.buildChatSystemPrompt(
            userName = userName,
            languagePreference = preferredLanguage,
            memoryContext = if (memoryEnabled) memoryStore.buildPromptContext() else "",
            persona = selectedPersona,
            userSkillsContext = userSkillsContext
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
                            if (index >= 0) messages[index] = ChatLine(
                                id = answerId,
                                isUser = false,
                                text = response.toString(),
                                sourceLabel = "Firebase AI",
                                actionDetail = if (attachment != null) "Processed attachment via Firebase AI Logic" else "Streamed via Firebase AI Logic"
                            )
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
                        if (index >= 0) messages[index] = ChatLine(
                            id = answerId,
                            isUser = false,
                            text = response.toString(),
                            sourceLabel = "Direct Gemini REST",
                            actionDetail = "Answered via user-configured Gemini API key fallback"
                        )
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

    var expandedDetailId by remember { mutableStateOf<Long?>(null) }

    // Brighter Jarvis identity palette (Royal Blue, Neon Cyan, Emerald Green, Deep Navy contrast)
    val bgBrush = Brush.verticalGradient(
        listOf(Color(0xFF0A244D), Color(0xFF103468), Color(0xFF091E3F))
    )
    val panelColor = Color(0xFF0D2C59).copy(alpha = 0.90f)
    val borderColor = Color(0xFF38BDF8).copy(alpha = 0.48f)

    CompositionLocalProvider(LocalJarvisPalette provides DarkJarvisPalette) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Luminous Jarvis Chat Header Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(panelColor)
                    .border(1.2.dp, borderColor, RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.mirah_logo),
                            contentDescription = "Mirah AI logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .border(2.dp, Color(0xFF22D3EE), CircleShape)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = selectedPersona.displayName,
                                style = JarvisTypography.titleLight.copy(fontSize = 19.sp),
                                color = Color(0xFFF8FAFC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "PERSONAL AI · ${if (busy) "THINKING" else "READY"}",
                                style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 1.0.sp),
                                color = if (busy) Color(0xFFFBBF24) else Color(0xFF22D3EE),
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = "বাংলা · EN",
                        style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                        color = Color(0xFFBAE6FD)
                    )
                }

                // 3D Action Navigation Row (48dp min touch targets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Jarvis3DPill(
                        text = "← Back",
                        style = Jarvis3DStyles.Navigation3D,
                        enabled = !busy,
                        fontSize = 12.sp,
                        accessibilityLabel = "Go back to home screen",
                        onClick = {
                            ttsHolder.value?.stop()
                            speechRecognizer?.cancel()
                            onBack()
                        },
                        modifier = Modifier.weight(0.95f)
                    )
                    Jarvis3DPill(
                        text = "History",
                        style = Jarvis3DStyles.Secondary3D,
                        enabled = !busy && historyReady,
                        fontSize = 12.sp,
                        accessibilityLabel = "Open chat history",
                        onClick = {
                            scope.launch {
                                historyItems = historyStore.listConversations()
                                showHistory = true
                            }
                        },
                        modifier = Modifier.weight(1.0f)
                    )
                    Jarvis3DPill(
                        text = "＋ New",
                        style = Jarvis3DStyles.Primary3D,
                        enabled = !busy && historyReady,
                        fontSize = 12.sp,
                        accessibilityLabel = "Start a new conversation",
                        onClick = {
                            activeJob?.cancel()
                            activeJob = null
                            busy = false
                            ttsHolder.value?.stop()
                            messages.clear()
                            input = ""
                            pendingAttachment = null
                            error = null
                            statusNotice = null
                            lastFailedPrompt = null
                            lastFailedAttachment = null
                            expandedDetailId = null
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF7F1D1D).copy(alpha = 0.85f))
                        .border(1.dp, Color(0xFFFB7185), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        "Firebase বা Gemini API Key কনফিগার করা হয়নি। Settings → API key থেকে কী যোগ করুন।",
                        color = Color(0xFFFFE4E6),
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }

            // Conversational Message List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF123A72), Color(0xFF1A4F94), Color(0xFF0E2B57))
                                    )
                                )
                                .border(1.3.dp, Color(0xFF38BDF8).copy(alpha = 0.58f), RoundedCornerShape(24.dp))
                                .padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                "✦  READY WHEN YOU ARE",
                                style = JarvisTypography.statusMono.copy(fontSize = 11.sp),
                                color = Color(0xFF22D3EE)
                            )
                            Text(
                                "${selectedPersona.displayName} প্রস্তুত আছে",
                                style = JarvisTypography.titleLight.copy(fontSize = 24.sp),
                                color = Color(0xFFF8FAFC)
                            )
                            Text(
                                "বাংলা, English বা Banglish-এ প্রশ্ন করুন। ছবি, স্ক্রিনশট বা PDF যুক্ত করতে পারেন, অথবা ভয়েস বাটনে ট্যাপ করে কথা বলুন।",
                                fontSize = 15.sp,
                                lineHeight = 23.sp,
                                color = Color(0xFFE0F2FE)
                            )
                        }
                    }
                }

                items(messages, key = { it.id }) { item ->
                    val isExpanded = expandedDetailId == item.id
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (item.isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .clip(
                                    RoundedCornerShape(
                                        topStart = 20.dp,
                                        topEnd = 20.dp,
                                        bottomStart = if (item.isUser) 20.dp else 6.dp,
                                        bottomEnd = if (item.isUser) 6.dp else 20.dp
                                    )
                                )
                                .background(
                                    if (item.isUser) {
                                        Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF1D4ED8)))
                                    } else {
                                        Brush.linearGradient(listOf(Color(0xFF0F3263), Color(0xFF0B254A)))
                                    }
                                )
                                .border(
                                    width = 1.2.dp,
                                    color = if (item.isUser) Color(0xFF93C5FD) else Color(0xFF22D3EE).copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(
                                        topStart = 20.dp,
                                        topEnd = 20.dp,
                                        bottomStart = if (item.isUser) 20.dp else 6.dp,
                                        bottomEnd = if (item.isUser) 6.dp else 20.dp
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Clear sender header + optional expandable source badge
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (item.isUser) "YOU" else selectedPersona.displayName,
                                    style = JarvisTypography.statusMono.copy(fontSize = 10.sp, letterSpacing = 1.1.sp),
                                    color = if (item.isUser) Color(0xFFDBEAFE) else Color(0xFF22D3EE)
                                )
                                if (!item.isUser && !item.sourceLabel.isNullOrBlank()) {
                                    Text(
                                        text = "${item.sourceLabel} ${if (isExpanded) "▴" else "▾"}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFBAE6FD),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF1E4A85).copy(alpha = 0.7f))
                                            .clickable {
                                                expandedDetailId = if (isExpanded) null else item.id
                                            }
                                            .semantics {
                                                role = Role.Button
                                                contentDescription = "Toggle response details"
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isExpanded && !item.actionDetail.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF071A36))
                                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = item.actionDetail.orEmpty(),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = Color(0xFFBAE6FD)
                                    )
                                }
                            }

                            item.attachmentLabel?.let { label ->
                                Text(
                                    text = "Attached: $label",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFF7DD3FC)
                                )
                            }

                            if (item.text.isBlank() && busy && !item.isUser) {
                                ThinkingPulseDots()
                            } else if (item.isUser) {
                                Text(
                                    text = item.text,
                                    fontSize = 16.sp,
                                    lineHeight = 24.sp,
                                    color = Color.White
                                )
                            } else {
                                MarkdownMessageContent(item.text)
                            }

                            // Accessible 48dp touch-target message actions
                            if (item.text.isNotBlank()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ChatActionChip(
                                        label = "Copy",
                                        color = if (item.isUser) Color(0xFFDBEAFE) else Color(0xFF22D3EE),
                                        onClick = {
                                            clipboard.setText(AnnotatedString(item.text))
                                            statusNotice = "Copied to clipboard."
                                        }
                                    )
                                    ChatActionChip(
                                        label = "Share",
                                        color = if (item.isUser) Color(0xFFDBEAFE) else Color(0xFFBAE6FD),
                                        onClick = {
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, item.text)
                                            }
                                            runCatching {
                                                context.startActivity(Intent.createChooser(sendIntent, "Share via"))
                                            }.onFailure { error = "No app available to share text." }
                                        }
                                    )
                                    if (!item.isUser) {
                                        ChatActionChip(
                                            label = if (speakingMessageId == item.id) "Stop Voice" else "Listen",
                                            color = if (speakingMessageId == item.id) Color(0xFFFB7185) else Color(0xFF34D399),
                                            onClick = { speakMessage(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Attachment preview chip
            pendingAttachment?.let { att ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(panelColor)
                        .border(1.2.dp, Color(0xFF22D3EE), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${if (att.isImage) "Image" else "Document"}: ${att.displayName}",
                        fontSize = 14.sp,
                        color = Color(0xFFF8FAFC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { pendingAttachment = null },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Remove", color = Color(0xFFFB7185), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            statusNotice?.let {
                Text(it, fontSize = 13.sp, color = Color(0xFF22D3EE), modifier = Modifier.padding(horizontal = 4.dp))
            }

            error?.let { errText ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF7F1D1D).copy(alpha = 0.85f))
                        .border(1.dp, Color(0xFFFB7185), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        errText,
                        color = Color(0xFFFFE4E6),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.weight(1f)
                    )
                    lastFailedPrompt?.let { retryPrompt ->
                        Spacer(Modifier.width(8.dp))
                        Jarvis3DPill(
                            text = "Retry",
                            style = Jarvis3DStyles.Destructive3D,
                            fontSize = 12.sp,
                            onClick = { executeStream(retryPrompt, lastFailedAttachment, appendUserBubble = false) }
                        )
                    }
                }
            }

            if (busy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = Color(0xFF22D3EE)
                    )
                    Text("Generating reply…", fontSize = 13.sp, color = Color(0xFFBAE6FD))
                    Spacer(Modifier.weight(1f))
                    Jarvis3DPill(
                        text = "■ Stop",
                        style = Jarvis3DStyles.Destructive3D,
                        fontSize = 12.sp,
                        onClick = { activeJob?.cancel() }
                    )
                }
            } else if (messages.any { it.isUser }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Jarvis3DPill(
                        text = "↻ Regenerate",
                        style = Jarvis3DStyles.Secondary3D,
                        fontSize = 12.sp,
                        onClick = { regenerateLast() }
                    )
                }
            }

            // Spacious 2-row 3D Composer Dock
            val canSend = (client != null || !prefs.getApiKey().isNullOrBlank()) && !busy && historyReady
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(panelColor)
                    .border(1.2.dp, borderColor, RoundedCornerShape(22.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = canSend,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        lineHeight = 23.sp,
                        color = Color(0xFFF8FAFC)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    placeholder = {
                        Text(
                            "বাংলা বা English লিখুন…",
                            color = Color(0xFFBAE6FD).copy(alpha = 0.72f),
                            fontSize = 15.sp
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFFF8FAFC),
                        unfocusedTextColor = Color(0xFFF8FAFC),
                        focusedContainerColor = Color(0xFF071D3D),
                        unfocusedContainerColor = Color(0xFF071D3D),
                        focusedBorderColor = Color(0xFF22D3EE),
                        unfocusedBorderColor = Color(0xFF2B6CB0),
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
                        style = Jarvis3DStyles.Navigation3D,
                        enabled = canSend,
                        fontSize = 12.sp,
                        accessibilityLabel = "Attach image, PDF, or text file",
                        onClick = {
                            attachmentLauncher.launch(
                                arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf", "text/plain")
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Jarvis3DPill(
                        text = if (listeningVoice) "■ Stop" else "Mic",
                        style = if (listeningVoice) Jarvis3DStyles.Destructive3D else Jarvis3DStyles.Voice3D,
                        enabled = !busy,
                        fontSize = 12.sp,
                        accessibilityLabel = if (listeningVoice) "Stop voice dictation" else "Start voice dictation",
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) startVoiceInput()
                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        modifier = Modifier.weight(0.95f)
                    )
                    Jarvis3DButton(
                        text = "Send ✦",
                        style = Jarvis3DStyles.Primary3D,
                        enabled = canSend && (input.isNotBlank() || pendingAttachment != null),
                        cornerRadius = 999.dp,
                        depth = 3.dp,
                        fontSize = 13.sp,
                        accessibilityLabel = "Send message",
                        onClick = { send() },
                        modifier = Modifier.weight(1.2f)
                    )
                }
            }
        }

        if (showHistory) {
            AlertDialog(
                onDismissRequest = { showHistory = false },
                containerColor = Color(0xFF0E2B57),
                titleContentColor = Color(0xFFF8FAFC),
                textContentColor = Color(0xFFE0F2FE),
                title = { Text("Chat history", fontWeight = FontWeight.Bold) },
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
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF143C75))
                                            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            item.title,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFF8FAFC),
                                            maxLines = 2
                                        )
                                        Text(
                                            "${item.messageCount} messages",
                                            fontSize = 12.sp,
                                            color = Color(0xFFBAE6FD)
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TextButton(
                                                onClick = {
                                                    showHistory = false
                                                    restoreConversation(item.id)
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) { Text("Open", color = Color(0xFF22D3EE)) }
                                            TextButton(
                                                onClick = {
                                                    renameTarget = item
                                                    renameDraft = item.title
                                                    showHistory = false
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) { Text("Rename", color = Color(0xFFBAE6FD)) }
                                            TextButton(
                                                onClick = {
                                                    pendingDeleteId = item.id
                                                    showHistory = false
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) { Text("Delete", color = Color(0xFFFB7185)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHistory = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Close", color = Color(0xFF22D3EE))
                    }
                }
            )
        }

        renameTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { renameTarget = null },
                containerColor = Color(0xFF0E2B57),
                titleContentColor = Color(0xFFF8FAFC),
                textContentColor = Color(0xFFE0F2FE),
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
                    TextButton(
                        onClick = {
                            scope.launch {
                                historyStore.renameConversation(target.id, renameDraft)
                                historyItems = historyStore.listConversations()
                                renameTarget = null
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Save", color = Color(0xFF22D3EE)) }
                },
                dismissButton = {
                    TextButton(onClick = { renameTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Cancel", color = Color(0xFFBAE6FD))
                    }
                }
            )
        }

        pendingDeleteId?.let { deleteId ->
            AlertDialog(
                onDismissRequest = { pendingDeleteId = null },
                containerColor = Color(0xFF0E2B57),
                titleContentColor = Color(0xFFF8FAFC),
                textContentColor = Color(0xFFE0F2FE),
                title = { Text("Delete conversation?") },
                text = { Text("This permanently removes the selected conversation from this device.") },
                confirmButton = {
                    TextButton(
                        onClick = {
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
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text("Delete", color = Color(0xFFFB7185)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteId = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Cancel", color = Color(0xFFBAE6FD))
                    }
                }
            )
        }
    }
}

@Composable
private fun ChatActionChip(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ThinkingPulseDots() {
    val transition = rememberInfiniteTransition(label = "chatThinkingDots")
    val a1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "dot1"
    )
    val a2 by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "dot2"
    )
    val a3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(680), RepeatMode.Reverse),
        label = "dot3"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 6.dp)
    ) {
        listOf(a1, a2, a3).forEach { alpha ->
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF22D3EE).copy(alpha = alpha))
            )
        }
        Text(
            text = "Thinking…",
            fontSize = 14.sp,
            color = Color(0xFFBAE6FD)
        )
    }
}

@Composable
private fun MarkdownMessageContent(rawText: String) {
    val palette = LocalJarvisPalette.current
    val blocks = remember(rawText) { MarkdownBlockParser.parse(rawText) }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> Text(
                    text = block.text,
                    fontSize = if (block.level == 1) 18.sp else 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF8FAFC)
                )
                is MarkdownBlock.BulletItem -> Text(
                    text = "• ${block.text}",
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = Color(0xFFF8FAFC)
                )
                is MarkdownBlock.Paragraph -> Text(
                    text = block.text,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = Color(0xFFF8FAFC)
                )
                is MarkdownBlock.CodeBlock -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF06162E))
                        .border(1.dp, palette.cyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (block.language.isNotBlank()) {
                        Text(
                            text = block.language,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.cyan
                        )
                    }
                    Text(
                        text = block.code,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = Color(0xFFE0F2FE),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}
