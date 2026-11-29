package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun ensureFirebaseApp(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }

    runCatching {
        FirebaseApp.initializeApp(appContext)
    }.getOrNull()?.let { return it }

    // Fallback: resolve google-services strings explicitly across applicationId and namespace
    val res = appContext.resources
    val candidatePackages = listOf(appContext.packageName, context.packageName, "com.example").distinct()

    fun findString(key: String): String? {
        for (pkg in candidatePackages) {
            val id = res.getIdentifier(key, "string", pkg)
            if (id != 0) {
                val value = runCatching { res.getString(id) }.getOrNull()
                if (!value.isNullOrBlank()) return value
            }
        }
        return null
    }

    val appId = findString("google_app_id")
    val apiKey = findString("google_api_key")
    if (appId.isNullOrBlank() || apiKey.isNullOrBlank()) {
        Log.e(TAG, "Missing google_app_id/google_api_key resources in $candidatePackages")
        return null
    }

    val builder = FirebaseOptions.Builder()
        .setApplicationId(appId)
        .setApiKey(apiKey)
    findString("project_id")?.let { builder.setProjectId(it) }
    findString("gcm_defaultSenderId")?.let { builder.setGcmSenderId(it) }
    findString("google_storage_bucket")?.let { builder.setStorageBucket(it) }
    findString("firebase_database_url")?.let { builder.setDatabaseUrl(it) }

    return runCatching {
        FirebaseApp.initializeApp(appContext, builder.build())
    }.onFailure { err ->
        Log.e(TAG, "Explicit FirebaseApp initialization failed", err)
    }.getOrNull()
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = ensureFirebaseApp(context) ?: run {
            Log.e(TAG, "Cannot configure App Check: FirebaseApp is unavailable.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = firebaseApp.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() ensures the secret is written before DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
