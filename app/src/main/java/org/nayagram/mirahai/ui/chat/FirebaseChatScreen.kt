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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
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
import kotlinx.coroutines.withTimeout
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import org.nayagram.mirahai.firebase.FirebaseGeminiClient
import org.nayagram.mirahai.ui.components.MirahGlassBackground
import org.nayagram.mirahai.data.BrandTypography
import org.nayagram.mirahai.ui.components.MirahBrandTitle
import org.nayagram.mirahai.ui.components.MirahGlassCard
import org.nayagram.mirahai.ui.components.MirahIconCircleButton
import org.nayagram.mirahai.ui.components.MirahPrimaryButton
import org.nayagram.mirahai.ui.components.MirahSecondaryButton
import org.nayagram.mirahai.ui.theme.JarvisRadii
import org.nayagram.mirahai.ui.theme.JarvisTypography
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
            runCatching { org.nayagram.mirahai.service.JarvisController.getInstance(context).voiceSessionManager.clearToIdle() }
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
        runCatching {
            val ctrl = org.nayagram.mirahai.service.JarvisController.getInstance(context)
            ctrl.stopSpeaking()
            ctrl.voiceSessionManager.beginOutput(
                engine = org.nayagram.mirahai.voice.VoiceSessionManager.OutputEngine.ANDROID_TTS,
                persona = prefs.getPersona(),
                textPreview = item.text.take(120)
            )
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
            if (appendUserBubble && messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.lastIndex)
            }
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
                        withTimeout(25_000L) {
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
                            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                            if (messages.isNotEmpty() && lastVisible >= messages.lastIndex - 2) {
                                listState.scrollToItem(messages.lastIndex)
                            }
                            }
                        }
                    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                        firebaseError = java.util.concurrent.TimeoutException("AI response timed out after 25s.")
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
                        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                        if (messages.isNotEmpty() && lastVisible >= messages.lastIndex - 2) {
                            listState.animateScrollToItem(messages.lastIndex)
                        }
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

    val isBangla = preferredLanguage == "bn"
    val canSend = (client != null || !prefs.getApiKey().isNullOrBlank()) && !busy && historyReady
    val userBubbleShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp)
    val aiBubbleShape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 22.dp)
    val outerShadow = if (palette.isDark) Color.Black.copy(alpha = 0.25f) else palette.accent.copy(alpha = 0.08f)

    MirahGlassBackground(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Luxury Frosted Glass Chat Header
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 12.dp,
                elevation = 8.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MirahIconCircleButton(
                            label = "←",
                            size = 44.dp,
                            tint = palette.primary,
                            onClick = {
                                ttsHolder.value?.stop()
                                speechRecognizer?.cancel()
                                onBack()
                            }
                        )
                        Image(
                            painter = painterResource(id = R.drawable.mirah_logo),
                            contentDescription = "Mirah AI avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .border(2.dp, Brush.linearGradient(listOf(palette.accent, palette.cyan)), CircleShape)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            MirahBrandTitle(
                                rawName = selectedPersona.displayName,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (busy) palette.lavender else palette.emerald)
                                )
                                Text(
                                    text = if (busy) {
                                        if (isBangla) "উত্তর লিখছে…" else "Thinking…"
                                    } else {
                                        if (isBangla) "সাহায্যের জন্য প্রস্তুত" else "Ready to chat"
                                    },
                                    style = JarvisTypography.caption,
                                    color = palette.secondary,
                                    maxLines = 1
                                )
                            }
                        }
                        // Language pill toggle (বাংলা | EN | Auto)
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(JarvisRadii.pill))
                                .background(
                                    if (palette.isDark) palette.surfaceElevated else Color(0xFFE6EFFB)
                                )
                                .border(1.dp, palette.divider, RoundedCornerShape(JarvisRadii.pill))
                                .clickable(role = Role.Button) {
                                    val next = when (preferredLanguage) {
                                        "bn" -> "en"
                                        "en" -> "auto"
                                        else -> "bn"
                                    }
                                    prefs.setLanguage(next)
                                    statusNotice = when (next) {
                                        "bn" -> "ভাষা: বাংলা"
                                        "en" -> "Language: English"
                                        else -> "Language: Auto (বাংলা / EN)"
                                    }
                                }
                                .padding(horizontal = 11.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (preferredLanguage) {
                                    "bn" -> "বাংলা"
                                    "en" -> "EN"
                                    else -> "বাং/EN"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent
                            )
                        }
                    }

                    // Clean History + New Chat Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MirahSecondaryButton(
                            text = if (isBangla) "চ্যাট ইতিহাস" else "History",
                            modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                            onClick = {
                                if (!busy && historyReady) {
                                    scope.launch {
                                        historyItems = historyStore.listConversations()
                                        showHistory = true
                                    }
                                }
                            }
                        )
                        MirahPrimaryButton(
                            text = if (isBangla) "＋ নতুন চ্যাট" else "＋ New Chat",
                            modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                            enabled = !busy && historyReady,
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
                            }
                        )
                    }
                }
            }

            if (client == null && prefs.getApiKey().isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 88.dp)
                        .clip(RoundedCornerShape(JarvisRadii.md))
                        .background(palette.errorSurface)
                        .border(1.dp, palette.error.copy(alpha = 0.55f), RoundedCornerShape(JarvisRadii.md))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isBangla) {
                            "Firebase বা Gemini API Key কনফিগার করা হয়নি। Settings → API Vault থেকে কী যোগ করুন।"
                        } else {
                            "Firebase or Gemini API Key is not configured. Add a key in Settings → API Vault."
                        },
                        color = palette.error,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Conversational Message List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        MirahGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(JarvisRadii.xl),
                            contentPadding = 22.dp,
                            elevation = 10.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .shadow(
                                            elevation = 10.dp,
                                            shape = CircleShape,
                                            ambientColor = palette.cyan.copy(alpha = 0.35f),
                                            spotColor = palette.accent.copy(alpha = 0.35f)
                                        )
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(palette.accent, palette.cyan)))
                                        .padding(3.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.mirah_logo),
                                        contentDescription = "Mirah AI",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                                    )
                                }
                                Text(
                                    text = if (isBangla) {
                                        "${BrandTypography.formatDisplayName(selectedPersona.displayName)} আপনার জন্য প্রস্তুত"
                                    } else {
                                        "Hi, I'm ${BrandTypography.formatDisplayName(selectedPersona.displayName)}"
                                    },
                                    style = JarvisTypography.titleLight.copy(fontSize = 22.sp),
                                    color = palette.primary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (isBangla) {
                                        "বাংলা, English বা Banglish-এ প্রশ্ন করুন। ছবি বা PDF যুক্ত করুন, অথবা মাইক্রোফোনে কথা বলুন।"
                                    } else {
                                        "Ask anything in English, বাংলা, or Banglish. Attach images or PDFs, or tap the mic to speak."
                                    },
                                    style = JarvisTypography.bodyMuted,
                                    color = palette.secondary,
                                    textAlign = TextAlign.Center
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val suggestions = if (isBangla) {
                                        listOf("আজকের কাজের প্ল্যান দাও", "একটি সুন্দর ইমেইল লিখে দাও", "ছবি বিশ্লেষণ করতে সাহায্য করো")
                                    } else {
                                        listOf("Plan my day clearly", "Draft a polite email", "Explain a photo or PDF")
                                    }
                                    suggestions.forEach { suggestion ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(JarvisRadii.pill))
                                                .background(if (palette.isDark) palette.surfaceElevated else Color.White.copy(alpha = 0.92f))
                                                .border(1.dp, palette.accent.copy(alpha = 0.30f), RoundedCornerShape(JarvisRadii.pill))
                                                .clickable(enabled = canSend) { input = suggestion }
                                                .padding(horizontal = 14.dp, vertical = 9.dp)
                                        ) {
                                            Text(
                                                text = suggestion,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = palette.accent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                itemsIndexed(messages, key = { _, item -> item.id }) { index, item ->
                    val isExpanded = expandedDetailId == item.id
                    val prevSameSender = index > 0 && messages[index - 1].isUser == item.isUser
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (item.isUser) Arrangement.End else Arrangement.Start,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        if (!item.isUser) {
                            if (!prevSameSender) {
                                Image(
                                    painter = painterResource(id = R.drawable.mirah_logo),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .border(1.2.dp, palette.cyan.copy(alpha = 0.65f), CircleShape)
                                )
                            } else {
                                Spacer(modifier = Modifier.size(30.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth(if (item.isUser) 0.84f else 0.88f)
                                .shadow(
                                    elevation = if (item.isUser) 6.dp else 5.dp,
                                    shape = if (item.isUser) userBubbleShape else aiBubbleShape,
                                    ambientColor = if (item.isUser) palette.accent.copy(alpha = 0.28f) else outerShadow,
                                    spotColor = if (item.isUser) palette.accent.copy(alpha = 0.28f) else outerShadow
                                )
                                .clip(if (item.isUser) userBubbleShape else aiBubbleShape)
                                .background(
                                    if (item.isUser) {
                                        Brush.linearGradient(listOf(palette.accent, palette.cyan))
                                    } else {
                                        Brush.linearGradient(
                                            listOf(
                                                palette.glassSurface,
                                                if (palette.isDark) palette.surfaceElevated.copy(alpha = 0.86f) else Color.White.copy(alpha = 0.94f)
                                            )
                                        )
                                    }
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (item.isUser) Color.White.copy(alpha = 0.35f) else palette.glassBorder,
                                    shape = if (item.isUser) userBubbleShape else aiBubbleShape
                                )
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!prevSameSender || (!item.isUser && !item.sourceLabel.isNullOrBlank())) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (item.isUser) (if (isBangla) "আপনি" else "You") else BrandTypography.formatDisplayName(selectedPersona.displayName),
                                        style = JarvisTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (item.isUser) Color.White.copy(alpha = 0.88f) else palette.accent
                                    )
                                    if (!item.isUser && !item.sourceLabel.isNullOrBlank()) {
                                        Text(
                                            text = "${item.sourceLabel} ${if (isExpanded) "▴" else "▾"}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = palette.secondary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(JarvisRadii.pill))
                                                .background(if (palette.isDark) palette.backgroundMid else palette.surfaceElevated)
                                                .clickable {
                                                    expandedDetailId = if (isExpanded) null else item.id
                                                }
                                                .semantics {
                                                    role = Role.Button
                                                    contentDescription = "Toggle response details"
                                                }
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            AnimatedVisibility(visible = isExpanded && !item.actionDetail.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (palette.isDark) palette.background else palette.surfaceElevated)
                                        .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = item.actionDetail.orEmpty(),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = palette.secondary
                                    )
                                }
                            }

                            item.attachmentLabel?.let { label ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (item.isUser) Color.White.copy(alpha = 0.20f) else palette.surfaceElevated)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "📎 $label",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (item.isUser) Color.White else palette.accent
                                    )
                                }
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

                            if (item.text.isNotBlank()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    ChatActionChip(
                                        label = if (isBangla) "কপি" else "Copy",
                                        color = if (item.isUser) Color.White.copy(alpha = 0.92f) else palette.accent,
                                        onClick = {
                                            clipboard.setText(AnnotatedString(item.text))
                                            statusNotice = if (isBangla) "কপি হয়েছে।" else "Copied to clipboard."
                                        }
                                    )
                                    if (!item.isUser) {
                                        ChatActionChip(
                                            label = if (isBangla) "শেয়ার" else "Share",
                                            color = palette.secondary,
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
                                        ChatActionChip(
                                            label = if (speakingMessageId == item.id) {
                                                if (isBangla) "থামান" else "Stop"
                                            } else {
                                                if (isBangla) "শুনুন" else "Listen"
                                            },
                                            color = if (speakingMessageId == item.id) palette.error else palette.emerald,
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
                        .background(palette.glassSurface)
                        .border(1.2.dp, palette.cyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${if (att.isImage) "🖼" else "📄"} ${att.displayName}",
                        fontSize = 14.sp,
                        color = palette.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { pendingAttachment = null },
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text(if (isBangla) "বাদ দিন" else "Remove", color = palette.error, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            statusNotice?.let {
                Text(
                    text = it,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.emerald,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }

            // Compact, height-capped dismissible error banner (prevents crushing the chat list!)
            error?.let { errText ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 112.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.errorSurface)
                        .border(1.dp, palette.error.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = errText,
                        color = palette.error,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    lastFailedPrompt?.let { retryPrompt ->
                        Box(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.error)
                                .clickable(role = Role.Button) {
                                    executeStream(retryPrompt, lastFailedAttachment, appendUserBubble = false)
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isBangla) "আবার" else "Retry",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { error = null }
                            .semantics { contentDescription = "Dismiss error" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = palette.error, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (busy) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.2.dp,
                        color = palette.accent
                    )
                    Text(
                        text = if (isBangla) "উত্তর তৈরি হচ্ছে…" else "Generating reply…",
                        fontSize = 13.sp,
                        color = palette.secondary
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(palette.errorSurface)
                            .border(1.dp, palette.error.copy(alpha = 0.5f), RoundedCornerShape(JarvisRadii.pill))
                            .clickable(role = Role.Button) { activeJob?.cancel() }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isBangla) "■ থামান" else "■ Stop",
                            color = palette.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else if (messages.any { it.isUser }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(JarvisRadii.pill))
                            .background(palette.glassSurface)
                            .border(1.dp, palette.divider, RoundedCornerShape(JarvisRadii.pill))
                            .clickable(role = Role.Button) { regenerateLast() }
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isBangla) "↻ আবার লিখুন" else "↻ Regenerate",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accent
                        )
                    }
                }
            }

            // Luxury Keyboard-Safe Floating Glass Composer
            MirahGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(JarvisRadii.xl),
                contentPadding = 10.dp,
                elevation = 10.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    MirahIconCircleButton(
                        label = "＋",
                        size = 44.dp,
                        tint = if (canSend) palette.accent else palette.muted,
                        onClick = {
                            if (canSend) {
                                attachmentLauncher.launch(
                                    arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf", "text/plain")
                                )
                            }
                        }
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        enabled = canSend,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            color = palette.primary
                        ),
                        shape = RoundedCornerShape(18.dp),
                        placeholder = {
                            Text(
                                text = if (isBangla) "বাংলা বা English লিখুন…" else "Ask Mirah AI anything…",
                                color = palette.muted,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.primary,
                            unfocusedTextColor = palette.primary,
                            disabledTextColor = palette.muted,
                            focusedContainerColor = if (palette.isDark) palette.background else Color(0xFFF3F8FF),
                            unfocusedContainerColor = if (palette.isDark) palette.background else Color(0xFFF3F8FF),
                            disabledContainerColor = if (palette.isDark) palette.background.copy(alpha = 0.6f) else Color(0xFFEEF4FC),
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.divider,
                            cursorColor = palette.accent
                        ),
                        maxLines = 4
                    )
                    val micActive = listeningVoice
                    MirahIconCircleButton(
                        label = if (micActive) "■" else "🎙",
                        size = 44.dp,
                        tint = if (micActive) palette.error else palette.emerald,
                        accentBorder = if (micActive) palette.error else palette.emerald.copy(alpha = 0.45f),
                        onClick = {
                            if (!busy) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) startVoiceInput()
                                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    )
                    val readyToSend = canSend && (input.isNotBlank() || pendingAttachment != null)
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .shadow(
                                elevation = if (readyToSend || busy) 8.dp else 0.dp,
                                shape = CircleShape,
                                ambientColor = palette.accent.copy(alpha = 0.35f),
                                spotColor = palette.accent.copy(alpha = 0.35f)
                            )
                            .clip(CircleShape)
                            .background(
                                when {
                                    busy -> Brush.linearGradient(listOf(palette.error, Color(0xFFF43F5E)))
                                    readyToSend -> Brush.linearGradient(listOf(palette.accent, palette.cyan))
                                    else -> Brush.linearGradient(listOf(palette.divider, palette.divider))
                                }
                            )
                            .clickable(enabled = readyToSend || busy, role = Role.Button) {
                                if (busy) activeJob?.cancel() else send()
                            }
                            .semantics {
                                contentDescription = if (busy) "Stop response" else "Send message"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (busy) "■" else "↑",
                            color = if (readyToSend || busy) Color.White else palette.muted,
                            fontSize = if (busy) 15.sp else 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (showHistory) {
            AlertDialog(
                onDismissRequest = { showHistory = false },
                containerColor = palette.surface,
                titleContentColor = palette.primary,
                textContentColor = palette.secondary,
                title = { Text(if (isBangla) "চ্যাট ইতিহাস" else "Chat history", fontWeight = FontWeight.Bold) },
                text = {
                    Column(modifier = Modifier.heightIn(max = 420.dp)) {
                        if (historyItems.isEmpty()) {
                            Text(if (isBangla) "এখনো কোনো সংরক্ষিত কথোপকথন নেই।" else "No saved conversations yet.")
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(historyItems, key = { it.id }) { item ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(palette.surfaceElevated)
                                            .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.primary,
                                            maxLines = 2
                                        )
                                        Text(
                                            text = "${item.messageCount} messages",
                                            fontSize = 12.sp,
                                            color = palette.secondary
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TextButton(
                                                onClick = {
                                                    showHistory = false
                                                    restoreConversation(item.id)
                                                },
                                                modifier = Modifier.heightIn(min = 44.dp)
                                            ) { Text("Open", color = palette.accent, fontWeight = FontWeight.SemiBold) }
                                            TextButton(
                                                onClick = {
                                                    renameTarget = item
                                                    renameDraft = item.title
                                                    showHistory = false
                                                },
                                                modifier = Modifier.heightIn(min = 44.dp)
                                            ) { Text("Rename", color = palette.secondary) }
                                            TextButton(
                                                onClick = {
                                                    pendingDeleteId = item.id
                                                    showHistory = false
                                                },
                                                modifier = Modifier.heightIn(min = 44.dp)
                                            ) { Text("Delete", color = palette.error) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showHistory = false }, modifier = Modifier.heightIn(min = 44.dp)) {
                        Text("Close", color = palette.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }

        renameTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { renameTarget = null },
                containerColor = palette.surface,
                titleContentColor = palette.primary,
                textContentColor = palette.secondary,
                title = { Text("Rename conversation", fontWeight = FontWeight.Bold) },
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
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) { Text("Save", color = palette.accent, fontWeight = FontWeight.SemiBold) }
                },
                dismissButton = {
                    TextButton(onClick = { renameTarget = null }, modifier = Modifier.heightIn(min = 44.dp)) {
                        Text("Cancel", color = palette.secondary)
                    }
                }
            )
        }

        pendingDeleteId?.let { deleteId ->
            AlertDialog(
                onDismissRequest = { pendingDeleteId = null },
                containerColor = palette.surface,
                titleContentColor = palette.primary,
                textContentColor = palette.secondary,
                title = { Text("Delete conversation?", fontWeight = FontWeight.Bold) },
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
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) { Text("Delete", color = palette.error, fontWeight = FontWeight.SemiBold) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteId = null }, modifier = Modifier.heightIn(min = 44.dp)) {
                        Text("Cancel", color = palette.secondary)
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
        modifier = Modifier.heightIn(min = 28.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ThinkingPulseDots() {
    val palette = LocalJarvisPalette.current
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
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        listOf(a1, a2, a3).forEach { alpha ->
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = alpha))
            )
        }
        Text(
            text = "Thinking…",
            fontSize = 14.sp,
            color = palette.secondary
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
                    color = palette.primary
                )
                is MarkdownBlock.BulletItem -> Text(
                    text = "• ${block.text}",
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = palette.primary
                )
                is MarkdownBlock.Paragraph -> Text(
                    text = block.text,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    color = palette.primary
                )
                is MarkdownBlock.CodeBlock -> {
                    val codeClipboard = LocalClipboardManager.current
                    var codeCopied by remember(block.code) { mutableStateOf(false) }
                    LaunchedEffect(codeCopied) {
                        if (codeCopied) {
                            kotlinx.coroutines.delay(1_800L)
                            codeCopied = false
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (palette.isDark) Color(0xFF07162E) else Color(0xFF0F1E36))
                            .border(1.dp, palette.cyan.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = block.language.ifBlank { "code" },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.cyan
                            )
                            Text(
                                text = if (codeCopied) "Copied ✓" else "Copy",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (codeCopied) palette.emerald else Color(0xFFBAE6FD),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        codeClipboard.setText(AnnotatedString(block.code))
                                        codeCopied = true
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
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
}
