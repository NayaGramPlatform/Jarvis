package org.nayagram.mirahai.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import org.nayagram.mirahai.agent.TaskExecutionStatus
import org.nayagram.mirahai.agent.VerifiedActionResult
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

    private val calledContacts = HashSet<String>()

    fun resetTaskState() {
        synchronized(calledContacts) {
            calledContacts.clear()
        }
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

        val matched = candidates.firstOrNull { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            label.equals(query, ignoreCase = true)
        } ?: candidates.firstOrNull { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            label.contains(query, ignoreCase = true)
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

        val granted = runBlocking {
            PermissionProxyActivity.ensurePermissions(
                context,
                arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
            )
        }
        if (!granted) {
            return fail("call_contact", "permission_denied", "Contacts or call permission was denied.")
        }

        val matches = resolveContactMatches(query)
        val resolvedNumber = when {
            matches.size > 1 -> {
                val names = matches.values.distinct().take(5).joinToString(", ")
                return fail(
                    "call_contact",
                    "ambiguous_contact",
                    "Multiple contacts match '$query' ($names). Ask the user which one to call."
                )
            }
            matches.size == 1 -> matches.keys.first()
            query.any(Char::isDigit) -> query
            else -> return fail("call_contact", "contact_not_found", "No contact found matching '$query'.")
        }

        val key = resolvedNumber.filter { it.isDigit() || it == '+' }
        val alreadyCalled = synchronized(calledContacts) { key in calledContacts }
        if (alreadyCalled) {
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
            synchronized(calledContacts) {
                calledContacts.add(key)
            }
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
        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$query%"),
            null
        ) ?: return matches

        cursor.use { c ->
            while (c.moveToNext() && matches.size < 5) {
                val displayName = c.getString(0)?.trim().orEmpty().ifBlank { query }
                val rawNumber = c.getString(1)?.trim().orEmpty()
                val normalized = rawNumber.filter { it.isDigit() || it == '+' }
                if (normalized.isNotEmpty() && normalized !in matches) {
                    matches[normalized] = displayName
                }
            }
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
