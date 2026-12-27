package org.nayagram.mirahai.firebase

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

internal object MirahAppCheck {
    fun install(appCheck: FirebaseAppCheck, isDebuggable: Boolean) {
        check(!isDebuggable) { "Release App Check provider cannot be installed in a debug build." }
        appCheck.installAppCheckProviderFactory(
            PlayIntegrityAppCheckProviderFactory.getInstance()
        )
    }
}
