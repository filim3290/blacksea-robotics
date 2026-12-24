package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// =========================================================
// XP, SEVİYE, BAŞARI, LİDERLİK & DİJİTAL PROFİL MODELLERİ
// =========================================================

object XpSourceType {
    const val TASK_COMPLETED = "task_completed"
    const val PROJECT_CONTRIBUTION = "project_contribution"
    const val TRAINING_COMPLETED = "training_completed"
    const val KB_APPROVED = "kb_approved"
    const val COMPETITION_PARTICIPATION = "competition_participation"
    const val EVENT_PARTICIPATION = "event_participation"
    const val REVERSAL = "reversal"
    const val ADMIN_ADJUSTMENT = "admin_adjustment"

    val ALL = setOf(
        TASK_COMPLETED,
        PROJECT_CONTRIBUTION,
        TRAINING_COMPLETED,
        KB_APPROVED,
        COMPETITION_PARTICIPATION,
        EVENT_PARTICIPATION,
        REVERSAL,
        ADMIN_ADJUSTMENT
    )

    fun displayName(raw: String?): String = when (raw?.trim()?.lowercase()) {
        TASK_COMPLETED -> "Görev Tamamlama"
        PROJECT_CONTRIBUTION -> "Proje Katkısı"
        TRAINING_COMPLETED -> "Eğitim Tamamlama"
        KB_APPROVED -> "Bilgi Kütüphanesi Katkısı"
        COMPETITION_PARTICIPATION -> "Yarışma Katılımı"
        EVENT_PARTICIPATION -> "Takım Etkinliği Katılımı"
        REVERSAL -> "Puan Düzeltmesi (İade)"
        ADMIN_ADJUSTMENT -> "Yönetici Düzeltmesi"
        else -> "Takım Katkısı"
    }
}

@Keep
@IgnoreExtraProperties
data class LevelTierConfig(
    val level: Int = 1,
    val title: String = "Yeni Üye",
    val minXp: Int = 0
)

@Keep
@IgnoreExtraProperties
data class XpRuleConfig(
    val taskCompleted: Int = 20,
    val projectContribution: Int = 50,
    val trainingCompleted: Int = 15,
    val kbContentApproved: Int = 25,
    val competitionParticipation: Int = 100,
    val eventParticipation: Int = 20,
    val levelThresholds: List<Int> = listOf(0, 100, 250, 500, 900, 1500),
    val levelTitles: List<String> = DEFAULT_LEVEL_TITLES,
    val updatedById: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun xpForSource(sourceType: String): Int = when (sourceType.trim().lowercase()) {
        XpSourceType.TASK_COMPLETED -> taskCompleted
        XpSourceType.PROJECT_CONTRIBUTION -> projectContribution
        XpSourceType.TRAINING_COMPLETED -> trainingCompleted
        XpSourceType.KB_APPROVED -> kbContentApproved
        XpSourceType.COMPETITION_PARTICIPATION -> competitionParticipation
        XpSourceType.EVENT_PARTICIPATION -> eventParticipation
        else -> 0
    }.coerceIn(0, 500)

    fun resolvedTiers(): List<LevelTierConfig> {
        val thresholds = if (levelThresholds.size >= 6) levelThresholds.take(6) else DEFAULT_LEVEL_THRESHOLDS
        val titles = if (levelTitles.size >= 6) levelTitles.take(6) else DEFAULT_LEVEL_TITLES
        return (0 until 6).map { idx ->
            LevelTierConfig(
                level = idx + 1,
                title = titles[idx].ifBlank { DEFAULT_LEVEL_TITLES[idx] },
                minXp = thresholds[idx].coerceAtLeast(0)
            )
        }.sortedBy { it.minXp }
    }

    companion object {
        val DEFAULT_LEVEL_THRESHOLDS = listOf(0, 100, 250, 500, 900, 1500)
        val DEFAULT_LEVEL_TITLES = listOf(
            "Yeni Üye",
            "Takım Üyesi",
            "Gelişen Mühendis",
            "Deneyimli Üye",
            "Uzman",
            "Takımın Yıldızı"
        )
    }
}

data class LevelInfo(
    val level: Int,
    val title: String,
    val totalXp: Int,
    val currentTierMinXp: Int,
    val nextTierMinXp: Int?,
    val xpToNextLevel: Int,
    val progressFraction: Float
)

fun computeLevelInfo(totalXpRaw: Int, config: XpRuleConfig = XpRuleConfig()): LevelInfo {
    val totalXp = totalXpRaw.coerceAtLeast(0)
    val tiers = config.resolvedTiers()
    var currentIndex = 0
    for (i in tiers.indices) {
        if (totalXp >= tiers[i].minXp) {
            currentIndex = i
        }
    }
    val current = tiers[currentIndex]
    val next = tiers.getOrNull(currentIndex + 1)
    if (next == null) {
        return LevelInfo(
            level = current.level,
            title = current.title,
            totalXp = totalXp,
            currentTierMinXp = current.minXp,
            nextTierMinXp = null,
            xpToNextLevel = 0,
            progressFraction = 1f
        )
    }
    val span = (next.minXp - current.minXp).coerceAtLeast(1)
    val intoTier = (totalXp - current.minXp).coerceIn(0, span)
    return LevelInfo(
        level = current.level,
        title = current.title,
        totalXp = totalXp,
        currentTierMinXp = current.minXp,
        nextTierMinXp = next.minXp,
        xpToNextLevel = (next.minXp - totalXp).coerceAtLeast(0),
        progressFraction = intoTier.toFloat() / span.toFloat()
    )
}

/**
 * Deterministic ID builder guarantees the same source action can NEVER award XP twice for the same user.
 */
fun buildXpTransactionId(
    sourceType: String,
    teamId: String,
    sourceId: String,
    userId: String
): String {
    fun clean(raw: String) = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(40)
    val st = clean(sourceType.lowercase())
    val tm = clean(teamId.ifBlank { PLATFORM_MAIN_TEAM_ID })
    val src = clean(sourceId)
    val uid = clean(userId)
    return "${st}_${tm}_${src}_${uid}".take(120)
}

fun buildXpReversalId(originalTxId: String): String {
    val clean = originalTxId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(110)
    return "rev_$clean"
}

@Keep
@IgnoreExtraProperties
data class XpTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val teamId: String = PLATFORM_MAIN_TEAM_ID,
    val amount: Int = 0,
    val sourceType: String = XpSourceType.TASK_COMPLETED,
    val sourceId: String = "",
    val reason: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val reversed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

// =========================================================
// BAŞARILAR VE ROZETLER (achievements / userAchievements)
// =========================================================

@Keep
@IgnoreExtraProperties
data class AchievementDefinition(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val criteriaLabel: String = "",
    val iconKey: String = "star",
    val category: String = "general",
    val requiredCount: Int = 1,
    val orderIndex: Int = 0
)

object DefaultAchievements {
    const val FIRST_TASK = "first_task"
    const val PROJECT_ARCHITECT = "project_architect"
    const val TEAM_PLAYER = "team_player"
    const val LIFELONG_LEARNER = "lifelong_learner"
    const val PRODUCTIVE_ENGINEER = "productive_engineer"
    const val COMPETITOR = "competitor"

    val ALL: List<AchievementDefinition> = listOf(
        AchievementDefinition(
            id = FIRST_TASK,
            title = "İlk Görev",
            description = "Takımdaki ilk görevini başarıyla tamamladın.",
            criteriaLabel = "1 görev tamamla",
            iconKey = "task_alt",
            category = "tasks",
            requiredCount = 1,
            orderIndex = 1
        ),
        AchievementDefinition(
            id = PROJECT_ARCHITECT,
            title = "Proje Mimarı",
            description = "Bir robotik projesine liderlik ettin veya katkı sağladın.",
            criteriaLabel = "1 projede yer al",
            iconKey = "architecture",
            category = "projects",
            requiredCount = 1,
            orderIndex = 2
        ),
        AchievementDefinition(
            id = TEAM_PLAYER,
            title = "Takım Oyuncusu",
            description = "Takım etkinlikleri veya ortak çalışmalara aktif katıldın.",
            criteriaLabel = "3 takım etkinliği veya ortak görev",
            iconKey = "groups",
            category = "team",
            requiredCount = 3,
            orderIndex = 3
        ),
        AchievementDefinition(
            id = LIFELONG_LEARNER,
            title = "Öğrenmeye Açık",
            description = "Eğitim içeriklerini tamamlayarak teknik becerilerini geliştirdin.",
            criteriaLabel = "1 eğitim tamamla",
            iconKey = "school",
            category = "learning",
            requiredCount = 1,
            orderIndex = 4
        ),
        AchievementDefinition(
            id = PRODUCTIVE_ENGINEER,
            title = "Üretken Mühendis",
            description = "Birden fazla görevi veya bilgi kütüphanesi katkısını tamamladın.",
            criteriaLabel = "5 görev tamamla",
            iconKey = "engineering",
            category = "tasks",
            requiredCount = 5,
            orderIndex = 5
        ),
        AchievementDefinition(
            id = COMPETITOR,
            title = "Yarışmacı",
            description = "Takımla birlikte bir yarışmaya katıldın veya katkı verdin.",
            criteriaLabel = "1 yarışmaya katıl",
            iconKey = "emoji_events",
            category = "competition",
            requiredCount = 1,
            orderIndex = 6
        )
    )
}

@Keep
@IgnoreExtraProperties
data class UserAchievement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val achievementId: String = "",
    val teamId: String = PLATFORM_MAIN_TEAM_ID,
    @ServerTimestamp val earnedAt: Timestamp? = null
)

fun buildUserAchievementId(userId: String, achievementId: String): String =
    "${userId.trim()}_${achievementId.trim()}".take(128)

data class UserGrowthStats(
    val totalXp: Int = 0,
    val teamXp: Int = 0,
    val completedTasks: Int = 0,
    val joinedProjects: Int = 0,
    val ledProjects: Int = 0,
    val completedTrainings: Int = 0,
    val approvedKbContents: Int = 0,
    val eventsParticipated: Int = 0,
    val competitionsParticipated: Int = 0
)

fun evaluateEarnedAchievementIds(
    stats: UserGrowthStats,
    existingIds: Set<String> = emptySet()
): Set<String> {
    val earned = existingIds.toMutableSet()
    if (stats.completedTasks >= 1) earned.add(DefaultAchievements.FIRST_TASK)
    if (stats.joinedProjects >= 1 || stats.ledProjects >= 1) earned.add(DefaultAchievements.PROJECT_ARCHITECT)
    if (stats.eventsParticipated + stats.completedTasks >= 3) earned.add(DefaultAchievements.TEAM_PLAYER)
    if (stats.completedTrainings >= 1 || stats.approvedKbContents >= 1) earned.add(DefaultAchievements.LIFELONG_LEARNER)
    if (stats.completedTasks >= 5 || stats.approvedKbContents >= 2) earned.add(DefaultAchievements.PRODUCTIVE_ENGINEER)
    if (stats.competitionsParticipated >= 1) earned.add(DefaultAchievements.COMPETITOR)
    return earned
}

// =========================================================
// DİJİTAL ÜYE KARTI VE KİŞİSEL PROFİL (userProfiles/{userId})
// =========================================================

object ExpertiseTags {
    val ALL: List<String> = listOf(
        "Python",
        "C++",
        "Arduino",
        "ESP32",
        "Elektronik",
        "Robotik",
        "CAD Tasarım",
        "3D Modelleme",
        "Yapay Zeka",
        "Görüntü İşleme",
        "Web Geliştirme"
    )
}

@Keep
@IgnoreExtraProperties
data class UserDigitalProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoUrl: String = "",
    val bio: String = "",
    val expertiseTags: List<String> = emptyList(),
    val showBio: Boolean = true,
    val showExpertise: Boolean = true,
    val showProjects: Boolean = true,
    val showBadges: Boolean = true,
    val showStats: Boolean = true,
    val showActivities: Boolean = true,
    val completedTrainingsCount: Int = 0,
    val completedTrainingIds: List<String> = emptyList(),
    @ServerTimestamp val joinedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /**
     * Returns a privacy-filtered copy suitable for showing to other team members.
     * Never contains email addresses or private account flags.
     */
    fun redactedForViewer(isOwner: Boolean): UserDigitalProfile {
        if (isOwner) return this
        return copy(
            bio = if (showBio) bio else "",
            expertiseTags = if (showExpertise) expertiseTags else emptyList(),
            completedTrainingsCount = if (showStats) completedTrainingsCount else 0,
            completedTrainingIds = emptyList()
        )
    }
}

data class ProjectPortfolioItem(
    val projectId: String,
    val teamId: String,
    val name: String,
    val coverImageUrl: String,
    val roleInProject: String,
    val status: String,
    val progressPercent: Int,
    val tasksAssigned: Int,
    val tasksCompleted: Int
)

fun buildUserProjectPortfolio(
    userId: String,
    projects: List<RobotProject>,
    tasks: List<TeamTask>
): List<ProjectPortfolioItem> {
    if (userId.isBlank()) return emptyList()
    return projects.mapNotNull { project ->
        val projectTasks = tasks.filter { it.projectId == project.id }
        val userTasks = projectTasks.filter { userId in it.effectiveAssigneeIds() }
        val isLead = project.leadUserId == userId
        val isCreator = project.createdById == userId
        val isMember = userId in project.effectiveMemberIds()
        if (!isLead && !isMember && !isCreator && userTasks.isEmpty()) return@mapNotNull null

        val roleLabel = when {
            isLead -> "Proje Lideri"
            isCreator -> "Proje Oluşturucusu"
            isMember -> "Proje Üyesi"
            else -> "Görev Katkıcısı"
        }
        val completed = userTasks.count { TeamTaskStatus.normalize(it.status) == TeamTaskStatus.DONE }
        ProjectPortfolioItem(
            projectId = project.id,
            teamId = project.teamId,
            name = project.name,
            coverImageUrl = project.coverImageUrl,
            roleInProject = roleLabel,
            status = project.status,
            progressPercent = project.computeProgressPercent(projectTasks),
            tasksAssigned = userTasks.size,
            tasksCompleted = completed
        )
    }
}

// =========================================================
// LİDERLİK TABLOSU (LEADERBOARD)
// =========================================================

enum class LeaderboardWindow(val label: String, val daysBack: Long?) {
    WEEKLY("Haftalık", 7L),
    MONTHLY("Aylık", 30L),
    ALL_TIME("Genel", null)
}

data class LeaderboardEntry(
    val rank: Int,
    val userId: String,
    val displayName: String,
    val username: String,
    val photoUrl: String,
    val xp: Int,
    val levelInfo: LevelInfo,
    val isTeamScoped: Boolean
)

fun buildLeaderboardEntries(
    transactions: List<XpTransaction>,
    window: LeaderboardWindow,
    teamIdFilter: String?,
    profilesByUid: Map<String, UserDigitalProfile>,
    membershipsByUid: Map<String, TeamMembership>,
    config: XpRuleConfig = XpRuleConfig(),
    nowMs: Long = System.currentTimeMillis()
): List<LeaderboardEntry> {
    val cutoffMs = window.daysBack?.let { nowMs - it * 86_400_000L } ?: Long.MIN_VALUE
    val totalsByUid = linkedMapOf<String, Int>()
    for (tx in transactions) {
        if (tx.userId.isBlank()) continue
        if (!teamIdFilter.isNullOrBlank() && tx.teamId != teamIdFilter) continue
        val txMs = tx.createdAt?.toDate()?.time ?: nowMs
        if (txMs < cutoffMs) continue
        totalsByUid[tx.userId] = (totalsByUid[tx.userId] ?: 0) + tx.amount
    }
    // Include active team members with 0 XP in team view so real teams always render meaningfully
    if (!teamIdFilter.isNullOrBlank()) {
        membershipsByUid.values
            .filter { it.isActive() && it.teamId == teamIdFilter && it.userId.isNotBlank() }
            .forEach { totalsByUid.putIfAbsent(it.userId, 0) }
    }

    val sorted = totalsByUid.entries
        .map { (uid, xp) -> uid to xp.coerceAtLeast(0) }
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy {
            profilesByUid[it.first]?.displayName?.lowercase()
                ?: membershipsByUid[it.first]?.userName?.lowercase()
                ?: it.first
        })

    return sorted.mapIndexed { index, (uid, xp) ->
        val prof = profilesByUid[uid]
        val mem = membershipsByUid[uid]
        val name = prof?.displayName?.takeIf { it.isNotBlank() }
            ?: mem?.userName?.takeIf { it.isNotBlank() }
            ?: "Takım Üyesi"
        val username = prof?.username?.takeIf { it.isNotBlank() }
            ?: mem?.userEmail?.substringBefore("@").orEmpty()
        val photo = prof?.photoUrl?.takeIf { it.isNotBlank() }
            ?: mem?.userPhotoUrl.orEmpty()
        LeaderboardEntry(
            rank = index + 1,
            userId = uid,
            displayName = name,
            username = username,
            photoUrl = photo,
            xp = xp,
            levelInfo = computeLevelInfo(xp, config),
            isTeamScoped = !teamIdFilter.isNullOrBlank()
        )
    }
}
