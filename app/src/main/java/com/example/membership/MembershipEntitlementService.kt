package com.example.membership

/**
 * Result of checking whether a user may access a gated premium capability.
 */
sealed class FeatureAccessDecision {
    data object Allowed : FeatureAccessDecision()
    data class DeniedFeatureDisabled(val featureKey: String) : FeatureAccessDecision()
    data class DeniedPlanRequired(
        val requiredPlan: SubscriptionPlanId,
        val currentPlan: SubscriptionPlanId
    ) : FeatureAccessDecision()

    val isAllowed: Boolean
        get() = this is Allowed
}

/**
 * Result of evaluating a user's team creation capacity against centralized membership rules.
 */
sealed class TeamCreationDecision {
    data object AllowedExistingFreeRights : TeamCreationDecision()
    data class AllowedWithinLimit(val currentCount: Int, val maxTeams: Int) : TeamCreationDecision()
    data object AllowedUnlimited : TeamCreationDecision()
    data class DeniedLimitReached(
        val currentCount: Int,
        val maxTeams: Int,
        val planId: SubscriptionPlanId
    ) : TeamCreationDecision()

    val isAllowed: Boolean
        get() = this !is DeniedLimitReached
}

/**
 * Result of checking whether purchasing a plan is currently open.
 */
sealed class PurchaseAvailability {
    data object Available : PurchaseAvailability()
    data object NotActiveYet : PurchaseAvailability()
    data object NotApplicableForFreePlan : PurchaseAvailability()
}

/**
 * Centralized membership authorization and entitlement service.
 *
 * Security invariants:
 * - Client code never mutates membership status or escalates plans.
 * - Existing free team features always remain accessible (`hasExistingTeamFeatureAccess() == true`).
 * - Hidden capabilities require BOTH the corresponding feature flag AND the active plan entitlement.
 * - Purchases are blocked whenever `purchasesEnabled == false`.
 * - Ads are blocked whenever `adsEnabled == false` OR the user's effective plan has `adsFree == true`.
 */
class MembershipEntitlementService(
    private val featureFlagProvider: FeatureFlagProvider = StaticFeatureFlagProvider(),
    val pricing: MembershipPricing = MembershipPricing.DEFAULT
) {
    fun getFlags(): MembershipFeatureFlags = featureFlagProvider.getFlags()

    fun isMembershipScreenVisible(): Boolean = getFlags().membershipScreenVisible

    fun getEntitlementsForPlan(planId: SubscriptionPlanId): PlanEntitlements =
        PlanEntitlements.forPlan(planId)

    /**
     * Resolves a user's effective entitlements. When `membershipEnabled` is false (current release),
     * every user receives FREE entitlements without retroactively restricting existing features.
     */
    fun getEffectiveEntitlements(
        membership: AccountMembership?,
        nowMs: Long = System.currentTimeMillis()
    ): PlanEntitlements {
        val flags = getFlags()
        if (!flags.membershipEnabled || membership == null) {
            return PlanEntitlements.FREE
        }
        val activePlan = membership.effectiveActivePlan(nowMs)
        return PlanEntitlements.forPlan(activePlan)
    }

    /**
     * Always returns true — existing Blacksea Robotics team collaboration features are free
     * and equal for every user.
     */
    fun hasExistingTeamFeatureAccess(): Boolean = true

    /**
     * Returns true ONLY when ads are globally enabled AND the user does not hold an ad-free plan.
     * In the current phase (`adsEnabled == false`), this always returns false.
     */
    fun shouldShowAds(
        membership: AccountMembership?,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val flags = getFlags()
        if (!flags.adsEnabled) return false
        return !getEffectiveEntitlements(membership, nowMs).adsFree
    }

    /**
     * Evaluates team creation eligibility.
     * When `multiTeamCreationEnabled` is false or the user is on FREE, existing free rights apply.
     * When enabled: PLUS allows up to 3 teams; PRO allows unlimited teams.
     */
    fun canCreateAdditionalTeam(
        membership: AccountMembership?,
        currentOwnedTeamsCount: Int,
        nowMs: Long = System.currentTimeMillis()
    ): TeamCreationDecision {
        val safeCount = currentOwnedTeamsCount.coerceAtLeast(0)
        val flags = getFlags()
        if (!flags.multiTeamCreationEnabled || !flags.membershipEnabled) {
            return TeamCreationDecision.AllowedExistingFreeRights
        }
        val entitlements = getEffectiveEntitlements(membership, nowMs)
        return when (val limit = entitlements.teamCreationLimit) {
            TeamCreationLimit.ExistingFreeRights -> TeamCreationDecision.AllowedExistingFreeRights
            TeamCreationLimit.Unlimited -> TeamCreationDecision.AllowedUnlimited
            is TeamCreationLimit.MaxTeams -> {
                if (safeCount < limit.limit) {
                    TeamCreationDecision.AllowedWithinLimit(safeCount, limit.limit)
                } else {
                    TeamCreationDecision.DeniedLimitReached(safeCount, limit.limit, entitlements.planId)
                }
            }
        }
    }

    fun canAddGoogleAccount(
        membership: AccountMembership?,
        nowMs: Long = System.currentTimeMillis()
    ): FeatureAccessDecision {
        val flags = getFlags()
        if (!flags.multipleGoogleAccountsEnabled || !flags.membershipEnabled) {
            return FeatureAccessDecision.DeniedFeatureDisabled("multipleGoogleAccountsEnabled")
        }
        val entitlements = getEffectiveEntitlements(membership, nowMs)
        return if (entitlements.multipleGoogleAccounts) {
            FeatureAccessDecision.Allowed
        } else {
            FeatureAccessDecision.DeniedPlanRequired(SubscriptionPlanId.PLUS, entitlements.planId)
        }
    }

    fun canSwitchGoogleAccount(
        membership: AccountMembership?,
        nowMs: Long = System.currentTimeMillis()
    ): FeatureAccessDecision {
        val flags = getFlags()
        if (!flags.accountSwitchingEnabled || !flags.membershipEnabled) {
            return FeatureAccessDecision.DeniedFeatureDisabled("accountSwitchingEnabled")
        }
        val entitlements = getEffectiveEntitlements(membership, nowMs)
        return if (entitlements.accountSwitching) {
            FeatureAccessDecision.Allowed
        } else {
            FeatureAccessDecision.DeniedPlanRequired(SubscriptionPlanId.PLUS, entitlements.planId)
        }
    }

    fun canCollaborateCrossTeam(
        membership: AccountMembership?,
        nowMs: Long = System.currentTimeMillis()
    ): FeatureAccessDecision {
        val flags = getFlags()
        if (!flags.crossTeamCollaborationEnabled || !flags.membershipEnabled) {
            return FeatureAccessDecision.DeniedFeatureDisabled("crossTeamCollaborationEnabled")
        }
        val entitlements = getEffectiveEntitlements(membership, nowMs)
        return if (entitlements.crossTeamCollaboration) {
            FeatureAccessDecision.Allowed
        } else {
            FeatureAccessDecision.DeniedPlanRequired(SubscriptionPlanId.PRO, entitlements.planId)
        }
    }

    fun checkPurchaseAvailability(planId: SubscriptionPlanId): PurchaseAvailability {
        if (planId == SubscriptionPlanId.FREE) {
            return PurchaseAvailability.NotApplicableForFreePlan
        }
        val flags = getFlags()
        return if (flags.purchasesEnabled && flags.membershipEnabled) {
            PurchaseAvailability.Available
        } else {
            PurchaseAvailability.NotActiveYet
        }
    }
}
