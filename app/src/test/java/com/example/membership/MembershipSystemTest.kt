package com.example.membership

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.ads.AdConfig
import com.example.ads.AdFormat
import com.example.ads.AdPlacement
import com.example.ads.AdPolicyController
import com.example.ads.AdProvider
import com.example.ads.ForbiddenAdArea
import com.example.ads.NoOpAdProvider
import com.example.model.UserProfile
import com.example.ui.screens.MembershipScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.BlackseaRoboticsTheme
import com.google.firebase.Timestamp
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MembershipSystemTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `pricing keeps Plus at X TL and Pro at exact 2X TL for symbolic and numeric values`() {
        val symbolic = MembershipPricing.DEFAULT
        assertEquals("X TL", symbolic.formatCompactPrice(SubscriptionPlanId.PLUS))
        assertEquals("2X TL", symbolic.formatCompactPrice(SubscriptionPlanId.PRO))
        assertEquals("X TL / Ay", symbolic.formatPeriodicPrice(SubscriptionPlanId.PLUS))
        assertEquals("2X TL / Ay", symbolic.formatPeriodicPrice(SubscriptionPlanId.PRO))

        val numeric = MembershipPricing(plusMonthlyAmount = 49)
        assertEquals("49 TL / Ay", numeric.formatPeriodicPrice(SubscriptionPlanId.PLUS))
        assertEquals("98 TL / Ay", numeric.formatPeriodicPrice(SubscriptionPlanId.PRO))
        assertEquals("0 TL", numeric.formatCompactPrice(SubscriptionPlanId.FREE))
    }

    @Test
    fun `default feature flags keep only Membership screen visible and all hidden capabilities OFF`() {
        val flags = MembershipFeatureFlags.CURRENT_DEFAULTS
        assertTrue(flags.membershipScreenVisible)
        assertFalse(flags.membershipEnabled)
        assertFalse(flags.purchasesEnabled)
        assertFalse(flags.adsEnabled)
        assertFalse(flags.multiTeamCreationEnabled)
        assertFalse(flags.multipleGoogleAccountsEnabled)
        assertFalse(flags.accountSwitchingEnabled)
        assertFalse(flags.crossTeamCollaborationEnabled)
    }

    @Test
    fun `AccountMembership effectiveActivePlan falls back to FREE for inactive or expired subscriptions`() {
        val nowMs = 1_800_000_000_000L
        val futureTs = Timestamp(Date(nowMs + 86_400_000L))
        val pastTs = Timestamp(Date(nowMs - 86_400_000L))

        val activePlus = AccountMembership(
            userId = "u1",
            planId = SubscriptionPlanId.PLUS.id,
            status = SubscriptionStatus.ACTIVE.value,
            expiresAt = futureTs
        )
        assertEquals(SubscriptionPlanId.PLUS, activePlus.effectiveActivePlan(nowMs))

        val expiredPro = AccountMembership(
            userId = "u1",
            planId = SubscriptionPlanId.PRO.id,
            status = SubscriptionStatus.ACTIVE.value,
            expiresAt = pastTs
        )
        assertEquals(SubscriptionPlanId.FREE, expiredPro.effectiveActivePlan(nowMs))

        assertEquals(
            SubscriptionPlanId.FREE,
            activePlus.copy(status = SubscriptionStatus.PENDING.value).effectiveActivePlan(nowMs)
        )
        assertEquals(
            SubscriptionPlanId.FREE,
            activePlus.copy(status = SubscriptionStatus.CANCELLED.value).effectiveActivePlan(nowMs)
        )
        assertEquals(
            SubscriptionPlanId.FREE,
            activePlus.copy(status = SubscriptionStatus.EXPIRED.value).effectiveActivePlan(nowMs)
        )
        assertEquals(SubscriptionPlanId.FREE, AccountMembership.freeFor("u1").effectiveActivePlan(nowMs))
    }

    @Test
    fun `entitlement matrix protects existing free features and enforces Plus and Pro rules`() {
        val free = PlanEntitlements.forPlan(SubscriptionPlanId.FREE)
        assertTrue(free.existingTeamFeaturesIncluded)
        assertFalse(free.adsFree)
        assertEquals(TeamCreationLimit.MaxTeams(1), free.teamCreationLimit)
        assertFalse(free.multipleGoogleAccounts)
        assertFalse(free.accountSwitching)
        assertFalse(free.crossTeamCollaboration)

        val plus = PlanEntitlements.forPlan(SubscriptionPlanId.PLUS)
        assertTrue(plus.existingTeamFeaturesIncluded)
        assertTrue(plus.adsFree)
        assertEquals(TeamCreationLimit.MaxTeams(3), plus.teamCreationLimit)
        assertTrue(plus.multipleGoogleAccounts)
        assertTrue(plus.accountSwitching)
        assertFalse(plus.crossTeamCollaboration)

        val pro = PlanEntitlements.forPlan(SubscriptionPlanId.PRO)
        assertTrue(pro.existingTeamFeaturesIncluded)
        assertTrue(pro.adsFree)
        assertEquals(TeamCreationLimit.Unlimited, pro.teamCreationLimit)
        assertTrue(pro.multipleGoogleAccounts)
        assertTrue(pro.accountSwitching)
        assertTrue(pro.crossTeamCollaboration)
    }

    @Test
    fun `service denies gated features under current defaults and enforces limits when flags are enabled`() {
        val defaultService = MembershipEntitlementService()
        val nowMs = 1_800_000_000_000L
        val futureTs = Timestamp(Date(nowMs + 86_400_000L))
        val proUser = AccountMembership(
            userId = "u_pro",
            planId = SubscriptionPlanId.PRO.id,
            status = SubscriptionStatus.ACTIVE.value,
            expiresAt = futureTs
        )
        val plusUser = AccountMembership(
            userId = "u_plus",
            planId = SubscriptionPlanId.PLUS.id,
            status = SubscriptionStatus.ACTIVE.value,
            expiresAt = futureTs
        )
        val freeUser = AccountMembership.freeFor("u_free")

        // Current production defaults: everything hidden and purchases inactive
        assertTrue(defaultService.hasExistingTeamFeatureAccess())
        assertTrue(defaultService.isMembershipScreenVisible())
        assertEquals(PurchaseAvailability.NotActiveYet, defaultService.checkPurchaseAvailability(SubscriptionPlanId.PLUS))
        assertEquals(PurchaseAvailability.NotActiveYet, defaultService.checkPurchaseAvailability(SubscriptionPlanId.PRO))
        assertFalse(defaultService.shouldShowAds(freeUser, nowMs))
        assertFalse(defaultService.canAddGoogleAccount(proUser, nowMs).isAllowed)
        assertFalse(defaultService.canSwitchGoogleAccount(proUser, nowMs).isAllowed)
        assertFalse(defaultService.canCollaborateCrossTeam(proUser, nowMs).isAllowed)
        assertTrue(defaultService.canCreateAdditionalTeam(freeUser, currentOwnedTeamsCount = 5, nowMs).isAllowed)

        // Future scenario: all feature flags enabled
        val enabledService = MembershipEntitlementService(
            featureFlagProvider = StaticFeatureFlagProvider(
                MembershipFeatureFlags(
                    membershipScreenVisible = true,
                    membershipEnabled = true,
                    purchasesEnabled = true,
                    adsEnabled = true,
                    multiTeamCreationEnabled = true,
                    multipleGoogleAccountsEnabled = true,
                    accountSwitchingEnabled = true,
                    crossTeamCollaborationEnabled = true
                )
            )
        )
        assertTrue(enabledService.shouldShowAds(freeUser, nowMs))
        assertFalse(enabledService.shouldShowAds(plusUser, nowMs))
        assertFalse(enabledService.shouldShowAds(proUser, nowMs))

        assertTrue(enabledService.canCreateAdditionalTeam(plusUser, currentOwnedTeamsCount = 2, nowMs).isAllowed)
        assertFalse(enabledService.canCreateAdditionalTeam(plusUser, currentOwnedTeamsCount = 3, nowMs).isAllowed)
        assertTrue(enabledService.canCreateAdditionalTeam(proUser, currentOwnedTeamsCount = 100, nowMs).isAllowed)
        assertTrue(enabledService.canCreateAdditionalTeam(freeUser, currentOwnedTeamsCount = 0, nowMs).isAllowed)
        assertFalse(enabledService.canCreateAdditionalTeam(freeUser, currentOwnedTeamsCount = 1, nowMs).isAllowed)

        assertFalse(enabledService.canAddGoogleAccount(freeUser, nowMs).isAllowed)
        assertTrue(enabledService.canAddGoogleAccount(plusUser, nowMs).isAllowed)
        assertTrue(enabledService.canSwitchGoogleAccount(proUser, nowMs).isAllowed)

        assertFalse(enabledService.canCollaborateCrossTeam(freeUser, nowMs).isAllowed)
        assertFalse(enabledService.canCollaborateCrossTeam(plusUser, nowMs).isAllowed)
        assertTrue(enabledService.canCollaborateCrossTeam(proUser, nowMs).isAllowed)
    }

    @Test
    fun `passive ad infrastructure forbids team workspaces, allows 1 Teams banner, and gates fullscreen ads`() {
        val defaultService = MembershipEntitlementService()
        val controller = AdPolicyController(defaultService)
        val freeUser = AccountMembership.freeFor("u_free")

        // Only 4 defined placements: 1 static banner on Teams tab + 3 fullscreen non-workspace placements
        assertEquals(
            setOf(
                AdPlacement.TEAMS_TAB_BANNER,
                AdPlacement.TEAM_JOIN_APPLICATION,
                AdPlacement.TEAM_CREATE_APPLICATION,
                AdPlacement.REWARDED_OPT_IN
            ),
            controller.getAllDefinedPlacements().toSet()
        )
        assertEquals(listOf(AdPlacement.TEAMS_TAB_BANNER), controller.getStaticBannerPlacements())
        assertEquals(AdFormat.BANNER_STATIC, AdPlacement.TEAMS_TAB_BANNER.format)
        assertEquals(1, controller.getRule(AdPlacement.TEAMS_TAB_BANNER).maxPerScreen)
        assertEquals(AdFormat.REWARDED_FULLSCREEN, AdPlacement.REWARDED_OPT_IN.format)
        assertTrue(controller.getRule(AdPlacement.REWARDED_OPT_IN).userInitiatedOnly)
        assertTrue(controller.getForbiddenAreas().contains(ForbiddenAdArea.TASKS))
        assertTrue(controller.getForbiddenAreas().contains(ForbiddenAdArea.INVENTORY))
        assertTrue(controller.getForbiddenAreas().contains(ForbiddenAdArea.CALENDAR_COMPETITIONS))
        assertTrue(controller.getForbiddenAreas().contains(ForbiddenAdArea.ROOMS_CHAT))
        assertTrue(controller.getForbiddenAreas().contains(ForbiddenAdArea.ANNOUNCEMENTS))
        assertTrue(controller.getForbiddenAreas().contains(ForbiddenAdArea.HOME_WORKSPACE))

        assertFalse(NoOpAdProvider.isReady())
        AdPlacement.entries.forEach { placement ->
            assertFalse(controller.getRule(placement).enabled)
            assertFalse(controller.shouldDisplayAd(placement, freeUser, userInitiated = true))
        }

        // Simulate future enabled state with ready provider
        val readyFakeProvider = object : AdProvider {
            override val providerId: String = "future_stub"
            override fun isReady(): Boolean = true
            override fun canServePlacement(placement: AdPlacement): Boolean = true
        }
        val activeFlagsService = MembershipEntitlementService(
            StaticFeatureFlagProvider(
                MembershipFeatureFlags(
                    membershipEnabled = true,
                    adsEnabled = true
                )
            )
        )
        val activeAdConfig = AdConfig(
            globalAdsEnabled = true,
            providerId = "future_stub",
            placementRules = AdPlacement.entries.associateWith {
                controller.getRule(it).copy(enabled = true)
            }
        )
        val activeController = AdPolicyController(activeFlagsService, activeAdConfig, readyFakeProvider)
        val nowMs = 1_800_000_000_000L
        val plusActive = AccountMembership(
            userId = "u_plus",
            planId = SubscriptionPlanId.PLUS.id,
            status = SubscriptionStatus.ACTIVE.value,
            expiresAt = Timestamp(Date(nowMs + 86_400_000L))
        )

        // NEVER inside team workspace, even when everything is enabled
        AdPlacement.entries.forEach { placement ->
            assertFalse(
                activeController.shouldDisplayAd(
                    placement = placement,
                    membership = freeUser,
                    isInsideTeamWorkspace = true,
                    userInitiated = true,
                    nowMs = nowMs
                )
            )
        }

        // Free user outside workspace: static Teams banner allowed; Plus/Pro blocked
        assertTrue(activeController.shouldDisplayAd(AdPlacement.TEAMS_TAB_BANNER, freeUser, nowMs = nowMs))
        assertFalse(activeController.shouldDisplayAd(AdPlacement.TEAMS_TAB_BANNER, plusActive, nowMs = nowMs))

        // Team application interstitial enforces cooldown
        assertTrue(activeController.shouldDisplayAd(AdPlacement.TEAM_JOIN_APPLICATION, freeUser, nowMs = nowMs))
        assertFalse(
            activeController.shouldDisplayAd(
                AdPlacement.TEAM_JOIN_APPLICATION,
                freeUser,
                lastShownAtMs = nowMs - 30_000L,
                nowMs = nowMs
            )
        )
        assertTrue(
            activeController.shouldDisplayAd(
                AdPlacement.TEAM_JOIN_APPLICATION,
                freeUser,
                lastShownAtMs = nowMs - 181_000L,
                nowMs = nowMs
            )
        )

        // Rewarded fullscreen requires explicit user initiation
        assertFalse(activeController.shouldDisplayAd(AdPlacement.REWARDED_OPT_IN, freeUser, userInitiated = false, nowMs = nowMs))
        assertTrue(activeController.shouldDisplayAd(AdPlacement.REWARDED_OPT_IN, freeUser, userInitiated = true, nowMs = nowMs))
        assertFalse(activeController.shouldDisplayAd(AdPlacement.REWARDED_OPT_IN, plusActive, userInitiated = true, nowMs = nowMs))
    }

    @Test
    fun `disabled billing, multi-account, and collaboration services prevent fake activation and leaks`() = runTest {
        val service = MembershipEntitlementService()
        val billing = InactiveMembershipBillingService(service)
        assertFalse(billing.isBillingAvailable())
        assertTrue(billing.startSubscriptionCheckout("u1", SubscriptionPlanId.PRO) is BillingActionResult.NotActiveYet)
        assertTrue(billing.restorePurchases("u1") is BillingActionResult.NotActiveYet)
        assertTrue(billing.getBillingHistory("u1") is BillingActionResult.NotActiveYet)

        val multiAccount = DisabledMultiAccountSessionService(service)
        assertFalse(multiAccount.getSessionState().isSwitchingSupported)
        assertFalse(
            multiAccount.linkGoogleAccount(
                AccountMembership.freeFor("u1"),
                LinkedGoogleAccountMetadata(uid = "u2", email = "other@example.com")
            ).isAllowed
        )

        val collabService = DisabledCrossTeamCollaborationService(service)
        assertFalse(
            collabService.createCollaborationInvite(
                AccountMembership.freeFor("u1"),
                sourceTeamId = "team_a",
                targetTeamId = "team_b",
                requestedScopes = setOf(CrossTeamSharedScope.SHARED_ANNOUNCEMENTS)
            ).isAllowed
        )

        val activeCollab = CrossTeamCollaborationRecord(
            id = "c1",
            sourceTeamId = "team_a",
            targetTeamId = "team_b",
            participantTeamIds = listOf("team_a", "team_b"),
            sharedScopes = listOf(CrossTeamSharedScope.SHARED_CALENDAR_EVENTS.key),
            status = CrossTeamCollaborationStatus.ACTIVE.value
        )
        assertTrue(activeCollab.canTeamAccessScope("team_b", CrossTeamSharedScope.SHARED_CALENDAR_EVENTS))
        assertFalse(activeCollab.canTeamAccessScope("team_b", CrossTeamSharedScope.SHARED_TASKS))
        assertFalse(activeCollab.canTeamAccessScope("team_c", CrossTeamSharedScope.SHARED_CALENDAR_EVENTS))
    }

    @Test
    fun `MembershipScreen renders Plus X TL, Pro 2X TL, comparison table, and inactive dialog in light mode`() {
        var backPressed = false
        composeTestRule.setContent {
            BlackseaRoboticsTheme(darkTheme = false) {
                MembershipScreen(onBack = { backPressed = true })
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Blacksea Premium").assertIsDisplayed()
        composeTestRule.onNodeWithText("X TL / Ay").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("2X TL / Ay").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("membership_comparison_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Takımlar arası iş birliği").assertCountEquals(2)

        // Tap Plus buy button -> shows inactive purchase dialog
        composeTestRule.onNodeWithTag("membership_buy_plus_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Satın Alma Henüz Aktif Değil").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Üyelik satın alma sistemi şu anda kullanıma açık değildir. Bu özellik ilerleyen güncellemelerde aktif edilecektir."
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("Anladım").performClick()
        composeTestRule.waitForIdle()

        // Tap Pro buy button -> shows inactive purchase dialog
        composeTestRule.onNodeWithTag("membership_buy_pro_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Satın Alma Henüz Aktif Değil").assertIsDisplayed()
        composeTestRule.onNodeWithTag("membership_inactive_dialog_ok_button").performClick()
        composeTestRule.waitForIdle()

        // Back button returns cleanly
        composeTestRule.onNodeWithTag("membership_back_button").performClick()
        assertTrue(backPressed)
    }

    @Test
    fun `MembershipScreen renders cleanly on small screens in dark mode`() {
        composeTestRule.setContent {
            BlackseaRoboticsTheme(darkTheme = true) {
                Box(modifier = Modifier.size(width = 320.dp, height = 640.dp)) {
                    MembershipScreen(onBack = {})
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Blacksea Premium").assertIsDisplayed()
        composeTestRule.onNodeWithTag("membership_plus_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("membership_pro_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("membership_comparison_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("membership_inactive_notice_card").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `ProfileScreen shows single Uyelik button without any Plus or Pro badges`() {
        var openedMembership = false
        val profile = UserProfile(
            id = "u_test",
            userId = "u_test",
            firstName = "Deniz",
            lastName = "Yılmaz",
            email = "deniz@example.com"
        )
        composeTestRule.setContent {
            BlackseaRoboticsTheme(darkTheme = false) {
                ProfileScreen(
                    currentUserProfile = profile,
                    activeTeam = null,
                    activeMembership = null,
                    repository = null,
                    onNavigateToMembership = { openedMembership = true },
                    onSignOut = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_membership_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Üyelik").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_membership_button").performClick()
        assertTrue(openedMembership)

        // Ensure no Plus/Pro badge text leaked onto ProfileScreen
        composeTestRule.onNodeWithText("Plus Satın Al").assertDoesNotExist()
        composeTestRule.onNodeWithText("Pro Satın Al").assertDoesNotExist()
        composeTestRule.onNodeWithText("PLUS").assertDoesNotExist()
        composeTestRule.onNodeWithText("PRO").assertDoesNotExist()
    }
}
