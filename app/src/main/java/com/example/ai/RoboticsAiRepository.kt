package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.model.AiDraftAction
import com.example.model.CalendarEventType
import com.example.model.CompetitionPrepStage
import com.example.model.InventoryItem
import com.example.model.RobotProject
import com.example.model.RobotProjectStatus
import com.example.model.TeamAnnouncement
import com.example.model.TeamCalendarEvent
import com.example.model.TeamCompetition
import com.example.model.TeamInfo
import com.example.model.TeamTask
import com.example.model.TeamTaskPriority
import com.example.model.TeamTaskStatus
import com.example.model.TeamType
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.HarmCategory
import com.google.firebase.ai.type.InvalidStateException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.SafetySetting
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

const val AI_MAX_PROMPT_CHARS = 2000

class MalformedStructuredOutputException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

sealed interface AiFailureReason {
    val userMessage: String

    data class Offline(
        override val userMessage: String = "İnternet bağlantısı yok. Bağlantınızı kontrol edip tekrar deneyin."
    ) : AiFailureReason

    data class Timeout(
        override val userMessage: String = "Yapay zekâ yanıtı zaman aşımına uğradı. Lütfen tekrar deneyin."
    ) : AiFailureReason

    data class AppCheckForbidden(
        override val userMessage: String = "App Check güvenlik doğrulaması tamamlanamadı. Release/APK kurulumunda reCAPTCHA veya sertifika doğrulaması reddedilmiş olabilir; Firebase Console → App Check ayarlarını kontrol edin."
    ) : AiFailureReason

    data class Unauthenticated(
        override val userMessage: String = "Oturum doğrulanamadı veya süresi doldu. Lütfen tekrar giriş yapın."
    ) : AiFailureReason

    data class ModelNotFound(
        override val userMessage: String = "Yapay zekâ modeli geçici olarak bulunamadı. Lütfen daha sonra tekrar deneyin."
    ) : AiFailureReason

    data class QuotaExceeded(
        override val userMessage: String = "Yapay zekâ kullanım kotası geçici olarak doldu. Kısa bir süre sonra tekrar deneyin."
    ) : AiFailureReason

    data class ServiceUnavailable(
        override val userMessage: String = "Yapay zekâ servisi şu anda yoğun veya erişilemiyor. Lütfen tekrar deneyin."
    ) : AiFailureReason

    data class InvalidRequest(
        override val userMessage: String = "İstek veya içerik güvenlik/biçim kuralları nedeniyle işlenemedi. Sorunuzu düzenleyip tekrar deneyin."
    ) : AiFailureReason

    data class MalformedStructuredJson(
        override val userMessage: String = "Yapay zekâ taslak yanıtı okunamadı. İsteğinizi biraz daha açık yazıp tekrar deneyin."
    ) : AiFailureReason

    data class DataLayerError(
        override val userMessage: String = "Takım verilerine erişilirken bir veri hatası oluştu. Yetkinizi ve bağlantınızı kontrol edin."
    ) : AiFailureReason

    data class Unknown(
        override val userMessage: String = "Yapay zekâ yanıtı alınamadı. Lütfen kısa süre sonra tekrar deneyin."
    ) : AiFailureReason
}

fun classifyAiFailure(throwable: Throwable?): AiFailureReason {
    if (throwable == null) return AiFailureReason.Unknown()

    val chain = generateSequence(throwable) { it.cause }.take(6).toList()
    val combinedMsg = chain.mapNotNull { it.message }
        .joinToString(" | ")
        .lowercase(Locale.ROOT)

    // 1. Timeout
    if (chain.any {
            it is TimeoutCancellationException ||
                it is RequestTimeoutException ||
                it is SocketTimeoutException
        } || "timeout" in combinedMsg || "timed out" in combinedMsg || "deadline exceeded" in combinedMsg
    ) {
        return AiFailureReason.Timeout()
    }

    // 2. Offline / Network unreachable
    if (chain.any {
            it is UnknownHostException ||
                it is ConnectException ||
                it is FirebaseNetworkException
        } || "unable to resolve host" in combinedMsg ||
        "network is unreachable" in combinedMsg ||
        "failed to connect" in combinedMsg ||
        "no address associated" in combinedMsg ||
        "offline" in combinedMsg ||
        "internet" in combinedMsg
    ) {
        return AiFailureReason.Offline()
    }

    // 3. Malformed structured JSON
    if (chain.any { it is MalformedStructuredOutputException || it is JSONException }) {
        return AiFailureReason.MalformedStructuredJson()
    }

    // 4. App Check / reCAPTCHA / 403 forbidden
    if ("app check" in combinedMsg ||
        "appcheck" in combinedMsg ||
        "attestation" in combinedMsg ||
        "recaptcha" in combinedMsg
    ) {
        return AiFailureReason.AppCheckForbidden()
    }
    if (Regex("\\b403\\b").containsMatchIn(combinedMsg)) {
        return AiFailureReason.AppCheckForbidden(
            "Yapay zekâ servisine erişim reddedildi (HTTP 403). App Check yapılandırması, uygulama imzası veya servis yetkilerini kontrol edin."
        )
    }

    // 5. Auth / 401
    if (chain.any { it is FirebaseAuthException } ||
        Regex("\\b401\\b").containsMatchIn(combinedMsg) ||
        "unauthenticated" in combinedMsg ||
        "not signed in" in combinedMsg ||
        "id token" in combinedMsg ||
        "oturum" in combinedMsg
    ) {
        return AiFailureReason.Unauthenticated()
    }

    // 6. Model not found / 404
    if (Regex("\\b404\\b").containsMatchIn(combinedMsg) ||
        "not_found" in combinedMsg ||
        "model not found" in combinedMsg ||
        "is not found for api version" in combinedMsg
    ) {
        return AiFailureReason.ModelNotFound()
    }

    // 7. Quota / 429
    if (chain.any { it is QuotaExceededException } ||
        Regex("\\b429\\b").containsMatchIn(combinedMsg) ||
        "resource_exhausted" in combinedMsg ||
        "resource exhausted" in combinedMsg ||
        "quota" in combinedMsg ||
        "rate limit" in combinedMsg ||
        "too many requests" in combinedMsg
    ) {
        return AiFailureReason.QuotaExceeded()
    }

    // 8. Firestore / Data layer
    if (chain.any { it is FirebaseFirestoreException } ||
        "firestore" in combinedMsg ||
        "permission_denied" in combinedMsg
    ) {
        return AiFailureReason.DataLayerError()
    }

    // 9. Content / safety / 400 invalid request
    if (chain.any { it is PromptBlockedException || it is ContentBlockedException }) {
        return AiFailureReason.InvalidRequest(
            "Bu istek güvenlik filtresi nedeniyle engellendi. Lütfen yalnızca teknik robotik sorusu yazın."
        )
    }
    if (chain.any { it is ResponseStoppedException }) {
        return AiFailureReason.InvalidRequest(
            "Yanıt güvenlik veya uzunluk sınırına takıldı. Sorunuzu biraz daha kısa sorarak tekrar deneyin."
        )
    }
    if (chain.any { it is InvalidStateException || it is IllegalArgumentException } ||
        Regex("\\b400\\b").containsMatchIn(combinedMsg) ||
        "invalid_argument" in combinedMsg ||
        "karakter" in combinedMsg
    ) {
        return AiFailureReason.InvalidRequest()
    }

    // 10. Server 503 / 500 / 502 / 504 unavailable
    if (chain.any { it is ServerException } ||
        Regex("\\b50[0234]\\b").containsMatchIn(combinedMsg) ||
        "unavailable" in combinedMsg ||
        "overloaded" in combinedMsg ||
        "high demand" in combinedMsg ||
        "service unavailable" in combinedMsg
    ) {
        return AiFailureReason.ServiceUnavailable()
    }

    return AiFailureReason.Unknown()
}

fun sanitizeAiExceptionMessage(throwable: Throwable?): String =
    classifyAiFailure(throwable).userMessage

/**
 * Normalizes chat history into strictly alternating ("user", "model") pairs ending on a "model"
 * turn so `GenerativeModel.startChat(history)` always matches Gemini's role alternation contract.
 */
fun normalizeAlternatingChatHistory(
    history: List<Pair<Boolean, String>>,
    maxTurns: Int = 8
): List<Pair<String, String>> {
    if (history.isEmpty() || maxTurns <= 0) return emptyList()
    val merged = mutableListOf<Pair<String, String>>()
    for ((isUser, rawText) in history) {
        val text = rawText.trim().take(1200)
        if (text.isBlank()) continue
        val role = if (isUser) "user" else "model"
        val prev = merged.lastOrNull()
        if (prev != null && prev.first == role) {
            merged[merged.lastIndex] = role to "${prev.second}\n$text".take(1500)
        } else {
            merged.add(role to text)
        }
    }
    while (merged.isNotEmpty() && merged.first().first != "user") {
        merged.removeAt(0)
    }
    while (merged.isNotEmpty() && merged.last().first != "model") {
        merged.removeAt(merged.lastIndex)
    }
    val bounded = merged.takeLast(maxTurns).toMutableList()
    while (bounded.isNotEmpty() && bounded.first().first != "user") {
        bounded.removeAt(0)
    }
    while (bounded.isNotEmpty() && bounded.last().first != "model") {
        bounded.removeAt(bounded.lastIndex)
    }
    return bounded
}

fun buildAlternatingChatContents(
    history: List<Pair<Boolean, String>>,
    maxTurns: Int = 8
): List<Content> = normalizeAlternatingChatHistory(history, maxTurns).map { (role, text) ->
    content(role = role) { text(text) }
}

/**
 * Parses Gemini structured JSON output directly into [AiDraftAction].
 */
fun parseAiDraftJson(rawJson: String): AiDraftAction {
    val obj = JSONObject(rawJson)
    val rawKind = obj.optString("kind", "none").trim().lowercase(Locale.ROOT)
    val validKind = if (rawKind in setOf("task", "calendar_event", "robot_project")) rawKind else "none"
    val rawSubTeam = obj.optString("subTeam", TeamType.GENERAL.displayName).trim()
    val matchedSubTeam = TeamType.entries.firstOrNull {
        it.displayName.equals(rawSubTeam, ignoreCase = true)
    }?.displayName ?: TeamType.GENERAL.displayName

    return AiDraftAction(
        kind = validKind,
        title = obj.optString("title", "").trim().take(120),
        description = obj.optString("description", "").trim().take(1200),
        subTeam = matchedSubTeam,
        priority = TeamTaskPriority.normalize(obj.optString("priority", TeamTaskPriority.NORMAL)),
        dueDateText = obj.optString("dueDateText", "").trim().take(40),
        eventType = CalendarEventType.normalize(obj.optString("eventType", CalendarEventType.MEETING)),
        location = obj.optString("location", "").trim().take(120),
        projectCategory = obj.optString("projectCategory", "FRC / TEKNOFEST").trim().take(60)
    )
}

/**
 * Builds a compact, strictly single-team context summary so Gemini only ever sees the active
 * team's workspace data without personal emails, UIDs, or member PII.
 */
fun buildTeamContextSummary(
    team: TeamInfo,
    projects: List<RobotProject>,
    tasks: List<TeamTask>,
    events: List<TeamCalendarEvent>,
    competitions: List<TeamCompetition>,
    inventoryItems: List<InventoryItem>,
    announcements: List<TeamAnnouncement>,
    nowMs: Long = System.currentTimeMillis()
): String {
    val dateFmt = SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("tr-TR"))
    val activeTasks = tasks.filter { !TeamTaskStatus.isTerminal(it.status) }
    val overdueCount = activeTasks.count { it.isOverdue(nowMs) }
    val lowStock = inventoryItems.filter { it.isLowStock() }

    return buildString {
        appendLine("AKTİF TAKIM KİMLİĞİ:")
        appendLine("- Takım: ${team.name} (${team.shortCode})")
        appendLine("- Okul / Şehir: ${team.schoolName} / ${team.city}")
        appendLine("- Yarışma Alanı: ${team.competition}")
        appendLine()
        appendLine("ROBOT PROJELERİ (${projects.size}):")
        if (projects.isEmpty()) {
            appendLine("- Henüz robot projesi eklenmemiş.")
        } else {
            projects.take(6).forEach { p ->
                val linked = tasks.filter { it.projectId == p.id }
                appendLine("- ${p.name} [${RobotProjectStatus.displayName(p.status)}, %${p.computeProgressPercent(linked)}] • Sürüm: ${p.softwareVersion}")
            }
        }
        appendLine()
        appendLine("GÖREV ÖZETİ (Toplam: ${tasks.size}, Açık: ${activeTasks.size}, Geciken: $overdueCount):")
        activeTasks.take(10).forEach { t ->
            appendLine("- [${t.subTeam} | ${TeamTaskPriority.normalize(t.priority)}] ${t.title} -> ${TeamTaskStatus.displayName(t.status)}${if (t.dueDateText.isNotBlank()) " (${t.dueDateText})" else ""}")
        }
        appendLine()
        appendLine("YAKLAŞAN YARIŞMALAR & ETKİNLİKLER:")
        competitions.take(4).forEach { c ->
            val days = c.daysUntilCompetition(nowMs)
            appendLine("- Yarışma: ${c.name} (${CompetitionPrepStage.displayName(c.prepStage)}${if (days != null) ", $days gün" else ""})")
        }
        events.filter { it.isUpcoming(nowMs) }.take(6).forEach { e ->
            val dt = if (e.dateTimeMs > 0L) dateFmt.format(Date(e.dateTimeMs)) else "Tarihsiz"
            appendLine("- Etkinlik: ${e.title} ($dt, ${e.location.ifBlank { "Atölye" }})")
        }
        appendLine()
        appendLine("DÜŞÜK STOK MALZEMELER (${lowStock.size} / ${inventoryItems.size}):")
        lowStock.take(8).forEach { item ->
            appendLine("- ${item.name}: ${item.quantity} ${item.unit} (Eşik: ${item.minStockThreshold})")
        }
        if (announcements.isNotEmpty()) {
            appendLine()
            appendLine("SON DUYURULAR:")
            announcements.take(3).forEach { ann ->
                appendLine("- ${ann.title}: ${ann.content.take(120)}")
            }
        }
    }
}

const val AI_IMAGE_MAX_BYTES = 5 * 1024 * 1024
const val AI_IMAGE_MAX_DIMENSION = 1280

/**
 * Pure validation check for Gemini multimodal image attachments.
 * Returns null if valid, or a Turkish user-friendly error message otherwise.
 */
fun validateAiAttachmentImage(byteCount: Long, mimeType: String?): String? {
    val cleanMime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
    if (cleanMime.isNotBlank() && !cleanMime.startsWith("image/")) {
        return "Yalnızca görsel dosyaları (JPEG, PNG, WebP) eklenebilir."
    }
    if (byteCount == 0L) {
        return "Seçilen görsel boş veya okunamadı."
    }
    if (byteCount > AI_IMAGE_MAX_BYTES.toLong()) {
        return "Görsel boyutu 5 MB sınırını aşıyor. Daha küçük bir fotoğraf seçin."
    }
    return null
}

suspend fun decodeAndScaleAiBitmap(
    context: Context,
    uri: Uri,
    maxDimension: Int = AI_IMAGE_MAX_DIMENSION
): Result<Pair<Bitmap, Long>> = withContext(Dispatchers.IO) {
    try {
        val mimeType = try { context.contentResolver.getType(uri) } catch (_: Exception) { null }
        val declaredSize = try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        val earlyError = validateAiAttachmentImage(declaredSize, mimeType)
        if (earlyError != null) {
            return@withContext Result.failure(IllegalArgumentException(earlyError))
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            return@withContext Result.failure(IllegalArgumentException("Seçilen dosya geçerli bir görsel olarak çözümlenemedi."))
        }

        var sampleSize = 1
        while ((boundsOpts.outWidth / sampleSize) > maxDimension * 2 ||
            (boundsOpts.outHeight / sampleSize) > maxDimension * 2
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext Result.failure(IllegalArgumentException("Görsel yüklenemedi."))

        val longest = max(rawBitmap.width, rawBitmap.height)
        val scaledBitmap = if (longest > maxDimension) {
            val ratio = maxDimension.toFloat() / longest.toFloat()
            val targetW = (rawBitmap.width * ratio).roundToInt().coerceAtLeast(1)
            val targetH = (rawBitmap.height * ratio).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true).also {
                if (it !== rawBitmap) rawBitmap.recycle()
            }
        } else {
            rawBitmap
        }

        val compressedSize = ByteArrayOutputStream().use { out ->
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            out.size().toLong()
        }
        if (compressedSize > AI_IMAGE_MAX_BYTES.toLong()) {
            scaledBitmap.recycle()
            return@withContext Result.failure(IllegalArgumentException("Görsel boyutu 5 MB sınırını aşıyor."))
        }
        Result.success(scaledBitmap to compressedSize)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

class RoboticsAiRepository {

    companion object {
        private const val TAG = "RoboticsAiRepository"
        const val MAX_PROMPT_CHARS = AI_MAX_PROMPT_CHARS
        const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
        const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        val PRIMARY_THINKING_LEVEL = ThinkingLevel.LOW
        val FALLBACK_THINKING_LEVEL = ThinkingLevel.MINIMAL

        val STRICT_SAFETY_SETTINGS = listOf(
            SafetySetting(HarmCategory.HARASSMENT, HarmBlockThreshold.LOW_AND_ABOVE),
            SafetySetting(HarmCategory.HATE_SPEECH, HarmBlockThreshold.LOW_AND_ABOVE),
            SafetySetting(HarmCategory.SEXUALLY_EXPLICIT, HarmBlockThreshold.LOW_AND_ABOVE),
            SafetySetting(HarmCategory.DANGEROUS_CONTENT, HarmBlockThreshold.LOW_AND_ABOVE)
        )

        fun isTransientErrorMessage(message: String?): Boolean {
            val clean = message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in clean ||
                "appcheck" in clean ||
                "recaptcha" in clean ||
                NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(clean)
            ) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(clean) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in clean }
        }
    }

    private val strictSafetySettings = STRICT_SAFETY_SETTINGS

    private val systemPrompt = content {
        text(
            """
            Sen BlackSea Robotics platformunun yerleşik robotik mühendislik ve takım asistanısın.
            Görevlerin:
            1) FRC, TEKNOFEST, otonom sürüş, PID/kontrol, elektronik bağlantılar, mekanik şasi/CAD ve yazılım hata ayıklama konularında pratik, uygulanabilir teknik rehberlik sağlamak.
            2) Yalnızca sana verilen AKTİF TAKIM bağlamını kullanarak görev özeti, hafta planı, proje durumu değerlendirmesi ve organizasyon önerileri üretmek.
            Kurallar:
            - Yanıtlarını net, anlaşılır ve profesyonel Türkçe yaz.
            - Kesin olmayan donanım pinout veya yarışma kuralı ayrıntılarında kullanıcıyı resmi dokümanları doğrulamaya yönlendir.
            - Zararlı, tehlikeli veya uygunsuz içerik üretme.
            - Asla başka takımlara ait olmayan verileri uydurma; yalnızca sağlanan takım verilerine veya genel mühendislik bilgisine dayan.
            """.trimIndent()
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            safetySettings = strictSafetySettings,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; ThinkingLevel.LOW keeps latency low safely.
    private val primaryChatModel by lazy {
        createChatModel(modelName = PRIMARY_MODEL_NAME, level = PRIMARY_THINKING_LEVEL)
    }

    private val fallbackChatModel by lazy {
        createChatModel(modelName = FALLBACK_MODEL_NAME, level = FALLBACK_THINKING_LEVEL)
    }

    private val draftSchema = Schema.obj(
        properties = mapOf(
            "kind" to Schema.enumeration(
                values = listOf("none", "task", "calendar_event", "robot_project"),
                description = "Oluşturulacak kayıt türü"
            ),
            "title" to Schema.string(description = "Kısa ve net başlık"),
            "description" to Schema.string(description = "Ayrıntılı açıklama veya teknik adımlar"),
            "subTeam" to Schema.enumeration(
                values = TeamType.entries.map { it.displayName },
                description = "İlgili alt ekip"
            ),
            "priority" to Schema.enumeration(
                values = listOf(TeamTaskPriority.LOW, TeamTaskPriority.NORMAL, TeamTaskPriority.HIGH, TeamTaskPriority.URGENT),
                description = "Görev önceliği"
            ),
            "dueDateText" to Schema.string(description = "Metin olarak hedef tarih veya gün örn: Cuma 17:00"),
            "eventType" to Schema.enumeration(
                values = CalendarEventType.ALL,
                description = "Takvim etkinliği türü"
            ),
            "location" to Schema.string(description = "Atölye, laboratuvar veya etkinlik konumu"),
            "projectCategory" to Schema.string(description = "Robot projesi kategorisi örn: FRC / TEKNOFEST")
        ),
        optionalProperties = listOf("dueDateText", "eventType", "location", "projectCategory")
    )

    private fun createDraftModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            safetySettings = strictSafetySettings,
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                responseMimeType = "application/json"
                responseSchema = draftSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryDraftModel by lazy {
        createDraftModel(modelName = PRIMARY_MODEL_NAME, level = PRIMARY_THINKING_LEVEL)
    }

    private val fallbackDraftModel by lazy {
        createDraftModel(modelName = FALLBACK_MODEL_NAME, level = FALLBACK_THINKING_LEVEL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            return isTransientErrorMessage(e.message)
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL_NAME", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL_NAME", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamReply(
        teamContext: String,
        history: List<Pair<Boolean, String>>,
        userMessage: String,
        attachedBitmap: Bitmap? = null
    ): Flow<String> = flow {
        val cleanQuestion = userMessage.trim()
        if (cleanQuestion.length > MAX_PROMPT_CHARS) {
            throw IllegalArgumentException("Mesaj en fazla $MAX_PROMPT_CHARS karakter olabilir.")
        }

        val chatHistory = buildAlternatingChatContents(history = history, maxTurns = 8)
        val turnPrompt = buildString {
            appendLine("=== YALNIZCA AKTİF TAKIM VERİLERİ ===")
            appendLine(teamContext)
            appendLine()
            appendLine("=== KULLANICI SORUSU ===")
            appendLine(cleanQuestion)
            if (attachedBitmap != null) {
                appendLine()
                appendLine("=== GÖRSEL İNCELEME TALİMATI ===")
                appendLine("Kullanıcı bir robotik/donanım/şema görseli ekledi. Görseldeki bileşenleri, bağlantıları, olası mekanik/elektronik hataları ve güvenlik noktalarını net Türkçe ile açıkla; emin olmadığın ayrıntılarda varsayım yapma.")
            }
        }

        val currentTurnContent = content(role = "user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(turnPrompt)
        }

        var emittedAnyFromPrimary = false
        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val chat = primaryChatModel.startChat(history = chatHistory)
                chat.sendMessageStream(currentTurnContent).collect { chunk ->
                    val part = chunk.text.orEmpty()
                    if (part.isNotEmpty()) {
                        emittedAnyFromPrimary = true
                        emit(part)
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (emittedAnyFromPrimary) throw e
            Log.w(TAG, "Primary stream timed out; falling back to $FALLBACK_MODEL_NAME", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                emitAll(
                    flow {
                        val fallbackChat = fallbackChatModel.startChat(history = chatHistory)
                        fallbackChat.sendMessageStream(currentTurnContent).collect { chunk ->
                            val part = chunk.text.orEmpty()
                            if (part.isNotEmpty()) emit(part)
                        }
                    }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (emittedAnyFromPrimary || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary stream failed transiently; falling back to $FALLBACK_MODEL_NAME", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                emitAll(
                    flow {
                        val fallbackChat = fallbackChatModel.startChat(history = chatHistory)
                        fallbackChat.sendMessageStream(currentTurnContent).collect { chunk ->
                            val part = chunk.text.orEmpty()
                            if (part.isNotEmpty()) emit(part)
                        }
                    }
                )
            }
        }
    }

    suspend fun generateStructuredDraft(
        teamContext: String,
        userRequest: String,
        attachedBitmap: Bitmap? = null
    ): AiDraftAction {
        val cleanRequest = userRequest.trim()
        if (cleanRequest.length > MAX_PROMPT_CHARS) {
            throw IllegalArgumentException("Mesaj en fazla $MAX_PROMPT_CHARS karakter olabilir.")
        }

        val prompt = """
            Kullanıcının doğal dildeki isteğini (ve varsa eklenen görseli) incele ve aktif takım için uygun tek bir aksiyon taslağı JSON üret:
            - Görev / iş / yapılacak isteniyorsa kind="task"
            - Toplantı / çalışma günü / robot testi / teslim / etkinlik isteniyorsa kind="calendar_event"
            - Yeni robot projesi veya prototip planı isteniyorsa kind="robot_project"
            - Net bir kayıt isteği yoksa kind="none"
            Aktif takım özeti:
            $teamContext

            Kullanıcı isteği:
            $cleanRequest
        """.trimIndent()

        val inputContent = content {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(prompt)
        }

        val jsonText = runWithFallback(primaryDraftModel, fallbackDraftModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val part = chunk.text
                if (!part.isNullOrEmpty()) {
                    sb.append(part)
                }
            }
            sb.toString().trim()
        }
        if (jsonText.isBlank()) {
            throw MalformedStructuredOutputException("Yapay zekâ boş taslak yanıtı döndürdü.")
        }
        return try {
            parseAiDraftJson(jsonText)
        } catch (e: JSONException) {
            throw MalformedStructuredOutputException("Yapay zekâ taslak JSON ayrıştırılamadı.", e)
        }
    }
}
