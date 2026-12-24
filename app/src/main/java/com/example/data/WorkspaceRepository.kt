package com.example.data

import android.content.Context
import com.example.model.CalendarEventType
import com.example.model.CompetitionParticipationStatus
import com.example.model.CompetitionPrepStage
import com.example.model.IdeaItem
import com.example.model.InventoryItem
import com.example.model.InventoryTransactionLog
import com.example.model.MemberContributionStat
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.ProjectActivityEntry
import com.example.model.RobotLabAttachment
import com.example.model.RobotProject
import com.example.model.RobotProjectStatus
import com.example.model.RobotTestLog
import com.example.model.SharedProjectFile
import com.example.model.SubTeamProgressStat
import com.example.model.TaskComment
import com.example.model.TeamCalendarEvent
import com.example.model.TeamCompetition
import com.example.model.TeamMembership
import com.example.model.TeamStatisticsSummary
import com.example.model.TeamTask
import com.example.model.TeamTaskPriority
import com.example.model.TeamTaskStatus
import com.example.model.TeamType
import com.example.notifications.NotificationPreferences
import com.example.util.logDebugWarn
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Pure, deterministic team statistics calculator operating exclusively on real Firestore entities
 * belonging to the active team workspace.
 */
fun computeTeamStatistics(
    members: List<TeamMembership>,
    projects: List<RobotProject>,
    tasks: List<TeamTask>,
    competitions: List<TeamCompetition>,
    events: List<TeamCalendarEvent>,
    inventoryItems: List<InventoryItem>,
    files: List<SharedProjectFile>,
    ideas: List<IdeaItem>,
    nowMs: Long = System.currentTimeMillis()
): TeamStatisticsSummary {
    val activeMembers = members.filter { it.isActive() }
    val pendingMembers = members.count { it.isPending() }

    val activeProjects = projects.count {
        val st = RobotProjectStatus.normalize(it.status)
        st == RobotProjectStatus.PLANNING || st == RobotProjectStatus.IN_PROGRESS || st == RobotProjectStatus.TESTING
    }
    val completedProjects = projects.count {
        RobotProjectStatus.normalize(it.status) == RobotProjectStatus.COMPLETED
    }

    val nonCancelledTasks = tasks.filter { TeamTaskStatus.normalize(it.status) != TeamTaskStatus.CANCELLED }
    val completedTasks = nonCancelledTasks.count { TeamTaskStatus.normalize(it.status) == TeamTaskStatus.DONE }
    val inProgressTasks = nonCancelledTasks.count {
        val st = TeamTaskStatus.normalize(it.status)
        st == TeamTaskStatus.IN_PROGRESS || st == TeamTaskStatus.IN_REVIEW
    }
    val overdueTasks = nonCancelledTasks.count { it.isOverdue(nowMs) }

    val upcomingCompetitions = competitions.count { comp ->
        val cancelled = CompetitionParticipationStatus.normalize(comp.participationStatus) == CompetitionParticipationStatus.CANCELLED
        !cancelled && (comp.competitionDateMs <= 0L || comp.competitionDateMs >= nowMs - 86_400_000L)
    }
    val upcomingEvents = events.count { it.isUpcoming(nowMs) }

    val totalUnits = inventoryItems.sumOf { it.quantity.coerceAtLeast(0L) }
    val lowStockCount = inventoryItems.count { it.isLowStock() }
    val loanedUnits = inventoryItems.sumOf { it.loanedQuantity.coerceAtLeast(0L) }

    // Sub-team completion metrics
    val subTeamNames = (nonCancelledTasks.map { it.subTeam.ifBlank { TeamType.GENERAL.displayName } } +
        listOf(
            TeamType.SOFTWARE.displayName,
            TeamType.MECHANIC.displayName,
            TeamType.PR.displayName,
            TeamType.MANAGEMENT.displayName
        )).distinct()
    val subTeamProgress = subTeamNames.mapNotNull { sub ->
        val matching = nonCancelledTasks.filter {
            it.subTeam.ifBlank { TeamType.GENERAL.displayName }.equals(sub, ignoreCase = true)
        }
        if (matching.isEmpty()) null
        else SubTeamProgressStat(
            subTeam = sub,
            totalTasks = matching.size,
            doneTasks = matching.count { TeamTaskStatus.normalize(it.status) == TeamTaskStatus.DONE }
        )
    }

    // 7-day real task & file activity histogram
    val dayFmt = SimpleDateFormat("EE", Locale.forLanguageTag("tr-TR"))
    val cal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val weeklyTrend = (6 downTo 0).map { daysAgo ->
        val dayStart = cal.timeInMillis - daysAgo * 86_400_000L
        val dayEnd = dayStart + 86_400_000L
        val taskCount = tasks.count { t ->
            val createdMs = t.createdAt?.toDate()?.time ?: 0L
            val updatedMs = t.updatedAt?.toDate()?.time ?: 0L
            (createdMs in dayStart until dayEnd) ||
                (TeamTaskStatus.normalize(t.status) == TeamTaskStatus.DONE && updatedMs in dayStart until dayEnd)
        }
        val fileCount = files.count { f ->
            val createdMs = f.createdAt?.toDate()?.time ?: 0L
            createdMs in dayStart until dayEnd
        }
        dayFmt.format(Date(dayStart)).take(3) to (taskCount + fileCount)
    }

    // Factual member activity counts (non-comparative)
    val memberStats = activeMembers.map { m ->
        val uid = m.userId
        val assigned = nonCancelledTasks.filter { uid in it.effectiveAssigneeIds() }
        val completed = assigned.count { TeamTaskStatus.normalize(it.status) == TeamTaskStatus.DONE }
        val shared = files.count { it.uploadedById == uid }
        MemberContributionStat(
            userId = uid,
            userName = m.userName.ifBlank { m.userEmail.substringBefore("@") },
            subTeam = m.subTeam.ifBlank { TeamType.GENERAL.displayName },
            completedTasks = completed,
            assignedTasks = assigned.size,
            filesShared = shared
        )
    }.sortedByDescending { it.completedTasks + it.assignedTasks + it.filesShared }

    return TeamStatisticsSummary(
        totalMembers = activeMembers.size,
        pendingMembers = pendingMembers,
        activeProjects = activeProjects,
        completedProjects = completedProjects,
        totalTasks = nonCancelledTasks.size,
        completedTasks = completedTasks,
        inProgressTasks = inProgressTasks,
        overdueTasks = overdueTasks,
        upcomingCompetitions = upcomingCompetitions,
        upcomingEvents = upcomingEvents,
        totalInventoryItems = inventoryItems.size,
        totalInventoryUnits = totalUnits,
        lowStockItems = lowStockCount,
        loanedUnits = loanedUnits,
        sharedFilesCount = files.size,
        ideasCount = ideas.size,
        subTeamProgress = subTeamProgress,
        weeklyTaskTrend = weeklyTrend,
        memberContributions = memberStats
    )
}

/**
 * Isolated per-team workspace repository covering Enhanced Tasks, Robot Lab,
 * Calendar & Competitions, Inventory Transactions, and Smart Reminders.
 */
class WorkspaceRepository(val baseRepo: BlackseaRepository) {

    private val db get() = baseRepo.db

    private fun teamDoc(teamId: String) =
        db.collection("teams").document(teamId.ifBlank { PLATFORM_MAIN_TEAM_ID })

    private fun projectsCol(teamId: String): CollectionReference =
        teamDoc(teamId).collection("projects")

    private fun calendarCol(teamId: String): CollectionReference =
        teamDoc(teamId).collection("calendar_events")

    private fun competitionsCol(teamId: String): CollectionReference =
        teamDoc(teamId).collection("competitions")

    private fun inventoryCol(teamId: String): CollectionReference =
        teamDoc(teamId).collection("inventory")

    private fun inventoryLogsCol(teamId: String): CollectionReference =
        teamDoc(teamId).collection("inventory_logs")

    // ==========================================
    // ENHANCED TASKS & COMMENTS
    // ==========================================

    fun observeTaskComments(teamId: String, taskId: String): Flow<List<TaskComment>> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return baseRepo.tasksCollection(cleanTeamId)
            .document(taskId)
            .collection("comments")
            .snapshots()
            .map { snap ->
                snap.toObjects(TaskComment::class.java)
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "teams/$cleanTeamId/tasks/$taskId/comments")
                emit(emptyList())
            }
    }

    suspend fun addTaskComment(
        teamId: String,
        task: TeamTask,
        text: String,
        authorName: String,
        authorRoles: List<String> = emptyList(),
        teamName: String = ""
    ): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val cleanText = text.trim().take(1000)
        if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Yorum boş olamaz."))
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = baseRepo.tasksCollection(cleanTeamId)
            .document(task.id)
            .collection("comments")
            .document()
        return try {
            docRef.set(
                mapOf(
                    "teamId" to cleanTeamId,
                    "taskId" to task.id,
                    "authorId" to uid,
                    "authorName" to authorName.trim().ifBlank { "Takım Üyesi" }.take(120),
                    "authorRoles" to authorRoles,
                    "text" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val targets = (task.effectiveAssigneeIds() + task.createdById)
                .filter { it.isNotBlank() && it != uid }
                .distinct()
            targets.forEach { recipient ->
                baseRepo.createNotification(
                    recipientUserId = recipient,
                    title = "Göreve Yorum Yapıldı",
                    message = "$authorName \"${task.title}\" görevine yorum yazdı: ${cleanText.take(60)}",
                    type = "task_updated",
                    targetId = task.id,
                    senderName = authorName,
                    senderId = uid,
                    teamId = cleanTeamId,
                    teamName = teamName
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "teams/$cleanTeamId/tasks/${task.id}/comments")
            Result.failure(e)
        }
    }

    suspend fun deleteTaskComment(teamId: String, taskId: String, commentId: String): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return try {
            baseRepo.tasksCollection(cleanTeamId)
                .document(taskId)
                .collection("comments")
                .document(commentId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "teams/$cleanTeamId/tasks/$taskId/comments/$commentId")
            Result.failure(e)
        }
    }

    suspend fun updateTeamTaskFull(
        teamId: String,
        task: TeamTask,
        title: String,
        description: String,
        subTeam: String,
        priority: String,
        status: String,
        assigneeIds: List<String>,
        assigneeNames: List<String>,
        projectId: String,
        projectName: String,
        startDateMs: Long,
        dueDateMs: Long,
        dueDateText: String,
        attachmentUrl: String = task.attachmentUrl,
        attachmentName: String = task.attachmentName,
        attachmentType: String = task.attachmentType,
        attachmentStoragePath: String = task.attachmentStoragePath,
        attachmentSize: Long = task.attachmentSize,
        actorName: String,
        teamName: String = ""
    ): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val cleanTitle = title.trim().take(140)
        if (cleanTitle.length < 2) {
            return Result.failure(IllegalArgumentException("Görev başlığı en az 2 karakter olmalıdır."))
        }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanAssignees = assigneeIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val cleanNames = assigneeNames.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val normalizedStatus = TeamTaskStatus.normalize(status)
        val normalizedPriority = TeamTaskPriority.normalize(priority)
        val updates = mapOf(
            "title" to cleanTitle,
            "description" to description.trim().take(1500),
            "subTeam" to subTeam.ifBlank { TeamType.GENERAL.displayName }.take(80),
            "priority" to normalizedPriority,
            "status" to normalizedStatus,
            "assignedToId" to (cleanAssignees.firstOrNull().orEmpty().take(128)),
            "assignedToName" to cleanNames.joinToString(", ").take(160),
            "assigneeIds" to cleanAssignees,
            "assigneeNames" to cleanNames,
            "projectId" to projectId.trim().take(128),
            "projectName" to projectName.trim().take(140),
            "startDateMs" to startDateMs.coerceAtLeast(0L),
            "dueDateMs" to dueDateMs.coerceAtLeast(0L),
            "dueDateText" to dueDateText.trim().take(60),
            "attachmentUrl" to attachmentUrl.trim().take(1500),
            "attachmentName" to attachmentName.trim().take(160),
            "attachmentType" to attachmentType.trim().take(40),
            "attachmentStoragePath" to attachmentStoragePath.trim().take(500),
            "attachmentSize" to attachmentSize.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            baseRepo.tasksCollection(cleanTeamId).document(task.id).update(updates).await()
            val prevAssignees = task.effectiveAssigneeIds().toSet()
            val newlyAssigned = cleanAssignees.filter { it !in prevAssignees && it != uid }
            newlyAssigned.forEach { recipient ->
                baseRepo.createNotification(
                    recipientUserId = recipient,
                    title = "Size Görev Atandı",
                    message = "$actorName sizi \"$cleanTitle\" görevine ekledi.",
                    type = "task_assigned",
                    targetId = task.id,
                    senderName = actorName,
                    senderId = uid,
                    teamId = cleanTeamId,
                    teamName = teamName
                )
            }
            if (TeamTaskStatus.normalize(task.status) != normalizedStatus) {
                (cleanAssignees + task.createdById)
                    .filter { it.isNotBlank() && it != uid && it !in newlyAssigned }
                    .distinct()
                    .forEach { recipient ->
                        baseRepo.createNotification(
                            recipientUserId = recipient,
                            title = "Görev Durumu Güncellendi",
                            message = "$actorName \"$cleanTitle\" görevini '${TeamTaskStatus.displayName(normalizedStatus)}' olarak güncelledi.",
                            type = "task_updated",
                            targetId = task.id,
                            senderName = actorName,
                            senderId = uid,
                            teamId = cleanTeamId,
                            teamName = teamName
                        )
                    }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "teams/$cleanTeamId/tasks/${task.id}")
            Result.failure(e)
        }
    }

    suspend fun updateTaskStatusWithNotify(
        teamId: String,
        task: TeamTask,
        newStatus: String,
        actorName: String,
        teamName: String = ""
    ): Result<Unit> {
        val result = baseRepo.updateTeamTaskStatus(teamId, task.id, newStatus)
        if (result.isSuccess) {
            val uid = try { baseRepo.requireUserId() } catch (_: Exception) { "" }
            val normalized = TeamTaskStatus.normalize(newStatus)
            (task.effectiveAssigneeIds() + task.createdById)
                .filter { it.isNotBlank() && it != uid }
                .distinct()
                .forEach { recipient ->
                    baseRepo.createNotification(
                        recipientUserId = recipient,
                        title = "Görev Durumu Güncellendi",
                        message = "$actorName \"${task.title}\" görevini '${TeamTaskStatus.displayName(normalized)}' durumuna aldı.",
                        type = "task_updated",
                        targetId = task.id,
                        senderName = actorName,
                        senderId = uid,
                        teamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID },
                        teamName = teamName
                    )
                }
        }
        return result
    }

    // ==========================================
    // ROBOT LABORATUVARI (PROJECTS, TEST LOGS, ACTIVITY)
    // ==========================================

    fun observeRobotProjects(teamId: String): Flow<List<RobotProject>> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return projectsCol(cleanTeamId)
            .snapshots()
            .map { snap ->
                snap.toObjects(RobotProject::class.java)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "teams/$cleanTeamId/projects")
                emit(emptyList())
            }
    }

    fun canManageProject(project: RobotProject, userId: String, isTeamManager: Boolean): Boolean {
        if (isTeamManager) return true
        if (userId.isBlank()) return false
        return project.leadUserId == userId || project.createdById == userId
    }

    suspend fun saveRobotProject(
        teamId: String,
        project: RobotProject,
        actorName: String,
        activitySummary: String = ""
    ): Result<String> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val cleanName = project.name.trim().take(120)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Proje adı en az 2 karakter olmalıdır."))
        }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val isCreate = project.id.isBlank()
        val docRef = if (isCreate) projectsCol(cleanTeamId).document() else projectsCol(cleanTeamId).document(project.id)
        val normalizedStatus = RobotProjectStatus.normalize(project.status)
        val normalizedPriority = TeamTaskPriority.normalize(project.priority)
        val cleanLeadId = project.leadUserId.trim().take(128)
        val cleanLeadName = project.leadUserName.trim().take(120)
        val mergedMemberIds = (project.memberIds + cleanLeadId)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val mergedMemberNames = (project.memberNames + cleanLeadName)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val payload = buildMap<String, Any> {
            put("teamId", cleanTeamId)
            put("name", cleanName)
            put("description", project.description.trim().take(2000))
            put("coverImageUrl", project.coverImageUrl.trim().take(1500))
            put("coverImageStoragePath", project.coverImageStoragePath.trim().take(500))
            put("season", project.season.trim().ifBlank { "2026" }.take(40))
            put("category", project.category.trim().ifBlank { "FRC / TEKNOFEST" }.take(60))
            put("priority", normalizedPriority)
            put("leadUserId", cleanLeadId)
            put("leadUserName", cleanLeadName)
            put("memberIds", mergedMemberIds)
            put("memberNames", mergedMemberNames)
            put("startDateMs", project.startDateMs.coerceAtLeast(0L))
            put("targetDateMs", project.targetDateMs.coerceAtLeast(0L))
            put("status", normalizedStatus)
            put("milestones", project.milestones.map { m ->
                mapOf(
                    "id" to m.id.ifBlank { "m_${System.nanoTime()}" },
                    "title" to m.title.trim().take(140),
                    "isDone" to m.isDone,
                    "targetDateText" to m.targetDateText.trim().take(40)
                )
            })
            put("mechanicalNotes", project.mechanicalNotes.trim().take(4000))
            put("mechanicalCadLinks", project.mechanicalCadLinks.map { it.trim() }.filter { it.isNotBlank() }.take(30))
            put("mechanicalDrawingsNotes", project.mechanicalDrawingsNotes.trim().take(3000))
            put("electronicComponents", project.electronicComponents.map { it.trim() }.filter { it.isNotBlank() }.take(80))
            put("electronicWiringNotes", project.electronicWiringNotes.trim().take(4000))
            put("electronicSensorSpecs", project.electronicSensorSpecs.trim().take(3000))
            put("electronicTestNotes", project.electronicTestNotes.trim().take(3000))
            put("softwareRepoUrl", project.softwareRepoUrl.trim().take(500))
            put("softwareVersion", project.softwareVersion.trim().ifBlank { "v1.0.0" }.take(60))
            put("softwareNotes", project.softwareNotes.trim().take(4000))
            put("softwareCodeSnippet", project.softwareCodeSnippet.take(12000))
            put("softwareBugs", project.softwareBugs.map { it.trim() }.filter { it.isNotBlank() }.take(60))
            put("attachments", project.attachments.take(50).map { att ->
                mapOf(
                    "id" to att.id.ifBlank { "att_${System.nanoTime()}" },
                    "name" to att.name.trim().take(160),
                    "url" to att.url.trim().take(1500),
                    "fileType" to att.fileType.trim().take(40),
                    "fileSize" to att.fileSize.coerceAtLeast(0L),
                    "storagePath" to att.storagePath.trim().take(500),
                    "tabSection" to att.tabSection.trim().ifBlank { "mechanical" }.take(40),
                    "uploadedById" to att.uploadedById.trim().take(128),
                    "uploadedByName" to att.uploadedByName.trim().take(120)
                )
            })
            if (isCreate) {
                put("createdById", uid)
                put("createdByName", actorName.trim().ifBlank { "Takım Üyesi" }.take(120))
                put("createdAt", FieldValue.serverTimestamp())
            }
            put("updatedAt", FieldValue.serverTimestamp())
        }
        return try {
            if (isCreate) {
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            val actionText = activitySummary.ifBlank {
                if (isCreate) "Yeni robot projesi oluşturuldu: $cleanName" else "Proje bilgileri güncellendi"
            }
            appendProjectActivity(cleanTeamId, docRef.id, uid, actorName, actionText)
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, "teams/$cleanTeamId/projects/${docRef.id}")
            Result.failure(e)
        }
    }

    suspend fun addProjectAttachment(
        teamId: String,
        project: RobotProject,
        attachment: RobotLabAttachment,
        actorName: String
    ): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val normalizedAtt = attachment.copy(
            id = attachment.id.ifBlank { "att_${System.currentTimeMillis()}" },
            uploadedById = attachment.uploadedById.ifBlank { uid },
            uploadedByName = attachment.uploadedByName.ifBlank { actorName }
        )
        return saveRobotProject(
            teamId = cleanTeamId,
            project = project.copy(attachments = (project.attachments + normalizedAtt).take(50)),
            actorName = actorName,
            activitySummary = "Dosya eklendi (${normalizedAtt.tabSection}): ${normalizedAtt.name}"
        ).map { Unit }
    }

    suspend fun removeProjectAttachment(
        teamId: String,
        project: RobotProject,
        attachment: RobotLabAttachment,
        actorName: String
    ): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val updated = project.attachments.filterNot { it.id == attachment.id }
        val result = saveRobotProject(
            teamId = cleanTeamId,
            project = project.copy(attachments = updated),
            actorName = actorName,
            activitySummary = "Dosya kaldırıldı: ${attachment.name}"
        ).map { Unit }
        if (result.isSuccess && attachment.storagePath.isNotBlank()) {
            try {
                baseRepo.deleteStorageObject(attachment.storagePath)
            } catch (_: Exception) {
            }
        }
        return result
    }

    suspend fun deleteRobotProject(teamId: String, projectId: String): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val docRef = projectsCol(cleanTeamId).document(projectId)
        return try {
            try {
                val existing = docRef.get().await().toObject(RobotProject::class.java)
                if (existing != null) {
                    if (existing.coverImageStoragePath.isNotBlank()) {
                        baseRepo.deleteStorageObject(existing.coverImageStoragePath)
                    }
                    existing.attachments.forEach { att ->
                        if (att.storagePath.isNotBlank()) {
                            baseRepo.deleteStorageObject(att.storagePath)
                        }
                    }
                }
                val logs = docRef.collection("test_logs").get().await()
                logs.documents.forEach { d ->
                    val mediaPath = d.getString("mediaStoragePath").orEmpty()
                    if (mediaPath.isNotBlank()) baseRepo.deleteStorageObject(mediaPath)
                    d.reference.delete().await()
                }
                val act = docRef.collection("activity").get().await()
                act.documents.forEach { it.reference.delete().await() }
            } catch (_: Exception) {
            }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "teams/$cleanTeamId/projects/$projectId")
            Result.failure(e)
        }
    }

    fun observeProjectTestLogs(teamId: String, projectId: String): Flow<List<RobotTestLog>> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return projectsCol(cleanTeamId)
            .document(projectId)
            .collection("test_logs")
            .snapshots()
            .map { snap ->
                snap.toObjects(RobotTestLog::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "teams/$cleanTeamId/projects/$projectId/test_logs")
                emit(emptyList())
            }
    }

    suspend fun addProjectTestLog(teamId: String, log: RobotTestLog): Result<String> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val cleanTitle = log.title.trim().take(140)
        if (cleanTitle.length < 2) {
            return Result.failure(IllegalArgumentException("Test kaydı başlığı en az 2 karakter olmalıdır."))
        }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val col = projectsCol(cleanTeamId).document(log.projectId).collection("test_logs")
        val docRef = col.document()
        return try {
            docRef.set(
                mapOf(
                    "teamId" to cleanTeamId,
                    "projectId" to log.projectId,
                    "title" to cleanTitle,
                    "subsystem" to log.subsystem.ifBlank { "Genel" }.take(60),
                    "resultStatus" to log.resultStatus.ifBlank { "Başarılı" }.take(40),
                    "testNotes" to log.testNotes.trim().take(2000),
                    "issuesFound" to log.issuesFound.trim().take(1500),
                    "solutionApplied" to log.solutionApplied.trim().take(1500),
                    "mediaUrl" to log.mediaUrl.trim().take(1500),
                    "mediaType" to log.mediaType.trim().take(40),
                    "mediaName" to log.mediaName.trim().take(160),
                    "mediaStoragePath" to log.mediaStoragePath.trim().take(500),
                    "mediaSize" to log.mediaSize.coerceAtLeast(0L),
                    "authorId" to uid,
                    "authorName" to log.authorName.trim().ifBlank { "Takım Üyesi" }.take(120),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appendProjectActivity(
                cleanTeamId,
                log.projectId,
                uid,
                log.authorName,
                "Test kaydı eklendi: $cleanTitle (${log.resultStatus})"
            )
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "teams/$cleanTeamId/projects/${log.projectId}/test_logs")
            Result.failure(e)
        }
    }

    suspend fun deleteProjectTestLog(teamId: String, projectId: String, logId: String): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val docRef = projectsCol(cleanTeamId).document(projectId).collection("test_logs").document(logId)
        return try {
            try {
                val mediaPath = docRef.get().await().getString("mediaStoragePath").orEmpty()
                if (mediaPath.isNotBlank()) baseRepo.deleteStorageObject(mediaPath)
            } catch (_: Exception) {
            }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "teams/$cleanTeamId/projects/$projectId/test_logs/$logId")
            Result.failure(e)
        }
    }

    fun observeProjectActivity(teamId: String, projectId: String): Flow<List<ProjectActivityEntry>> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return projectsCol(cleanTeamId)
            .document(projectId)
            .collection("activity")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(40)
            .snapshots()
            .map { snap -> snap.toObjects(ProjectActivityEntry::class.java) }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "teams/$cleanTeamId/projects/$projectId/activity")
                emit(emptyList())
            }
    }

    private suspend fun appendProjectActivity(
        teamId: String,
        projectId: String,
        actorId: String,
        actorName: String,
        actionText: String
    ) {
        try {
            projectsCol(teamId).document(projectId).collection("activity").document().set(
                mapOf(
                    "teamId" to teamId,
                    "projectId" to projectId,
                    "actorId" to actorId,
                    "actorName" to actorName.trim().ifBlank { "Takım Üyesi" }.take(120),
                    "actionText" to actionText.trim().take(240),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: Exception) {
            logDebugWarn("WorkspaceRepo", "Project activity append skipped", e)
        }
    }

    // ==========================================
    // TAKVİM & YARIŞMA YÖNETİMİ
    // ==========================================

    fun observeCalendarEvents(teamId: String): Flow<List<TeamCalendarEvent>> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return calendarCol(cleanTeamId)
            .snapshots()
            .map { snap ->
                snap.toObjects(TeamCalendarEvent::class.java)
                    .sortedBy { it.dateTimeMs }
            }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "teams/$cleanTeamId/calendar_events")
                emit(emptyList())
            }
    }

    suspend fun saveCalendarEvent(
        teamId: String,
        event: TeamCalendarEvent,
        notifyTeam: Boolean = false,
        teamName: String = ""
    ): Result<String> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val cleanTitle = event.title.trim().take(140)
        if (cleanTitle.length < 2) {
            return Result.failure(IllegalArgumentException("Etkinlik başlığı en az 2 karakter olmalıdır."))
        }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val isCreate = event.id.isBlank()
        val docRef = if (isCreate) calendarCol(cleanTeamId).document() else calendarCol(cleanTeamId).document(event.id)
        val payload = buildMap<String, Any> {
            put("teamId", cleanTeamId)
            put("title", cleanTitle)
            put("description", event.description.trim().take(1500))
            put("eventType", CalendarEventType.normalize(event.eventType))
            put("dateTimeMs", event.dateTimeMs.coerceAtLeast(0L))
            put("endDateTimeMs", event.endDateTimeMs.coerceAtLeast(0L))
            put("location", event.location.trim().take(160))
            put("subTeam", event.subTeam.trim().ifBlank { TeamType.GENERAL.displayName }.take(80))
            put("projectId", event.projectId.trim().take(128))
            put("projectName", event.projectName.trim().take(140))
            put("reminderEnabled", event.reminderEnabled)
            if (isCreate) {
                put("createdById", uid)
                put("createdByName", event.createdByName.trim().ifBlank { "Takım Üyesi" }.take(120))
                put("createdAt", FieldValue.serverTimestamp())
            }
            put("updatedAt", FieldValue.serverTimestamp())
        }
        return try {
            if (isCreate) docRef.set(payload).await() else docRef.update(payload).await()
            if (notifyTeam) {
                val dateFmt = SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("tr-TR"))
                val dateStr = if (event.dateTimeMs > 0L) dateFmt.format(Date(event.dateTimeMs)) else "Yakında"
                val titlePrefix = if (isCreate) "Yeni Takım Etkinliği" else "Takım Etkinliği Güncellendi"
                baseRepo.createNotification(
                    recipientUserId = "all",
                    title = "$titlePrefix: $cleanTitle",
                    message = "${CalendarEventType.displayName(event.eventType)} • $dateStr${if (event.location.isNotBlank()) " • ${event.location}" else ""}",
                    type = "calendar_event",
                    targetId = docRef.id,
                    senderName = event.createdByName,
                    senderId = uid,
                    teamId = cleanTeamId,
                    teamName = teamName,
                    targetType = "team",
                    deepLink = "calendar:${docRef.id}"
                )
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, "teams/$cleanTeamId/calendar_events")
            Result.failure(e)
        }
    }

    suspend fun deleteCalendarEvent(teamId: String, eventId: String): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return try {
            calendarCol(cleanTeamId).document(eventId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "teams/$cleanTeamId/calendar_events/$eventId")
            Result.failure(e)
        }
    }

    fun observeCompetitions(teamId: String): Flow<List<TeamCompetition>> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return competitionsCol(cleanTeamId)
            .snapshots()
            .map { snap ->
                snap.toObjects(TeamCompetition::class.java)
                    .sortedBy { if (it.competitionDateMs > 0L) it.competitionDateMs else Long.MAX_VALUE }
            }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "teams/$cleanTeamId/competitions")
                emit(emptyList())
            }
    }

    suspend fun saveCompetition(
        teamId: String,
        competition: TeamCompetition,
        notifyTeam: Boolean = false,
        teamName: String = ""
    ): Result<String> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val cleanName = competition.name.trim().take(140)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Yarışma adı en az 2 karakter olmalıdır."))
        }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val isCreate = competition.id.isBlank()
        val docRef = if (isCreate) competitionsCol(cleanTeamId).document() else competitionsCol(cleanTeamId).document(competition.id)
        val payload = buildMap<String, Any> {
            put("teamId", cleanTeamId)
            put("name", cleanName)
            put("organizer", competition.organizer.trim().take(140))
            put("category", competition.category.trim().ifBlank { "TEKNOFEST" }.take(80))
            put("description", competition.description.trim().take(2000))
            put("registrationDateMs", competition.registrationDateMs.coerceAtLeast(0L))
            put("deadlineMs", competition.deadlineMs.coerceAtLeast(0L))
            put("competitionDateMs", competition.competitionDateMs.coerceAtLeast(0L))
            put("location", competition.location.trim().take(160))
            put("requiredDocs", competition.requiredDocs.trim().take(1500))
            put("prepStage", CompetitionPrepStage.normalize(competition.prepStage))
            put("participationStatus", CompetitionParticipationStatus.normalize(competition.participationStatus))
            put("linkedProjectId", competition.linkedProjectId.trim().take(128))
            put("linkedProjectName", competition.linkedProjectName.trim().take(140))
            if (isCreate) {
                put("createdById", uid)
                put("createdByName", competition.createdByName.trim().ifBlank { "Takım Üyesi" }.take(120))
                put("createdAt", FieldValue.serverTimestamp())
            }
            put("updatedAt", FieldValue.serverTimestamp())
        }
        return try {
            if (isCreate) docRef.set(payload).await() else docRef.update(payload).await()
            if (isCreate && notifyTeam) {
                baseRepo.createNotification(
                    recipientUserId = "all",
                    title = "Yarışma Takvime Eklendi: $cleanName",
                    message = "${CompetitionPrepStage.displayName(competition.prepStage)} • ${competition.location.ifBlank { competition.category }}",
                    type = "competition_reminder",
                    targetId = docRef.id,
                    senderName = competition.createdByName,
                    senderId = uid,
                    teamId = cleanTeamId,
                    teamName = teamName
                )
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, "teams/$cleanTeamId/competitions")
            Result.failure(e)
        }
    }

    suspend fun deleteCompetition(teamId: String, competitionId: String): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return try {
            competitionsCol(cleanTeamId).document(competitionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "teams/$cleanTeamId/competitions/$competitionId")
            Result.failure(e)
        }
    }

    // ==========================================
    // MALZEME ENVANTERİ (TRANSACTION-SAFE)
    // ==========================================

    fun observeInventoryItems(teamId: String): Flow<List<InventoryItem>> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return inventoryCol(cleanTeamId)
            .snapshots()
            .map { snap ->
                snap.toObjects(InventoryItem::class.java)
                    .sortedWith(
                        compareByDescending<InventoryItem> { it.isLowStock() }
                            .thenBy { it.name.lowercase(Locale.forLanguageTag("tr-TR")) }
                    )
            }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "teams/$cleanTeamId/inventory")
                emit(emptyList())
            }
    }

    fun observeInventoryLogs(teamId: String): Flow<List<InventoryTransactionLog>> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return inventoryLogsCol(cleanTeamId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80)
            .snapshots()
            .map { snap -> snap.toObjects(InventoryTransactionLog::class.java) }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "teams/$cleanTeamId/inventory_logs")
                emit(emptyList())
            }
    }

    suspend fun saveInventoryItemDetails(
        teamId: String,
        item: InventoryItem,
        actorName: String,
        teamName: String = ""
    ): Result<String> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val cleanName = item.name.trim().take(120)
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Malzeme adı en az 2 karakter olmalıdır."))
        }
        if (item.quantity < 0L || item.minStockThreshold < 0L) {
            return Result.failure(IllegalArgumentException("Stok miktarı veya eşik değeri negatif olamaz."))
        }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val isCreate = item.id.isBlank()
        val docRef = if (isCreate) inventoryCol(cleanTeamId).document() else inventoryCol(cleanTeamId).document(item.id)
        val payload = buildMap<String, Any> {
            put("teamId", cleanTeamId)
            put("name", cleanName)
            put("category", item.category.ifBlank { "Elektronik" }.take(60))
            put("description", item.description.trim().take(1000))
            put("photoUrl", item.photoUrl.trim().take(1500))
            put("photoStoragePath", item.photoStoragePath.trim().take(500))
            put("quantity", item.quantity.coerceAtLeast(0L))
            put("unit", item.unit.trim().ifBlank { "Adet" }.take(30))
            put("storageLocation", item.storageLocation.trim().take(120))
            put("minStockThreshold", item.minStockThreshold.coerceAtLeast(0L))
            if (isCreate) {
                put("loanedQuantity", 0L)
                put("loanedToUserId", "")
                put("loanedToName", "")
                put("loanedAtMs", 0L)
                put("createdById", uid)
                put("createdByName", actorName.trim().ifBlank { "Takım Üyesi" }.take(120))
                put("createdAt", FieldValue.serverTimestamp())
            }
            put("updatedAt", FieldValue.serverTimestamp())
        }
        return try {
            if (isCreate) {
                docRef.set(payload).await()
                inventoryLogsCol(cleanTeamId).document().set(
                    mapOf(
                        "teamId" to cleanTeamId,
                        "itemId" to docRef.id,
                        "itemName" to cleanName,
                        "actionType" to "add",
                        "deltaQuantity" to item.quantity,
                        "resultingQuantity" to item.quantity,
                        "actorUserId" to uid,
                        "actorName" to actorName.trim().ifBlank { "Takım Üyesi" }.take(120),
                        "note" to "İlk stok kaydı oluşturuldu",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(payload).await()
            }
            if (item.minStockThreshold > 0L && item.quantity <= item.minStockThreshold) {
                baseRepo.createNotification(
                    recipientUserId = "managers",
                    title = "Düşük Stok Uyarısı: $cleanName",
                    message = "$cleanName stoğu kritik seviyede (${item.quantity} ${item.unit}).",
                    type = "low_stock",
                    targetId = docRef.id,
                    senderName = actorName,
                    senderId = uid,
                    teamId = cleanTeamId,
                    teamName = teamName
                )
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, "teams/$cleanTeamId/inventory")
            Result.failure(e)
        }
    }

    suspend fun deleteInventoryItem(teamId: String, itemId: String): Result<Unit> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val docRef = inventoryCol(cleanTeamId).document(itemId)
        return try {
            try {
                val photoPath = docRef.get().await().getString("photoStoragePath").orEmpty()
                if (photoPath.isNotBlank()) baseRepo.deleteStorageObject(photoPath)
            } catch (_: Exception) {
            }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "teams/$cleanTeamId/inventory/$itemId")
            Result.failure(e)
        }
    }

    /**
     * Atomically adjusts item stock via Firestore Transaction so stock can never drop below 0
     * or below currently loaned units.
     */
    suspend fun adjustInventoryStock(
        teamId: String,
        itemId: String,
        delta: Long,
        actorName: String,
        note: String = "",
        teamName: String = ""
    ): Result<Long> {
        if (delta == 0L) return Result.success(0L)
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val itemRef = inventoryCol(cleanTeamId).document(itemId)
        val logRef = inventoryLogsCol(cleanTeamId).document()
        return try {
            var itemName = ""
            var unit = "Adet"
            var threshold = 0L
            var crossedLowStock = false
            val newQty = db.runTransaction { tx ->
                val snap = tx.get(itemRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Malzeme kaydı bulunamadı.")
                }
                val currentQty = snap.getLong("quantity") ?: 0L
                val loanedQty = snap.getLong("loanedQuantity") ?: 0L
                threshold = snap.getLong("minStockThreshold") ?: 0L
                itemName = snap.getString("name").orEmpty()
                unit = snap.getString("unit") ?: "Adet"
                val resulting = currentQty + delta
                if (resulting < 0L) {
                    throw IllegalArgumentException("Stok miktarı 0'ın altına düşemez (Mevcut: $currentQty $unit).")
                }
                if (resulting < loanedQty) {
                    throw IllegalArgumentException("Ödünç verilmiş $loanedQty $unit geri alınmadan toplam stok bunun altına düşürülemez.")
                }
                crossedLowStock = threshold > 0L && resulting <= threshold && currentQty > threshold
                tx.update(
                    itemRef,
                    mapOf(
                        "quantity" to resulting,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    logRef,
                    mapOf(
                        "teamId" to cleanTeamId,
                        "itemId" to itemId,
                        "itemName" to itemName,
                        "actionType" to if (delta > 0L) "increment" else "decrement",
                        "deltaQuantity" to delta,
                        "resultingQuantity" to resulting,
                        "actorUserId" to uid,
                        "actorName" to actorName.trim().ifBlank { "Takım Üyesi" }.take(120),
                        "note" to note.trim().take(240),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                resulting
            }.await()

            if (crossedLowStock) {
                baseRepo.createNotification(
                    recipientUserId = "managers",
                    title = "Düşük Stok Uyarısı: $itemName",
                    message = "$itemName stoğu minimum eşiğe düştü ($newQty $unit).",
                    type = "low_stock",
                    targetId = itemId,
                    senderName = actorName,
                    senderId = uid,
                    teamId = cleanTeamId,
                    teamName = teamName
                )
            }
            Result.success(newQty)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "teams/$cleanTeamId/inventory/$itemId")
            Result.failure(e)
        }
    }

    suspend fun lendOrReturnInventoryItem(
        teamId: String,
        itemId: String,
        isReturning: Boolean,
        amount: Long,
        borrowerUserId: String,
        borrowerName: String,
        actorName: String,
        note: String = ""
    ): Result<Unit> {
        if (amount <= 0L) {
            return Result.failure(IllegalArgumentException("Miktar en az 1 olmalıdır."))
        }
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val itemRef = inventoryCol(cleanTeamId).document(itemId)
        val logRef = inventoryLogsCol(cleanTeamId).document()
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(itemRef)
                if (!snap.exists()) throw IllegalStateException("Malzeme bulunamadı.")
                val totalQty = snap.getLong("quantity") ?: 0L
                val currentLoaned = snap.getLong("loanedQuantity") ?: 0L
                val itemName = snap.getString("name").orEmpty()
                val unit = snap.getString("unit") ?: "Adet"

                if (!isReturning) {
                    val available = (totalQty - currentLoaned).coerceAtLeast(0L)
                    if (amount > available) {
                        throw IllegalArgumentException("Ödünç verilebilecek yeterli boşta stok yok (Müsait: $available $unit).")
                    }
                    val nextLoaned = currentLoaned + amount
                    tx.update(
                        itemRef,
                        mapOf(
                            "loanedQuantity" to nextLoaned,
                            "loanedToUserId" to borrowerUserId.trim().take(128),
                            "loanedToName" to borrowerName.trim().take(120),
                            "loanedAtMs" to System.currentTimeMillis(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        logRef,
                        mapOf(
                            "teamId" to cleanTeamId,
                            "itemId" to itemId,
                            "itemName" to itemName,
                            "actionType" to "lend",
                            "deltaQuantity" to -amount,
                            "resultingQuantity" to totalQty,
                            "actorUserId" to uid,
                            "actorName" to actorName.trim().ifBlank { "Takım Üyesi" }.take(120),
                            "targetUserId" to borrowerUserId.trim().take(128),
                            "targetUserName" to borrowerName.trim().take(120),
                            "note" to note.trim().ifBlank { "${borrowerName.ifBlank { "Üye" }} tarafından ödünç alındı" }.take(240),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    if (currentLoaned <= 0L) {
                        throw IllegalArgumentException("Bu malzemede aktif ödünç kaydı yok.")
                    }
                    val actualReturn = amount.coerceAtMost(currentLoaned)
                    val nextLoaned = (currentLoaned - actualReturn).coerceAtLeast(0L)
                    tx.update(
                        itemRef,
                        mapOf(
                            "loanedQuantity" to nextLoaned,
                            "loanedToUserId" to if (nextLoaned == 0L) "" else (snap.getString("loanedToUserId") ?: ""),
                            "loanedToName" to if (nextLoaned == 0L) "" else (snap.getString("loanedToName") ?: ""),
                            "loanedAtMs" to if (nextLoaned == 0L) 0L else (snap.getLong("loanedAtMs") ?: 0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        logRef,
                        mapOf(
                            "teamId" to cleanTeamId,
                            "itemId" to itemId,
                            "itemName" to itemName,
                            "actionType" to "return",
                            "deltaQuantity" to actualReturn,
                            "resultingQuantity" to totalQty,
                            "actorUserId" to uid,
                            "actorName" to actorName.trim().ifBlank { "Takım Üyesi" }.take(120),
                            "targetUserId" to (snap.getString("loanedToUserId") ?: ""),
                            "targetUserName" to (snap.getString("loanedToName") ?: ""),
                            "note" to note.trim().ifBlank { "Atölyeye iade edildi" }.take(240),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "teams/$cleanTeamId/inventory/$itemId")
            Result.failure(e)
        }
    }

    // ==========================================
    // DEDUPLICATED SMART REMINDERS (OVERDUE TASKS & UPCOMING COMPETITIONS)
    // ==========================================

    suspend fun checkAndTriggerTeamReminders(
        context: Context,
        teamId: String,
        teamName: String,
        currentUserId: String,
        tasks: List<TeamTask>,
        competitions: List<TeamCompetition>,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (teamId.isBlank() || currentUserId.isBlank()) return
        // 1. Overdue tasks assigned to current user (deduped 24h)
        tasks.filter {
            it.isOverdue(nowMs) && (currentUserId in it.effectiveAssigneeIds() || it.createdById == currentUserId)
        }.take(3).forEach { task ->
            val key = "overdue_${teamId}_${task.id}"
            if (NotificationPreferences.shouldEmitDeduplicatedReminder(context, currentUserId, key, nowMs)) {
                baseRepo.createNotification(
                    recipientUserId = currentUserId,
                    title = "Geciken Görev Hatırlatması",
                    message = "\"${task.title}\" görevinin teslim tarihi geçti (${task.dueDateText.ifBlank { "Planlanan tarih" }}).",
                    type = "task_overdue",
                    targetId = task.id,
                    senderName = "Takım Takibi",
                    senderId = currentUserId,
                    teamId = teamId,
                    teamName = teamName
                )
            }
        }

        // 2. Upcoming competitions within 3 days
        competitions.filter { comp ->
            val days = comp.daysUntilCompetition(nowMs)
            days != null && days in 0L..3L &&
                CompetitionParticipationStatus.normalize(comp.participationStatus) != CompetitionParticipationStatus.CANCELLED
        }.take(2).forEach { comp ->
            val days = comp.daysUntilCompetition(nowMs) ?: 0L
            val key = "comp_${teamId}_${comp.id}_${days}d"
            if (NotificationPreferences.shouldEmitDeduplicatedReminder(context, currentUserId, key, nowMs)) {
                val whenText = if (days == 0L) "Bugün!" else "$days gün kaldı"
                baseRepo.createNotification(
                    recipientUserId = currentUserId,
                    title = "Yarışma Yaklaşıyor: ${comp.name}",
                    message = "${comp.name} için $whenText • Hazırlık: ${CompetitionPrepStage.displayName(comp.prepStage)}",
                    type = "competition_reminder",
                    targetId = comp.id,
                    senderName = "Yarışma Takvimi",
                    senderId = currentUserId,
                    teamId = teamId,
                    teamName = teamName
                )
            }
        }
    }
}
