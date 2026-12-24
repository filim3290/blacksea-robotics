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
    const val DEFAULT_WORKER_URL = "https://blacksea-fcm-worker.filim3290.workers.dev"
    const val CLOUD_FUNCTIONS_MANAGED_URL =
        "https://us-central1-gen-lang-client-0922417463.cloudfunctions.net/sendManagedNotification"

    private val dispatchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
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
            .ifBlank { DEFAULT_WORKER_URL }
    }

    fun getManagedEndpointUrl(): String {
        return resolveManagedEndpointUrl(getWorkerBaseUrl())
    }

    fun isConfigured(): Boolean = getWorkerBaseUrl().isNotBlank()

    /**
     * Triggers an immediate push dispatch for an already-created notifications/{id} doc.
     * Fire-and-forget: never blocks UI or fails the underlying Firestore write.
     * Includes 1x automatic retry for expired ID tokens (401) or transient network/5xx blips.
     */
    fun dispatchNotificationAsync(user: FirebaseUser?, notificationId: String) {
        val baseUrl = getWorkerBaseUrl()
        val cleanId = notificationId.trim()
        if (baseUrl.isBlank() || cleanId.isBlank() || user == null) return

        dispatchScope.launch {
            val payload = JSONObject().put("notificationId", cleanId).toString()
            val mediaType = "application/json; charset=utf-8".toMediaType()
            var forceRefreshToken = false

            for (attempt in 0..1) {
                try {
                    val idToken = user.getIdToken(forceRefreshToken).await()?.token.orEmpty()
                    if (idToken.isBlank()) return@launch
                    val req = Request.Builder()
                        .url("$baseUrl/dispatch-notification")
                        .post(payload.toRequestBody(mediaType))
                        .header("Authorization", "Bearer $idToken")
                        .build()
                    val code = httpClient.newCall(req).execute().use { resp -> resp.code }
                    if (code in 200..299) {
                        return@launch
                    }
                    if (code == 401 && attempt == 0 && !forceRefreshToken) {
                        forceRefreshToken = true
                        continue
                    }
                    if ((code == 429 || code in 500..599) && attempt == 0) {
                        kotlinx.coroutines.delay(450L)
                        continue
                    }
                    logDebugWarn(TAG, "Instant FCM dispatch returned HTTP $code for $cleanId")
                    return@launch
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    if (attempt == 0) {
                        kotlinx.coroutines.delay(450L)
                        continue
                    }
                    logDebugWarn(TAG, "Instant FCM dispatch request failed for $cleanId", e)
                }
            }
        }
    }
}
