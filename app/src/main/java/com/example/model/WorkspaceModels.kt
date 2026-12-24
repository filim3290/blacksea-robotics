package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.concurrent.TimeUnit

// =========================================================
// TASK COMMENTS (teams/{teamId}/tasks/{taskId}/comments)
// =========================================================

@Keep
@IgnoreExtraProperties
data class TaskComment(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val taskId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorRoles: List<String> = emptyList(),
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// =========================================================
// ROBOT LABORATUVARI (teams/{teamId}/projects/{projectId})
// =========================================================

object RobotProjectStatus {
    const val PLANNING = "planning"
    const val IN_PROGRESS = "in_progress"
    const val IN_REVIEW = "in_review"
    const val TESTING = "testing"
    const val COMPLETED = "completed"
    const val CANCELLED = "cancelled"
    const val ARCHIVED = "archived"

    val ALL = listOf(PLANNING, IN_PROGRESS, IN_REVIEW, TESTING, COMPLETED, CANCELLED, ARCHIVED)
    val PRIMARY_SELECTABLE = listOf(PLANNING, IN_PROGRESS, IN_REVIEW, COMPLETED, CANCELLED)

    fun normalize(raw: String?): String {
        val clean = raw?.trim()?.lowercase()
        return if (clean in ALL) clean!! else PLANNING
    }

    fun displayName(raw: String?): String = when (normalize(raw)) {
        IN_PROGRESS -> "Devam Ediyor"
        IN_REVIEW -> "İncelemede"
        TESTING -> "Test Aşamasında"
        COMPLETED -> "Tamamlandı"
        CANCELLED -> "İptal Edildi"
        ARCHIVED -> "Arşivlendi"
        else -> "Planlanıyor"
    }
}

@Keep
@IgnoreExtraProperties
data class RobotMilestone(
    val id: String = "",
    val title: String = "",
    val isDone: Boolean = false,
    val targetDateText: String = ""
)

@Keep
@IgnoreExtraProperties
data class RobotLabAttachment(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val fileType: String = "",
    val fileSize: Long = 0L,
    val storagePath: String = "",
    val tabSection: String = "mechanical",
    val uploadedById: String = "",
    val uploadedByName: String = ""
)

@Keep
@IgnoreExtraProperties
data class RobotProject(
    @DocumentId val id: String = "",
    val teamId: String = PLATFORM_MAIN_TEAM_ID,
    val name: String = "",
    val description: String = "",
    val coverImageUrl: String = "",
    val coverImageStoragePath: String = "",
    val season: String = "2026",
    val category: String = "FRC / TEKNOFEST",
    val priority: String = TeamTaskPriority.NORMAL,
    val leadUserId: String = "",
    val leadUserName: String = "",
    val memberIds: List<String> = emptyList(),
    val memberNames: List<String> = emptyList(),
    val startDateMs: Long = 0L,
    val targetDateMs: Long = 0L,
    val status: String = RobotProjectStatus.IN_PROGRESS,
    val milestones: List<RobotMilestone> = emptyList(),
    // Mechanical tab
    val mechanicalNotes: String = "",
    val mechanicalCadLinks: List<String> = emptyList(),
    val mechanicalDrawingsNotes: String = "",
    // Electronic tab
    val electronicComponents: List<String> = emptyList(),
    val electronicWiringNotes: String = "",
    val electronicSensorSpecs: String = "",
    val electronicTestNotes: String = "",
    // Software tab
    val softwareRepoUrl: String = "",
    val softwareVersion: String = "v1.0.0",
    val softwareNotes: String = "",
    val softwareCodeSnippet: String = "",
    val softwareBugs: List<String> = emptyList(),
    val attachments: List<RobotLabAttachment> = emptyList(),
    val createdById: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveMemberIds(): List<String> =
        (memberIds + leadUserId)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    fun computeTaskCounts(linkedTasks: List<TeamTask>): Pair<Int, Int> {
        val relevantTasks = linkedTasks.filter {
            TeamTaskStatus.normalize(it.status) != TeamTaskStatus.CANCELLED
        }
        val taskDone = relevantTasks.count {
            TeamTaskStatus.normalize(it.status) == TeamTaskStatus.DONE
        }
        return taskDone to relevantTasks.size
    }

    fun computeProgressPercent(linkedTasks: List<TeamTask> = emptyList()): Int {
        val milestoneTotal = milestones.size
        val milestoneDone = milestones.count { it.isDone }
        val (taskDone, taskTotal) = computeTaskCounts(linkedTasks)

        val totalUnits = milestoneTotal + taskTotal
        if (totalUnits == 0) {
            return when (RobotProjectStatus.normalize(status)) {
                RobotProjectStatus.COMPLETED -> 100
                RobotProjectStatus.IN_REVIEW, RobotProjectStatus.TESTING -> 75
                RobotProjectStatus.IN_PROGRESS -> 35
                RobotProjectStatus.CANCELLED -> 0
                else -> 10
            }
        }
        return ((milestoneDone + taskDone) * 100) / totalUnits
    }
}

@Keep
@IgnoreExtraProperties
data class RobotTestLog(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val projectId: String = "",
    val title: String = "",
    val subsystem: String = "Genel", // "Mekanik", "Elektronik", "Yazılım", "Genel"
    val resultStatus: String = "Başarılı", // "Başarılı", "Kısmi", "Başarısız"
    val testNotes: String = "",
    val issuesFound: String = "",
    val solutionApplied: String = "",
    val mediaUrl: String = "",
    val mediaType: String = "",
    val mediaName: String = "",
    val mediaStoragePath: String = "",
    val mediaSize: Long = 0L,
    val authorId: String = "",
    val authorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectActivityEntry(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val projectId: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actionText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// =========================================================
// TAKVİM & YARIŞMA YÖNETİMİ
// =========================================================

object CalendarEventType {
    const val MEETING = "meeting"
    const val WORKDAY = "workday"
    const val ROBOT_TEST = "robot_test"
    const val COMPETITION = "competition"
    const val DEADLINE = "deadline"
    const val DELIVERY = "delivery"
    const val EVENT = "event"
    const val ANNOUNCEMENT = "announcement"

    val ALL = listOf(MEETING, WORKDAY, ROBOT_TEST, COMPETITION, DEADLINE, DELIVERY, EVENT, ANNOUNCEMENT)

    fun normalize(raw: String?): String {
        val clean = raw?.trim()?.lowercase()
        return if (clean in ALL) clean!! else MEETING
    }

    fun displayName(raw: String?): String = when (normalize(raw)) {
        WORKDAY -> "Atölye / Çalışma Günü"
        ROBOT_TEST -> "Robot Testi"
        COMPETITION -> "Yarışma"
        DEADLINE -> "Son Tarih (Deadline)"
        DELIVERY -> "Proje Teslimi"
        EVENT -> "Etkinlik"
        ANNOUNCEMENT -> "Önemli Duyuru"
        else -> "Toplantı"
    }
}

@Keep
@IgnoreExtraProperties
data class TeamCalendarEvent(
    @DocumentId val id: String = "",
    val teamId: String = PLATFORM_MAIN_TEAM_ID,
    val title: String = "",
    val description: String = "",
    val eventType: String = CalendarEventType.MEETING,
    val dateTimeMs: Long = 0L,
    val endDateTimeMs: Long = 0L,
    val location: String = "",
    val subTeam: String = TeamType.GENERAL.displayName,
    val projectId: String = "",
    val projectName: String = "",
    val reminderEnabled: Boolean = true,
    val createdById: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isUpcoming(nowMs: Long = System.currentTimeMillis()): Boolean = dateTimeMs >= (nowMs - 3_600_000L)
}

object CompetitionPrepStage {
    const val PLANNING = "planning"
    const val REGISTERED = "registered"
    const val IN_PREP = "in_prep"
    const val READY = "ready"
    const val COMPETED = "competed"

    val ALL = listOf(PLANNING, REGISTERED, IN_PREP, READY, COMPETED)

    fun normalize(raw: String?): String {
        val clean = raw?.trim()?.lowercase()
        return if (clean in ALL) clean!! else PLANNING
    }

    fun displayName(raw: String?): String = when (normalize(raw)) {
        REGISTERED -> "Kayıt Yapıldı"
        IN_PREP -> "Hazırlık Sürecinde"
        READY -> "Yarışmaya Hazır"
        COMPETED -> "Tamamlandı"
        else -> "Planlama"
    }
}

object CompetitionParticipationStatus {
    const val CONSIDERING = "considering"
    const val APPLIED = "applied"
    const val ACCEPTED = "accepted"
    const val COMPETED = "competed"
    const val CANCELLED = "cancelled"

    val ALL = listOf(CONSIDERING, APPLIED, ACCEPTED, COMPETED, CANCELLED)

    fun normalize(raw: String?): String {
        val clean = raw?.trim()?.lowercase()
        return if (clean in ALL) clean!! else APPLIED
    }

    fun displayName(raw: String?): String = when (normalize(raw)) {
        CONSIDERING -> "Değerlendiriliyor"
        ACCEPTED -> "Kabul Edildi / Kesinleşti"
        COMPETED -> "Katılım Sağlandı"
        CANCELLED -> "İptal Edildi"
        else -> "Başvuru Yapıldı"
    }
}

@Keep
@IgnoreExtraProperties
data class TeamCompetition(
    @DocumentId val id: String = "",
    val teamId: String = PLATFORM_MAIN_TEAM_ID,
    val name: String = "",
    val organizer: String = "",
    val category: String = "TEKNOFEST",
    val description: String = "",
    val registrationDateMs: Long = 0L,
    val deadlineMs: Long = 0L,
    val competitionDateMs: Long = 0L,
    val location: String = "",
    val requiredDocs: String = "",
    val prepStage: String = CompetitionPrepStage.PLANNING,
    val participationStatus: String = CompetitionParticipationStatus.APPLIED,
    val linkedProjectId: String = "",
    val linkedProjectName: String = "",
    val createdById: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun daysUntilCompetition(nowMs: Long = System.currentTimeMillis()): Long? {
        if (competitionDateMs <= 0L) return null
        val diff = competitionDateMs - nowMs
        return if (diff >= 0L) TimeUnit.MILLISECONDS.toDays(diff) else -TimeUnit.MILLISECONDS.toDays(-diff)
    }
}

// =========================================================
// MALZEME ENVANTERİ (teams/{teamId}/inventory)
// =========================================================

object InventoryCategory {
    val ALL = listOf(
        "Elektronik",
        "Mekanik",
        "Sensör",
        "Motor",
        "Batarya & Güç",
        "Kablo & Bağlantı",
        "El Aletleri",
        "Güvenlik",
        "Diğer"
    )
}

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val teamId: String = PLATFORM_MAIN_TEAM_ID,
    val name: String = "",
    val category: String = "Elektronik",
    val description: String = "",
    val photoUrl: String = "",
    val photoStoragePath: String = "",
    val quantity: Long = 0L,
    val unit: String = "Adet",
    val storageLocation: String = "",
    val minStockThreshold: Long = 2L,
    val loanedQuantity: Long = 0L,
    val loanedToUserId: String = "",
    val loanedToName: String = "",
    val loanedAtMs: Long = 0L,
    val createdById: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isLowStock(): Boolean = minStockThreshold > 0L && quantity <= minStockThreshold
    fun availableQuantity(): Long = (quantity - loanedQuantity).coerceAtLeast(0L)
}

@Keep
@IgnoreExtraProperties
data class InventoryTransactionLog(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val actionType: String = "", // "add", "increment", "decrement", "lend", "return", "edit", "delete"
    val deltaQuantity: Long = 0L,
    val resultingQuantity: Long = 0L,
    val actorUserId: String = "",
    val actorName: String = "",
    val targetUserId: String = "",
    val targetUserName: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// =========================================================
// TAKIM İSTATİSTİKLERİ (Computed from real Firestore data)
// =========================================================

data class MemberContributionStat(
    val userId: String,
    val userName: String,
    val subTeam: String,
    val completedTasks: Int,
    val assignedTasks: Int,
    val filesShared: Int
)

data class SubTeamProgressStat(
    val subTeam: String,
    val totalTasks: Int,
    val doneTasks: Int
) {
    val progressRatio: Float
        get() = if (totalTasks == 0) 0f else doneTasks.toFloat() / totalTasks.toFloat()
}

data class TeamStatisticsSummary(
    val totalMembers: Int = 0,
    val pendingMembers: Int = 0,
    val activeProjects: Int = 0,
    val completedProjects: Int = 0,
    val totalTasks: Int = 0,
    val completedTasks: Int = 0,
    val inProgressTasks: Int = 0,
    val overdueTasks: Int = 0,
    val upcomingCompetitions: Int = 0,
    val upcomingEvents: Int = 0,
    val totalInventoryItems: Int = 0,
    val totalInventoryUnits: Long = 0L,
    val lowStockItems: Int = 0,
    val loanedUnits: Long = 0L,
    val sharedFilesCount: Int = 0,
    val ideasCount: Int = 0,
    val subTeamProgress: List<SubTeamProgressStat> = emptyList(),
    val weeklyTaskTrend: List<Pair<String, Int>> = emptyList(), // Day label -> created/completed actions
    val memberContributions: List<MemberContributionStat> = emptyList()
)
