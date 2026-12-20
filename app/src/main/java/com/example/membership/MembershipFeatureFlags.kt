package com.example.membership

/**
 * Centralized feature flag configuration for the membership, purchase, ads, and future premium systems.
 *
 * Notice that `membershipScreenVisible` is intentionally decoupled from `membershipEnabled` and all
 * development flags so that the `Üyelik` informational screen remains visible while every purchase,
 * ad, multi-team limit, multi-account, and cross-team collaboration feature stays strictly disabled.
 */
data class MembershipFeatureFlags(
    val membershipScreenVisible: Boolean = true,
    val membershipEnabled: Boolean = false,
    val purchasesEnabled: Boolean = false,
    val adsEnabled: Boolean = false,
    val multiTeamCreationEnabled: Boolean = false,
    val multipleGoogleAccountsEnabled: Boolean = false,
    val accountSwitchingEnabled: Boolean = false,
    val crossTeamCollaborationEnabled: Boolean = false
) {
    companion object {
        /**
         * Production defaults for the current release phase:
         * ONLY the `Üyelik` screen is reachable; all active billing, ads, and gated capabilities are OFF.
         */
        val CURRENT_DEFAULTS = MembershipFeatureFlags(
            membershipScreenVisible = true,
            membershipEnabled = false,
            purchasesEnabled = false,
            adsEnabled = false,
            multiTeamCreationEnabled = false,
            multipleGoogleAccountsEnabled = false,
            accountSwitchingEnabled = false,
            crossTeamCollaborationEnabled = false
        )
    }
}

/**
 * Provider abstraction so flags can later be backed by server-controlled config or remote flags
 * without changing entitlement consumers across the codebase.
 */
interface FeatureFlagProvider {
    fun getFlags(): MembershipFeatureFlags
}

class StaticFeatureFlagProvider(
    private val flags: MembershipFeatureFlags = MembershipFeatureFlags.CURRENT_DEFAULTS
) : FeatureFlagProvider {
    override fun getFlags(): MembershipFeatureFlags = flags
}
