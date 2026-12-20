package com.example.ads

import com.example.membership.AccountMembership
import com.example.membership.MembershipEntitlementService

/**
 * Centralized catalog of potential future advertising placements.
 * NONE of these placements render any UI boxes, loading spinners, or SDK calls while ads are off.
 */
enum class AdPlacement(
    val key: String,
    val description: String
) {
    HOME_FEED(
        key = "home_feed",
        description = "Ana sayfadaki uygun içerik bölümlerinin arasında"
    ),
    TASKS_LIST_END(
        key = "tasks_list_end",
        description = "Görev listesinin sonunda, oluşturma ve görüntülemeyi engellemeyecek şekilde"
    ),
    INVENTORY_LIST_BOTTOM(
        key = "inventory_list_bottom",
        description = "Envanter listesinin alt bölümünde"
    ),
    CALENDAR_BOTTOM(
        key = "calendar_bottom",
        description = "Takvim ekranının alt bölümünde"
    ),
    ANNOUNCEMENTS_FEED(
        key = "announcements_feed",
        description = "Duyuru içeriklerinin arasında"
    )
}

/**
 * Per-placement frequency and activation rule for future ad serving.
 */
data class AdPlacementRule(
    val placement: AdPlacement,
    val enabled: Boolean = false,
    val minItemsBeforeDisplay: Int = 4,
    val maxPerScreen: Int = 1
)

/**
 * Centralized ad configuration.
 * All advertising is strictly disabled in the current release (`globalAdsEnabled = false`,
 * `providerId = "none"`, and every placement rule has `enabled = false`).
 */
data class AdConfig(
    val globalAdsEnabled: Boolean = false,
    val providerId: String = "none",
    val placementRules: Map<AdPlacement, AdPlacementRule> = AdPlacement.entries.associateWith { placement ->
        AdPlacementRule(
            placement = placement,
            enabled = false,
            minItemsBeforeDisplay = when (placement) {
                AdPlacement.HOME_FEED -> 2
                AdPlacement.TASKS_LIST_END -> 3
                AdPlacement.INVENTORY_LIST_BOTTOM -> 3
                AdPlacement.CALENDAR_BOTTOM -> 1
                AdPlacement.ANNOUNCEMENTS_FEED -> 3
            },
            maxPerScreen = 1
        )
    }
) {
    fun ruleFor(placement: AdPlacement): AdPlacementRule =
        placementRules[placement] ?: AdPlacementRule(placement = placement, enabled = false)
}

/**
 * Passive provider abstraction so an ad SDK (e.g., Google AdMob) could be plugged in later
 * without coupling app screens or policy checks to a specific vendor SDK.
 *
 * NOTE: No ad SDK, AdMob dependency, AD_ID permission, or ad request exists in this app.
 */
interface AdProvider {
    val providerId: String
    fun isReady(): Boolean
    fun canServePlacement(placement: AdPlacement): Boolean
}

/**
 * No-op passive provider used while advertising is completely disabled.
 */
data object NoOpAdProvider : AdProvider {
    override val providerId: String = "none"
    override fun isReady(): Boolean = false
    override fun canServePlacement(placement: AdPlacement): Boolean = false
}

/**
 * Central policy gate combining global config, feature flags, placement rules,
 * user entitlement (`adsFree`), and provider readiness.
 */
class AdPolicyController(
    private val entitlementService: MembershipEntitlementService,
    private val config: AdConfig = AdConfig(),
    private val provider: AdProvider = NoOpAdProvider
) {
    fun shouldDisplayAd(
        placement: AdPlacement,
        membership: AccountMembership?,
        itemCount: Int = 0,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!config.globalAdsEnabled) return false
        if (!entitlementService.shouldShowAds(membership, nowMs)) return false
        val rule = config.ruleFor(placement)
        if (!rule.enabled) return false
        if (itemCount < rule.minItemsBeforeDisplay) return false
        if (!provider.isReady()) return false
        return provider.canServePlacement(placement)
    }

    fun getAllDefinedPlacements(): List<AdPlacement> = AdPlacement.entries

    fun getRule(placement: AdPlacement): AdPlacementRule = config.ruleFor(placement)
}
