package com.example.ads

import com.example.membership.AccountMembership
import com.example.membership.MembershipEntitlementService

/**
 * Supported advertising formats for future monetization.
 * Team workspaces never show any of these formats.
 */
enum class AdFormat(
    val key: String,
    val label: String
) {
    /** Fixed banner slot — strictly restricted to 1 slot on the Teams tab. */
    BANNER_STATIC("banner_static", "Sabit Alan (Banner)"),

    /** Full-screen transition ad shown outside internal team activities (e.g., team applications). */
    INTERSTITIAL_FULLSCREEN("interstitial_fullscreen", "Tam Ekran Geçiş Reklamı"),

    /** Opt-in full-screen "reklam izle, ödül al" ad strictly initiated by the user. */
    REWARDED_FULLSCREEN("rewarded_fullscreen", "Tam Ekran Ödüllü Reklam")
}

/**
 * Screens/flows where ads are explicitly forbidden forever to protect team productivity.
 */
enum class ForbiddenAdArea(
    val key: String,
    val label: String
) {
    HOME_WORKSPACE("home_workspace", "Ana Sayfa (Takım Çalışma Özeti)"),
    ROOMS_CHAT("rooms_chat", "Takım Sohbet Odaları"),
    TASKS("tasks", "Görevler"),
    CALENDAR_COMPETITIONS("calendar_competitions", "Takvim ve Yarışmalar"),
    INVENTORY("inventory", "Envanter"),
    ROBOT_LAB("robot_lab", "Robot Laboratuvarı"),
    MATERIALS_FILES_IDEAS("materials_files_ideas", "Materyaller (Dosyalar ve Fikirler)"),
    TEAM_STATISTICS("team_statistics", "Takım İstatistikleri"),
    ANNOUNCEMENTS("announcements", "Duyurular"),
    ADMIN_MODERATION("admin_moderation", "Yönetici ve Moderasyon Paneli")
}

/**
 * Centralized catalog of potential future advertising placements.
 *
 * Design policy:
 * - ZERO ads inside any team workspace or internal team activity (`ForbiddenAdArea`).
 * - At most 1 static banner slot (`TEAMS_TAB_BANNER`) inside the Teams tab.
 * - Other placements are full-screen interstitial or user-initiated "reklam izle, ödül al"
 *   rewarded ads triggered strictly during non-workspace flows such as team applications.
 * - NONE of these placements render any UI boxes, loading spinners, or SDK calls right now.
 */
enum class AdPlacement(
    val key: String,
    val format: AdFormat,
    val description: String
) {
    TEAMS_TAB_BANNER(
        key = "teams_tab_banner",
        format = AdFormat.BANNER_STATIC,
        description = "Takımlar sekmesinde en fazla 1 adet sabit reklam alanı"
    ),
    TEAM_JOIN_APPLICATION(
        key = "team_join_application",
        format = AdFormat.INTERSTITIAL_FULLSCREEN,
        description = "Takıma katılma başvurusu tamamlanırken tam ekran reklam"
    ),
    TEAM_CREATE_APPLICATION(
        key = "team_create_application",
        format = AdFormat.INTERSTITIAL_FULLSCREEN,
        description = "Yeni takım oluşturma başvurusu gönderilirken tam ekran reklam"
    ),
    REWARDED_OPT_IN(
        key = "rewarded_opt_in",
        format = AdFormat.REWARDED_FULLSCREEN,
        description = "Takım içi faaliyetler dışında isteğe bağlı 'reklam izle, ödül al' tam ekran reklamı"
    )
}

/**
 * Per-placement activation, cooldown, and interaction rules for future ad serving.
 */
data class AdPlacementRule(
    val placement: AdPlacement,
    val enabled: Boolean = false,
    val maxPerScreen: Int = 1,
    val cooldownSeconds: Long = 0L,
    val userInitiatedOnly: Boolean = false
)

/**
 * Contract for server-verified future rewarded ad outcomes ("reklam izle, ödül al").
 * Rewards must never be granted from unverified client flags alone.
 */
sealed class RewardedAdOutcome {
    data class RewardEarned(val rewardKey: String, val amount: Int = 1) : RewardedAdOutcome()
    data object DismissedBeforeCompletion : RewardedAdOutcome()
    data object Unavailable : RewardedAdOutcome()
}

/**
 * Centralized ad configuration.
 * All advertising is strictly disabled in the current release (`globalAdsEnabled = false`,
 * `providerId = "none"`, and every placement rule has `enabled = false`).
 */
data class AdConfig(
    val globalAdsEnabled: Boolean = false,
    val providerId: String = "none",
    val placementRules: Map<AdPlacement, AdPlacementRule> = AdPlacement.entries.associateWith { placement ->
        when (placement) {
            AdPlacement.TEAMS_TAB_BANNER -> AdPlacementRule(
                placement = placement,
                enabled = false,
                maxPerScreen = 1,
                cooldownSeconds = 0L,
                userInitiatedOnly = false
            )
            AdPlacement.TEAM_JOIN_APPLICATION,
            AdPlacement.TEAM_CREATE_APPLICATION -> AdPlacementRule(
                placement = placement,
                enabled = false,
                maxPerScreen = 1,
                cooldownSeconds = 180L,
                userInitiatedOnly = false
            )
            AdPlacement.REWARDED_OPT_IN -> AdPlacementRule(
                placement = placement,
                enabled = false,
                maxPerScreen = 1,
                cooldownSeconds = 60L,
                userInitiatedOnly = true
            )
        }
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
 * Central policy gate combining global config, feature flags, workspace isolation,
 * user entitlement (`adsFree`), cooldowns, user-initiation requirement, and provider readiness.
 */
class AdPolicyController(
    private val entitlementService: MembershipEntitlementService,
    private val config: AdConfig = AdConfig(),
    private val provider: AdProvider = NoOpAdProvider
) {
    /**
     * Evaluates whether an ad is allowed for a given placement and context.
     *
     * Guaranteed invariants:
     * - Returns `false` unconditionally whenever `isInsideTeamWorkspace == true`.
     * - Returns `false` unconditionally for active Plus / Pro members (`adsFree == true`).
     * - Returns `false` for `REWARDED_FULLSCREEN` unless `userInitiated == true`.
     * - Enforces cooldown between consecutive full-screen impressions.
     * - Returns `false` unconditionally today while flags, config, and provider are passive.
     */
    fun shouldDisplayAd(
        placement: AdPlacement,
        membership: AccountMembership?,
        isInsideTeamWorkspace: Boolean = false,
        userInitiated: Boolean = false,
        lastShownAtMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isInsideTeamWorkspace) return false
        if (!config.globalAdsEnabled) return false
        if (!entitlementService.shouldShowAds(membership, nowMs)) return false
        val rule = config.ruleFor(placement)
        if (!rule.enabled) return false
        if (rule.userInitiatedOnly && !userInitiated) return false
        if (rule.cooldownSeconds > 0L && lastShownAtMs > 0L) {
            val elapsedMs = nowMs - lastShownAtMs
            if (elapsedMs < rule.cooldownSeconds * 1000L) return false
        }
        if (!provider.isReady()) return false
        return provider.canServePlacement(placement)
    }

    fun getAllDefinedPlacements(): List<AdPlacement> = AdPlacement.entries

    fun getForbiddenAreas(): List<ForbiddenAdArea> = ForbiddenAdArea.entries

    fun getStaticBannerPlacements(): List<AdPlacement> =
        AdPlacement.entries.filter { it.format == AdFormat.BANNER_STATIC }

    fun getFullScreenPlacements(): List<AdPlacement> =
        AdPlacement.entries.filter {
            it.format == AdFormat.INTERSTITIAL_FULLSCREEN ||
                it.format == AdFormat.REWARDED_FULLSCREEN
        }

    fun getRule(placement: AdPlacement): AdPlacementRule = config.ruleFor(placement)
}
