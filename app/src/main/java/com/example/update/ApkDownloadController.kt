package com.example.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.util.logDebug
import com.example.util.logDebugError
import com.example.util.logDebugWarn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

enum class ApkDownloadErrorKind {
    OFFLINE,
    CONNECTION_LOST,
    TIMEOUT,
    INSUFFICIENT_STORAGE,
    INCOMPLETE_FILE,
    MISSING_APK,
    SERVER_ERROR,
    INVALID_URL,
    MANIFEST_PERMISSION_MISSING,
    VERIFICATION_FAILED,
    UNKNOWN
}

sealed interface ApkVerificationResult {
    data class Valid(
        val file: File,
        val fileName: String,
        val fileSize: Long,
        val packageName: String,
        val versionCode: Long,
        val sha256Checked: Boolean,
        val sha256Actual: String,
        val signatureVerified: Boolean
    ) : ApkVerificationResult

    data class Invalid(
        val reasonCode: String,
        val userMessage: String
    ) : ApkVerificationResult
}

sealed interface ApkDownloadUiState {
    val releaseTag: String

    data object Idle : ApkDownloadUiState {
        override val releaseTag: String = ""
    }

    data class Preparing(
        override val releaseTag: String,
        val fileName: String,
        val totalBytes: Long
    ) : ApkDownloadUiState

    data class Started(
        override val releaseTag: String,
        val fileName: String,
        val totalBytes: Long
    ) : ApkDownloadUiState

    data class Downloading(
        override val releaseTag: String,
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int,
        val speedBytesPerSec: Long,
        val etaSeconds: Long?
    ) : ApkDownloadUiState

    data class Paused(
        override val releaseTag: String,
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : ApkDownloadUiState

    data class Resuming(
        override val releaseTag: String,
        val fileName: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : ApkDownloadUiState

    data class Verifying(
        override val releaseTag: String,
        val fileName: String
    ) : ApkDownloadUiState

    data class Completed(
        override val releaseTag: String,
        val releaseInfo: AppReleaseInfo,
        val verifiedFile: File,
        val fileName: String,
        val fileSize: Long,
        val sha256Verified: Boolean,
        val signatureVerified: Boolean,
        val packageVerified: Boolean
    ) : ApkDownloadUiState

    data class AwaitingInstallPermission(
        override val releaseTag: String,
        val releaseInfo: AppReleaseInfo,
        val verifiedFile: File,
        val fileName: String
    ) : ApkDownloadUiState

    data class Installing(
        override val releaseTag: String,
        val fileName: String,
        val awaitingSystemConfirmation: Boolean
    ) : ApkDownloadUiState

    data class InstallSuccess(
        override val releaseTag: String,
        val fileName: String
    ) : ApkDownloadUiState

    data class InstallCancelled(
        override val releaseTag: String,
        val releaseInfo: AppReleaseInfo,
        val verifiedFile: File,
        val fileName: String
    ) : ApkDownloadUiState

    data class VerificationFailed(
        override val releaseTag: String,
        val fileName: String,
        val userMessage: String
    ) : ApkDownloadUiState

    data class Failed(
        override val releaseTag: String,
        val fileName: String,
        val userMessage: String,
        val kind: ApkDownloadErrorKind,
        val canRetry: Boolean = true
    ) : ApkDownloadUiState
}

/**
 * Process-wide singleton controller for native in-app APK downloads backed by WorkManager + OkHttp.
 * Survives screen navigation, dialog dismissal, and app backgrounding.
 */
object ApkDownloadController {

    private const val TAG = "ApkDownloadController"
    private const val UNIQUE_WORK_NAME = "bsr_standalone_apk_download"
    private const val STORAGE_SAFETY_MARGIN_BYTES = 15L * 1024L * 1024L
    private const val PART_EXT = ".part"

    private val _state = MutableStateFlow<ApkDownloadUiState>(ApkDownloadUiState.Idle)
    val state: StateFlow<ApkDownloadUiState> = _state.asStateFlow()

    private val activeReleaseRef = AtomicReference<AppReleaseInfo?>(null)
    private val readyVerifiedFileRef = AtomicReference<File?>(null)
    private val isPausedRequested = AtomicBoolean(false)
    private val isCancelledRequested = AtomicBoolean(false)
    private val isWorkerRunning = AtomicBoolean(false)

    private val httpClient = com.example.util.SharedHttpClient.base.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getActiveRelease(): AppReleaseInfo? = activeReleaseRef.get()

    fun isDownloadActiveFor(tag: String): Boolean {
        val current = _state.value
        return current.releaseTag == tag &&
            (current is ApkDownloadUiState.Preparing ||
                current is ApkDownloadUiState.Started ||
                current is ApkDownloadUiState.Downloading ||
                current is ApkDownloadUiState.Resuming ||
                current is ApkDownloadUiState.Verifying)
    }

    fun hasActiveBackgroundOrPendingState(): Boolean {
        return when (_state.value) {
            is ApkDownloadUiState.Preparing,
            is ApkDownloadUiState.Started,
            is ApkDownloadUiState.Downloading,
            is ApkDownloadUiState.Paused,
            is ApkDownloadUiState.Resuming,
            is ApkDownloadUiState.Verifying,
            is ApkDownloadUiState.Completed,
            is ApkDownloadUiState.AwaitingInstallPermission,
            is ApkDownloadUiState.Installing -> true
            else -> false
        }
    }

    fun startOrResumeDownload(context: Context, releaseInfo: AppReleaseInfo) {
        val appContext = context.applicationContext
        val tag = releaseInfo.tagName.ifBlank { "v${releaseInfo.versionName}" }
        val fileName = sanitizeApkFileName(releaseInfo.apkFileName, tag)

        // Prevent duplicate simultaneous downloads for the same release
        if (isWorkerRunning.get() && activeReleaseRef.get()?.tagName == tag) {
            logDebug(TAG, "Ignoring duplicate download request for $tag (already running)")
            return
        }

        // Reuse already verified APK if present on disk
        val updatesDir = getUpdatesDir(appContext)
        val finalFile = File(updatesDir, fileName)
        if (finalFile.exists() && finalFile.length() > 0L) {
            val mgr = AppUpdateManager(appContext)
            val recheck = mgr.verifyDownloadedApk(finalFile, releaseInfo)
            if (recheck is ApkVerificationResult.Valid) {
                activeReleaseRef.set(releaseInfo)
                readyVerifiedFileRef.set(finalFile)
                _state.value = ApkDownloadUiState.Completed(
                    releaseTag = tag,
                    releaseInfo = releaseInfo,
                    verifiedFile = finalFile,
                    fileName = fileName,
                    fileSize = recheck.fileSize,
                    sha256Verified = recheck.sha256Checked,
                    signatureVerified = recheck.signatureVerified,
                    packageVerified = true
                )
                return
            } else {
                finalFile.delete()
            }
        }

        // Basic pre-flight validation before queuing WorkManager
        if (!isValidHttpsApkUrl(releaseInfo.apkDownloadUrl)) {
            _state.value = ApkDownloadUiState.Failed(
                releaseTag = tag,
                fileName = fileName,
                userMessage = "Bu sürüm için geçerli ve güvenli bir APK indirme bağlantısı bulunamadı.",
                kind = ApkDownloadErrorKind.MISSING_APK,
                canRetry = false
            )
            return
        }

        if (!isNetworkConnected(appContext)) {
            _state.value = ApkDownloadUiState.Failed(
                releaseTag = tag,
                fileName = fileName,
                userMessage = "İndirme başlatılamadı. İnternet bağlantını kontrol edip tekrar deneyebilirsin.",
                kind = ApkDownloadErrorKind.OFFLINE,
                canRetry = true
            )
            return
        }

        val requiredBytes = (if (releaseInfo.apkSize > 0L) releaseInfo.apkSize else 25L * 1024L * 1024L) +
            STORAGE_SAFETY_MARGIN_BYTES
        val availableBytes = getAvailableCacheBytes(updatesDir)
        if (availableBytes in 1L until requiredBytes) {
            _state.value = ApkDownloadUiState.Failed(
                releaseTag = tag,
                fileName = fileName,
                userMessage = "Telefonunda yeterli boş alan bulunmuyor. Yer açıp tekrar deneyin.",
                kind = ApkDownloadErrorKind.INSUFFICIENT_STORAGE,
                canRetry = true
            )
            return
        }

        val partFile = File(updatesDir, "$fileName$PART_EXT")
        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        val resuming = existingBytes > 0L

        activeReleaseRef.set(releaseInfo)
        isPausedRequested.set(false)
        isCancelledRequested.set(false)

        _state.value = if (resuming) {
            val pct = if (releaseInfo.apkSize > 0L) {
                ((existingBytes * 100L) / releaseInfo.apkSize).toInt().coerceIn(0, 99)
            } else 0
            ApkDownloadUiState.Resuming(tag, fileName, existingBytes, releaseInfo.apkSize, pct)
        } else {
            ApkDownloadUiState.Preparing(tag, fileName, releaseInfo.apkSize)
        }

        val inputData = workDataOf(
            KEY_TAG_NAME to tag,
            KEY_VERSION_NAME to releaseInfo.versionName,
            KEY_VERSION_CODE to releaseInfo.versionCode,
            KEY_TITLE to releaseInfo.title,
            KEY_CHANGELOG to releaseInfo.changelog,
            KEY_PUBLISHED_AT to releaseInfo.publishedAt,
            KEY_APK_URL to releaseInfo.apkDownloadUrl,
            KEY_APK_FILE_NAME to fileName,
            KEY_APK_SIZE to releaseInfo.apkSize,
            KEY_EXPECTED_SHA256 to releaseInfo.expectedSha256,
            KEY_EXPECTED_CERT_SHA256 to releaseInfo.expectedCertSha256,
            KEY_IS_FORCE to releaseInfo.isForceUpdate
        )

        val request = OneTimeWorkRequestBuilder<ApkDownloadWorker>()
            .setInputData(inputData)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        val policy = if (resuming || !isWorkerRunning.get()) {
            ExistingWorkPolicy.REPLACE
        } else {
            ExistingWorkPolicy.KEEP
        }
        WorkManager.getInstance(appContext).enqueueUniqueWork(UNIQUE_WORK_NAME, policy, request)
    }

    fun pauseDownload() {
        val current = _state.value
        if (current is ApkDownloadUiState.Downloading ||
            current is ApkDownloadUiState.Started ||
            current is ApkDownloadUiState.Preparing ||
            current is ApkDownloadUiState.Resuming
        ) {
            isPausedRequested.set(true)
        }
    }

    fun cancelDownload(context: Context) {
        val appContext = context.applicationContext
        val current = _state.value
        isCancelledRequested.set(true)
        isPausedRequested.set(false)
        runCatching {
            WorkManager.getInstance(appContext).cancelUniqueWork(UNIQUE_WORK_NAME)
        }

        val fileName = when (current) {
            is ApkDownloadUiState.Downloading -> current.fileName
            is ApkDownloadUiState.Paused -> current.fileName
            is ApkDownloadUiState.Resuming -> current.fileName
            is ApkDownloadUiState.Preparing -> current.fileName
            is ApkDownloadUiState.Started -> current.fileName
            else -> activeReleaseRef.get()?.apkFileName.orEmpty()
        }
        if (fileName.isNotBlank()) {
            File(getUpdatesDir(appContext), "$fileName$PART_EXT").delete()
        }
        readyVerifiedFileRef.set(null)
        _state.value = ApkDownloadUiState.Idle
    }

    fun resetStateIfTerminal() {
        when (_state.value) {
            is ApkDownloadUiState.Failed,
            is ApkDownloadUiState.VerificationFailed,
            is ApkDownloadUiState.InstallSuccess -> _state.value = ApkDownloadUiState.Idle
            else -> Unit
        }
    }

    fun markAwaitingInstallPermission(releaseInfo: AppReleaseInfo, verifiedFile: File) {
        val tag = releaseInfo.tagName.ifBlank { "v${releaseInfo.versionName}" }
        activeReleaseRef.set(releaseInfo)
        readyVerifiedFileRef.set(verifiedFile)
        _state.value = ApkDownloadUiState.AwaitingInstallPermission(
            releaseTag = tag,
            releaseInfo = releaseInfo,
            verifiedFile = verifiedFile,
            fileName = sanitizeApkFileName(releaseInfo.apkFileName, tag)
        )
    }

    fun restoreCompletedFromReadyFile(releaseInfo: AppReleaseInfo, verifiedFile: File) {
        val tag = releaseInfo.tagName.ifBlank { "v${releaseInfo.versionName}" }
        val fileName = sanitizeApkFileName(releaseInfo.apkFileName, tag)
        activeReleaseRef.set(releaseInfo)
        readyVerifiedFileRef.set(verifiedFile)
        _state.value = ApkDownloadUiState.Completed(
            releaseTag = tag,
            releaseInfo = releaseInfo,
            verifiedFile = verifiedFile,
            fileName = fileName,
            fileSize = verifiedFile.length(),
            sha256Verified = releaseInfo.expectedSha256.isNotBlank(),
            signatureVerified = true,
            packageVerified = true
        )
    }

    fun syncInstallResult(installState: InstallResultState) {
        val current = _state.value
        val active = activeReleaseRef.get()
        val tag = current.releaseTag.ifBlank { active?.tagName.orEmpty() }
        val fileName = sanitizeApkFileName(active?.apkFileName.orEmpty(), tag)
        val verifiedFile = when (current) {
            is ApkDownloadUiState.Completed -> current.verifiedFile
            is ApkDownloadUiState.AwaitingInstallPermission -> current.verifiedFile
            is ApkDownloadUiState.InstallCancelled -> current.verifiedFile
            else -> readyVerifiedFileRef.get()
        }

        when (installState) {
            is InstallResultState.Installing -> {
                if (tag.isNotBlank()) {
                    _state.value = ApkDownloadUiState.Installing(
                        releaseTag = tag,
                        fileName = fileName,
                        awaitingSystemConfirmation = false
                    )
                }
            }
            is InstallResultState.PendingUserAction -> {
                if (tag.isNotBlank()) {
                    _state.value = ApkDownloadUiState.Installing(
                        releaseTag = tag,
                        fileName = fileName,
                        awaitingSystemConfirmation = true
                    )
                }
            }
            is InstallResultState.Success -> {
                if (tag.isNotBlank()) {
                    readyVerifiedFileRef.set(null)
                    _state.value = ApkDownloadUiState.InstallSuccess(tag, fileName)
                }
            }
            is InstallResultState.Error -> {
                if (tag.isBlank()) return
                val isCancelled = installState.statusCode == android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED
                if (isCancelled && active != null && verifiedFile != null && verifiedFile.exists()) {
                    _state.value = ApkDownloadUiState.InstallCancelled(tag, active, verifiedFile, fileName)
                } else {
                    val kind = when (installState.statusCode) {
                        android.content.pm.PackageInstaller.STATUS_FAILURE_STORAGE -> ApkDownloadErrorKind.INSUFFICIENT_STORAGE
                        android.content.pm.PackageInstaller.STATUS_FAILURE_BLOCKED -> ApkDownloadErrorKind.MANIFEST_PERMISSION_MISSING
                        else -> ApkDownloadErrorKind.UNKNOWN
                    }
                    _state.value = ApkDownloadUiState.Failed(
                        releaseTag = tag,
                        fileName = fileName,
                        userMessage = installState.userMessage,
                        kind = kind,
                        canRetry = true
                    )
                }
            }
            InstallResultState.Idle -> Unit
        }
    }

    fun markManifestInstallPermissionMissing(releaseInfo: AppReleaseInfo) {
        val tag = releaseInfo.tagName.ifBlank { "v${releaseInfo.versionName}" }
        _state.value = ApkDownloadUiState.Failed(
            releaseTag = tag,
            fileName = sanitizeApkFileName(releaseInfo.apkFileName, tag),
            userMessage = "Bu sürüm Google Play uyumlu yapı olarak derlendiği için uygulama içi APK kurulum izni içermiyor. Güncellemek için Google Play Store'u veya GitHub Release standalone APK sürümünü kullanın.",
            kind = ApkDownloadErrorKind.MANIFEST_PERMISSION_MISSING,
            canRetry = false
        )
    }

    internal suspend fun executeWorkerDownload(
        context: Context,
        releaseInfo: AppReleaseInfo
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isWorkerRunning.compareAndSet(false, true)) {
            return@withContext true
        }
        val tag = releaseInfo.tagName.ifBlank { "v${releaseInfo.versionName}" }
        val fileName = sanitizeApkFileName(releaseInfo.apkFileName, tag)
        val updatesDir = getUpdatesDir(context)
        val partFile = File(updatesDir, "$fileName$PART_EXT")
        val finalFile = File(updatesDir, fileName)
        val updateManager = AppUpdateManager(context)

        try {
            if (!isValidHttpsApkUrl(releaseInfo.apkDownloadUrl)) {
                _state.value = ApkDownloadUiState.Failed(
                    releaseTag = tag,
                    fileName = fileName,
                    userMessage = "Geçerli bir HTTPS APK indirme bağlantısı bulunamadı.",
                    kind = ApkDownloadErrorKind.INVALID_URL,
                    canRetry = false
                )
                return@withContext false
            }

            // Pre-check signing certificate compatibility BEFORE downloading megabytes
            val installedCerts = updateManager.getInstalledSigningCertSha256()
            if (!updateManager.isReleaseSignatureCompatible(releaseInfo, installedCerts)) {
                _state.value = ApkDownloadUiState.VerificationFailed(
                    releaseTag = tag,
                    fileName = fileName,
                    userMessage = "İndirilen dosyanın güvenlik kontrolü tamamlanamadı. İmza sertifikası mevcut kurulumla eşleşmediği için kurulum başlatılmadı."
                )
                return@withContext false
            }

            // Remove old unrelated files in updates directory except this release's .part/.apk
            updatesDir.listFiles()?.forEach { f ->
                if (f.name != fileName && f.name != "$fileName$PART_EXT") {
                    f.delete()
                }
            }

            // Reuse existing fully verified file
            if (finalFile.exists() && finalFile.length() > 0L) {
                val existingCheck = updateManager.verifyDownloadedApk(finalFile, releaseInfo)
                if (existingCheck is ApkVerificationResult.Valid) {
                    _state.value = ApkDownloadUiState.Completed(
                        releaseTag = tag,
                        releaseInfo = releaseInfo,
                        verifiedFile = finalFile,
                        fileName = fileName,
                        fileSize = existingCheck.fileSize,
                        sha256Verified = existingCheck.sha256Checked,
                        signatureVerified = existingCheck.signatureVerified,
                        packageVerified = true
                    )
                    return@withContext true
                }
                finalFile.delete()
            }

            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val reqBuilder = Request.Builder()
                .url(releaseInfo.apkDownloadUrl.trim())
                .header("User-Agent", "BlackseaRobotics-AndroidApp/${updateManager.getCurrentVersionName()}")
                .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")

            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
                _state.value = ApkDownloadUiState.Resuming(
                    releaseTag = tag,
                    fileName = fileName,
                    downloadedBytes = existingBytes,
                    totalBytes = releaseInfo.apkSize,
                    progressPercent = if (releaseInfo.apkSize > 0L) {
                        ((existingBytes * 100L) / releaseInfo.apkSize).toInt().coerceIn(0, 99)
                    } else 0
                )
            } else {
                _state.value = ApkDownloadUiState.Started(tag, fileName, releaseInfo.apkSize)
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                // Range already satisfied (server says file is complete)
                if (response.code == 416 && existingBytes > 0L && partFile.exists()) {
                    return@withContext finalizeAndVerify(partFile, finalFile, tag, fileName, releaseInfo, updateManager)
                }

                if (!response.isSuccessful) {
                    logDebugError(TAG, "APK HTTP error ${response.code}")
                    _state.value = ApkDownloadUiState.Failed(
                        releaseTag = tag,
                        fileName = fileName,
                        userMessage = "İndirme sunucusu şu anda yanıt vermiyor. Lütfen daha sonra tekrar deneyin.",
                        kind = ApkDownloadErrorKind.SERVER_ERROR,
                        canRetry = true
                    )
                    return@withContext false
                }

                val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                    partFile.delete()
                    _state.value = ApkDownloadUiState.VerificationFailed(
                        releaseTag = tag,
                        fileName = fileName,
                        userMessage = "İndirilen dosyanın güvenlik kontrolü tamamlanamadı. Kurulum başlatılmadı."
                    )
                    return@withContext false
                }

                val isResumedPartial = response.code == 206 && existingBytes > 0L
                val body = response.body ?: run {
                    _state.value = ApkDownloadUiState.Failed(
                        releaseTag = tag,
                        fileName = fileName,
                        userMessage = "İndirme sırasında bağlantı kesildi. Yeniden denemek için dokun.",
                        kind = ApkDownloadErrorKind.INCOMPLETE_FILE,
                        canRetry = true
                    )
                    return@withContext false
                }

                val contentLength = body.contentLength()
                val totalBytes = when {
                    isResumedPartial && contentLength > 0L -> existingBytes + contentLength
                    contentLength > 0L -> contentLength
                    else -> releaseInfo.apkSize
                }

                // Re-check disk space against exact server Content-Length
                val remainingNeeded = (totalBytes - if (isResumedPartial) existingBytes else 0L).coerceAtLeast(0L) +
                    STORAGE_SAFETY_MARGIN_BYTES
                val freeBytes = getAvailableCacheBytes(updatesDir)
                if (freeBytes in 1L until remainingNeeded) {
                    _state.value = ApkDownloadUiState.Failed(
                        releaseTag = tag,
                        fileName = fileName,
                        userMessage = "Telefonunda yeterli boş alan bulunmuyor. Yer açıp tekrar deneyin.",
                        kind = ApkDownloadErrorKind.INSUFFICIENT_STORAGE,
                        canRetry = true
                    )
                    return@withContext false
                }

                if (!isResumedPartial && partFile.exists()) {
                    partFile.delete()
                }

                var downloadedBytes = if (isResumedPartial) existingBytes else 0L
                var windowStartTimeMs = System.currentTimeMillis()
                var windowStartBytes = downloadedBytes
                var smoothedSpeed = 0.0
                var lastEmitTimeMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile, isResumedPartial).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (isCancelledRequested.get()) {
                                output.flush()
                                partFile.delete()
                                _state.value = ApkDownloadUiState.Idle
                                return@withContext false
                            }
                            if (isPausedRequested.get()) {
                                output.flush()
                                val pct = if (totalBytes > 0L) {
                                    ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
                                } else 0
                                _state.value = ApkDownloadUiState.Paused(
                                    releaseTag = tag,
                                    fileName = fileName,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes,
                                    progressPercent = pct
                                )
                                return@withContext true
                            }

                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitTimeMs >= 160L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                                val elapsedMs = (now - windowStartTimeMs).coerceAtLeast(1L)
                                if (elapsedMs >= 400L) {
                                    val instantSpeed = ((downloadedBytes - windowStartBytes) * 1000.0) / elapsedMs.toDouble()
                                    smoothedSpeed = if (smoothedSpeed <= 0.0) {
                                        instantSpeed
                                    } else {
                                        (smoothedSpeed * 0.65) + (instantSpeed * 0.35)
                                    }
                                    windowStartTimeMs = now
                                    windowStartBytes = downloadedBytes
                                }
                                val pct = if (totalBytes > 0L) {
                                    ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                } else 0
                                val speedLong = smoothedSpeed.toLong().coerceAtLeast(0L)
                                val eta = computeEtaSeconds(downloadedBytes, totalBytes, speedLong)

                                _state.value = ApkDownloadUiState.Downloading(
                                    releaseTag = tag,
                                    fileName = fileName,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes,
                                    progressPercent = pct,
                                    speedBytesPerSec = speedLong,
                                    etaSeconds = eta
                                )
                                lastEmitTimeMs = now
                            }
                        }
                        output.flush()
                    }
                }

                // Verify completeness against server Content-Length
                if (totalBytes > 0L && downloadedBytes < totalBytes) {
                    _state.value = ApkDownloadUiState.Failed(
                        releaseTag = tag,
                        fileName = fileName,
                        userMessage = "İndirme yarım kaldı. Kaldığı yerden devam etmek için tekrar deneyin.",
                        kind = ApkDownloadErrorKind.INCOMPLETE_FILE,
                        canRetry = true
                    )
                    return@withContext false
                }
            }

            finalizeAndVerify(partFile, finalFile, tag, fileName, releaseInfo, updateManager)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: UnknownHostException) {
            logDebugError(TAG, "No internet while downloading APK", e)
            _state.value = ApkDownloadUiState.Failed(
                releaseTag = tag,
                fileName = fileName,
                userMessage = "İnternet bağlantısı yok. Bağlantını kontrol edip tekrar deneyebilirsin.",
                kind = ApkDownloadErrorKind.OFFLINE,
                canRetry = true
            )
            false
        } catch (e: SocketTimeoutException) {
            logDebugError(TAG, "APK download timed out", e)
            _state.value = ApkDownloadUiState.Failed(
                releaseTag = tag,
                fileName = fileName,
                userMessage = "İndirme zaman aşımına uğradı. Yeniden denemek için dokun.",
                kind = ApkDownloadErrorKind.TIMEOUT,
                canRetry = true
            )
            false
        } catch (e: IOException) {
            logDebugError(TAG, "IO error while downloading APK", e)
            val msg = e.message.orEmpty().lowercase(Locale.ROOT)
            val isNoSpace = "no space" in msg || "enospc" in msg
            _state.value = ApkDownloadUiState.Failed(
                releaseTag = tag,
                fileName = fileName,
                userMessage = if (isNoSpace) {
                    "Telefonunda yeterli boş alan bulunmuyor. Yer açıp tekrar deneyin."
                } else {
                    "İndirme sırasında bağlantı kesildi. Yeniden denemek için dokun."
                },
                kind = if (isNoSpace) ApkDownloadErrorKind.INSUFFICIENT_STORAGE else ApkDownloadErrorKind.CONNECTION_LOST,
                canRetry = true
            )
            false
        } catch (e: Exception) {
            logDebugError(TAG, "Unexpected APK download error", e)
            _state.value = ApkDownloadUiState.Failed(
                releaseTag = tag,
                fileName = fileName,
                userMessage = "İndirme tamamlanamadı. Lütfen tekrar deneyin.",
                kind = ApkDownloadErrorKind.UNKNOWN,
                canRetry = true
            )
            false
        } finally {
            isWorkerRunning.set(false)
        }
    }

    private fun finalizeAndVerify(
        partFile: File,
        finalFile: File,
        tag: String,
        fileName: String,
        releaseInfo: AppReleaseInfo,
        updateManager: AppUpdateManager
    ): Boolean {
        _state.value = ApkDownloadUiState.Verifying(tag, fileName)
        return when (val result = updateManager.verifyDownloadedApk(partFile, releaseInfo)) {
            is ApkVerificationResult.Valid -> {
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                readyVerifiedFileRef.set(finalFile)
                _state.value = ApkDownloadUiState.Completed(
                    releaseTag = tag,
                    releaseInfo = releaseInfo,
                    verifiedFile = finalFile,
                    fileName = fileName,
                    fileSize = result.fileSize,
                    sha256Verified = result.sha256Checked,
                    signatureVerified = result.signatureVerified,
                    packageVerified = true
                )
                true
            }
            is ApkVerificationResult.Invalid -> {
                partFile.delete()
                finalFile.delete()
                readyVerifiedFileRef.set(null)
                logDebugWarn(TAG, "APK verification failed: ${result.reasonCode}")
                _state.value = ApkDownloadUiState.VerificationFailed(
                    releaseTag = tag,
                    fileName = fileName,
                    userMessage = result.userMessage
                )
                false
            }
        }
    }

    private fun getUpdatesDir(context: Context): File {
        val dir = File(context.cacheDir, "updates")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun getAvailableCacheBytes(dir: File): Long {
        return try {
            val stat = StatFs(dir.absolutePath)
            stat.availableBlocksLong * stat.blockSizeLong
        } catch (_: Exception) {
            -1L
        }
    }

    private fun isNetworkConnected(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    internal fun sanitizeApkFileName(rawName: String, fallbackTag: String): String {
        val cleaned = rawName.trim().substringAfterLast("/").substringAfterLast("\\")
        return when {
            cleaned.isNotBlank() && cleaned.endsWith(".apk", ignoreCase = true) -> cleaned
            cleaned.isNotBlank() -> "$cleaned.apk"
            else -> "BlackseaRobotics-${fallbackTag.ifBlank { "update" }}.apk"
        }
    }

    internal fun isValidHttpsApkUrl(rawUrl: String): Boolean {
        val url = rawUrl.trim()
        if (!url.startsWith("https://", ignoreCase = true)) return false
        val pathPart = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        if (pathPart.endsWith(".aab") || pathPart.endsWith(".zip") || pathPart.endsWith(".tar.gz")) return false
        return pathPart.endsWith(".apk")
    }

    internal fun computeEtaSeconds(downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long): Long? {
        if (totalBytes <= 0L || speedBytesPerSec <= 0L || downloadedBytes >= totalBytes) return null
        val remaining = totalBytes - downloadedBytes
        return ((remaining + speedBytesPerSec - 1L) / speedBytesPerSec).coerceAtLeast(1L)
    }

    fun formatSpeed(speedBytesPerSec: Long): String {
        if (speedBytesPerSec <= 0L) return ""
        val mbPerSec = speedBytesPerSec / (1024.0 * 1024.0)
        return if (mbPerSec >= 1.0) {
            String.format(Locale.forLanguageTag("tr-TR"), "%.1f MB/sn", mbPerSec)
        } else {
            val kbPerSec = (speedBytesPerSec / 1024.0).coerceAtLeast(1.0)
            String.format(Locale.forLanguageTag("tr-TR"), "%.0f KB/sn", kbPerSec)
        }
    }

    fun formatEta(etaSeconds: Long?): String {
        if (etaSeconds == null || etaSeconds <= 0L) return ""
        return when {
            etaSeconds < 60L -> "$etaSeconds saniye"
            else -> {
                val mins = etaSeconds / 60L
                val secs = etaSeconds % 60L
                if (secs == 0L) "$mins dk" else "$mins dk $secs sn"
            }
        }
    }

    internal const val KEY_TAG_NAME = "tag_name"
    internal const val KEY_VERSION_NAME = "version_name"
    internal const val KEY_VERSION_CODE = "version_code"
    internal const val KEY_TITLE = "title"
    internal const val KEY_CHANGELOG = "changelog"
    internal const val KEY_PUBLISHED_AT = "published_at"
    internal const val KEY_APK_URL = "apk_url"
    internal const val KEY_APK_FILE_NAME = "apk_file_name"
    internal const val KEY_APK_SIZE = "apk_size"
    internal const val KEY_EXPECTED_SHA256 = "expected_sha256"
    internal const val KEY_EXPECTED_CERT_SHA256 = "expected_cert_sha256"
    internal const val KEY_IS_FORCE = "is_force"
}

class ApkDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val url = inputData.getString(ApkDownloadController.KEY_APK_URL).orEmpty()
        if (url.isBlank()) return Result.failure()

        val releaseInfo = AppReleaseInfo(
            tagName = inputData.getString(ApkDownloadController.KEY_TAG_NAME).orEmpty(),
            versionName = inputData.getString(ApkDownloadController.KEY_VERSION_NAME).orEmpty(),
            versionCode = inputData.getInt(ApkDownloadController.KEY_VERSION_CODE, 0),
            title = inputData.getString(ApkDownloadController.KEY_TITLE).orEmpty(),
            changelog = inputData.getString(ApkDownloadController.KEY_CHANGELOG).orEmpty(),
            publishedAt = inputData.getString(ApkDownloadController.KEY_PUBLISHED_AT).orEmpty(),
            apkDownloadUrl = url,
            apkFileName = inputData.getString(ApkDownloadController.KEY_APK_FILE_NAME).orEmpty(),
            apkSize = inputData.getLong(ApkDownloadController.KEY_APK_SIZE, 0L),
            expectedSha256 = inputData.getString(ApkDownloadController.KEY_EXPECTED_SHA256).orEmpty(),
            expectedCertSha256 = inputData.getString(ApkDownloadController.KEY_EXPECTED_CERT_SHA256).orEmpty(),
            isForceUpdate = inputData.getBoolean(ApkDownloadController.KEY_IS_FORCE, false)
        )

        val ok = ApkDownloadController.executeWorkerDownload(applicationContext, releaseInfo)
        return if (ok) Result.success() else Result.failure()
    }
}
