package com.example

import com.example.ai.RoboticsAiRepository
import com.example.ai.buildTeamContextSummary
import com.example.ai.parseAiDraftJson
import com.example.model.TeamInfo
import com.example.model.TeamTask
import com.example.model.TeamTaskPriority
import com.example.model.TeamTaskStatus
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.ThinkingLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiComplianceTest {

    @Test
    fun `model failover configuration uses gemini-4-hydrogen primary and gemini-3_5-flash-lite fallback safely`() {
        assertEquals("gemini-4-hydrogen", RoboticsAiRepository.PRIMARY_MODEL_NAME)
        assertEquals("gemini-3.5-flash-lite", RoboticsAiRepository.FALLBACK_MODEL_NAME)
        assertNotEquals(RoboticsAiRepository.PRIMARY_MODEL_NAME, RoboticsAiRepository.FALLBACK_MODEL_NAME)

        // Primary model rejects ThinkingLevel.MINIMAL with HTTP 400; ensure LOW is used for primary
        assertEquals(ThinkingLevel.LOW, RoboticsAiRepository.PRIMARY_THINKING_LEVEL)
        assertEquals(ThinkingLevel.MINIMAL, RoboticsAiRepository.FALLBACK_THINKING_LEVEL)
        assertNotEquals(ThinkingLevel.MINIMAL, RoboticsAiRepository.PRIMARY_THINKING_LEVEL)

        // Transient server/quota/timeout conditions trigger fallback
        assertTrue(RoboticsAiRepository.isTransientErrorMessage("HTTP 429 Too Many Requests"))
        assertTrue(RoboticsAiRepository.isTransientErrorMessage("503 Service Unavailable - overloaded"))
        assertTrue(RoboticsAiRepository.isTransientErrorMessage("504 Gateway Timeout / Deadline Exceeded"))
        assertTrue(RoboticsAiRepository.isTransientErrorMessage("RESOURCE_EXHAUSTED quota exceeded"))

        // Non-transient client/AppCheck errors must NOT mask configuration errors via fallback
        assertFalse(RoboticsAiRepository.isTransientErrorMessage("HTTP 400 INVALID_ARGUMENT"))
        assertFalse(RoboticsAiRepository.isTransientErrorMessage("HTTP 403 App Check token rejected"))
        assertFalse(RoboticsAiRepository.isTransientErrorMessage("401 Unauthorized"))
    }

    @Test
    fun `strict HarmBlockThreshold LOW_AND_ABOVE safety settings cover all required harm categories`() {
        val settings = RoboticsAiRepository.STRICT_SAFETY_SETTINGS
        assertEquals(4, settings.size)
        assertNotEquals(HarmBlockThreshold.LOW_AND_ABOVE, HarmBlockThreshold.MEDIUM_AND_ABOVE)
        assertNotEquals(HarmBlockThreshold.LOW_AND_ABOVE, HarmBlockThreshold.ONLY_HIGH)
    }

    @Test
    fun `buildTeamContextSummary includes workspace status without exposing member PII emails or UIDs`() {
        val team = TeamInfo(
            id = "team_bsr",
            name = "BlackSea Robotics",
            shortCode = "BSR",
            schoolName = "Ünye Fen Lisesi",
            city = "Ordu",
            competition = "FRC",
            managerName = "İlker Hoca",
            managerContact = "secret-teacher@example.com",
            founderId = "uid_founder_999",
            founderEmail = "secret-founder@example.com"
        )
        val tasks = listOf(
            TeamTask(
                id = "task_1",
                teamId = "team_bsr",
                title = "Swerve Otonom Kalibrasyon",
                subTeam = "Yazılım Ekibi",
                assignedToId = "uid_student_123",
                assignedToName = "Ahmet",
                priority = TeamTaskPriority.HIGH,
                status = TeamTaskStatus.IN_PROGRESS,
                dueDateText = "Cuma 17:00"
            )
        )

        val summary = buildTeamContextSummary(
            team = team,
            projects = emptyList(),
            tasks = tasks,
            events = emptyList(),
            competitions = emptyList(),
            inventoryItems = emptyList(),
            announcements = emptyList(),
            nowMs = 1_700_000_000_000L
        )

        assertTrue(summary.contains("BlackSea Robotics"))
        assertTrue(summary.contains("Swerve Otonom Kalibrasyon"))
        assertFalse("Email PII must never enter Gemini prompt context", summary.contains("@example.com"))
        assertFalse("Founder UID must never enter Gemini prompt context", summary.contains("uid_founder_999"))
        assertFalse("Assignee UID must never enter Gemini prompt context", summary.contains("uid_student_123"))
    }

    @Test
    fun `parseAiDraftJson normalizes structured draft actions cleanly`() {
        val draft = parseAiDraftJson(
            """
            {
              "kind": "task",
              "title": "PID Tuning",
              "description": "Arm motoru kP/kD değerlerini test et",
              "subTeam": "Yazılım Ekibi",
              "priority": "Yüksek",
              "dueDateText": "Yarın 15:00"
            }
            """.trimIndent()
        )
        assertEquals("task", draft.kind)
        assertEquals("PID Tuning", draft.title)
        assertEquals("Yazılım Ekibi", draft.subTeam)
        assertEquals("Yüksek", draft.priority)
        assertTrue(draft.hasActionableDraft())

        val invalidKind = parseAiDraftJson("""{"kind":"delete_database","title":"x"}""")
        assertEquals("none", invalidKind.kind)
        assertFalse(invalidKind.hasActionableDraft())
    }
}
