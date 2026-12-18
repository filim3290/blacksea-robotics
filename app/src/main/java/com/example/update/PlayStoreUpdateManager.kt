package com.example.update

import android.content.Context
import android.content.IntentSender
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.example.util.logDebug
import com.example.util.logDebugWarn
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PlayUpdateUiState {
    data object Idle : PlayUpdateUiState
    data object Checking : PlayUpdateUiState
    data object NotAvailable : PlayUpdateUiState
    data class Available(
        val availableVersionCode: Int,
        val supportsFlexible: Boolean,
        val supportsImmediate: Boolean,
        val isImmediateRequired: Boolean
    ) : PlayUpdateUiState
    data class Downloading(
        val progressPercent: Int,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : PlayUpdateUiState
    data object Downloaded : PlayUpdateUiState
    data object Installing : PlayUpdateUiState
    data object Canceled : PlayUpdateUiState
    data class Failed(val userMessage: String) : PlayUpdateUiState
}

/**
 * Google Play In-App Updates API wrapper for Play Store distributed builds.
 * Supports Flexible updates (background download + restart prompt) and Immediate updates
 * (for mandatory updates) without using any external APK download or PackageInstaller APIs.
 */
class PlayStoreUpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val playAppUpdateManager = AppUpdateManagerFactory.create(appContext)
    private var cachedUpdateInfo: AppUpdateInfo? = null
    private var listenerRegistered = false

    private val _state = MutableStateFlow<PlayUpdateUiState>(PlayUpdateUiState.Idle)
    val state: StateFlow<PlayUpdateUiState> = _state.asStateFlow()

    private val installStateListener = InstallStateUpdatedListener { installState ->
        when (installState.installStatus()) {
            InstallStatus.PENDING -> {
                _state.value = PlayUpdateUiState.Downloading(0, 0L, 0L)
            }
            InstallStatus.DOWNLOADING -> {
                val downloaded = installState.bytesDownloaded()
                val total = installState.totalBytesToDownload()
                val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                _state.value = PlayUpdateUiState.Downloading(pct, downloaded, total)
            }
            InstallStatus.DOWNLOADED -> {
                _state.value = PlayUpdateUiState.Downloaded
            }
            InstallStatus.INSTALLING -> {
                _state.value = PlayUpdateUiState.Installing
            }
            InstallStatus.INSTALLED -> {
                _state.value = PlayUpdateUiState.Idle
            }
            InstallStatus.CANCELED -> {
                _state.value = PlayUpdateUiState.Canceled
            }
            InstallStatus.FAILED -> {
                _state.value = PlayUpdateUiState.Failed(
                    "Google Play güncellemesi tamamlanamadı. Lütfen daha sonra tekrar deneyin."
                )
            }
            else -> Unit
        }
    }

    fun registerListener() {
        if (!listenerRegistered) {
            try {
                playAppUpdateManager.registerListener(installStateListener)
                listenerRegistered = true
            } catch (e: Exception) {
                logDebugWarn(TAG, "Failed to register Play InstallStateUpdatedListener", e)
            }
        }
    }

    fun unregisterListener() {
        if (listenerRegistered) {
            try {
                playAppUpdateManager.unregisterListener(installStateListener)
            } catch (e: Exception) {
                logDebugWarn(TAG, "Failed to unregister Play InstallStateUpdatedListener", e)
            } finally {
                listenerRegistered = false
            }
        }
    }

    fun checkForUpdate(forceImmediate: Boolean = false) {
        _state.value = PlayUpdateUiState.Checking
        registerListener()
        playAppUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                cachedUpdateInfo = info
                if (info.installStatus() == InstallStatus.DOWNLOADED) {
                    _state.value = PlayUpdateUiState.Downloaded
                    return@addOnSuccessListener
                }
                val availability = info.updateAvailability()
                if (availability == UpdateAvailability.UPDATE_AVAILABLE ||
                    availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                ) {
                    val flexAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)
                    val immAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                    val requireImmediate = (forceImmediate || info.updatePriority() >= 4) && immAllowed
                    logDebug(TAG, "Play update available: code=${info.availableVersionCode()}, flex=$flexAllowed, imm=$immAllowed")
                    _state.value = PlayUpdateUiState.Available(
                        availableVersionCode = info.availableVersionCode(),
                        supportsFlexible = flexAllowed,
                        supportsImmediate = immAllowed,
                        isImmediateRequired = requireImmediate
                    )
                } else {
                    _state.value = PlayUpdateUiState.NotAvailable
                }
            }
            .addOnFailureListener { e ->
                logDebugWarn(TAG, "Play In-App Update check failed", e)
                _state.value = PlayUpdateUiState.Failed(
                    "Google Play güncelleme bilgisi alınamadı. Bağlantınızı kontrol edip tekrar deneyin."
                )
            }
    }

    fun startUpdateFlow(
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        preferImmediate: Boolean = false
    ): Boolean {
        val info = cachedUpdateInfo ?: run {
            checkForUpdate(forceImmediate = preferImmediate)
            return false
        }
        val updateType = when {
            preferImmediate && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            else -> {
                _state.value = PlayUpdateUiState.Failed(
                    "Bu sürüm için Google Play güncellemesi şu anda başlatılamıyor."
                )
                return false
            }
        }
        return try {
            val options = AppUpdateOptions.newBuilder(updateType).build()
            playAppUpdateManager.startUpdateFlowForResult(info, launcher, options)
        } catch (e: IntentSender.SendIntentException) {
            logDebugWarn(TAG, "Play update IntentSender failed", e)
            _state.value = PlayUpdateUiState.Failed(
                "Google Play güncelleme ekranı açılamadı. Lütfen tekrar deneyin."
            )
            false
        } catch (e: Exception) {
            logDebugWarn(TAG, "Play update start failed", e)
            _state.value = PlayUpdateUiState.Failed(
                "Google Play güncellemesi başlatılamadı. Lütfen tekrar deneyin."
            )
            false
        }
    }

    fun onActivityResultCanceled() {
        _state.value = PlayUpdateUiState.Canceled
    }

    fun completeFlexibleUpdate() {
        try {
            _state.value = PlayUpdateUiState.Installing
            playAppUpdateManager.completeUpdate()
        } catch (e: Exception) {
            logDebugWarn(TAG, "completeUpdate failed", e)
            _state.value = PlayUpdateUiState.Failed(
                "Güncelleme kurulumu başlatılamadı. Uygulamayı kapatıp açarak tekrar deneyin."
            )
        }
    }

    companion object {
        private const val TAG = "PlayStoreUpdateManager"
    }
}
