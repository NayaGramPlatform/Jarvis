package org.nayagram.mirahai.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import org.nayagram.mirahai.MainActivity
import org.nayagram.mirahai.R

/**
 * Microphone foreground service holding a PARTIAL_WAKE_LOCK for screen-off wake-word detection,
 * with explicit Open, Pause/Resume, and Stop notification controls.
 */
class JarvisForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var paused: Boolean = false

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Mirah::WakeWordLock").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialTaskRunning =
            intent?.action == ACTION_UPDATE_TASK && intent.getBooleanExtra(EXTRA_TASK_RUNNING, false)
        val notification = buildNotification(taskRunning = initialTaskRunning, isPaused = paused)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val controller = JarvisController.getInstance(this)
        when (intent?.action) {
            ACTION_STOP_TASK -> {
                controller.cancelActiveTask()
                updateNotification(taskRunning = false, isPaused = paused)
                return START_STICKY
            }
            ACTION_PAUSE_LISTENING -> {
                paused = true
                controller.prefs.setWakeWordEnabled(false)
                controller.syncWakeWordServiceState()
                updateNotification(taskRunning = false, isPaused = true)
                return START_NOT_STICKY
            }
            ACTION_RESUME_LISTENING -> {
                paused = false
                controller.prefs.setWakeWordEnabled(true)
                controller.ensureWakeListeningIfStandby()
                updateNotification(taskRunning = false, isPaused = false)
                return START_STICKY
            }
            ACTION_UPDATE_TASK -> {
                val running = intent.getBooleanExtra(EXTRA_TASK_RUNNING, false)
                updateNotification(taskRunning = running, isPaused = paused)
                return START_STICKY
            }
        }

        paused = false
        controller.ensureWakeListeningIfStandby()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateNotification(taskRunning: Boolean, isPaused: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(taskRunning, isPaused))
    }

    private fun buildNotification(taskRunning: Boolean, isPaused: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentPending = PendingIntent.getActivity(this, 1, openAppIntent, piFlags)

        val subtitle = when {
            taskRunning -> "Running phone task"
            isPaused -> "Wake listening paused"
            else -> "Ready · Listening for Hey Mirah"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mirah)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(subtitle)
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Open", contentPending)

        val pauseResumeIntent = Intent(this, JarvisForegroundService::class.java).apply {
            action = if (isPaused) ACTION_RESUME_LISTENING else ACTION_PAUSE_LISTENING
        }
        builder.addAction(
            0,
            if (isPaused) "Resume" else "Pause",
            PendingIntent.getService(this, 3, pauseResumeIntent, piFlags)
        )

        val stopIntent = Intent(this, JarvisForegroundService::class.java).apply {
            action = ACTION_STOP_TASK
        }
        builder.addAction(
            0,
            "Stop",
            PendingIntent.getService(this, 2, stopIntent, piFlags)
        )

        return builder.build()
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.app_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "mirah_wake_channel"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP_TASK = "org.nayagram.mirahai.ACTION_STOP_TASK"
        private const val ACTION_PAUSE_LISTENING = "org.nayagram.mirahai.ACTION_PAUSE_LISTENING"
        private const val ACTION_RESUME_LISTENING = "org.nayagram.mirahai.ACTION_RESUME_LISTENING"
        private const val ACTION_UPDATE_TASK = "org.nayagram.mirahai.ACTION_UPDATE_TASK"
        private const val EXTRA_TASK_RUNNING = "task_running"

        fun updateNotificationState(context: Context, taskRunning: Boolean) {
            val intent = Intent(context, JarvisForegroundService::class.java).apply {
                action = ACTION_UPDATE_TASK
                putExtra(EXTRA_TASK_RUNNING, taskRunning)
            }
            runCatching { context.startService(intent) }
        }
    }
}
