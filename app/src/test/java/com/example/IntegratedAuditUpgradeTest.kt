package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.model.LEGAL_BUNDLE_VERSION
import com.example.model.LEGAL_EFFECTIVE_DATE
import com.example.model.LegalDocumentType
import com.example.model.LegalDocumentsRepository
import com.example.model.UserProfile
import com.example.model.withTeamContext
import com.example.ui.components.FirstUseLegalConsentGateScreen
import com.example.ui.theme.BlackseaRoboticsTheme
import com.example.ui.theme.Typography
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class IntegratedAuditUpgradeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun ensureFirebaseInitialized() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
    }

    @Test
    fun `LegalDocumentsRepository keeps versioned Turkish texts without AI claims or fabricated entity metadata`() {
        assertEquals("2026.12.2", LEGAL_BUNDLE_VERSION)
        assertEquals("2026-12-18", LEGAL_EFFECTIVE_DATE)

        LegalDocumentType.entries.forEach { docType ->
            val doc = LegalDocumentsRepository.getDocument(docType)
            assertEquals(docType, doc.type)
            assertTrue(doc.sections.isNotEmpty())
            assertTrue(doc.sections.all { it.heading.isNotBlank() && it.body.isNotBlank() })
            assertFalse(docType.name.contains("AI"))
        }

        val termsText = LegalDocumentsRepository.getDocument(LegalDocumentType.TERMS_OF_USE)
            .sections.joinToString("\n") { it.body }
        assertTrue(termsText.contains("[TAMAMLANACAK:"))
        assertFalse(termsText.contains("info@blacksearobotics.com"))
        assertFalse(termsText.contains("Gemini"))
        assertFalse(termsText.contains("Firebase AI Logic"))
        assertFalse(termsText.contains("App Check"))

        val privacyText = LegalDocumentsRepository.getDocument(LegalDocumentType.PRIVACY_KVKK_NOTICE)
            .sections.joinToString("\n") { it.body }
        assertFalse(privacyText.contains("Gemini"))
        assertFalse(privacyText.contains("Firebase AI Logic"))
        assertFalse(privacyText.contains("App Check"))
    }

    @Test
    fun `UserProfile legal acceptance and cross-team manager isolation remain strict`() {
        val unaccepted = UserProfile(
            userId = "u1",
            email = "member@school.edu.tr",
            role = "Takım Kaptanı",
            roles = listOf("Takım Kaptanı"),
            isSuperAdmin = true,
            legalBundleVersion = "2025.01.0",
            legalTermsVersion = "2025.01.0",
            legalPrivacyVersion = "2025.01.0",
            legalCommunityVersion = "2025.01.0",
            legalConsentAcceptedAt = com.google.firebase.Timestamp.now()
        )
        assertFalse(unaccepted.hasAcceptedCurrentLegalBundle())
        assertFalse(unaccepted.hasAcceptedCurrentUgcTerms())

        val accepted = unaccepted.copy(
            legalBundleVersion = LEGAL_BUNDLE_VERSION,
            legalTermsVersion = LEGAL_BUNDLE_VERSION,
            legalPrivacyVersion = LEGAL_BUNDLE_VERSION,
            legalCommunityVersion = LEGAL_BUNDLE_VERSION
        )
        assertTrue(accepted.hasAcceptedCurrentLegalBundle())
        assertTrue(accepted.hasAcceptedCurrentUgcTerms())

        // User was manager in Team A, switches to Team B without membership -> must have zero manager privileges
        val isolatedProfile = accepted.withTeamContext(teamId = "team_b", membership = null)
        assertEquals("team_b", isolatedProfile.activeTeamId)
        assertFalse(isolatedProfile.isSuperAdmin)
        assertFalse(isolatedProfile.isPlatformAdmin)
        assertFalse(isolatedProfile.isManagerAccount())
        assertNotEquals("Takım Kaptanı", isolatedProfile.role)
    }

    @Test
    fun `Material3 Typography scale defines distinct hierarchy styles`() {
        assertTrue(Typography.displaySmall.fontSize > Typography.headlineLarge.fontSize)
        assertTrue(Typography.headlineLarge.fontSize > Typography.headlineSmall.fontSize)
        assertTrue(Typography.titleLarge.fontSize > Typography.bodyLarge.fontSize)
        assertTrue(Typography.bodyLarge.fontSize > Typography.bodySmall.fontSize)
        assertTrue(Typography.labelLarge.fontSize > Typography.labelSmall.fontSize)
    }

    @Test
    fun `FirstUseLegalConsentGateScreen requires both mandatory checks and triggers decline cleanly`() {
        var acceptedOptional: Boolean? = null
        var declined = false

        composeTestRule.setContent {
            BlackseaRoboticsTheme(darkTheme = false) {
                FirstUseLegalConsentGateScreen(
                    isSubmitting = false,
                    errorMessage = null,
                    onAcceptAndContinue = { optionalOptIn -> acceptedOptional = optionalOptIn },
                    onDeclineAndSignOut = { declined = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("first_use_legal_gate").assertIsDisplayed()
        composeTestRule.onNodeWithTag("legal_accept_continue_button").assertIsNotEnabled()

        // Only first mandatory checkbox -> still disabled
        composeTestRule.onNodeWithTag("consent_checkbox_terms").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("legal_accept_continue_button").assertIsNotEnabled()

        // Second mandatory checkbox -> enabled (without needing optional checkbox)
        composeTestRule.onNodeWithTag("consent_checkbox_privacy_read").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("legal_accept_continue_button").performScrollTo().assertIsEnabled()

        // Decline button triggers sign-out path cleanly
        composeTestRule.onNodeWithTag("legal_decline_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(declined)

        // Accepting passes false for optional checkbox unless toggled
        composeTestRule.onNodeWithTag("legal_accept_continue_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(false, acceptedOptional)
    }
}
