package com.example.notifications

import com.example.BuildConfig
import com.example.util.logDebugWarn
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import okhttp3.MediaType.Companion.toMediaType
import com.example.util.SharedHttpClient
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Lightweight client that asks the free Cloudflare Workers FCM dispatcher to deliver
 * high-priority HTTP v1 push notifications immediately after Firestore writes.
 *
 * Security:
 *  - Contains NO server secrets or Firebase service-account keys.
 *  - Sends only the public worker HTTPS URL and the caller's Firebase ID token.
 *  - The worker independently verifies the JWT signature and Firestore document ownership.
 */
object FcmPushClient {
    private const val TAG = "FcmPushClient"
    const val CLOUD_FUNCTIONS_MANAGED_URL =
        "https://us-central1-gen-lang-client-0922417463.cloudfunctions.net/sendManagedNotification"

    private val dispatchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    internal fun normalizeWorkerBaseUrl(raw: String?): String {
        val clean = raw?.trim()?.trimEnd('/').orEmpty()
        if (clean.isBlank()) return ""
        return if (clean.startsWith("https://", ignoreCase = true) && !clean.contains(" ")) {
            clean
        } else {
            ""
        }
    }

    internal fun resolveManagedEndpointUrl(workerBaseUrlRaw: String?): String {
        val base = normalizeWorkerBaseUrl(workerBaseUrlRaw)
        return if (base.isNotBlank()) {
            "$base/send-managed-notification"
        } else {
            CLOUD_FUNCTIONS_MANAGED_URL
        }
    }

    fun getWorkerBaseUrl(): String {
        return normalizeWorkerBaseUrl(BuildConfig.FCM_WORKER_URL)
    }

    fun getManagedEndpointUrl(): String {
        return resolveManagedEndpointUrl(BuildConfig.FCM_WORKER_URL)
    }

    fun isConfigured(): Boolean = getWorkerBaseUrl().isNotBlank()

    /**
     * Triggers an immediate push dispatch for an already-created notifications/{id} doc.
     * Fire-and-forget: never blocks UI or fails the underlying Firestore write.
     */
    fun dispatchNotificationAsync(user: FirebaseUser?, notificationId: String) {
        val baseUrl = getWorkerBaseUrl()
        val cleanId = notificationId.trim()
        if (baseUrl.isBlank() || cleanId.isBlank() || user == null) return

        dispatchScope.launch {
            try {
                val idToken = user.getIdToken(false).await()?.token.orEmpty()
                if (idToken.isBlank()) return@launch
                val payload = JSONObject().put("notificationId", cleanId).toString()
                val req = Request.Builder()
                    .url("$baseUrl/dispatch-notification")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("Authorization", "Bearer $idToken")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        logDebugWarn(TAG, "Instant FCM dispatch returned HTTP ${resp.code} for $cleanId")
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                logDebugWarn(TAG, "Instant FCM dispatch request failed for $cleanId", e)
            }
        }
    }
}
