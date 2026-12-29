package org.nayagram.mirahai.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import org.nayagram.mirahai.MainActivity
import org.nayagram.mirahai.R

class JarvisWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val views = buildViews(context, "Ready · Tap Voice or Chat")
        for (appWidgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    companion object {
        const val EXTRA_LAUNCH_ACTION = "org.nayagram.mirahai.extra.LAUNCH_ACTION"
        const val LAUNCH_VOICE = "launch_voice"
        const val LAUNCH_CHAT = "launch_chat"

        fun updateAll(context: Context, statusText: String) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, JarvisWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    val views = buildViews(context, statusText)
                    for (id in ids) manager.updateAppWidget(id, views)
                }
            }
        }

        private fun buildViews(context: Context, statusText: String): RemoteViews {
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val voiceIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_LAUNCH_ACTION, LAUNCH_VOICE)
            }
            val chatIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_LAUNCH_ACTION, LAUNCH_CHAT)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val openPending = PendingIntent.getActivity(context, 41, openAppIntent, flags)
            val voicePending = PendingIntent.getActivity(context, 42, voiceIntent, flags)
            val chatPending = PendingIntent.getActivity(context, 43, chatIntent, flags)
            return RemoteViews(context.packageName, R.layout.widget_jarvis).apply {
                setTextViewText(R.id.widget_status, statusText)
                setOnClickPendingIntent(R.id.widget_root, openPending)
                setOnClickPendingIntent(R.id.widget_btn_voice, voicePending)
                setOnClickPendingIntent(R.id.widget_btn_chat, chatPending)
            }
        }
    }
}
