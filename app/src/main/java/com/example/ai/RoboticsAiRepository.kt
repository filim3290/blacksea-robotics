package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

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
 * team's workspace data.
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
        private const val MODEL_NAME = "gemini-3.8-flash"
        private const val TIMEOUT_MS = 60_000L
    }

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
            - Asla başka takımlara ait olmayan verileri uydurma; yalnızca sağlanan takım verilerine veya genel mühendislik bilgisine dayan.
            """.trimIndent()
        )
    }

    private val chatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            systemInstruction = systemPrompt
        )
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

    private val draftModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = draftSchema
            }
        )
    }

    fun streamReply(
        teamContext: String,
        history: List<Pair<Boolean, String>>,
        userMessage: String,
        attachedBitmap: Bitmap? = null
    ): Flow<String> = flow {
        val prompt = buildString {
            appendLine("=== YALNIZCA AKTİF TAKIM VERİLERİ ===")
            appendLine(teamContext)
            if (history.isNotEmpty()) {
                appendLine()
                appendLine("=== SON SOHBET GEÇMİŞİ ===")
                history.takeLast(6).forEach { (isUser, msg) ->
                    appendLine("${if (isUser) "Üye" else "Asistan"}: ${msg.take(600)}")
                }
            }
            appendLine()
            appendLine("=== KULLANICI SORUSU ===")
            appendLine(userMessage.trim())
            if (attachedBitmap != null) {
                appendLine()
                appendLine("=== GÖRSEL İNCELEME TALİMATI ===")
                appendLine("Kullanıcı bir robotik/donanım/şema görseli ekledi. Görseldeki bileşenleri, bağlantıları, olası mekanik/elektronik hataları ve güvenlik noktalarını net Türkçe ile açıkla; emin olmadığın ayrıntılarda varsayım yapma.")
            }
        }

        val inputContent = content {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(prompt)
        }

        withTimeout(TIMEOUT_MS) {
            chatModel.generateContentStream(inputContent).collect { chunk ->
                val part = chunk.text.orEmpty()
                if (part.isNotEmpty()) {
                    emit(part)
                }
            }
        }
    }

    suspend fun generateStructuredDraft(
        teamContext: String,
        userRequest: String,
        attachedBitmap: Bitmap? = null
    ): AiDraftAction {
        val prompt = """
            Kullanıcının doğal dildeki isteğini (ve varsa eklenen görseli) incele ve aktif takım için uygun tek bir aksiyon taslağı JSON üret:
            - Görev / iş / yapılacak isteniyorsa kind="task"
            - Toplantı / çalışma günü / robot testi / teslim / etkinlik isteniyorsa kind="calendar_event"
            - Yeni robot projesi veya prototip planı isteniyorsa kind="robot_project"
            - Net bir kayıt isteği yoksa kind="none"
            Aktif takım özeti:
            $teamContext

            Kullanıcı isteği:
            ${userRequest.trim()}
        """.trimIndent()

        val inputContent = content {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(prompt)
        }

        val response = withTimeout(TIMEOUT_MS) {
            draftModel.generateContent(inputContent)
        }
        val jsonText = response.text ?: throw IllegalStateException("Yapay zekâ boş taslak yanıtı döndürdü.")
        return parseAiDraftJson(jsonText)
    }
}
