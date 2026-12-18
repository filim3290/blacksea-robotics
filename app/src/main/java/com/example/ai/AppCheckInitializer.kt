package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val APP_CHECK_TAG = "AppCheckInit"

/**
 * Installs Firebase App Check before any Firebase service call in MainActivity.onCreate().
 * Never called from Application.onCreate() so InstrumentationRegistry / Activity extras work reliably.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context) ?: return
        val appCheck = Firebase.appCheck

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")
            if (!debugToken.isNullOrBlank()) {
                val persistenceKey = app.persistenceKey
                val prefsName = "com.google.firebase.appcheck.debug.store.$persistenceKey"
                val editor = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit()
                editor.putString(
                    "com.google.firebase.appcheck.debug.DEBUG_SECRET",
                    debugToken.trim()
                )
                editor.commit()
            }
            appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
            Log.i(APP_CHECK_TAG, "Installed DebugAppCheckProviderFactory (tokenProvided=${!debugToken.isNullOrBlank()})")
        } else {
            val resId = context.resources.getIdentifier("recaptcha_site_key", "string", context.packageName)
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank() && !siteKey.contains("YOUR_RECAPTCHA", ignoreCase = true)) {
                    appCheck.installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.i(APP_CHECK_TAG, "Installed RecaptchaAppCheckProviderFactory for release build")
                } else {
                    Log.e(APP_CHECK_TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(APP_CHECK_TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(APP_CHECK_TAG, "Failed to initialize Firebase App Check", e)
    }
}
