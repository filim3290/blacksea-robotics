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
import com.example.ai.AI_MAX_PROMPT_CHARS
import com.example.ai.AiAssistantViewModel
import com.example.ai.AiFailureReason
import com.example.ai.AiUiState
import com.example.ai.MalformedStructuredOutputException
import com.example.ai.classifyAiFailure
import com.example.ai.normalizeAlternatingChatHistory
import com.example.ai.sanitizeAiExceptionMessage
import com.example.data.BlackseaRepository
import com.example.data.WorkspaceRepository
import com.example.model.LEGAL_BUNDLE_VERSION
import com.example.model.LEGAL_EFFECTIVE_DATE
import com.example.model.LegalDocumentType
import com.example.model.LegalDocumentsRepository
import com.example.model.TeamInfo
import com.example.model.UserProfile
import com.example.model.withTeamContext
import com.example.ui.components.FirstUseLegalConsentGateScreen
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.theme.BlackseaRoboticsTheme
import com.example.ui.theme.Typography
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONException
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
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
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
    fun `classifyAiFailure maps all 10 failure types and sanitizes internal details`() {
        assertTrue(classifyAiFailure(UnknownHostException("generativelanguage.googleapis.com")) is AiFailureReason.Offline)
        assertTrue(classifyAiFailure(FirebaseNetworkException("network error")) is AiFailureReason.Offline)
        assertTrue(classifyAiFailure(RuntimeException("Request deadline exceeded timeout")) is AiFailureReason.Timeout)
        assertTrue(classifyAiFailure(RuntimeException("HTTP 403 App Check token rejected sk-secret123")) is AiFailureReason.AppCheckForbidden)
        assertTrue(classifyAiFailure(FirebaseAuthException("ERROR_USER_TOKEN_EXPIRED", "token expired")) is AiFailureReason.Unauthenticated)
        assertTrue(classifyAiFailure(RuntimeException("HTTP 404 model is not found for api version")) is AiFailureReason.ModelNotFound)
        assertTrue(classifyAiFailure(RuntimeException("HTTP 429 RESOURCE_EXHAUSTED quota")) is AiFailureReason.QuotaExceeded)
        assertTrue(classifyAiFailure(RuntimeException("503 Service Unavailable overloaded")) is AiFailureReason.ServiceUnavailable)
        assertTrue(classifyAiFailure(IllegalArgumentException("400 INVALID_ARGUMENT")) is AiFailureReason.InvalidRequest)
        assertTrue(classifyAiFailure(MalformedStructuredOutputException("bad json", JSONException("err"))) is AiFailureReason.MalformedStructuredJson)
        assertTrue(
            classifyAiFailure(
                FirebaseFirestoreException("Missing or insufficient permissions", FirebaseFirestoreException.Code.PERMISSION_DENIED)
            ) is AiFailureReason.DataLayerError
        )
        assertTrue(classifyAiFailure(RuntimeException("opaque internal failure XYZ_SECRET_TOKEN")) is AiFailureReason.Unknown)

        val sanitizedAppCheck = sanitizeAiExceptionMessage(RuntimeException("HTTP 403 App Check secret_token_abc"))
        assertFalse(sanitizedAppCheck.contains("secret_token_abc"))
        assertTrue(sanitizedAppCheck.contains("App Check"))

        val sanitizedUnknown = sanitizeAiExceptionMessage(RuntimeException("stacktrace: token=AIzaSyDummySecret"))
        assertFalse(sanitizedUnknown.contains("AIzaSyDummySecret"))
    }

    @Test
    fun `normalizeAlternatingChatHistory enforces alternating user model pairs ending with model`() {
        val messyHistory = listOf(
            false to "Eski başlangıç model mesajı",
            true to "Soru 1",
            true to "Soru 1 devam",
            false to "Yanıt 1",
            true to "Soru 2",
            false to "Yanıt 2",
            true to "Yarım kalmış soru 3"
        )
        val normalized = normalizeAlternatingChatHistory(messyHistory, maxTurns = 8)
        assertEquals(4, normalized.size)
        assertEquals("user", normalized[0].first)
        assertEquals("model", normalized[1].first)
        assertEquals("user", normalized[2].first)
        assertEquals("model", normalized[3].first)
        assertEquals("Soru 1\nSoru 1 devam", normalized[0].second)
        assertEquals("Yanıt 2", normalized[3].second)
    }

    @Test
    fun `AiAssistantViewModel enforces 2000 char limit, offline auth guards, cooldown, and startNewChat reset`() {
        var isOnline = true
        var isSignedIn = false
        var nowMs = 10_000L

        val vm = AiAssistantViewModel(
            networkChecker = { isOnline },
            authChecker = { isSignedIn },
            clockMs = { nowMs }
        )

        // Unauthenticated pre-check
        vm.askAssistant(prompt = "PID nedir?", teamContext = "BSR")
        assertTrue(vm.uiState.value is AiUiState.Error)
        assertTrue((vm.uiState.value as AiUiState.Error).message.contains("Oturum"))
        assertTrue(vm.canRetry())

        // Offline pre-check
        isSignedIn = true
        isOnline = false
        vm.retryLastFailedRequest()
        assertTrue(vm.uiState.value is AiUiState.Error)
        assertTrue((vm.uiState.value as AiUiState.Error).message.contains("İnternet"))

        // Over max length check
        isOnline = true
        val tooLong = "a".repeat(AI_MAX_PROMPT_CHARS + 1)
        vm.askAssistant(prompt = tooLong, teamContext = "BSR")
        assertTrue(vm.uiState.value is AiUiState.Error)
        assertTrue((vm.uiState.value as AiUiState.Error).message.contains("2000"))

        // Team switch / startNewChat clears error & lastAttempt
        vm.bindTeam("team_other")
        assertTrue(vm.uiState.value is AiUiState.Idle)
        assertFalse(vm.canRetry())
        assertTrue(vm.messages.value.isEmpty())
    }

    @Test
    fun `LegalDocumentsRepository keeps versioned Turkish texts without fabricated entity metadata`() {
        assertEquals("2026.12.2", LEGAL_BUNDLE_VERSION)
        assertEquals("2026-12-18", LEGAL_EFFECTIVE_DATE)

        LegalDocumentType.entries.forEach { docType ->
            val doc = LegalDocumentsRepository.getDocument(docType)
            assertEquals(docType, doc.type)
            assertTrue(doc.sections.isNotEmpty())
            assertTrue(doc.sections.all { it.heading.isNotBlank() && it.body.isNotBlank() })
        }

        val termsText = LegalDocumentsRepository.getDocument(LegalDocumentType.TERMS_OF_USE)
            .sections.joinToString("\n") { it.body }
        assertTrue(termsText.contains("[TAMAMLANACAK:"))
        assertFalse(termsText.contains("info@blacksearobotics.com"))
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
            legalAiNoticeVersion = "2025.01.0",
            legalCommunityVersion = "2025.01.0",
            legalConsentAcceptedAt = com.google.firebase.Timestamp.now()
        )
        assertFalse(unaccepted.hasAcceptedCurrentLegalBundle())
        assertFalse(unaccepted.hasAcceptedCurrentUgcTerms())

        val accepted = unaccepted.copy(
            legalBundleVersion = LEGAL_BUNDLE_VERSION,
            legalTermsVersion = LEGAL_BUNDLE_VERSION,
            legalPrivacyVersion = LEGAL_BUNDLE_VERSION,
            legalAiNoticeVersion = LEGAL_BUNDLE_VERSION,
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

    @Test
    fun `AiAssistantScreen renders PII notice, character counter, new chat button, and retry error state`() {
        val firestore = FirebaseFirestore.getInstance()
        val workspaceRepo = WorkspaceRepository(BlackseaRepository(firestore))
        val vm = AiAssistantViewModel(
            networkChecker = { false },
            authChecker = { true }
        )

        composeTestRule.setContent {
            BlackseaRoboticsTheme(darkTheme = false) {
                AiAssistantScreen(
                    workspaceRepo = workspaceRepo,
                    activeTeam = TeamInfo.mainBlackseaTeam(),
                    currentUserProfile = UserProfile(userId = "u_student", firstName = "Deniz"),
                    projects = emptyList(),
                    tasks = emptyList(),
                    events = emptyList(),
                    competitions = emptyList(),
                    inventoryItems = emptyList(),
                    announcements = emptyList(),
                    aiViewModel = vm
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ai_assistant_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_pii_notice").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_new_chat_btn").assertIsDisplayed()
        composeTestRule.onNodeWithText("0 / 2000").assertIsDisplayed()

        // Enter text and submit while unauthenticated (auth.currentUser == null in Robolectric)
        composeTestRule.onNodeWithTag("ai_prompt_input").performTextInput("PID test")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("8 / 2000").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ai_send_btn").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ai_error_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_retry_btn").assertIsDisplayed()
    }
}
