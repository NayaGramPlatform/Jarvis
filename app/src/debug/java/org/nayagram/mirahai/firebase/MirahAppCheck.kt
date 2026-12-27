package org.nayagram.mirahai.firebase

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

internal object MirahAppCheck {
    fun install(appCheck: FirebaseAppCheck, isDebuggable: Boolean) {
        check(isDebuggable) { "Debug App Check provider cannot be installed in a release build." }
        appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
    }
}
