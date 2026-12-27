package org.nayagram.mirahai.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import android.content.pm.ApplicationInfo

/**
 * Initializes Firebase App Check before any Firebase AI Logic request.
 *
 * Firebase configuration is supplied by the developer's local
 * app/google-services.json and is intentionally not committed.
 */
object MirahFirebase {
    @Volatile
    private var initialized = false

    @Synchronized
    fun initialize(context: Context): Boolean {
        if (initialized) return true

        val app = FirebaseApp.getApps(context).firstOrNull()
            ?: FirebaseApp.initializeApp(context)
            ?: return false

        val appCheck = FirebaseAppCheck.getInstance(app)
        val isDebuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (isDebuggable) {
            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
        } else {
            appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
        }

        initialized = true
        return true
    }
}
