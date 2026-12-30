package org.nayagram.mirahai.tools

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import java.net.URLEncoder
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import org.nayagram.mirahai.agent.TaskExecutionStatus
import org.nayagram.mirahai.agent.VerifiedActionResult
import org.nayagram.mirahai.intelligence.ScreenIntelligenceEngine
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Direct system/app tools that bypass UI tapping whenever possible.
 *
 * Returns structured [TaskExecutionStatus] outcomes backed by read-back checks
 * where Android exposes them, and honestly reports [TaskExecutionStatus.VERIFICATION_REQUIRED]
 * for fire-and-forget system intents without completion callbacks.
 */
class DirectTools(
    private val context: Context,
    private val foregroundPackageProvider: (() -> String?)? = null,
) {

    private val deduplicator = DirectActionDeduplicator()

    fun resetTaskState() {
        deduplicator.reset()
    }

    fun openApp(appName: String): JsonObject {
        val query = appName.trim()
        if (query.isEmpty()) return fail("open_app", "invalid_arg", "app_name is required.")
        if (BlockedApps.isBlockedAppOrPackage(null, query)) {
            return fail("open_app", "blocked_app", "Opening banking, payment, wallet, or password apps is blocked.")
        }

        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val candidates = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)

        val queryLower = query.lowercase()
        val isTelegramAlias = queryLower.contains("telegram") || query.contains("টেলিগ্রাম")
        val matched = candidates.firstOrNull { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            label.equals(query, ignoreCase = true)
        } ?: candidates.firstOrNull { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            label.contains(query, ignoreCase = true)
        } ?: if (isTelegramAlias) {
            candidates.firstOrNull { ri ->
                val pkg = ri.activityInfo.packageName.orEmpty()
                val label = ri.loadLabel(pm)?.toString().orEmpty()
                ScreenIntelligenceEngine.isTelegramFamilyApp(pkg, label)
            }
        } else {
            null
        } ?: return fail("open_app", "app_not_found", "No launcher app matching '$query'.")

        val pkg = matched.activityInfo.packageName
        val appLabel = matched.loadLabel(pm)?.toString().orEmpty().ifBlank { pkg }
        if (BlockedApps.isBlockedAppOrPackage(pkg, appLabel)) {
            return fail("open_app", "blocked_app", "Sensitive financial or credential app is blocked.")
        }

        val launch = pm.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return fail("open_app", "launch_failed", "App '$query' has no launch intent.")

        val priorPkg = foregroundPackageProvider?.invoke()
        return runCatching {
            context.startActivity(launch)
            val observedPkg = awaitForegroundPackage(pkg, priorPkg)
            ResultVerifier.verifyAppLaunch(
                appLabel = appLabel,
                targetPackage = pkg,
                observedPackage = observedPkg,
                priorPackage = priorPkg,
            ).toToolJson()
        }.getOrElse {
            fail("open_app", "launch_failed", it.message ?: "Failed to launch app.")
        }
    }

    fun openUrl(url: String): JsonObject {
        val normalized = WebUrlValidator.normalize(url)
            ?: return fail(
                "open_url",
                "invalid_url",
                "Only valid HTTP or HTTPS web addresses are allowed."
            )
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val priorPkg = foregroundPackageProvider?.invoke()
        return runCatching {
            context.startActivity(intent)
            val observedPkg = awaitPackageChange(priorPkg)
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "open_url",
                actionDispatched = true,
                verified = false,
                stateChanged = if (priorPkg != null && observedPkg != null) priorPkg != observedPkg else null,
                verificationNote = "URL intent dispatched; inspect the foreground browser to verify the page loaded.",
                extras = buildMap {
                    put("url", normalized)
                    if (!observedPkg.isNullOrBlank()) put("observed_package", observedPkg)
                },
            ).toToolJson()
        }.getOrElse {
            fail("open_url", "open_url_failed", it.message ?: "Could not open URL.")
        }
    }

    fun playMedia(query: String, mediaType: String = "any"): JsonObject {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return fail("play_media", "invalid_arg", "Provide a video or music search query.")
        }
        val mode = mediaType.trim().lowercase().ifBlank { "any" }
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val wasActive = audioManager.isMusicActive
        val priorPkg = foregroundPackageProvider?.invoke()

        val candidates: List<Pair<String, Intent>> = when (mode) {
            "video" -> listOf(
                "youtube_search" to Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                ).apply {
                    setPackage("com.google.android.youtube")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                "media_play_search" to Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                    putExtra(android.app.SearchManager.QUERY, cleanQuery)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                "web_video_search" to Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            else -> listOf(
                "media_play_search" to Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                    putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                    putExtra(android.app.SearchManager.QUERY, cleanQuery)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                "youtube_search" to Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=$encoded")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }

        val pm = context.packageManager
        val chosen = candidates.firstOrNull { (_, intent) ->
            intent.resolveActivity(pm) != null
        } ?: return fail("play_media", "no_media_app", "No compatible media or video player app was found.")

        val (strategy, intent) = chosen
        return runCatching {
            context.startActivity(intent)
            val observedPkg = awaitPackageChange(priorPkg)
            // If a media player came forward for audio playback without starting audio,
            // issue a single standard play key event as a best-effort nudge.
            if (mode != "video" && !audioManager.isMusicActive) {
                val eventTime = SystemClock.uptimeMillis()
                audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
                audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
            }
            val activeAfter = awaitMediaState(audioManager, wasActive, "play")
            val playbackConfirmed = activeAfter && (mode != "video" || !wasActive || observedPkg != priorPkg)
            VerifiedActionResult(
                status = if (playbackConfirmed) TaskExecutionStatus.SUCCESS else TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "play_media",
                actionDispatched = true,
                verified = playbackConfirmed,
                stateChanged = if (priorPkg != null && observedPkg != null) priorPkg != observedPkg else activeAfter != wasActive,
                verificationNote = if (playbackConfirmed) {
                    "Media playback appears active for '$cleanQuery' via $strategy."
                } else {
                    "Opened $mode destination for '$cleanQuery' ($strategy), but Android could not confirm active playback. Tap a result if playback has not started."
                },
                retryAllowed = false,
                extras = buildMap {
                    put("strategy", strategy)
                    put("media_type", mode)
                    put("playback_confirmed", playbackConfirmed.toString())
                    if (!observedPkg.isNullOrBlank()) put("observed_package", observedPkg)
                }
            ).toToolJson()
        }.getOrElse {
            fail("play_media", "play_media_failed", it.message ?: "Could not open media player.")
        }
    }

    fun openSettings(section: String): JsonObject {
        val key = section.trim().lowercase().ifBlank { "main" }
        val action = when (key) {
            "wifi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "network" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS
            "sound" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_VOLUME else Settings.ACTION_SOUND_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "language" -> Settings.ACTION_LOCALE_SETTINGS
            "date" -> Settings.ACTION_DATE_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "main" -> Settings.ACTION_SETTINGS
            else -> return fail("open_settings", "invalid_section", "Unsupported settings section: '$section'.")
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val fallbackIntent = Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val finalIntent = if (intent.resolveActivity(context.packageManager) != null) intent else fallbackIntent
        val priorPkg = foregroundPackageProvider?.invoke()
        return runCatching {
            context.startActivity(finalIntent)
            val observedPkg = awaitPackageChange(priorPkg)
            val verified = !observedPkg.isNullOrBlank() && (observedPkg.contains("settings", ignoreCase = true) || (priorPkg != null && observedPkg != priorPkg))
            VerifiedActionResult(
                status = if (verified) TaskExecutionStatus.SUCCESS else TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "open_settings",
                actionDispatched = true,
                verified = verified,
                stateChanged = if (priorPkg != null && observedPkg != null) priorPkg != observedPkg else null,
                verificationNote = if (verified) {
                    "Opened Android '$key' settings."
                } else {
                    "Dispatched Android '$key' settings intent; check screen to confirm."
                },
                retryAllowed = false,
                extras = buildMap {
                    put("section", key)
                    if (!observedPkg.isNullOrBlank()) put("observed_package", observedPkg)
                }
            ).toToolJson()
        }.getOrElse {
            fail("open_settings", "settings_failed", it.message ?: "Could not open settings.")
        }
    }

    fun prepareMessage(
        recipient: String,
        body: String,
        channel: String,
        userConfirmed: Boolean,
        allowHandsFreeDraft: Boolean = false
    ): JsonObject {
        val query = recipient.trim()
        val cleanBody = body.trim()
        val targetChannel = channel.trim().lowercase().ifBlank { "sms" }
        if (query.isEmpty()) return fail("prepare_message", "invalid_arg", "Recipient name or number is required.")
        if (cleanBody.isEmpty()) return fail("prepare_message", "invalid_arg", "Message body is required.")
        if (targetChannel !in setOf("sms", "whatsapp")) {
            return fail("prepare_message", "invalid_channel", "Channel must be 'sms' or 'whatsapp'.")
        }
        // Draft-only composer launch never sends silently; allow hands-free Smart Mode or explicit confirmation.
        if (!userConfirmed && !allowHandsFreeDraft) {
            return fail(
                "prepare_message",
                "confirmation_unavailable",
                "Preparing a message draft requires explicit confirmation in the in-app dialog."
            )
        }
        val isPhoneNumber = DirectActionDeduplicator.isLikelyPhoneNumber(query)
        if (!isPhoneNumber) {
            val granted = runBlocking {
                PermissionProxyActivity.ensurePermissions(context, arrayOf(Manifest.permission.READ_CONTACTS))
            }
            if (!granted) {
                return fail("prepare_message", "permission_denied", PermissionDiagnostics.formatHint(Manifest.permission.READ_CONTACTS, "prepare_message"))
            }
        }
        val resolvedNumber = if (isPhoneNumber) {
            query.filter { it.isDigit() || it == '+' }
        } else {
            val matches = resolveContactMatches(query)
            when {
                matches.size > 1 -> {
                    val names = matches.values.distinct().take(5).joinToString(", ")
                    return fail("prepare_message", "ambiguous_contact", "Multiple contacts match '$query' ($names). Ask the user which one.")
                }
                matches.size == 1 -> matches.keys.first()
                else -> return fail("prepare_message", "contact_not_found", "No contact found matching '$query'.")
            }
        }

        if (deduplicator.hasPreparedMessage(targetChannel, resolvedNumber, cleanBody)) {
            return fail(
                "prepare_message",
                "duplicate_blocked",
                "This exact $targetChannel draft for '$query' was already prepared in the current task."
            )
        }

        val encodedText = URLEncoder.encode(cleanBody, "UTF-8")
        val intent = if (targetChannel == "whatsapp") {
            val digitsOnly = resolvedNumber.filter(Char::isDigit)
            if (!DirectActionDeduplicator.isValidWhatsAppPhone(digitsOnly)) {
                return fail(
                    "prepare_message",
                    "invalid_recipient",
                    "A valid phone number with country/area digits is required to open a WhatsApp draft."
                )
            }
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://api.whatsapp.com/send?phone=$digitsOnly&text=$encodedText")
            ).apply {
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$resolvedNumber")).apply {
                putExtra("sms_body", cleanBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        if (intent.resolveActivity(context.packageManager) == null) {
            return fail(
                "prepare_message",
                "app_unavailable",
                if (targetChannel == "whatsapp") "WhatsApp is not installed or unavailable on this device." else "No SMS app available to compose this message."
            )
        }

        return runCatching {
            context.startActivity(intent)
            deduplicator.markPreparedMessage(targetChannel, resolvedNumber, cleanBody)
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "prepare_message",
                actionDispatched = true,
                verified = false,
                verificationNote = "The message remains a draft ready to send in $targetChannel for '$query'. Review and tap Send — Mirah AI does not silently send messages.",
                retryAllowed = false,
                extras = mapOf("channel" to targetChannel, "draft_prepared" to "true")
            ).toToolJson()
        }.getOrElse {
            fail("prepare_message", "message_draft_failed", it.message ?: "Could not open message composer.")
        }
    }

    fun mediaControl(action: String): JsonObject {
        val normalized = action.lowercase().trim()
        val keyCode = when (normalized) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play_pause", "toggle" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> return fail("media_control", "invalid_action", "Unknown media action: $action")
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val wasActive = audioManager.isMusicActive
        val eventTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))

        val isActiveAfter = if (normalized in setOf("play", "pause", "stop", "play_pause", "toggle")) {
            awaitMediaState(audioManager, wasActive, normalized)
        } else {
            audioManager.isMusicActive
        }
        return ResultVerifier.verifyMediaControl(normalized, wasActive, isActiveAfter).toToolJson()
    }

    fun setVolume(percent: Int?, direction: String?): JsonObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val beforeLevel = am.getStreamVolume(stream)
        var requestedTarget: Int? = null

        when {
            percent != null -> {
                val clamped = percent.coerceIn(0, 100)
                val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
                requestedTarget = target
                am.setStreamVolume(stream, target, 0)
            }
            direction.equals("up", ignoreCase = true) -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, 0)
            }
            direction.equals("down", ignoreCase = true) -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, 0)
            }
            direction.equals("mute", ignoreCase = true) -> {
                requestedTarget = 0
                am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
            }
            direction.equals("unmute", ignoreCase = true) -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
            }
            else -> return fail("set_volume", "invalid_arg", "Provide percent or direction (up/down/mute/unmute).")
        }
        val actualLevel = am.getStreamVolume(stream)
        val actualPct = ((actualLevel.toFloat() / max) * 100).toInt()
        return ResultVerifier.verifyVolume(
            beforeLevel = beforeLevel,
            requestedTarget = requestedTarget,
            actualLevel = actualLevel,
            actualPercent = actualPct,
        ).toToolJson()
    }

    fun setFlashlight(on: Boolean): JsonObject {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return runCatching {
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return fail("set_flashlight", "no_flash", "No flashlight hardware available.")

            val observed = awaitTorchToggle(cm, cameraId, on)
            ResultVerifier.verifyFlashlight(targetOn = on, observedOn = observed).toToolJson()
        }.getOrElse {
            fail("set_flashlight", "flashlight_failed", it.message ?: "Could not toggle flashlight.")
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String?): JsonObject {
        if (hour !in 0..23 || minute !in 0..59) {
            return fail("set_alarm", "invalid_time", "Hour must be 0..23 and minute 0..59.")
        }
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            if (!label.isNullOrBlank()) {
                putExtra(AlarmClock.EXTRA_MESSAGE, label.trim())
            }
        }
        return runCatching {
            context.startActivity(intent)
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "set_alarm",
                actionDispatched = true,
                verified = false,
                verificationNote = "Alarm request sent for %02d:%02d; Android does not return a creation callback.".format(hour, minute),
                retryAllowed = false,
            ).toToolJson()
        }.getOrElse {
            fail("set_alarm", "alarm_failed", it.message ?: "Could not set alarm.")
        }
    }

    fun setTimer(seconds: Int, label: String?): JsonObject {
        if (seconds <= 0) return fail("set_timer", "invalid_duration", "Timer seconds must be positive.")
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            if (!label.isNullOrBlank()) {
                putExtra(AlarmClock.EXTRA_MESSAGE, label.trim())
            }
        }
        return runCatching {
            context.startActivity(intent)
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "set_timer",
                actionDispatched = true,
                verified = false,
                verificationNote = "Timer request sent for $seconds seconds; Android does not return a confirmation callback.",
                retryAllowed = false,
            ).toToolJson()
        }.getOrElse {
            fail("set_timer", "timer_failed", it.message ?: "Could not set timer.")
        }
    }

    fun lookupContact(query: String): JsonObject {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return fail("lookup_contact", "invalid_arg", "Provide a contact name or phone fragment to search.")
        }
        val granted = runBlocking {
            PermissionProxyActivity.ensurePermissions(context, arrayOf(Manifest.permission.READ_CONTACTS))
        }
        if (!granted) {
            return fail(
                "lookup_contact",
                "permission_denied",
                PermissionDiagnostics.formatHint(Manifest.permission.READ_CONTACTS, "lookup_contact")
            )
        }
        val matches = resolveContactMatches(cleanQuery)
        if (matches.isEmpty()) {
            return VerifiedActionResult(
                status = TaskExecutionStatus.FAILED,
                tool = "lookup_contact",
                actionDispatched = true,
                verified = true,
                verificationNote = "No contact found matching '$cleanQuery'.",
                retryAllowed = false,
                extras = mapOf("match_count" to "0")
            ).toToolJson()
        }
        val summary = matches.entries.joinToString("; ") { (num, label) -> "$label ($num)" }
        return VerifiedActionResult(
            status = TaskExecutionStatus.SUCCESS,
            tool = "lookup_contact",
            actionDispatched = true,
            verified = true,
            verificationNote = if (matches.size == 1) {
                "Found 1 contact: $summary."
            } else {
                "Found ${matches.size} matching contacts: $summary. Ask the user which one before calling or messaging."
            },
            retryAllowed = false,
            extras = mapOf(
                "match_count" to matches.size.toString(),
                "matches" to summary,
                "ambiguous" to (matches.size > 1).toString()
            )
        ).toToolJson()
    }

    fun searchWeb(query: String, engine: String = "google"): JsonObject {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return fail("search_web", "invalid_arg", "Provide a topic or query to search.")
        }
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val targetEngine = engine.trim().lowercase().ifBlank { "google" }
        val url = when (targetEngine) {
            "youtube" -> "https://www.youtube.com/results?search_query=$encoded"
            "maps" -> "https://www.google.com/maps/search/?api=1&query=$encoded"
            "google" -> "https://www.google.com/search?q=$encoded"
            else -> return fail("search_web", "invalid_engine", "Search engine must be 'google', 'youtube', or 'maps'.")
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            if (targetEngine == "youtube") setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val finalIntent = if (intent.resolveActivity(context.packageManager) != null) intent else fallback
        val priorPkg = foregroundPackageProvider?.invoke()
        return runCatching {
            context.startActivity(finalIntent)
            val observedPkg = awaitPackageChange(priorPkg)
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "search_web",
                actionDispatched = true,
                verified = false,
                stateChanged = if (priorPkg != null && observedPkg != null) priorPkg != observedPkg else null,
                verificationNote = "Opened $targetEngine search for '$cleanQuery'. Confirm results on screen.",
                retryAllowed = false,
                extras = buildMap {
                    put("engine", targetEngine)
                    put("url", url)
                    if (!observedPkg.isNullOrBlank()) put("observed_package", observedPkg)
                }
            ).toToolJson()
        }.getOrElse {
            fail("search_web", "search_failed", it.message ?: "Could not open search destination.")
        }
    }

    fun prepareComment(
        platform: String,
        text: String,
        userConfirmed: Boolean,
        allowHandsFreeDraft: Boolean = false
    ): JsonObject {
        val cleanPlatform = platform.trim().ifBlank { "the current app" }
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            return fail("prepare_comment", "invalid_arg", "Provide the exact comment text to prepare.")
        }
        if (!userConfirmed && !allowHandsFreeDraft) {
            return fail(
                "prepare_comment",
                "confirmation_unavailable",
                "Preparing a comment requires explicit one-time confirmation in the in-app dialog."
            )
        }
        if (deduplicator.hasPreparedComment(cleanPlatform, cleanText)) {
            return fail(
                "prepare_comment",
                "duplicate_blocked",
                "This exact comment draft for $cleanPlatform was already copied in the current task."
            )
        }
        return runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return fail("prepare_comment", "clipboard_unavailable", "Android clipboard service is unavailable.")
            clipboard.setPrimaryClip(ClipData.newPlainText("Mirah AI Comment Draft", cleanText))
            deduplicator.markPreparedComment(cleanPlatform, cleanText)
            VerifiedActionResult(
                status = TaskExecutionStatus.PARTIAL_SUCCESS,
                tool = "prepare_comment",
                actionDispatched = true,
                verified = true,
                verificationNote = "Comment copied to clipboard for $cleanPlatform. If the user explicitly asked you to post/send it, inspect the screen, enter the comment in the comment box via type_text, tap Post/Send/Comment directly in Hands-Free Mode, and verify it appears before saying it is published.",
                retryAllowed = false,
                extras = mapOf(
                    "platform" to cleanPlatform,
                    "draft_copied" to "true",
                    "published" to "false"
                )
            ).toToolJson()
        }.getOrElse {
            fail("prepare_comment", "comment_prepare_failed", it.message ?: "Could not prepare comment draft.")
        }
    }

    fun callContact(name: String, userConfirmed: Boolean): JsonObject {
        val query = name.trim()
        if (query.isEmpty()) return fail("call_contact", "invalid_arg", "Contact name or number is required.")

        // Fail closed unless trusted in-app confirmation was consumed by the dispatcher.
        if (!userConfirmed) {
            return fail(
                "call_contact",
                "confirmation_unavailable",
                "Calling is blocked until trusted in-app approval is confirmed."
            )
        }

        val isPhoneNumber = DirectActionDeduplicator.isLikelyPhoneNumber(query)
        if (!isPhoneNumber) {
            val contactsGranted = runBlocking {
                PermissionProxyActivity.ensurePermissions(context, arrayOf(Manifest.permission.READ_CONTACTS))
            }
            if (!contactsGranted) {
                return fail(
                    "call_contact",
                    "permission_denied",
                    PermissionDiagnostics.formatHint(Manifest.permission.READ_CONTACTS, "call_contact")
                )
            }
        }
        // Request CALL_PHONE opportunistically; if denied, fall back cleanly to ACTION_DIAL.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            runBlocking {
                PermissionProxyActivity.ensurePermissions(context, arrayOf(Manifest.permission.CALL_PHONE))
            }
        }

        val resolvedNumber = if (isPhoneNumber) {
            query.filter { it.isDigit() || it == '+' }
        } else {
            val matches = resolveContactMatches(query)
            when {
                matches.size > 1 -> {
                    val names = matches.values.distinct().take(5).joinToString(", ")
                    return fail(
                        "call_contact",
                        "ambiguous_contact",
                        "Multiple contacts match '$query' ($names). Ask the user which one to call."
                    )
                }
                matches.size == 1 -> matches.keys.first()
                else -> return fail("call_contact", "contact_not_found", "No contact found matching '$query'.")
            }
        }

        if (deduplicator.hasCalled(resolvedNumber)) {
            return fail(
                "call_contact",
                "duplicate_blocked",
                "A call request for this contact was already dispatched in the current task."
            )
        }

        val hasCallPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val intent = Intent(
            if (hasCallPermission) Intent.ACTION_CALL else Intent.ACTION_DIAL,
            Uri.parse("tel:$resolvedNumber")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            deduplicator.markCalled(resolvedNumber)
            val modeLabel = if (hasCallPermission) "Call intent" else "Dialer intent"
            VerifiedActionResult(
                status = TaskExecutionStatus.VERIFICATION_REQUIRED,
                tool = "call_contact",
                actionDispatched = true,
                verified = false,
                verificationNote = "$modeLabel dispatched for $query; Android does not confirm the call connected.",
                retryAllowed = false,
            ).toToolJson()
        }.getOrElse {
            fail("call_contact", "call_failed", it.message ?: "Could not place call.")
        }
    }

    private fun awaitForegroundPackage(targetPkg: String, priorPkg: String?): String? {
        val provider = foregroundPackageProvider ?: return null
        val deadline = System.currentTimeMillis() + FOREGROUND_VERIFY_TIMEOUT_MS
        var lastObserved: String? = null
        while (System.currentTimeMillis() < deadline) {
            val current = provider()
            if (!current.isNullOrBlank()) {
                lastObserved = current
                if (current == targetPkg) return current
                if (priorPkg != null && current != priorPkg) return current
            }
            try {
                Thread.sleep(150L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return lastObserved
            }
        }
        return lastObserved
    }

    private fun awaitPackageChange(priorPkg: String?): String? {
        val provider = foregroundPackageProvider ?: return null
        val deadline = System.currentTimeMillis() + 900L
        var lastObserved: String? = null
        while (System.currentTimeMillis() < deadline) {
            val current = provider()
            if (!current.isNullOrBlank()) {
                lastObserved = current
                if (priorPkg != null && current != priorPkg) return current
            }
            try {
                Thread.sleep(150L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return lastObserved
            }
        }
        return lastObserved
    }

    private fun awaitMediaState(
        audioManager: AudioManager,
        wasActive: Boolean,
        action: String,
    ): Boolean {
        val deadline = System.currentTimeMillis() + 700L
        var latest = audioManager.isMusicActive
        while (System.currentTimeMillis() < deadline) {
            latest = audioManager.isMusicActive
            val matched = when (action) {
                "play" -> latest
                "pause", "stop" -> !latest
                "play_pause", "toggle" -> latest != wasActive
                else -> false
            }
            if (matched) return latest
            try {
                Thread.sleep(120L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return latest
            }
        }
        return latest
    }

    private fun awaitTorchToggle(
        cm: CameraManager,
        cameraId: String,
        targetOn: Boolean,
    ): Boolean? {
        val matched = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(id: String, enabled: Boolean) {
                if (id == cameraId && enabled == targetOn) {
                    matched.set(true)
                    latch.countDown()
                }
            }
        }
        cm.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
        return try {
            cm.setTorchMode(cameraId, targetOn)
            val completed = try {
                latch.await(TORCH_VERIFY_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
            if (completed && matched.get()) targetOn else null
        } finally {
            runCatching { cm.unregisterTorchCallback(callback) }
        }
    }

    /** Returns normalized-number -> display-name for up to 5 distinct numbers. */
    private fun resolveContactMatches(query: String): Map<String, String> {
        val matches = LinkedHashMap<String, String>()
        val stripped = ScreenIntelligenceEngine.stripHonorifics(query)
        val phonetic = ScreenIntelligenceEngine.toLatinPhonetic(stripped)
        val terms = listOf(query.trim(), stripped, phonetic)
            .filter { it.isNotBlank() }
            .distinct()
        for (term in terms) {
            if (matches.size >= 5) break
            val cursor = context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$term%"),
                null
            ) ?: continue

            cursor.use { c ->
                while (c.moveToNext() && matches.size < 5) {
                    val displayName = c.getString(0)?.trim().orEmpty().ifBlank { term }
                    val rawNumber = c.getString(1)?.trim().orEmpty()
                    val normalized = rawNumber.filter { it.isDigit() || it == '+' }
                    if (normalized.isNotEmpty() && normalized !in matches) {
                        matches[normalized] = displayName
                    }
                }
            }
            if (matches.isNotEmpty()) break
        }
        return matches
    }

    private fun fail(tool: String, error: String, hint: String): JsonObject {
        return ResultVerifier.classifyError(
            tool = tool,
            errorCode = error,
            hint = hint,
            actionDispatched = false,
        ).toToolJson()
    }

    companion object {
        private const val FOREGROUND_VERIFY_TIMEOUT_MS = 1200L
        private const val TORCH_VERIFY_TIMEOUT_MS = 800L
    }
}

/**
 * Restricts open_url to ordinary web destinations. This prevents arbitrary URI
 * schemes from launching phone, intent, file, or other application handlers.
 */
internal object WebUrlValidator {
    fun normalize(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return null
        }

        val candidate = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            Regex("^[A-Za-z][A-Za-z0-9+.-]*:").containsMatchIn(trimmed) -> return null
            else -> "https://$trimmed"
        }

        return runCatching {
            val uri = java.net.URI(candidate)
            val scheme = uri.scheme?.lowercase()
            if (scheme !in setOf("http", "https")) return null
            if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) return null
            if (uri.port !in -1..65535) return null
            uri.toASCIIString()
        }.getOrNull()
    }
}
