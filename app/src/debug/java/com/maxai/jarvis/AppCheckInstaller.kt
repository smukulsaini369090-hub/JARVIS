package com.maxai.jarvis

import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import timber.log.Timber

internal object AppCheckInstaller {
    fun install(firebaseAppCheck: FirebaseAppCheck) {
        firebaseAppCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        Timber.d("Firebase App Check initialized with DebugAppCheckProviderFactory")
    }
}
