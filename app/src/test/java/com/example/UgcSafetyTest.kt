package com.example

import com.example.model.CURRENT_UGC_TERMS_VERSION
import com.example.model.ChatMessage
import com.example.model.IdeaComment
import com.example.model.IdeaItem
import com.example.model.SharedProjectFile
import com.example.model.UgcReport
import com.example.model.UgcReportStatus
import com.example.model.UgcReportTargetType
import com.example.model.UserProfile
import com.example.model.excludingBlocked
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UgcSafetyTest {

    @Test
    fun `hasAcceptedCurrentUgcTerms requires matching version and both timestamps`() {
        val now = Timestamp.now()
        val unaccepted = UserProfile(id = "u1", userId = "u1")
        assertFalse(unaccepted.hasAcceptedCurrentUgcTerms())

        val staleVersion = unaccepted.copy(
            termsVersion = "2025.01.0",
            termsAcceptedAt = now,
            privacyAcceptedAt = now
        )
        assertFalse(staleVersion.hasAcceptedCurrentUgcTerms())

        val missingPrivacyTimestamp = unaccepted.copy(
            termsVersion = CURRENT_UGC_TERMS_VERSION,
            termsAcceptedAt = now,
            privacyAcceptedAt = null
        )
        assertFalse(missingPrivacyTimestamp.hasAcceptedCurrentUgcTerms())

        val missingTermsTimestamp = unaccepted.copy(
            termsVersion = CURRENT_UGC_TERMS_VERSION,
            termsAcceptedAt = null,
            privacyAcceptedAt = now
        )
        assertFalse(missingTermsTimestamp.hasAcceptedCurrentUgcTerms())

        val fullyAccepted = unaccepted.copy(
            termsVersion = CURRENT_UGC_TERMS_VERSION,
            termsAcceptedAt = now,
            privacyAcceptedAt = now
        )
        assertTrue(fullyAccepted.hasAcceptedCurrentUgcTerms())
    }

    @Test
    fun `excludingBlocked hides messages ideas comments and shared files from blocked authors`() {
        val blocked = setOf("blocked_u1", "blocked_u2")

        val messages = listOf(
            ChatMessage(id = "m1", senderId = "safe_u", text = "Merhaba ekip"),
            ChatMessage(id = "m2", senderId = "blocked_u1", text = "Rahatsız edici mesaj"),
            ChatMessage(id = "m3", senderId = "safe_u2", text = "Toplantı 16:00'da")
        )
        val visibleMessages = messages.excludingBlocked(blocked)
        assertEquals(listOf("m1", "m3"), visibleMessages.map { it.id })

        val ideas = listOf(
            IdeaItem(id = "i1", authorId = "blocked_u2", title = "Spam Fikir"),
            IdeaItem(id = "i2", authorId = "safe_u", title = "Swerve Şasi")
        )
        assertEquals(listOf("i2"), ideas.excludingBlocked(blocked).map { it.id })

        val comments = listOf(
            IdeaComment(id = "c1", ideaId = "i2", authorId = "safe_u2", text = "Harika fikir"),
            IdeaComment(id = "c2", ideaId = "i2", authorId = "blocked_u1", text = "Hakaret")
        )
        assertEquals(listOf("c1"), comments.excludingBlocked(blocked).map { it.id })

        val files = listOf(
            SharedProjectFile(id = "f1", uploadedById = "blocked_u1", fileName = "spam.txt"),
            SharedProjectFile(id = "f2", uploadedById = "safe_u", fileName = "pid.kt")
        )
        assertEquals(listOf("f2"), files.excludingBlocked(blocked).map { it.id })
        assertEquals(2, files.excludingBlocked(emptySet()).size)
    }

    @Test
    fun `UgcReportTargetType and UgcReportStatus expose expected constants and display names`() {
        assertEquals(
            listOf("message", "idea", "comment", "file"),
            UgcReportTargetType.ALL
        )
        assertEquals("Sohbet Mesajı", UgcReportTargetType.displayName(UgcReportTargetType.MESSAGE))
        assertEquals("Fikir", UgcReportTargetType.displayName(UgcReportTargetType.IDEA))
        assertEquals("Yorum", UgcReportTargetType.displayName(UgcReportTargetType.COMMENT))
        assertEquals("Dosya", UgcReportTargetType.displayName(UgcReportTargetType.FILE))
        assertEquals("İçerik", UgcReportTargetType.displayName("unknown"))

        assertEquals(
            listOf("open", "reviewing", "resolved", "dismissed"),
            UgcReportStatus.ALL
        )
        assertEquals("Açık", UgcReportStatus.displayName(UgcReportStatus.OPEN))
        assertEquals("İnceleniyor", UgcReportStatus.displayName(UgcReportStatus.REVIEWING))
        assertEquals("Çözüldü", UgcReportStatus.displayName(UgcReportStatus.RESOLVED))
        assertEquals("Reddedildi", UgcReportStatus.displayName(UgcReportStatus.DISMISSED))

        val report = UgcReport(
            id = "rep_1",
            teamId = "team_a",
            targetType = UgcReportTargetType.MESSAGE,
            reportedUserId = "u_bad",
            reporterId = "u_reporter",
            status = UgcReportStatus.OPEN
        )
        assertEquals("u_reporter", report.reporterId)
        assertEquals("open", report.status)
    }
}
