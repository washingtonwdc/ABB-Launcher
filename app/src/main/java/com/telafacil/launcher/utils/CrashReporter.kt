package com.telafacil.launcher.utils

import android.content.Context
import android.os.Build
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Safe wrapper around Firebase Crashlytics.
 * Never throws when Firebase is not initialized (e.g., unit tests or builds without google-services.json)
 * and stores only non-PII diagnostic keys.
 */
object CrashReporter {

    @Volatile
    private var isInitialized = false

    fun init(
        context: Context,
        visionLevel: String? = null,
        dexterity: String? = null,
        hasSosContact: Boolean = false
    ) {
        try {
            val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
            if (app == null) {
                isInitialized = false
                return
            }
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCrashlyticsCollectionEnabled(true)
            crashlytics.setCustomKey("device_api", Build.VERSION.SDK_INT)
            crashlytics.setCustomKey("vision_level", visionLevel ?: "unknown")
            crashlytics.setCustomKey("dexterity", dexterity ?: "unknown")
            crashlytics.setCustomKey("has_sos_contact", hasSosContact)
            isInitialized = true
        } catch (_: Throwable) {
            isInitialized = false
        }
    }

    fun log(message: String) {
        if (!isInitialized) return
        try {
            FirebaseCrashlytics.getInstance().log(message)
        } catch (_: Throwable) {
            // Ignore in test/uninitialized environments
        }
    }

    fun recordException(tag: String, throwable: Throwable) {
        if (!isInitialized) return
        try {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.log("Non-fatal in $tag: ${throwable.javaClass.simpleName}")
            crashlytics.recordException(throwable)
        } catch (_: Throwable) {
            // Ignore in test/uninitialized environments
        }
    }
}
