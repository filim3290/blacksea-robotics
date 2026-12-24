package com.example.data

import com.example.model.AchievementDefinition
import com.example.model.DefaultAchievements
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.UserAchievement
import com.example.model.UserDigitalProfile
import com.example.model.XpRuleConfig
import com.example.model.XpSourceType
import com.example.model.XpTransaction
import com.example.model.buildUserAchievementId
import com.example.model.buildXpReversalId
import com.example.model.buildXpTransactionId
import com.example.notifications.FcmPushClient
import com.example.util.SharedHttpClient
import com.example.util.logDebugWarn
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class XpAwardResult(
    val awardedXp: Int = 0,
    val duplicate: Boolean = false,
    val unlockedBadges: List<String> = emptyList(),
    val viaServer: Boolean = false,
    val message: String = ""
)

/**
 * Manages configurable XP rules, immutable XP transaction history, achievements/badges,
 * and privacy-safe digital member profiles backed by Firestore + verified Worker endpoints.
 */
class GamificationRepository(val baseRepo: BlackseaRepository) {

    private val db get() = baseRepo.db
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun xpRulesDoc() = db.collection("app_config").document("xp_rules")
    private fun xpTxCol() = db.collection("xpTransactions")
    private fun achievementsCol() = db.collection("achievements")
    private fun userAchievementsCol() = db.collection("userAchievements")
    private fun digitalProfilesCol() = db.collection("userProfiles")

    // =========================================================
    // XP RULE CONFIG (app_config/xp_rules)
    // =========================================================

    fun observeXpRuleConfig(): Flow<XpRuleConfig> =
        xpRulesDoc()
            .snapshots()
            .map { snap -> snap.toObject(XpRuleConfig::class.java) ?: XpRuleConfig() }
            .catch { error ->
                logDebugWarn("GamificationRepo", "observeXpRuleConfig fallback to defaults", error)
                emit(XpRuleConfig())
            }

    suspend fun saveXpRuleConfig(config: XpRuleConfig): Result<Unit> {
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanThresholds = if (config.levelThresholds.size >= 6) {
            config.levelThresholds.take(6).map { it.coerceAtLeast(0) }.sorted()
        } else {
            XpRuleConfig.DEFAULT_LEVEL_THRESHOLDS
        }
        val cleanTitles = if (config.levelTitles.size >= 6) {
            config.levelTitles.take(6).mapIndexed { idx, t ->
                t.trim().ifBlank { XpRuleConfig.DEFAULT_LEVEL_TITLES[idx] }.take(40)
            }
        } else {
            XpRuleConfig.DEFAULT_LEVEL_TITLES
        }
        val payload = mapOf(
            "taskCompleted" to config.taskCompleted.coerceIn(0, 250),
            "projectContribution" to config.projectContribution.coerceIn(0, 250),
            "trainingCompleted" to config.trainingCompleted.coerceIn(0, 250),
            "kbContentApproved" to config.kbContentApproved.coerceIn(0, 250),
            "competitionParticipation" to config.competitionParticipation.coerceIn(0, 250),
            "eventParticipation" to config.eventParticipation.coerceIn(0, 250),
            "levelThresholds" to cleanThresholds,
            "levelTitles" to cleanTitles,
            "updatedById" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            xpRulesDoc().set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_config/xp_rules")
            Result.failure(e)
        }
    }

    // =========================================================
    // DIGITAL MEMBER PROFILE (userProfiles/{userId})
    // =========================================================

    fun observeDigitalProfile(userId: String): Flow<UserDigitalProfile?> {
        if (userId.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return digitalProfilesCol()
            .document(userId)
            .snapshots()
            .map { snap -> snap.toObject(UserDigitalProfile::class.java) }
            .catch { error ->
                logDebugWarn("GamificationRepo", "observeDigitalProfile failed", error)
                emit(null)
            }
    }

    fun observeAllDigitalProfiles(limitCount: Long = 100L): Flow<List<UserDigitalProfile>> =
        digitalProfilesCol()
            .limit(limitCount)
            .snapshots()
            .map { snap -> snap.toObjects(UserDigitalProfile::class.java) }
            .catch { error ->
                logDebugWarn("GamificationRepo", "observeAllDigitalProfiles failed", error)
                emit(emptyList())
            }

    suspend fun upsertDigitalProfile(
        userId: String,
        displayName: String,
        username: String,
        photoUrl: String,
        bio: String,
        expertiseTags: List<String>,
        showBio: Boolean,
        showExpertise: Boolean,
        showProjects: Boolean,
        showBadges: Boolean,
        showStats: Boolean,
        showActivities: Boolean
    ): Result<Unit> {
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid != userId) {
            return Result.failure(SecurityException("Yalnızca kendi dijital profilinizi güncelleyebilirsiniz."))
        }
        val docRef = digitalProfilesCol().document(userId)
        val cleanTags = expertiseTags
            .map { it.trim().take(40) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(15)
        return try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createPayload = mapOf(
                    "userId" to userId,
                    "displayName" to displayName.trim().take(120),
                    "username" to username.trim().take(60),
                    "photoUrl" to photoUrl.trim().take(1500),
                    "bio" to bio.trim().take(600),
                    "expertiseTags" to cleanTags,
                    "showBio" to showBio,
                    "showExpertise" to showExpertise,
                    "showProjects" to showProjects,
                    "showBadges" to showBadges,
                    "showStats" to showStats,
                    "showActivities" to showActivities,
                    "completedTrainingsCount" to 0,
                    "completedTrainingIds" to emptyList<String>(),
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "displayName" to displayName.trim().take(120),
                    "username" to username.trim().take(60),
                    "photoUrl" to photoUrl.trim().take(1500),
                    "bio" to bio.trim().take(600),
                    "expertiseTags" to cleanTags,
                    "showBio" to showBio,
                    "showExpertise" to showExpertise,
                    "showProjects" to showProjects,
                    "showBadges" to showBadges,
                    "showStats" to showStats,
                    "showActivities" to showActivities,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "userProfiles/$userId")
            Result.failure(e)
        }
    }

    // =========================================================
    // XP TRANSACTIONS (IMMUTABLE LEDGER)
    // =========================================================

    fun observeUserXpTransactions(userId: String, limitCount: Long = 100L): Flow<List<XpTransaction>> {
        if (userId.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return xpTxCol()
            .whereEqualTo("userId", userId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limitCount)
            .snapshots()
            .map { snap -> snap.toObjects(XpTransaction::class.java) }
            .catch { error ->
                // Fallback without composite index if index not yet deployed in Console
                logDebugWarn("GamificationRepo", "observeUserXpTransactions fallback query", error)
                try {
                    val snap = xpTxCol().whereEqualTo("userId", userId).limit(limitCount).get().await()
                    emit(snap.toObjects(XpTransaction::class.java).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L })
                } catch (_: Exception) {
                    emit(emptyList())
                }
            }
    }

    fun observeTeamXpTransactions(teamId: String, limitCount: Long = 200L): Flow<List<XpTransaction>> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        return xpTxCol()
            .whereEqualTo("teamId", cleanTeamId)
            .limit(limitCount)
            .snapshots()
            .map { snap ->
                snap.toObjects(XpTransaction::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "xpTransactions")
                emit(emptyList())
            }
    }

    fun observeGlobalXpTransactions(limitCount: Long = 300L): Flow<List<XpTransaction>> =
        xpTxCol()
            .limit(limitCount)
            .snapshots()
            .map { snap ->
                snap.toObjects(XpTransaction::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                handleFirestoreError(error, OperationType.LIST, "xpTransactions")
                emit(emptyList())
            }

    /**
     * Awards XP through the verified Cloudflare Worker endpoint first (authoritative, reads xp_rules,
     * prevents self-XP forgery and enforces deterministic duplicate prevention).
     * When the Worker URL is not configured yet and the caller is a team manager/platform admin,
     * writes a strictly rules-validated deterministic ledger entry directly to Firestore.
     */
    suspend fun awardXpVerified(
        targetUserId: String,
        teamId: String,
        sourceType: String,
        sourceId: String,
        reason: String,
        actorName: String,
        config: XpRuleConfig = XpRuleConfig(),
        canWriteAsManager: Boolean = false
    ): Result<XpAwardResult> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val cleanTarget = targetUserId.trim()
        if (cleanTarget.isBlank() || sourceId.isBlank() || sourceType !in XpSourceType.ALL) {
            return Result.failure(IllegalArgumentException("Geçersiz XP işlem bilgisi."))
        }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        // 1. Try authoritative server-side Cloudflare Worker endpoint when configured
        val workerBase = FcmPushClient.getWorkerBaseUrl()
        if (workerBase.isNotBlank()) {
            val serverRes = callWorkerXpEndpoint(
                endpoint = "$workerBase/award-xp",
                body = JSONObject().apply {
                    put("targetUserId", cleanTarget)
                    put("teamId", cleanTeamId)
                    put("sourceType", sourceType)
                    put("sourceId", sourceId)
                    put("reason", reason.trim().take(240))
                }
            )
            if (serverRes.isSuccess) return serverRes
            logDebugWarn("GamificationRepo", "Worker /award-xp failed", serverRes.exceptionOrNull())
        }

        // 2. Direct Firestore write verified by Firestore Security Rules:
        //    - Managers/admins may write verified team awards.
        //    - Active members may record their own task_completed XP (rules verify status == 'done',
        //      assignee/creator match, deterministic txId, and exact app_config/xp_rules amount).
        val isSelfTaskCompletion = sourceType == XpSourceType.TASK_COMPLETED && cleanTarget == uid
        if (!canWriteAsManager && !isSelfTaskCompletion) {
            return Result.failure(
                IllegalStateException("Bu XP türü yalnızca yönetici onayıyla işlenebilir.")
            )
        }
        val amount = config.xpForSource(sourceType)
        if (amount <= 0) {
            return Result.success(XpAwardResult(awardedXp = 0, duplicate = false, viaServer = false))
        }
        val txId = buildXpTransactionId(sourceType, cleanTeamId, sourceId, cleanTarget)
        val docRef = xpTxCol().document(txId)
        return try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                return Result.success(
                    XpAwardResult(
                        awardedXp = 0,
                        duplicate = true,
                        viaServer = false,
                        message = "Bu işlem için XP zaten tanımlandı."
                    )
                )
            }
            docRef.set(
                mapOf(
                    "userId" to cleanTarget,
                    "teamId" to cleanTeamId,
                    "amount" to amount,
                    "sourceType" to sourceType,
                    "sourceId" to sourceId.take(128),
                    "reason" to reason.trim().ifBlank { XpSourceType.displayName(sourceType) }.take(240),
                    "actorId" to uid,
                    "actorName" to actorName.trim().ifBlank { "Yönetici" }.take(120),
                    "reversed" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(
                XpAwardResult(
                    awardedXp = amount,
                    duplicate = false,
                    viaServer = false,
                    message = "+$amount XP eklendi!"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "xpTransactions/$txId")
            Result.failure(e)
        }
    }

    /**
     * Reverses a previously awarded XP transaction using a deterministic reversal doc ID
     * (never deletes or mutates the original ledger row).
     */
    suspend fun revokeXpVerified(
        targetUserId: String,
        teamId: String,
        originalSourceType: String,
        sourceId: String,
        reason: String,
        actorName: String,
        canWriteAsManager: Boolean = false
    ): Result<XpAwardResult> {
        val cleanTeamId = teamId.ifBlank { PLATFORM_MAIN_TEAM_ID }
        val uid = try {
            baseRepo.requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val workerBase = FcmPushClient.getWorkerBaseUrl()
        if (workerBase.isNotBlank()) {
            val serverRes = callWorkerXpEndpoint(
                endpoint = "$workerBase/revoke-xp",
                body = JSONObject().apply {
                    put("targetUserId", targetUserId)
                    put("teamId", cleanTeamId)
                    put("sourceType", originalSourceType)
                    put("sourceId", sourceId)
                    put("reason", reason.trim().take(240))
                }
            )
            if (serverRes.isSuccess) return serverRes
        }
        val isSelfTaskReversal = originalSourceType == XpSourceType.TASK_COMPLETED && targetUserId == uid
        if (!canWriteAsManager && !isSelfTaskReversal) {
            return Result.success(XpAwardResult(awardedXp = 0, duplicate = false, viaServer = false))
        }
        val origId = buildXpTransactionId(originalSourceType, cleanTeamId, sourceId, targetUserId)
        val revId = buildXpReversalId(origId)
        return try {
            val origSnap = xpTxCol().document(origId).get().await()
            if (!origSnap.exists()) {
                return Result.success(XpAwardResult(awardedXp = 0, duplicate = true))
            }
            val revSnap = xpTxCol().document(revId).get().await()
            if (revSnap.exists()) {
                return Result.success(XpAwardResult(awardedXp = 0, duplicate = true))
            }
            val origAmount = (origSnap.getLong("amount") ?: 0L).toInt()
            if (origAmount <= 0) return Result.success(XpAwardResult(awardedXp = 0))
            xpTxCol().document(revId).set(
                mapOf(
                    "userId" to targetUserId,
                    "teamId" to cleanTeamId,
                    "amount" to -origAmount,
                    "sourceType" to XpSourceType.REVERSAL,
                    "sourceId" to origId.take(240),
                    "reason" to reason.trim().ifBlank { "Görev geri alındı / iptal edildi" }.take(240),
                    "actorId" to uid,
                    "actorName" to actorName.trim().ifBlank { "Yönetici" }.take(120),
                    "reversed" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(XpAwardResult(awardedXp = -origAmount, viaServer = false))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "xpTransactions/$revId")
            Result.failure(e)
        }
    }

    private suspend fun callWorkerXpEndpoint(endpoint: String, body: JSONObject): Result<XpAwardResult> =
        withContext(Dispatchers.IO) {
            try {
                val user = Firebase.auth.currentUser
                    ?: return@withContext Result.failure(IllegalStateException("Oturum açık değil."))
                val idToken = user.getIdToken(false).await().token
                    ?: return@withContext Result.failure(IllegalStateException("Kimlik doğrulama jetonu alınamadı."))
                val req = Request.Builder()
                    .url(endpoint)
                    .header("Authorization", "Bearer $idToken")
                    .post(body.toString().toRequestBody(jsonMedia))
                    .build()
                SharedHttpClient.base.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val json = runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
                    if (!resp.isSuccessful || !json.optBoolean("ok", false)) {
                        val err = json.optString("error", "http_${resp.code}")
                        return@withContext Result.failure(IllegalStateException(err))
                    }
                    val badgesJson = json.optJSONArray("unlockedBadges")
                    val badges = buildList {
                        if (badgesJson != null) {
                            for (i in 0 until badgesJson.length()) {
                                add(badgesJson.optString(i))
                            }
                        }
                    }.filter { it.isNotBlank() }
                    Result.success(
                        XpAwardResult(
                            awardedXp = json.optInt("awardedXp", 0),
                            duplicate = json.optBoolean("duplicate", false),
                            unlockedBadges = badges,
                            viaServer = true,
                            message = json.optString("message", "")
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    // =========================================================
    // ACHIEVEMENTS & BADGES (achievements / userAchievements)
    // =========================================================

    fun observeAchievementCatalog(): Flow<List<AchievementDefinition>> =
        achievementsCol()
            .snapshots()
            .map { snap ->
                val remote = snap.toObjects(AchievementDefinition::class.java)
                val byId = DefaultAchievements.ALL.associateBy { it.id }.toMutableMap()
                remote.forEach { if (it.id.isNotBlank()) byId[it.id] = it }
                byId.values.sortedBy { it.orderIndex }
            }
            .catch {
                emit(DefaultAchievements.ALL)
            }

    fun observeUserAchievements(userId: String): Flow<List<UserAchievement>> {
        if (userId.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return userAchievementsCol()
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snap -> snap.toObjects(UserAchievement::class.java) }
            .catch { error ->
                logDebugWarn("GamificationRepo", "observeUserAchievements failed", error)
                emit(emptyList())
            }
    }

    suspend fun grantMissingAchievementsAsManager(
        userId: String,
        teamId: String,
        achievementIds: Set<String>
    ): Result<Int> {
        var granted = 0
        for (achId in achievementIds) {
            val docId = buildUserAchievementId(userId, achId)
            val docRef = userAchievementsCol().document(docId)
            try {
                if (!docRef.get().await().exists()) {
                    docRef.set(
                        mapOf(
                            "userId" to userId,
                            "achievementId" to achId,
                            "teamId" to teamId.ifBlank { PLATFORM_MAIN_TEAM_ID },
                            "earnedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    granted++
                }
            } catch (e: Exception) {
                logDebugWarn("GamificationRepo", "grantMissingAchievements skipped $achId", e)
            }
        }
        return Result.success(granted)
    }
}
