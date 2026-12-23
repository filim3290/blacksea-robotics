package com.example.notifications

import android.content.Context

/**
 * Per-user local notification category preferences and reminder deduplication store.
 */
data class NotificationCategorySettings(
    val chatEnabled: Boolean = true,
    val tasksEnabled: Boolean = true,
    val calendarEnabled: Boolean = true,
    val inventoryEnabled: Boolean = true,
    val announcementsEnabled: Boolean = true,
    val systemEnabled: Boolean = true,
    val updatesEnabled: Boolean = true
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "announcements" to announcementsEnabled,
        "teamNotifications" to announcementsEnabled,
        "taskNotifications" to tasksEnabled,
        "eventNotifications" to calendarEnabled,
        "systemNotifications" to systemEnabled,
        "chatNotifications" to chatEnabled,
        "inventoryNotifications" to inventoryEnabled,
        "updateNotifications" to updatesEnabled
    )

    companion object {
        fun fromFirestoreMap(map: Map<String, Any?>?): NotificationCategorySettings {
            if (map == null) return NotificationCategorySettings()
            val teamOrAnnounce = (map["announcements"] as? Boolean)
                ?: (map["teamNotifications"] as? Boolean)
                ?: true
            return NotificationCategorySettings(
                chatEnabled = (map["chatNotifications"] as? Boolean) ?: true,
                tasksEnabled = (map["taskNotifications"] as? Boolean) ?: true,
                calendarEnabled = (map["eventNotifications"] as? Boolean) ?: true,
                inventoryEnabled = (map["inventoryNotifications"] as? Boolean) ?: true,
                announcementsEnabled = teamOrAnnounce,
                systemEnabled = (map["systemNotifications"] as? Boolean) ?: true,
                updatesEnabled = (map["updateNotifications"] as? Boolean) ?: true
            )
        }
    }
}

object NotificationCategoryKey {
    const val ALL = "all"
    const val TASKS = "tasks"
    const val CALENDAR = "calendar"
    const val INVENTORY = "inventory"
    const val CHAT = "chat"
    const val ANNOUNCEMENTS = "announcements"
    const val SYSTEM = "system"
    const val UPDATES = "updates"

    fun categoryForType(type: String?): String {
        return when (type?.trim()?.lowercase().orEmpty()) {
            "task", "task_assigned", "task_updated", "task_overdue" -> TASKS
            "calendar_event", "event", "competition_reminder" -> CALENDAR
            "low_stock" -> INVENTORY
            "message", "file" -> CHAT
            "system" -> SYSTEM
            "update" -> UPDATES
            else -> ANNOUNCEMENTS
        }
    }

    fun displayName(category: String): String = when (category) {
        TASKS -> "Görevler"
        CALENDAR -> "Takvim & Yarışma"
        INVENTORY -> "Envanter"
        CHAT -> "Sohbet & Dosya"
        ANNOUNCEMENTS -> "Duyuru & Takım"
        SYSTEM -> "Sistem"
        UPDATES -> "Güncellemeler"
        else -> "Tümü"
    }
}

object NotificationPreferences {
    private const val PREFS_NAME = "bsr_notif_category_prefs"
    private const val REMINDER_DEDUPE_MS = 24L * 60L * 60L * 1000L

    private fun key(userId: String, category: String): String {
        val cleanUid = userId.trim().ifBlank { "default" }
        return "${cleanUid}_cat_$category"
    }

    fun getSettings(context: Context, userId: String): NotificationCategorySettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return NotificationCategorySettings(
            chatEnabled = prefs.getBoolean(key(userId, NotificationCategoryKey.CHAT), true),
            tasksEnabled = prefs.getBoolean(key(userId, NotificationCategoryKey.TASKS), true),
            calendarEnabled = prefs.getBoolean(key(userId, NotificationCategoryKey.CALENDAR), true),
            inventoryEnabled = prefs.getBoolean(key(userId, NotificationCategoryKey.INVENTORY), true),
            announcementsEnabled = prefs.getBoolean(key(userId, NotificationCategoryKey.ANNOUNCEMENTS), true),
            systemEnabled = prefs.getBoolean(key(userId, NotificationCategoryKey.SYSTEM), true),
            updatesEnabled = prefs.getBoolean(key(userId, NotificationCategoryKey.UPDATES), true)
        )
    }

    fun saveSettings(context: Context, userId: String, settings: NotificationCategorySettings) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(key(userId, NotificationCategoryKey.CHAT), settings.chatEnabled)
            .putBoolean(key(userId, NotificationCategoryKey.TASKS), settings.tasksEnabled)
            .putBoolean(key(userId, NotificationCategoryKey.CALENDAR), settings.calendarEnabled)
            .putBoolean(key(userId, NotificationCategoryKey.INVENTORY), settings.inventoryEnabled)
            .putBoolean(key(userId, NotificationCategoryKey.ANNOUNCEMENTS), settings.announcementsEnabled)
            .putBoolean(key(userId, NotificationCategoryKey.SYSTEM), settings.systemEnabled)
            .putBoolean(key(userId, NotificationCategoryKey.UPDATES), settings.updatesEnabled)
            .apply()
    }

    fun isTypeEnabled(settings: NotificationCategorySettings, type: String?): Boolean {
        return when (NotificationCategoryKey.categoryForType(type)) {
            NotificationCategoryKey.CHAT -> settings.chatEnabled
            NotificationCategoryKey.TASKS -> settings.tasksEnabled
            NotificationCategoryKey.CALENDAR -> settings.calendarEnabled
            NotificationCategoryKey.INVENTORY -> settings.inventoryEnabled
            NotificationCategoryKey.SYSTEM -> settings.systemEnabled
            NotificationCategoryKey.UPDATES -> settings.updatesEnabled
            else -> settings.announcementsEnabled
        }
    }

    fun isCategoryEnabledForType(context: Context, userId: String, type: String?): Boolean {
        val normalized = type?.trim()?.lowercase().orEmpty()
        // Never silence mandatory team moderation, support, or approval workflow alerts
        if (normalized in setOf(
                "member_pending",
                "member_appeal",
                "team_application_pending",
                "team_application_approved",
                "team_application_rejected",
                "team_suspended",
                "team_under_review",
                "team_resumed",
                "team_appeal",
                "support_ticket",
                "support_reply",
                "access_revoked"
            )
        ) {
            return true
        }
        return isTypeEnabled(getSettings(context, userId), type)
    }

    /**
     * Prevents repeated overdue/competition/low-stock reminder alerts within a 24h window.
     */
    fun shouldEmitDeduplicatedReminder(
        context: Context,
        userId: String,
        dedupeKey: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (dedupeKey.isBlank()) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fullKey = "${userId.trim().ifBlank { "default" }}_rem_$dedupeKey"
        val lastMs = prefs.getLong(fullKey, 0L)
        if (nowMs - lastMs < REMINDER_DEDUPE_MS) {
            return false
        }
        prefs.edit().putLong(fullKey, nowMs).apply()
        return true
    }
}
