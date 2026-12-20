package com.example.membership

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

/**
 * Subscription plan identifiers for the centralized Blacksea Robotics membership system.
 * Existing team collaboration features remain available equally on all plans, including FREE.
 */
enum class SubscriptionPlanId(
    val id: String,
    val displayName: String
) {
    FREE("free", "Ücretsiz"),
    PLUS("plus", "Plus"),
    PRO("pro", "Pro");

    companion object {
        fun normalize(raw: String?): SubscriptionPlanId {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: FREE
        }
    }
}

/**
 * Lifecycle statuses for a user's platform membership record.
 * Transitions to ACTIVE/EXPIRED/CANCELLED/PENDING are reserved strictly for trusted server-side
 * billing verification (never writable directly by normal clients).
 */
enum class SubscriptionStatus(val value: String) {
    FREE("free"),
    ACTIVE("active"),
    EXPIRED("expired"),
    CANCELLED("cancelled"),
    PENDING("pending");

    companion object {
        fun normalize(raw: String?): SubscriptionStatus {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.value == clean } ?: FREE
        }
    }
}

/**
 * Supported billing intervals for future Google Play Billing integration.
 */
enum class BillingPeriod(
    val id: String,
    val periodLabel: String
) {
    MONTHLY("monthly", "Ay"),
    YEARLY("yearly", "Yıl");

    companion object {
        fun normalize(raw: String?): BillingPeriod {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.id == clean } ?: MONTHLY
        }
    }
}

/**
 * Centralized pricing configuration.
 * Currently uses symbolic placeholder pricing (`X TL / Ay` for Plus and `2X TL / Ay` for Pro)
 * so real currency amounts can be switched from a single place when billing goes live.
 */
data class MembershipPricing(
    val plusPriceSymbol: String = "X",
    val plusMonthlyAmount: Int? = null,
    val proMultiplier: Int = 2,
    val currencySuffix: String = "TL",
    val defaultBillingPeriod: BillingPeriod = BillingPeriod.MONTHLY
) {
    init {
        require(proMultiplier == 2) { "Pro fiyatı Plus fiyatının tam iki katı (2X) olmalıdır." }
        if (plusMonthlyAmount != null) {
            require(plusMonthlyAmount > 0) { "Plus aylık fiyatı pozitif olmalıdır." }
        }
    }

    fun formatCompactPrice(planId: SubscriptionPlanId): String = when (planId) {
        SubscriptionPlanId.FREE -> "0 $currencySuffix"
        SubscriptionPlanId.PLUS -> {
            val value = plusMonthlyAmount?.toString() ?: plusPriceSymbol
            "$value $currencySuffix"
        }
        SubscriptionPlanId.PRO -> {
            val value = plusMonthlyAmount?.let { (it * proMultiplier).toString() }
                ?: "${proMultiplier}${plusPriceSymbol}"
            "$value $currencySuffix"
        }
    }

    fun formatPeriodicPrice(
        planId: SubscriptionPlanId,
        period: BillingPeriod = defaultBillingPeriod
    ): String {
        val compact = formatCompactPrice(planId)
        return "$compact / ${period.periodLabel}"
    }

    companion object {
        val DEFAULT = MembershipPricing()
    }
}

/**
 * Centralized team creation limit definitions.
 */
sealed class TeamCreationLimit {
    /** Preserves the existing free-tier team creation policy without retroactive restrictions. */
    data object ExistingFreeRights : TeamCreationLimit()

    /** Maximum number of teams a user can create under this plan. */
    data class MaxTeams(val limit: Int) : TeamCreationLimit()

    /** No fixed cap on team creation. */
    data object Unlimited : TeamCreationLimit()
}

/**
 * Central entitlement matrix derived from a user's active plan.
 * Note: `existingTeamFeaturesIncluded` is always `true` across all plans so existing
 * Blacksea Robotics team functionality is never paywalled.
 */
data class PlanEntitlements(
    val planId: SubscriptionPlanId,
    val adsFree: Boolean,
    val teamCreationLimit: TeamCreationLimit,
    val multipleGoogleAccounts: Boolean,
    val accountSwitching: Boolean,
    val crossTeamCollaboration: Boolean,
    val existingTeamFeaturesIncluded: Boolean = true
) {
    companion object {
        const val FREE_MAX_TEAMS = 1
        const val PLUS_MAX_TEAMS = 3

        val FREE = PlanEntitlements(
            planId = SubscriptionPlanId.FREE,
            adsFree = false,
            teamCreationLimit = TeamCreationLimit.MaxTeams(FREE_MAX_TEAMS),
            multipleGoogleAccounts = false,
            accountSwitching = false,
            crossTeamCollaboration = false,
            existingTeamFeaturesIncluded = true
        )

        val PLUS = PlanEntitlements(
            planId = SubscriptionPlanId.PLUS,
            adsFree = true,
            teamCreationLimit = TeamCreationLimit.MaxTeams(PLUS_MAX_TEAMS),
            multipleGoogleAccounts = true,
            accountSwitching = true,
            crossTeamCollaboration = false,
            existingTeamFeaturesIncluded = true
        )

        val PRO = PlanEntitlements(
            planId = SubscriptionPlanId.PRO,
            adsFree = true,
            teamCreationLimit = TeamCreationLimit.Unlimited,
            multipleGoogleAccounts = true,
            accountSwitching = true,
            crossTeamCollaboration = true,
            existingTeamFeaturesIncluded = true
        )

        fun forPlan(planId: SubscriptionPlanId): PlanEntitlements = when (planId) {
            SubscriptionPlanId.FREE -> FREE
            SubscriptionPlanId.PLUS -> PLUS
            SubscriptionPlanId.PRO -> PRO
        }
    }
}

/**
 * Firestore-compatible account membership document stored under `account_memberships/{userId}`.
 * Distinct from per-team `TeamMembership` records stored under `team_memberships/{teamId}_{userId}`.
 *
 * Security rule invariant: clients can ONLY read their own document; writes are strictly
 * disallowed on the client and reserved for trusted server-side verification.
 */
@Keep
@IgnoreExtraProperties
data class AccountMembership(
    @DocumentId
    val documentId: String = "",
    val userId: String = "",
    val planId: String = SubscriptionPlanId.FREE.id,
    val status: String = SubscriptionStatus.FREE.value,
    val startedAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    val autoRenew: Boolean = false,
    val billingPeriod: String = BillingPeriod.MONTHLY.id,
    val provider: String = "none",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedPlanId(): SubscriptionPlanId = SubscriptionPlanId.normalize(planId)

    fun resolvedStatus(): SubscriptionStatus = SubscriptionStatus.normalize(status)

    fun resolvedBillingPeriod(): BillingPeriod = BillingPeriod.normalize(billingPeriod)

    /**
     * Evaluates the effective active plan. Paid plans (`PLUS`/`PRO`) only take effect when
     * `status == ACTIVE` and the subscription has not expired. All other states fall back to `FREE`.
     */
    fun effectiveActivePlan(nowMs: Long = System.currentTimeMillis()): SubscriptionPlanId {
        val currentPlan = resolvedPlanId()
        if (currentPlan == SubscriptionPlanId.FREE) return SubscriptionPlanId.FREE
        if (resolvedStatus() != SubscriptionStatus.ACTIVE) return SubscriptionPlanId.FREE
        val expiryMs = expiresAt?.toDate()?.time
        if (expiryMs != null && expiryMs <= nowMs) return SubscriptionPlanId.FREE
        return currentPlan
    }

    companion object {
        fun freeFor(userId: String): AccountMembership = AccountMembership(
            documentId = userId,
            userId = userId,
            planId = SubscriptionPlanId.FREE.id,
            status = SubscriptionStatus.FREE.value,
            autoRenew = false,
            billingPeriod = BillingPeriod.MONTHLY.id,
            provider = "none"
        )
    }
}

/**
 * Presentation model for a feature row inside the Plus / Pro cards.
 */
data class PlanFeatureDescriptor(
    val title: String,
    val subtitle: String = ""
)

/**
 * Centralized catalog definition for a displayed subscription plan card.
 */
data class PlanCatalogItem(
    val planId: SubscriptionPlanId,
    val badgeLabel: String,
    val title: String,
    val description: String,
    val ctaLabel: String,
    val features: List<PlanFeatureDescriptor>
)

/**
 * Single row in the Free vs Plus vs Pro comparison matrix on the Membership screen.
 */
data class MembershipComparisonRow(
    val featureLabel: String,
    val freeValue: String,
    val plusValue: String,
    val proValue: String
)

object MembershipPlanCatalog {
    val PLUS_CARD = PlanCatalogItem(
        planId = SubscriptionPlanId.PLUS,
        badgeLabel = "PLUS",
        title = "Blacksea Plus",
        description = "Blacksea Robotics deneyimini geliştiren ek avantajlardan yararlan.",
        ctaLabel = "Plus Satın Al",
        features = listOf(
            PlanFeatureDescriptor(
                title = "Reklamsız kullanım",
                subtitle = "Uygulamada gösterilecek reklamlar Plus üyelerine gizlenir."
            ),
            PlanFeatureDescriptor(
                title = "Birden fazla ekip oluşturma",
                subtitle = "Tek hesapla en fazla ${PlanEntitlements.PLUS_MAX_TEAMS} farklı ekip oluşturma hakkı."
            ),
            PlanFeatureDescriptor(
                title = "Birden fazla Google hesabı",
                subtitle = "Aynı deneyim içinde birden fazla Google hesabını yönetme ve geçiş."
            )
        )
    )

    val PRO_CARD = PlanCatalogItem(
        planId = SubscriptionPlanId.PRO,
        badgeLabel = "PRO",
        title = "Blacksea Pro",
        description = "Blacksea Robotics'in bütün premium avantajlarından sınırsız şekilde yararlan.",
        ctaLabel = "Pro Satın Al",
        features = listOf(
            PlanFeatureDescriptor(
                title = "Plus paketinin tüm özellikleri",
                subtitle = "Reklamsız kullanım ve çoklu Google hesabı desteği dahil."
            ),
            PlanFeatureDescriptor(
                title = "Sınırsız ekip oluşturma",
                subtitle = "Sabit bir ekip sayısı sınırı olmadan çalışma alanı oluşturma."
            ),
            PlanFeatureDescriptor(
                title = "Takımlar arası iş birliği",
                subtitle = "Bağımsız takımlarla güvenli ve izin kontrollü ortak çalışma alanı."
            )
        )
    )

    val COMPARISON_ROWS: List<MembershipComparisonRow> = listOf(
        MembershipComparisonRow(
            featureLabel = "Mevcut takım özellikleri",
            freeValue = "✓",
            plusValue = "✓",
            proValue = "✓"
        ),
        MembershipComparisonRow(
            featureLabel = "Reklamsız kullanım",
            freeValue = "-",
            plusValue = "✓",
            proValue = "✓"
        ),
        MembershipComparisonRow(
            featureLabel = "Ekip oluşturma hakkı",
            freeValue = "${PlanEntitlements.FREE_MAX_TEAMS} ekip",
            plusValue = "En fazla ${PlanEntitlements.PLUS_MAX_TEAMS} ekip",
            proValue = "Sınırsız"
        ),
        MembershipComparisonRow(
            featureLabel = "Birden fazla Google hesabı",
            freeValue = "-",
            plusValue = "✓",
            proValue = "✓"
        ),
        MembershipComparisonRow(
            featureLabel = "Hesaplar arası geçiş",
            freeValue = "-",
            plusValue = "✓",
            proValue = "✓"
        ),
        MembershipComparisonRow(
            featureLabel = "Takımlar arası iş birliği",
            freeValue = "-",
            plusValue = "-",
            proValue = "✓"
        )
    )
}
