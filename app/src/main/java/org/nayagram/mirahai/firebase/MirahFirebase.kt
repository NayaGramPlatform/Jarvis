package org.nayagram.mirahai.firebase

import android.content.Context
import android.content.pm.ApplicationInfo
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck

/**
 * Initializes Firebase App Check before any Firebase AI Logic request.
 * Firebase configuration is supplied through app/google-services.json.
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
        val isDebuggable =
            context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

        // Provider implementation lives in the matching Android build-type
        // source set so debug-only classes are not referenced by release code.
        MirahAppCheck.install(appCheck, isDebuggable)

        initialized = true
        return true
    }
}
