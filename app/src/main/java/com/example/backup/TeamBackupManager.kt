package com.example.backup

import com.example.model.TeamCategory
import com.example.model.TeamLogoPreset
import org.json.JSONArray
import org.json.JSONObject

/**
 * Portable, validated JSON backup schema for Blacksea Robotics teams.
 *
 * Security invariants:
 * - Zero storage permissions required (used via Android SAF CreateDocument / OpenDocument).
 * - Never trusts imported `teamId`, `founderId`, `isMainTeam`, `status`, or admin roles.
 * - On import, all records are rebound strictly to the newly created team owned by the caller.
 * - Enforces maximum file size, item counts, and string length limits.
 */
data class BackupTeamMetadata(
    val name: String = "",
    val shortCode: String = "",
    val teamCategory: String = TeamCategory.SCHOOL,
    val competition: String = "",
    val schoolName: String = "",
    val city: String = "",
    val description: String = "",
    val motto: String = "",
    val logoKey: String = TeamLogoPreset.SHIELD.key,
    val accentColorHex: String = "#0284C7"
)

data class BackupRecord(
    val id: String,
    val fields: Map<String, Any?>
)

data class BackupRoomRecord(
    val id: String,
    val fields: Map<String, Any?>,
    val messages: List<BackupRecord> = emptyList()
)

data class BackupIdeaRecord(
    val id: String,
    val fields: Map<String, Any?>,
    val comments: List<BackupRecord> = emptyList()
)

data class BackupTaskRecord(
    val id: String,
    val fields: Map<String, Any?>,
    val comments: List<BackupRecord> = emptyList()
)

data class BackupProjectRecord(
    val id: String,
    val fields: Map<String, Any?>,
    val testLogs: List<BackupRecord> = emptyList(),
    val activity: List<BackupRecord> = emptyList()
)

data class TeamBackupData(
    val formatVersion: Int = TeamBackupManager.CURRENT_FORMAT_VERSION,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val team: BackupTeamMetadata,
    val rooms: List<BackupRoomRecord> = emptyList(),
    val ideas: List<BackupIdeaRecord> = emptyList(),
    val announcements: List<BackupRecord> = emptyList(),
    val tasks: List<BackupTaskRecord> = emptyList(),
    val projects: List<BackupProjectRecord> = emptyList(),
    val calendarEvents: List<BackupRecord> = emptyList(),
    val competitions: List<BackupRecord> = emptyList(),
    val inventory: List<BackupRecord> = emptyList(),
    val inventoryLogs: List<BackupRecord> = emptyList(),
    val filesMetadata: List<BackupRecord> = emptyList()
) {
    fun totalRecordCount(): Int =
        rooms.size +
            rooms.sumOf { it.messages.size } +
            ideas.size +
            ideas.sumOf { it.comments.size } +
            announcements.size +
            tasks.size +
            tasks.sumOf { it.comments.size } +
            projects.size +
            projects.sumOf { it.testLogs.size + it.activity.size } +
            calendarEvents.size +
            competitions.size +
            inventory.size +
            inventoryLogs.size +
            filesMetadata.size

    fun summaryLine(): String {
        val parts = mutableListOf<String>()
        if (rooms.isNotEmpty()) parts.add("${rooms.size} oda")
        if (tasks.isNotEmpty()) parts.add("${tasks.size} görev")
        if (ideas.isNotEmpty()) parts.add("${ideas.size} fikir")
        if (announcements.isNotEmpty()) parts.add("${announcements.size} duyuru")
        if (projects.isNotEmpty()) parts.add("${projects.size} proje")
        if (inventory.isNotEmpty()) parts.add("${inventory.size} envanter")
        if (calendarEvents.isNotEmpty()) parts.add("${calendarEvents.size} etkinlik")
        if (competitions.isNotEmpty()) parts.add("${competitions.size} yarışma")
        if (filesMetadata.isNotEmpty()) parts.add("${filesMetadata.size} materyal")
        return if (parts.isEmpty()) "Takım bilgileri" else parts.joinToString(", ")
    }
}

data class TeamBackupImportReport(
    val restoredCount: Int,
    val skippedCount: Int = 0
)

object TeamBackupManager {
    const val FORMAT_IDENTIFIER = "blacksea_team_backup"
    const val CURRENT_FORMAT_VERSION = 1
    const val MAX_BACKUP_BYTES = 5 * 1024 * 1024
    const val MAX_COLLECTION_ITEMS = 500
    const val MAX_NESTED_ITEMS = 300
    private const val MAX_STRING_LEN = 2000
    private const val MAX_ID_LEN = 80

    private val FORBIDDEN_FIELD_KEYS = setOf(
        "founderId", "founderEmail", "isMainTeam", "isTeamAdmin",
        "isSuperAdmin", "isPlatformAdmin", "role", "roles", "reviewedBy",
        "moderationReason", "rejectionReason", "gracePeriodEndsAtMs", "graceReason"
    )

    fun serialize(backup: TeamBackupData): String {
        val root = JSONObject()
        root.put("format", FORMAT_IDENTIFIER)
        root.put("formatVersion", CURRENT_FORMAT_VERSION)
        root.put("exportedAtMs", backup.exportedAtMs)

        val teamObj = JSONObject().apply {
            put("name", backup.team.name.take(80))
            put("shortCode", backup.team.shortCode.take(12))
            put("teamCategory", TeamCategory.normalize(backup.team.teamCategory))
            put("competition", backup.team.competition.take(100))
            put("schoolName", backup.team.schoolName.take(100))
            put("city", backup.team.city.take(60))
            put("description", backup.team.description.take(500))
            put("motto", backup.team.motto.take(120))
            put("logoKey", backup.team.logoKey.take(40))
            put("accentColorHex", backup.team.accentColorHex.take(12))
        }
        root.put("team", teamObj)

        root.put("rooms", JSONArray().apply {
            backup.rooms.take(MAX_COLLECTION_ITEMS).forEach { room ->
                put(JSONObject().apply {
                    put("id", sanitizeDocId(room.id, "room"))
                    put("fields", mapToJson(room.fields))
                    put("messages", recordsToJson(room.messages.take(MAX_NESTED_ITEMS)))
                })
            }
        })
        root.put("ideas", JSONArray().apply {
            backup.ideas.take(MAX_COLLECTION_ITEMS).forEach { idea ->
                put(JSONObject().apply {
                    put("id", sanitizeDocId(idea.id, "idea"))
                    put("fields", mapToJson(idea.fields))
                    put("comments", recordsToJson(idea.comments.take(MAX_NESTED_ITEMS)))
                })
            }
        })
        root.put("announcements", recordsToJson(backup.announcements.take(MAX_COLLECTION_ITEMS)))
        root.put("tasks", JSONArray().apply {
            backup.tasks.take(MAX_COLLECTION_ITEMS).forEach { task ->
                put(JSONObject().apply {
                    put("id", sanitizeDocId(task.id, "task"))
                    put("fields", mapToJson(task.fields))
                    put("comments", recordsToJson(task.comments.take(MAX_NESTED_ITEMS)))
                })
            }
        })
        root.put("projects", JSONArray().apply {
            backup.projects.take(MAX_COLLECTION_ITEMS).forEach { project ->
                put(JSONObject().apply {
                    put("id", sanitizeDocId(project.id, "project"))
                    put("fields", mapToJson(project.fields))
                    put("testLogs", recordsToJson(project.testLogs.take(MAX_NESTED_ITEMS)))
                    put("activity", recordsToJson(project.activity.take(MAX_NESTED_ITEMS)))
                })
            }
        })
        root.put("calendarEvents", recordsToJson(backup.calendarEvents.take(MAX_COLLECTION_ITEMS)))
        root.put("competitions", recordsToJson(backup.competitions.take(MAX_COLLECTION_ITEMS)))
        root.put("inventory", recordsToJson(backup.inventory.take(MAX_COLLECTION_ITEMS)))
        root.put("inventoryLogs", recordsToJson(backup.inventoryLogs.take(MAX_COLLECTION_ITEMS)))
        root.put("filesMetadata", recordsToJson(backup.filesMetadata.take(MAX_COLLECTION_ITEMS)))
        return root.toString(2)
    }

    fun parseAndValidate(rawJson: String): Result<TeamBackupData> {
        val bytes = rawJson.toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Yedek dosyası boş."))
        }
        if (bytes.size > MAX_BACKUP_BYTES) {
            return Result.failure(IllegalArgumentException("Yedek dosyası çok büyük (en fazla 5 MB desteklenir)."))
        }
        return try {
            val root = JSONObject(rawJson)
            val format = root.optString("format", "")
            if (format != FORMAT_IDENTIFIER) {
                return Result.failure(IllegalArgumentException("Geçersiz yedek dosyası formatı."))
            }
            val version = root.optInt("formatVersion", 0)
            if (version !in 1..CURRENT_FORMAT_VERSION) {
                return Result.failure(IllegalArgumentException("Desteklenmeyen yedek sürümü: v$version"))
            }
            val teamObj = root.optJSONObject("team")
                ?: return Result.failure(IllegalArgumentException("Yedek dosyasında takım bilgileri bulunamadı."))

            val teamName = teamObj.optString("name", "").trim().take(80)
            if (teamName.length < 2) {
                return Result.failure(IllegalArgumentException("Yedek dosyasındaki takım adı geçersiz."))
            }
            val rawColor = teamObj.optString("accentColorHex", "#0284C7").trim()
            val safeColor = if (rawColor.matches(Regex("^#[0-9A-Fa-f]{6}$"))) rawColor else "#0284C7"

            val metadata = BackupTeamMetadata(
                name = teamName,
                shortCode = teamObj.optString("shortCode", "").trim().uppercase().take(12),
                teamCategory = TeamCategory.normalize(teamObj.optString("teamCategory", TeamCategory.SCHOOL)),
                competition = teamObj.optString("competition", "").trim().take(100),
                schoolName = teamObj.optString("schoolName", "").trim().take(100),
                city = teamObj.optString("city", "").trim().take(60),
                description = teamObj.optString("description", "").trim().take(500),
                motto = teamObj.optString("motto", "").trim().take(120),
                logoKey = teamObj.optString("logoKey", TeamLogoPreset.SHIELD.key).trim().take(40)
                    .ifBlank { TeamLogoPreset.SHIELD.key },
                accentColorHex = safeColor
            )

            val rooms = parseRooms(root.optJSONArray("rooms"))
            val ideas = parseIdeas(root.optJSONArray("ideas"))
            val tasks = parseTasks(root.optJSONArray("tasks"))
            val projects = parseProjects(root.optJSONArray("projects"))

            Result.success(
                TeamBackupData(
                    formatVersion = version,
                    exportedAtMs = root.optLong("exportedAtMs", 0L).coerceAtLeast(0L),
                    team = metadata,
                    rooms = rooms,
                    ideas = ideas,
                    announcements = parseRecords(root.optJSONArray("announcements"), MAX_COLLECTION_ITEMS),
                    tasks = tasks,
                    projects = projects,
                    calendarEvents = parseRecords(root.optJSONArray("calendarEvents"), MAX_COLLECTION_ITEMS),
                    competitions = parseRecords(root.optJSONArray("competitions"), MAX_COLLECTION_ITEMS),
                    inventory = parseRecords(root.optJSONArray("inventory"), MAX_COLLECTION_ITEMS),
                    inventoryLogs = parseRecords(root.optJSONArray("inventoryLogs"), MAX_COLLECTION_ITEMS),
                    filesMetadata = parseRecords(root.optJSONArray("filesMetadata"), MAX_COLLECTION_ITEMS)
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Yedek dosyası okunamadı veya bozuk: ${e.message ?: "JSON hatası"}"))
        }
    }

    /**
     * Rewrites all team-scoped identity fields to safely import a backup record into [targetTeamId].
     * Never allows imported records to impersonate platform admins or point at another team.
     */
    fun sanitizeFieldsForTargetTeam(
        fields: Map<String, Any?>,
        targetTeamId: String,
        actorUserId: String,
        actorName: String,
        authorIdKey: String? = null,
        authorNameKey: String? = null
    ): Map<String, Any> {
        val result = linkedMapOf<String, Any>()
        fields.forEach { (key, value) ->
            if (key.isBlank() || key in FORBIDDEN_FIELD_KEYS) return@forEach
            if (key == "createdAt" || key == "updatedAt" || key == "editedAt") return@forEach
            val sanitized = sanitizeValue(value) ?: return@forEach
            result[key] = sanitized
        }
        result["teamId"] = targetTeamId
        if (!authorIdKey.isNullOrBlank()) {
            result[authorIdKey] = actorUserId
        }
        if (!authorNameKey.isNullOrBlank()) {
            result[authorNameKey] = actorName
        }
        return result
    }

    fun suggestedFileName(teamShortCode: String, teamName: String): String {
        val base = (teamShortCode.ifBlank { teamName })
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(24)
            .ifBlank { "takim" }
        return "blacksea_yedek_${base}.json"
    }

    fun sanitizeDocId(rawId: String, fallbackPrefix: String): String {
        val clean = rawId.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").take(MAX_ID_LEN)
        return if (clean.length >= 2) clean else "${fallbackPrefix}_${System.nanoTime() % 1_000_000}"
    }

    private fun recordsToJson(records: List<BackupRecord>): JSONArray {
        val array = JSONArray()
        records.forEach { record ->
            array.put(JSONObject().apply {
                put("id", sanitizeDocId(record.id, "rec"))
                put("fields", mapToJson(record.fields))
            })
        }
        return array
    }

    private fun mapToJson(map: Map<String, Any?>): JSONObject {
        val obj = JSONObject()
        map.forEach { (key, value) ->
            if (key in FORBIDDEN_FIELD_KEYS) return@forEach
            val jsonValue = toJsonValue(value)
            if (jsonValue != null) {
                obj.put(key, jsonValue)
            }
        }
        return obj
    }

    private fun toJsonValue(value: Any?): Any? = when (value) {
        null -> null
        is Boolean -> value
        is Int -> value.toLong()
        is Long -> value
        is Float -> if (value.isFinite()) value.toDouble() else 0.0
        is Double -> if (value.isFinite()) value else 0.0
        is String -> value.take(MAX_STRING_LEN)
        is List<*> -> JSONArray().apply {
            value.take(100).forEach { item ->
                val v = toJsonValue(item)
                if (v != null) put(v)
            }
        }
        is Map<*, *> -> JSONObject().apply {
            value.entries.take(50).forEach { (k, v) ->
                val keyStr = k?.toString()?.take(60) ?: return@forEach
                val safeV = toJsonValue(v)
                if (safeV != null) put(keyStr, safeV)
            }
        }
        else -> null // Timestamps & Firestore references are intentionally excluded and regenerated on import
    }

    private fun parseRooms(arr: JSONArray?): List<BackupRoomRecord> {
        if (arr == null) return emptyList()
        val count = minOf(arr.length(), MAX_COLLECTION_ITEMS)
        val out = mutableListOf<BackupRoomRecord>()
        for (i in 0 until count) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = sanitizeDocId(obj.optString("id", ""), "room_$i")
            val fields = jsonToMap(obj.optJSONObject("fields"))
            val messages = parseRecords(obj.optJSONArray("messages"), MAX_NESTED_ITEMS)
            out.add(BackupRoomRecord(id = id, fields = fields, messages = messages))
        }
        return out
    }

    private fun parseIdeas(arr: JSONArray?): List<BackupIdeaRecord> {
        if (arr == null) return emptyList()
        val count = minOf(arr.length(), MAX_COLLECTION_ITEMS)
        val out = mutableListOf<BackupIdeaRecord>()
        for (i in 0 until count) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = sanitizeDocId(obj.optString("id", ""), "idea_$i")
            out.add(
                BackupIdeaRecord(
                    id = id,
                    fields = jsonToMap(obj.optJSONObject("fields")),
                    comments = parseRecords(obj.optJSONArray("comments"), MAX_NESTED_ITEMS)
                )
            )
        }
        return out
    }

    private fun parseTasks(arr: JSONArray?): List<BackupTaskRecord> {
        if (arr == null) return emptyList()
        val count = minOf(arr.length(), MAX_COLLECTION_ITEMS)
        val out = mutableListOf<BackupTaskRecord>()
        for (i in 0 until count) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = sanitizeDocId(obj.optString("id", ""), "task_$i")
            out.add(
                BackupTaskRecord(
                    id = id,
                    fields = jsonToMap(obj.optJSONObject("fields")),
                    comments = parseRecords(obj.optJSONArray("comments"), MAX_NESTED_ITEMS)
                )
            )
        }
        return out
    }

    private fun parseProjects(arr: JSONArray?): List<BackupProjectRecord> {
        if (arr == null) return emptyList()
        val count = minOf(arr.length(), MAX_COLLECTION_ITEMS)
        val out = mutableListOf<BackupProjectRecord>()
        for (i in 0 until count) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = sanitizeDocId(obj.optString("id", ""), "project_$i")
            out.add(
                BackupProjectRecord(
                    id = id,
                    fields = jsonToMap(obj.optJSONObject("fields")),
                    testLogs = parseRecords(obj.optJSONArray("testLogs"), MAX_NESTED_ITEMS),
                    activity = parseRecords(obj.optJSONArray("activity"), MAX_NESTED_ITEMS)
                )
            )
        }
        return out
    }

    private fun parseRecords(arr: JSONArray?, maxItems: Int): List<BackupRecord> {
        if (arr == null) return emptyList()
        val count = minOf(arr.length(), maxItems)
        val out = mutableListOf<BackupRecord>()
        for (i in 0 until count) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = sanitizeDocId(obj.optString("id", ""), "rec_$i")
            out.add(BackupRecord(id = id, fields = jsonToMap(obj.optJSONObject("fields"))))
        }
        return out
    }

    private fun jsonToMap(obj: JSONObject?): Map<String, Any?> {
        if (obj == null) return emptyMap()
        val map = linkedMapOf<String, Any?>()
        val keys = obj.keys()
        var count = 0
        while (keys.hasNext() && count < 60) {
            val key = keys.next()
            if (key in FORBIDDEN_FIELD_KEYS) continue
            val v = obj.opt(key)
            val sanitized = sanitizeJsonValue(v) ?: continue
            map[key.take(60)] = sanitized
            count++
        }
        return map
    }

    private fun sanitizeJsonValue(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is Boolean -> v
        is Int -> v.toLong()
        is Long -> v
        is Double -> if (v.isFinite()) v else 0.0
        is String -> v.take(MAX_STRING_LEN)
        is JSONArray -> {
            val list = mutableListOf<Any>()
            for (i in 0 until minOf(v.length(), 100)) {
                val item = sanitizeJsonValue(v.opt(i))
                if (item != null) list.add(item)
            }
            list
        }
        is JSONObject -> {
            val nested = linkedMapOf<String, Any>()
            val keys = v.keys()
            var count = 0
            while (keys.hasNext() && count < 50) {
                val k = keys.next()
                val nestedV = sanitizeJsonValue(v.opt(k))
                if (nestedV != null) nested[k.take(60)] = nestedV
                count++
            }
            nested
        }
        else -> null
    }

    private fun sanitizeValue(v: Any?): Any? = when (v) {
        null -> null
        is Boolean -> v
        is Int -> v.toLong()
        is Long -> v
        is Double -> if (v.isFinite()) v else 0.0
        is String -> v.take(MAX_STRING_LEN)
        is List<*> -> v.take(100).mapNotNull { sanitizeValue(it) }
        is Map<*, *> -> v.entries.take(50).mapNotNull { (k, valItem) ->
            val key = k?.toString()?.take(60) ?: return@mapNotNull null
            val safe = sanitizeValue(valItem) ?: return@mapNotNull null
            key to safe
        }.toMap()
        else -> null
    }
}
