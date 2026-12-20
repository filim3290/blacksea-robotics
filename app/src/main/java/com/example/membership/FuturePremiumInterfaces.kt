package com.example.membership

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

// =========================================================================
// 1. FUTURE GOOGLE PLAY BILLING SERVICE INTERFACE (INACTIVE)
// =========================================================================

/**
 * Product catalog descriptor prepared for future Google Play Billing integration.
 */
data class BillingProductOffer(
    val productId: String,
    val planId: SubscriptionPlanId,
    val billingPeriod: BillingPeriod,
    val formattedPrice: String,
    val autoRenewing: Boolean = true
)

/**
 * Read-only purchase history entry prepared for future server-verified billing records.
 * Deliberately excludes card numbers, CVV, or payment method secrets.
 */
@Keep
@IgnoreExtraProperties
data class BillingHistoryEntry(
    @DocumentId
    val id: String = "",
    val userId: String = "",
    val planId: String = SubscriptionPlanId.FREE.id,
    val billingPeriod: String = BillingPeriod.MONTHLY.id,
    val status: String = SubscriptionStatus.FREE.value,
    val amountFormatted: String = "",
    val provider: String = "none",
    val purchasedAt: Timestamp? = null,
    val expiresAt: Timestamp? = null
)

sealed class BillingActionResult<out T> {
    data class Success<T>(val value: T) : BillingActionResult<T>()
    data object NotActiveYet : BillingActionResult<Nothing>()
    data class Error(val message: String) : BillingActionResult<Nothing>()
}

/**
 * Abstraction for future Google Play Billing integration.
 * No payment SDK or live checkout flow is attached in the current release.
 */
interface MembershipBillingService {
    fun isBillingAvailable(): Boolean
    suspend fun queryAvailableOffers(): BillingActionResult<List<BillingProductOffer>>
    suspend fun startSubscriptionCheckout(
        userId: String,
        planId: SubscriptionPlanId,
        period: BillingPeriod = BillingPeriod.MONTHLY
    ): BillingActionResult<Unit>
    suspend fun cancelSubscription(userId: String): BillingActionResult<Unit>
    suspend fun restorePurchases(userId: String): BillingActionResult<AccountMembership>
    suspend fun getBillingHistory(userId: String): BillingActionResult<List<BillingHistoryEntry>>
}

/**
 * Safe passive billing service used while `purchasesEnabled == false`.
 * Never initiates charges, never collects card info, and never activates PLUS/PRO locally.
 */
class InactiveMembershipBillingService(
    private val entitlementService: MembershipEntitlementService
) : MembershipBillingService {
    override fun isBillingAvailable(): Boolean =
        entitlementService.getFlags().purchasesEnabled &&
            entitlementService.getFlags().membershipEnabled

    override suspend fun queryAvailableOffers(): BillingActionResult<List<BillingProductOffer>> =
        if (!isBillingAvailable()) BillingActionResult.NotActiveYet
        else BillingActionResult.Error("Ödeme sağlayıcısı henüz yapılandırılmadı.")

    override suspend fun startSubscriptionCheckout(
        userId: String,
        planId: SubscriptionPlanId,
        period: BillingPeriod
    ): BillingActionResult<Unit> = BillingActionResult.NotActiveYet

    override suspend fun cancelSubscription(userId: String): BillingActionResult<Unit> =
        BillingActionResult.NotActiveYet

    override suspend fun restorePurchases(userId: String): BillingActionResult<AccountMembership> =
        BillingActionResult.NotActiveYet

    override suspend fun getBillingHistory(userId: String): BillingActionResult<List<BillingHistoryEntry>> =
        BillingActionResult.NotActiveYet
}

// =========================================================================
// 2. FUTURE MULTI-GOOGLE ACCOUNT & SESSION SWITCHING ARCHITECTURE (HIDDEN)
// =========================================================================

/**
 * Non-sensitive metadata representing a linked Google account for future Plus/Pro multi-account
 * management. Passwords, OAuth access tokens, refresh tokens, and ID tokens are strictly forbidden
 * from being stored in this model or local preferences.
 */
data class LinkedGoogleAccountMetadata(
    val uid: String,
    val email: String,
    val displayName: String = "",
    val photoUrl: String = "",
    val isPrimary: Boolean = false,
    val linkedAtMs: Long = 0L
)

/**
 * Immutable session snapshot for future account switching between linked Google accounts.
 * Current single-account Firebase Authentication & Credential Manager login remains untouched.
 */
data class MultiAccountSessionState(
    val activeUid: String = "",
    val linkedAccounts: List<LinkedGoogleAccountMetadata> = emptyList(),
    val isSwitchingSupported: Boolean = false
)

/**
 * Service contract prepared for future Credential Manager-based multi-account linking & switching.
 */
interface MultiAccountSessionService {
    fun getSessionState(): MultiAccountSessionState
    suspend fun linkGoogleAccount(
        currentMembership: AccountMembership?,
        accountMetadata: LinkedGoogleAccountMetadata
    ): FeatureAccessDecision
    suspend fun unlinkGoogleAccount(
        currentMembership: AccountMembership?,
        targetUid: String
    ): FeatureAccessDecision
    suspend fun switchActiveAccount(
        currentMembership: AccountMembership?,
        targetUid: String
    ): FeatureAccessDecision
}

/**
 * Safe disabled implementation used while `multipleGoogleAccountsEnabled` and
 * `accountSwitchingEnabled` are `false`. Preserves existing single-account Google Sign-In cleanly.
 */
class DisabledMultiAccountSessionService(
    private val entitlementService: MembershipEntitlementService
) : MultiAccountSessionService {
    override fun getSessionState(): MultiAccountSessionState = MultiAccountSessionState(
        isSwitchingSupported = false
    )

    override suspend fun linkGoogleAccount(
        currentMembership: AccountMembership?,
        accountMetadata: LinkedGoogleAccountMetadata
    ): FeatureAccessDecision = entitlementService.canAddGoogleAccount(currentMembership)

    override suspend fun unlinkGoogleAccount(
        currentMembership: AccountMembership?,
        targetUid: String
    ): FeatureAccessDecision = entitlementService.canAddGoogleAccount(currentMembership)

    override suspend fun switchActiveAccount(
        currentMembership: AccountMembership?,
        targetUid: String
    ): FeatureAccessDecision = entitlementService.canSwitchGoogleAccount(currentMembership)
}

// =========================================================================
// 3. FUTURE PRO CROSS-TEAM COLLABORATION DATA MODEL & SERVICE (HIDDEN)
// =========================================================================

enum class CrossTeamCollaborationStatus(val value: String) {
    PENDING("pending"),
    ACTIVE("active"),
    REJECTED("rejected"),
    REVOKED("revoked"),
    EXPIRED("expired");

    companion object {
        fun normalize(raw: String?): CrossTeamCollaborationStatus {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.value == clean } ?: PENDING
        }
    }
}

/**
 * Explicitly scoped shared resources allowed inside a future Pro cross-team collaboration.
 * Private team chat messages, member PII, and internal inventory logs are excluded by default
 * to preserve strict team data isolation.
 */
enum class CrossTeamSharedScope(val key: String, val label: String) {
    SHARED_ANNOUNCEMENTS("shared_announcements", "Ortak Duyurular"),
    SHARED_CALENDAR_EVENTS("shared_calendar_events", "Ortak Takvim Etkinlikleri"),
    SHARED_TASKS("shared_tasks", "Ortak Görevler"),
    SHARED_FILES("shared_files", "Ortak Paylaşım Dosyaları");

    companion object {
        fun normalizeAll(keys: List<String>): Set<CrossTeamSharedScope> =
            keys.mapNotNull { key -> entries.firstOrNull { it.key == key.trim().lowercase() } }.toSet()
    }
}

/**
 * Invitation document blueprint for future Pro cross-team collaboration (`cross_team_invites/{inviteId}`).
 * Protected by server-side validation and default-deny client rules until enabled.
 */
@Keep
@IgnoreExtraProperties
data class CrossTeamCollaborationInvite(
    @DocumentId
    val id: String = "",
    val sourceTeamId: String = "",
    val targetTeamId: String = "",
    val invitedByUserId: String = "",
    val note: String = "",
    val requestedScopes: List<String> = emptyList(),
    val status: String = CrossTeamCollaborationStatus.PENDING.value,
    val respondedByUserId: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
    val expiresAt: Timestamp? = null
)

/**
 * Active collaboration link blueprint (`cross_team_collaborations/{collabId}`).
 * Explicitly tracks granted scopes per direction so private team data stays strictly isolated.
 */
@Keep
@IgnoreExtraProperties
data class CrossTeamCollaborationRecord(
    @DocumentId
    val id: String = "",
    val sourceTeamId: String = "",
    val targetTeamId: String = "",
    val participantTeamIds: List<String> = emptyList(),
    val sharedScopes: List<String> = emptyList(),
    val status: String = CrossTeamCollaborationStatus.PENDING.value,
    val createdByUserId: String = "",
    val approvedByUserId: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun hasScope(scope: CrossTeamSharedScope): Boolean =
        CrossTeamCollaborationStatus.normalize(status) == CrossTeamCollaborationStatus.ACTIVE &&
            sharedScopes.contains(scope.key)

    fun involvesTeam(teamId: String): Boolean =
        teamId.isNotBlank() && (sourceTeamId == teamId || targetTeamId == teamId || participantTeamIds.contains(teamId))

    fun canTeamAccessScope(requestingTeamId: String, scope: CrossTeamSharedScope): Boolean =
        involvesTeam(requestingTeamId) && hasScope(scope)
}

/**
 * Service contract prepared for future server-backed Pro cross-team collaborations.
 */
interface CrossTeamCollaborationService {
    suspend fun createCollaborationInvite(
        membership: AccountMembership?,
        sourceTeamId: String,
        targetTeamId: String,
        requestedScopes: Set<CrossTeamSharedScope>,
        note: String = ""
    ): FeatureAccessDecision

    suspend fun respondToInvite(
        membership: AccountMembership?,
        inviteId: String,
        accept: Boolean
    ): FeatureAccessDecision

    suspend fun revokeCollaboration(
        membership: AccountMembership?,
        collaborationId: String
    ): FeatureAccessDecision
}

/**
 * Safe disabled implementation used while `crossTeamCollaborationEnabled` is `false`.
 * Blocks all client-initiated cross-team workspace access and prevents private data leaks.
 */
class DisabledCrossTeamCollaborationService(
    private val entitlementService: MembershipEntitlementService
) : CrossTeamCollaborationService {
    override suspend fun createCollaborationInvite(
        membership: AccountMembership?,
        sourceTeamId: String,
        targetTeamId: String,
        requestedScopes: Set<CrossTeamSharedScope>,
        note: String
    ): FeatureAccessDecision {
        val gate = entitlementService.canCollaborateCrossTeam(membership)
        if (!gate.isAllowed) return gate
        if (sourceTeamId.isBlank() || targetTeamId.isBlank() || sourceTeamId == targetTeamId) {
            return FeatureAccessDecision.DeniedFeatureDisabled("invalidCollaborationTeams")
        }
        return FeatureAccessDecision.DeniedFeatureDisabled("crossTeamCollaborationEnabled")
    }

    override suspend fun respondToInvite(
        membership: AccountMembership?,
        inviteId: String,
        accept: Boolean
    ): FeatureAccessDecision = entitlementService.canCollaborateCrossTeam(membership)

    override suspend fun revokeCollaboration(
        membership: AccountMembership?,
        collaborationId: String
    ): FeatureAccessDecision = entitlementService.canCollaborateCrossTeam(membership)
}
