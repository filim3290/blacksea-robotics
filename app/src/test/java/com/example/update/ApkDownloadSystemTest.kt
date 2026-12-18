package com.example.update

import android.content.Context
import android.content.pm.PackageInstaller
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ApkDownloadSystemTest {

    private lateinit var context: Context
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "apk_download_unit_tests").apply {
            deleteRecursively()
            mkdirs()
        }
        ApkDownloadController.cancelDownload(context)
    }

    private fun baseRelease(
        url: String = "https://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/BlackseaRobotics-v2.0.0.apk",
        size: Long = 250_000L,
        sha256: String = "",
        certSha256: String = ""
    ) = AppReleaseInfo(
        tagName = "v2.0.0",
        versionName = "2.0.0",
        versionCode = 100,
        title = "Blacksea Robotics v2.0.0",
        changelog = "• Güncelleme testi",
        publishedAt = "2026-12-18T00:00:00Z",
        apkDownloadUrl = url,
        apkFileName = "BlackseaRobotics-v2.0.0.apk",
        apkSize = size,
        expectedSha256 = sha256,
        expectedCertSha256 = certSha256
    )

    private fun writeSizedFile(name: String, sizeBytes: Int, header: ByteArray): File {
        val file = File(tempDir, name)
        FileOutputStream(file).use { out ->
            out.write(header)
            val remaining = (sizeBytes - header.size).coerceAtLeast(0)
            if (remaining > 0) {
                val chunk = ByteArray(minOf(8192, remaining))
                var written = 0
                while (written < remaining) {
                    val toWrite = minOf(chunk.size, remaining - written)
                    out.write(chunk, 0, toWrite)
                    written += toWrite
                }
            }
        }
        return file
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var read: Int
            while (input.read(buf).also { read = it } != -1) {
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    @Test
    fun `distribution channel strictly classifies Play Store vs standalone`() {
        assertEquals(
            DistributionChannel.PLAY_STORE,
            DistributionChannelResolver.classify("com.android.vending", isStandaloneBuild = false)
        )
        assertEquals(
            DistributionChannel.PLAY_STORE,
            DistributionChannelResolver.classify(" com.android.vending ", isStandaloneBuild = true)
        )
        assertEquals(
            DistributionChannel.STANDALONE_APK,
            DistributionChannelResolver.classify("com.google.android.packageinstaller", isStandaloneBuild = true)
        )
        assertEquals(
            DistributionChannel.STANDALONE_APK,
            DistributionChannelResolver.classify(null, isStandaloneBuild = false)
        )
    }

    @Test
    fun `selectBestApkAsset prefers universal signed HTTPS apk and rejects forbidden assets`() {
        val assets = JSONArray()
            .put(JSONObject("""{"name":"app-release.aab","state":"uploaded","size":15000000,"browser_download_url":"https://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/app-release.aab"}"""))
            .put(JSONObject("""{"name":"app-source.zip","state":"uploaded","size":15000000,"browser_download_url":"https://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/app-source.zip"}"""))
            .put(JSONObject("""{"name":"app-release-unsigned.apk","state":"uploaded","size":15000000,"browser_download_url":"https://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/app-release-unsigned.apk"}"""))
            .put(JSONObject("""{"name":"BlackseaRobotics-http.apk","state":"uploaded","size":15000000,"browser_download_url":"http://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/BlackseaRobotics-http.apk"}"""))
            .put(JSONObject("""{"name":"BlackseaRobotics-armeabi-v7a.apk","state":"uploaded","size":16000000,"browser_download_url":"https://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/BlackseaRobotics-armeabi-v7a.apk"}"""))
            .put(JSONObject("""{"name":"BlackseaRobotics-arm64-v8a.apk","state":"uploaded","size":17000000,"browser_download_url":"https://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/BlackseaRobotics-arm64-v8a.apk"}"""))
            .put(JSONObject("""{"name":"BlackseaRobotics-universal.apk","state":"uploaded","size":22000000,"browser_download_url":"https://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/BlackseaRobotics-universal.apk"}"""))

        val selected = AppUpdateManager.selectBestApkAsset(assets, arrayOf("arm64-v8a", "armeabi-v7a"))
        assertNotNull(selected)
        assertEquals("BlackseaRobotics-universal.apk", selected?.name)
    }

    @Test
    fun `selectBestApkAsset matches device ABI when no universal apk exists`() {
        val assets = JSONArray()
            .put(JSONObject("""{"name":"BlackseaRobotics-armeabi-v7a.apk","state":"uploaded","size":16000000,"browser_download_url":"https://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/BlackseaRobotics-armeabi-v7a.apk"}"""))
            .put(JSONObject("""{"name":"BlackseaRobotics-arm64-v8a.apk","state":"uploaded","size":17000000,"browser_download_url":"https://github.com/filim3290/blacksea-robotics/releases/download/v2.0.0/BlackseaRobotics-arm64-v8a.apk"}"""))

        assertEquals(
            "BlackseaRobotics-arm64-v8a.apk",
            AppUpdateManager.selectBestApkAsset(assets, arrayOf("arm64-v8a", "armeabi-v7a"))?.name
        )
        assertEquals(
            "BlackseaRobotics-armeabi-v7a.apk",
            AppUpdateManager.selectBestApkAsset(assets, arrayOf("armeabi-v7a"))?.name
        )
    }

    @Test
    fun `selectBestApkAsset returns null when only aab, zip, unsigned, draft or http assets exist`() {
        val assets = JSONArray()
            .put(JSONObject("""{"name":"app.aab","state":"uploaded","size":10000000,"browser_download_url":"https://github.com/x/y/releases/download/v1/app.aab"}"""))
            .put(JSONObject("""{"name":"bundle.zip","state":"uploaded","size":10000000,"browser_download_url":"https://github.com/x/y/releases/download/v1/bundle.zip"}"""))
            .put(JSONObject("""{"name":"bundle.tar.gz","state":"uploaded","size":10000000,"browser_download_url":"https://github.com/x/y/releases/download/v1/bundle.tar.gz"}"""))
            .put(JSONObject("""{"name":"app-unsigned.apk","state":"uploaded","size":10000000,"browser_download_url":"https://github.com/x/y/releases/download/v1/app-unsigned.apk"}"""))
            .put(JSONObject("""{"name":"app.apk","state":"starter","size":10000000,"browser_download_url":"https://github.com/x/y/releases/download/v1/app.apk"}"""))
            .put(JSONObject("""{"name":"insecure.apk","state":"uploaded","size":10000000,"browser_download_url":"http://github.com/x/y/releases/download/v1/insecure.apk"}"""))

        assertNull(AppUpdateManager.selectBestApkAsset(assets, arrayOf("arm64-v8a")))
    }

    @Test
    fun `isValidHttpsApkUrl enforces HTTPS and apk extension strictly`() {
        assertTrue(ApkDownloadController.isValidHttpsApkUrl("https://github.com/filim3290/blacksea-robotics/releases/download/v1.0.5/BlackseaRobotics-v1.0.5.apk"))
        assertTrue(ApkDownloadController.isValidHttpsApkUrl("https://github.com/filim3290/blacksea-robotics/releases/download/v1.0.5/BlackseaRobotics-v1.0.5.apk?token=abc"))

        assertFalse(ApkDownloadController.isValidHttpsApkUrl("http://github.com/filim3290/blacksea-robotics/releases/download/v1.0.5/app.apk"))
        assertFalse(ApkDownloadController.isValidHttpsApkUrl("https://github.com/filim3290/blacksea-robotics/releases/download/v1.0.5/app.aab"))
        assertFalse(ApkDownloadController.isValidHttpsApkUrl("https://github.com/filim3290/blacksea-robotics/releases/download/v1.0.5/app.zip"))
        assertFalse(ApkDownloadController.isValidHttpsApkUrl("https://github.com/filim3290/blacksea-robotics/releases/download/v1.0.5/notes.txt"))
        assertFalse(ApkDownloadController.isValidHttpsApkUrl(""))
    }

    @Test
    fun `sanitizeApkFileName and speed ETA formatters produce clean user facing strings`() {
        assertEquals("BlackseaRobotics-v2.0.0.apk", ApkDownloadController.sanitizeApkFileName("path/to/BlackseaRobotics-v2.0.0.apk", "v2.0.0"))
        assertEquals("update.apk", ApkDownloadController.sanitizeApkFileName("update", "v2.0.0"))
        assertEquals("BlackseaRobotics-v2.0.0.apk", ApkDownloadController.sanitizeApkFileName("", "v2.0.0"))

        assertEquals(10L, ApkDownloadController.computeEtaSeconds(downloadedBytes = 10_000L, totalBytes = 20_000L, speedBytesPerSec = 1_000L))
        assertNull(ApkDownloadController.computeEtaSeconds(downloadedBytes = 20_000L, totalBytes = 20_000L, speedBytesPerSec = 1_000L))
        assertNull(ApkDownloadController.computeEtaSeconds(downloadedBytes = 1_000L, totalBytes = 20_000L, speedBytesPerSec = 0L))

        assertEquals("2,0 MB/sn", ApkDownloadController.formatSpeed(2L * 1024L * 1024L))
        assertEquals("512 KB/sn", ApkDownloadController.formatSpeed(512L * 1024L))
        assertEquals("", ApkDownloadController.formatSpeed(0L))

        assertEquals("14 saniye", ApkDownloadController.formatEta(14L))
        assertEquals("2 dk", ApkDownloadController.formatEta(120L))
        assertEquals("1 dk 5 sn", ApkDownloadController.formatEta(65L))
        assertEquals("", ApkDownloadController.formatEta(null))
    }

    @Test
    fun `verifyDownloadedApk rejects non-HTTPS, missing, tiny, incomplete, corrupt magic, and SHA mismatch`() {
        val mgr = AppUpdateManager(context)
        val zipMagic = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

        val nonHttps = mgr.verifyDownloadedApk(
            writeSizedFile("ok.apk", 260_000, zipMagic),
            baseRelease(url = "http://example.com/app.apk", size = 260_000L)
        )
        assertTrue(nonHttps is ApkVerificationResult.Invalid && nonHttps.reasonCode == "NON_HTTPS_URL")

        val missing = mgr.verifyDownloadedApk(File(tempDir, "missing.apk"), baseRelease(size = 260_000L))
        assertTrue(missing is ApkVerificationResult.Invalid && missing.reasonCode == "FILE_TOO_SMALL")

        val tiny = mgr.verifyDownloadedApk(
            writeSizedFile("tiny.apk", 1_024, zipMagic),
            baseRelease(size = 1_024L)
        )
        assertTrue(tiny is ApkVerificationResult.Invalid && tiny.reasonCode == "FILE_TOO_SMALL")

        val incomplete = mgr.verifyDownloadedApk(
            writeSizedFile("part.apk", 250_000, zipMagic),
            baseRelease(size = 500_000L)
        )
        assertTrue(incomplete is ApkVerificationResult.Invalid && incomplete.reasonCode == "FILE_INCOMPLETE")

        val badMagic = mgr.verifyDownloadedApk(
            writeSizedFile("html.apk", 260_000, "<!DO".toByteArray()),
            baseRelease(size = 260_000L)
        )
        assertTrue(badMagic is ApkVerificationResult.Invalid && badMagic.reasonCode == "INVALID_ZIP_MAGIC")

        val shaMismatchFile = writeSizedFile("sha.apk", 260_000, zipMagic)
        val realSha = sha256Of(shaMismatchFile)
        val wrongSha = if (realSha.startsWith("0")) "1" + realSha.drop(1) else "0" + realSha.drop(1)
        val shaFail = mgr.verifyDownloadedApk(
            shaMismatchFile,
            baseRelease(size = 260_000L, sha256 = wrongSha)
        )
        assertTrue(shaFail is ApkVerificationResult.Invalid && shaFail.reasonCode == "SHA256_MISMATCH")
    }

    @Test
    fun `syncInstallResult tracks pending confirmation, recovers verified file on cancel, and classifies failures`() {
        val readyFile = writeSizedFile("verified.apk", 260_000, byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        val release = baseRelease(size = 260_000L)

        ApkDownloadController.restoreCompletedFromReadyFile(release, readyFile)
        assertTrue(ApkDownloadController.state.value is ApkDownloadUiState.Completed)

        // System confirmation prompt starts
        ApkDownloadController.syncInstallResult(InstallResultState.PendingUserAction)
        val pending = ApkDownloadController.state.value
        assertTrue(pending is ApkDownloadUiState.Installing && pending.awaitingSystemConfirmation)

        // User cancels system installer dialog -> MUST recover ready verified file!
        ApkDownloadController.syncInstallResult(
            InstallResultState.Error(
                statusCode = PackageInstaller.STATUS_FAILURE_ABORTED,
                statusName = "STATUS_FAILURE_ABORTED",
                rawMessage = "aborted",
                userMessage = "Kurulum iptal edildi."
            )
        )
        val cancelled = ApkDownloadController.state.value
        assertTrue(cancelled is ApkDownloadUiState.InstallCancelled)
        assertEquals(readyFile, (cancelled as ApkDownloadUiState.InstallCancelled).verifiedFile)

        // Storage error maps to INSUFFICIENT_STORAGE
        ApkDownloadController.syncInstallResult(
            InstallResultState.Error(
                statusCode = PackageInstaller.STATUS_FAILURE_STORAGE,
                statusName = "STATUS_FAILURE_STORAGE",
                rawMessage = "no space",
                userMessage = "Yer yok"
            )
        )
        val storageErr = ApkDownloadController.state.value
        assertTrue(storageErr is ApkDownloadUiState.Failed && storageErr.kind == ApkDownloadErrorKind.INSUFFICIENT_STORAGE)

        // Blocked maps to MANIFEST_PERMISSION_MISSING
        ApkDownloadController.syncInstallResult(
            InstallResultState.Error(
                statusCode = PackageInstaller.STATUS_FAILURE_BLOCKED,
                statusName = "STATUS_FAILURE_BLOCKED",
                rawMessage = "blocked",
                userMessage = "Engellendi"
            )
        )
        val blockedErr = ApkDownloadController.state.value
        assertTrue(blockedErr is ApkDownloadUiState.Failed && blockedErr.kind == ApkDownloadErrorKind.MANIFEST_PERMISSION_MISSING)

        // Success transitions to InstallSuccess
        ApkDownloadController.syncInstallResult(InstallResultState.Success)
        assertTrue(ApkDownloadController.state.value is ApkDownloadUiState.InstallSuccess)
    }
}
