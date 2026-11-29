package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.validateAiAttachmentImage
import com.example.data.BlackseaRepository
import com.example.data.FileUploadResult
import com.example.data.OperationType
import com.example.data.formatFirestoreDiagnostic
import com.example.model.InventoryItem
import com.example.model.RobotLabAttachment
import com.example.model.RobotProject
import com.example.model.RobotTestLog
import com.example.model.SharedProjectFile
import com.example.model.TeamTask
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecurityAndFeatureUpgradeTest {

    private lateinit var repo: BlackseaRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        repo = BlackseaRepository(FirebaseFirestore.getInstance())
    }

    @Test
    fun `resolveUploadMimeType maps extensions and falls back to resolver mime or detected type`() {
        assertEquals("image/jpeg", repo.resolveUploadMimeType("robot.jpg"))
        assertEquals("image/png", repo.resolveUploadMimeType("diagram.PNG"))
        assertEquals("video/mp4", repo.resolveUploadMimeType("drive_test.mp4"))
        assertEquals("application/pdf", repo.resolveUploadMimeType("manual.pdf"))
        assertEquals(
            "image/webp",
            repo.resolveUploadMimeType("1000012345", contentResolverMime = "image/webp")
        )
        assertEquals(
            "video/mp4",
            repo.resolveUploadMimeType("1000012345", contentResolverMime = null, detectedType = "video")
        )
        assertEquals(
            "text/plain",
            repo.resolveUploadMimeType("unknown_blob", contentResolverMime = "*/*")
        )
    }

    @Test
    fun `computeFcmTokenDocId is deterministic and unique per token`() {
        val tokenA = "fcm_sample_token_alpha_1234567890"
        val tokenB = "fcm_sample_token_beta_1234567890"

        val idA1 = repo.computeFcmTokenDocId(tokenA)
        val idA2 = repo.computeFcmTokenDocId(tokenA)
        val idB = repo.computeFcmTokenDocId(tokenB)

        assertTrue(idA1.startsWith("dev_"))
        assertEquals(36, idA1.length) // "dev_" + 32 hex chars
        assertEquals(idA1, idA2)
        assertNotEquals(idA1, idB)
        assertFalse(idA1.contains("/"))
    }

    @Test
    fun `FileUploadResult keeps remoteStoragePath separate from local cache storagePath`() {
        val uploaded = FileUploadResult(
            fileName = "chassis.step",
            fileType = "cad",
            fileSize = 4096L,
            downloadUrl = "https://firebasestorage.googleapis.com/v0/b/bucket/o/chassis.step",
            storagePath = "teams/team_1/task_attachments/123_chassis.step",
            remoteStoragePath = "teams/team_1/task_attachments/123_chassis.step"
        )
        assertEquals(uploaded.storagePath, uploaded.remoteStoragePath)

        val localFallback = FileUploadResult(
            fileName = "clip.mp4",
            fileType = "video",
            fileSize = 2048L,
            downloadUrl = "data:image/jpeg;base64,abc",
            storagePath = "local:/tmp/clip.mp4",
            remoteStoragePath = ""
        )
        assertTrue(localFallback.storagePath.startsWith("local:"))
        assertEquals("", localFallback.remoteStoragePath)
    }

    @Test
    fun `workspace and task models expose storage paths and formatted sizes safely`() {
        val task = TeamTask(
            id = "t1",
            teamId = "team_a",
            title = "PID Ayarı",
            attachmentUrl = "https://example.com/a.pdf",
            attachmentName = "a.pdf",
            attachmentType = "pdf",
            attachmentStoragePath = "teams/team_a/task_attachments/a.pdf",
            attachmentSize = 1536L
        )
        assertEquals("teams/team_a/task_attachments/a.pdf", task.attachmentStoragePath)
        assertEquals(1536L, task.attachmentSize)

        val attachment = RobotLabAttachment(
            id = "att1",
            name = "arm.step",
            url = "https://example.com/arm.step",
            fileType = "cad",
            fileSize = 2L * 1024L * 1024L,
            storagePath = "teams/team_a/robot_lab/mechanical/arm.step",
            tabSection = "mechanical"
        )
        val project = RobotProject(
            id = "p1",
            teamId = "team_a",
            name = "Kuzgun",
            coverImageUrl = "https://example.com/cover.jpg",
            coverImageStoragePath = "teams/team_a/robot_covers/cover.jpg",
            attachments = listOf(attachment)
        )
        assertEquals(1, project.attachments.size)
        assertEquals("teams/team_a/robot_covers/cover.jpg", project.coverImageStoragePath)

        val testLog = RobotTestLog(
            id = "log1",
            mediaName = "test.mp4",
            mediaStoragePath = "teams/team_a/robot_test_logs/test.mp4",
            mediaSize = 512_000L
        )
        assertEquals("test.mp4", testLog.mediaName)
        assertEquals(512_000L, testLog.mediaSize)

        val inventory = InventoryItem(
            id = "inv1",
            photoUrl = "https://example.com/motor.jpg",
            photoStoragePath = "teams/team_a/inventory_photos/motor.jpg"
        )
        assertEquals("teams/team_a/inventory_photos/motor.jpg", inventory.photoStoragePath)

        val shared = SharedProjectFile(fileName = "arm.step", fileSize = 2L * 1024L * 1024L)
        assertEquals("2.0 MB", shared.getFormattedSize())
    }

    @Test
    fun `validateAiAttachmentImage accepts valid images and rejects invalid types or sizes`() {
        assertNull(validateAiAttachmentImage(1024L, "image/jpeg"))
        assertNull(validateAiAttachmentImage(5L * 1024L * 1024L, "image/png"))
        assertNull(validateAiAttachmentImage(-1L, "image/webp"))

        assertNotNull(validateAiAttachmentImage(0L, "image/jpeg"))
        assertNotNull(validateAiAttachmentImage((5L * 1024L * 1024L) + 1L, "image/jpeg"))
        assertNotNull(validateAiAttachmentImage(1024L, "video/mp4"))
        assertNotNull(validateAiAttachmentImage(1024L, "application/pdf"))
    }

    @Test
    fun `formatFirestoreDiagnostic includes code and indexHint on FAILED_PRECONDITION`() {
        val indexError = FirebaseFirestoreException(
            "The query requires an index. You can create it here: https://console.firebase.google.com/...",
            FirebaseFirestoreException.Code.FAILED_PRECONDITION
        )
        val raw = formatFirestoreDiagnostic(
            rootError = indexError,
            operationType = OperationType.LIST,
            path = "teams/team_a/tasks"
        )
        val json = JSONObject(raw)
        assertEquals("FAILED_PRECONDITION", json.getString("code"))
        assertEquals("list", json.getString("operationType"))
        assertEquals("teams/team_a/tasks", json.getString("path"))
        assertTrue(json.has("indexHint"))
        assertTrue(json.getString("indexHint").contains("firestore.indexes.json"))

        val permError = FirebaseFirestoreException(
            "Missing or insufficient permissions.",
            FirebaseFirestoreException.Code.PERMISSION_DENIED
        )
        val permJson = JSONObject(
            formatFirestoreDiagnostic(
                rootError = permError,
                operationType = OperationType.WRITE,
                path = "users/u1"
            )
        )
        assertEquals("PERMISSION_DENIED", permJson.getString("code"))
        assertFalse(permJson.has("indexHint"))
    }
}
