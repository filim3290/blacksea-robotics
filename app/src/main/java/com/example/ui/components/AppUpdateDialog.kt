package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.blackseaColors
import com.example.update.ApkDownloadController
import com.example.update.ApkDownloadUiState
import com.example.update.AppReleaseInfo
import com.example.update.AppUpdateManager
import com.example.update.DistributionChannel
import com.example.update.DistributionChannelResolver
import com.example.update.PlayStoreUpdateManager
import com.example.update.PlayUpdateUiState
import com.example.update.UpdateInstallResultBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Distribution-aware in-app update dialog:
 * - PLAY_STORE: Uses Google Play In-App Updates API exclusively (Flexible & Immediate).
 * - STANDALONE_APK: Downloads, verifies (HTTPS, size, ZIP magic, SHA-256, package, signature),
 *   tracks live progress/speed/ETA via WorkManager + OkHttp, and invokes Android PackageInstaller
 *   inside the app with zero browser redirection.
 */
@Composable
fun AppUpdateDialog(
    releaseInfo: AppReleaseInfo,
    updateManager: AppUpdateManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val channel = remember(context) { DistributionChannelResolver.resolve(context) }

    if (channel == DistributionChannel.PLAY_STORE) {
        PlayStoreUpdateDialog(
            releaseInfo = releaseInfo,
            onDismiss = onDismiss
        )
    } else {
        StandaloneApkUpdateDialog(
            releaseInfo = releaseInfo,
            updateManager = updateManager,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun PlayStoreUpdateDialog(
    releaseInfo: AppReleaseInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val playManager = remember(context) { PlayStoreUpdateManager(context) }
    val playState by playManager.state.collectAsState()

    val updateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != android.app.Activity.RESULT_OK) {
            playManager.onActivityResultCanceled()
        }
    }

    LaunchedEffect(Unit) {
        playManager.checkForUpdate(forceImmediate = releaseInfo.isForceUpdate)
    }
    DisposableEffect(Unit) {
        onDispose { playManager.unregisterListener() }
    }

    val isImmediateRequired = releaseInfo.isForceUpdate ||
        (playState as? PlayUpdateUiState.Available)?.isImmediateRequired == true
    val canDismiss = !isImmediateRequired

    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss,
            usePlatformDefaultWidth = false
        )
    ) {
        BackHandler(enabled = !canDismiss) {}
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 480.dp)
                .padding(vertical = 20.dp)
                .testTag("play_store_update_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder),
            tonalElevation = 4.dp,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BlackseaLogo(size = 56)

                Text(
                    text = "Blacksea Robotics",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Blacksea Robotics için yeni bir güncelleme mevcut.",
                    fontSize = 14.sp,
                    color = ext.textSecondary,
                    textAlign = TextAlign.Center
                )

                when (val st = playState) {
                    PlayUpdateUiState.Checking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ext.accentBlue)
                            Text("Google Play güncelleme durumu kontrol ediliyor...", fontSize = 12.sp, color = ext.textSecondary)
                        }
                    }

                    is PlayUpdateUiState.Downloading -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.accentBlueContainer)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Google Play ile indiriliyor...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ext.accentBlue)
                                    Text("%${st.progressPercent}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.accentBlue)
                                }
                                LinearProgressIndicator(
                                    progress = { (st.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = ElectricBlue,
                                    trackColor = MaterialTheme.colorScheme.surface
                                )
                            }
                        }
                    }

                    PlayUpdateUiState.Downloaded -> {
                        Text(
                            text = "Güncelleme indirildi. Kurulumu tamamlamak için uygulamayı yeniden başlatın.",
                            fontSize = 13.sp,
                            color = ext.emeraldText,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.SemiBold
                        )
                        Button(
                            onClick = { playManager.completeFlexibleUpdate() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("play_complete_update_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ext.emeraldSolid, contentColor = Color.White)
                        ) {
                            Icon(imageVector = Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Yeniden Başlat ve Kur", fontWeight = FontWeight.Bold)
                        }
                    }

                    is PlayUpdateUiState.Failed -> {
                        Text(
                            text = st.userMessage,
                            fontSize = 12.sp,
                            color = ext.dangerText,
                            textAlign = TextAlign.Center
                        )
                    }

                    PlayUpdateUiState.Canceled -> {
                        Text(
                            text = "Güncelleme iptal edildi. Uygulamayı kullanmaya devam edebilirsiniz.",
                            fontSize = 12.sp,
                            color = ext.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    PlayUpdateUiState.NotAvailable -> {
                        Text(
                            text = "Google Play üzerinde şu anda daha yeni bir sürüm bulunmuyor.",
                            fontSize = 12.sp,
                            color = ext.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    PlayUpdateUiState.Installing -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ext.accentBlue)
                            Text("Kurulum tamamlanıyor...", fontSize = 12.sp, color = ext.accentBlue)
                        }
                    }

                    PlayUpdateUiState.Idle,
                    is PlayUpdateUiState.Available -> Unit
                }

                if (playState !is PlayUpdateUiState.Downloaded && playState !is PlayUpdateUiState.Installing) {
                    Button(
                        onClick = {
                            playManager.startUpdateFlow(updateLauncher, preferImmediate = isImmediateRequired)
                        },
                        enabled = playState !is PlayUpdateUiState.Checking && playState !is PlayUpdateUiState.Downloading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("play_start_update_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
                    ) {
                        Icon(imageVector = Icons.Default.Shop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Güncellemeyi Başlat", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                if (canDismiss) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dismiss_update_button")
                    ) {
                        Text("Daha Sonra", color = ext.textSecondary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StandaloneApkUpdateDialog(
    releaseInfo: AppReleaseInfo,
    updateManager: AppUpdateManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()

    val controllerState by ApkDownloadController.state.collectAsState()
    val installBusState by UpdateInstallResultBus.state.collectAsState()

    val releaseTag = releaseInfo.tagName.ifBlank { "v${releaseInfo.versionName}" }
    val displayFileName = remember(releaseInfo.apkFileName, releaseTag) {
        ApkDownloadController.sanitizeApkFileName(releaseInfo.apkFileName, releaseTag)
    }
    val formattedTotalMeta = remember(releaseInfo.apkSize) {
        AppUpdateManager.formatApkSize(releaseInfo.apkSize)
    }
    val isSignatureCompatible = remember(releaseInfo.expectedCertSha256) {
        updateManager.isReleaseSignatureCompatible(releaseInfo)
    }
    val hasManifestInstallPerm = remember(context) {
        DistributionChannelResolver.hasInstallPackagesManifestPermission(context)
    }

    // Forward PackageInstaller BroadcastReceiver events into the singleton controller
    LaunchedEffect(installBusState) {
        ApkDownloadController.syncInstallResult(installBusState)
    }

    // Only bind UI to state belonging to this release (otherwise show Idle for this release)
    val state: ApkDownloadUiState = if (controllerState.releaseTag == releaseTag) {
        controllerState
    } else {
        ApkDownloadUiState.Idle
    }

    fun canInstallUnknownSources(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun launchSystemInstaller(apkFile: File) {
        if (!hasManifestInstallPerm) {
            ApkDownloadController.markManifestInstallPermissionMissing(releaseInfo)
            return
        }
        if (!canInstallUnknownSources()) {
            ApkDownloadController.markAwaitingInstallPermission(releaseInfo, apkFile)
            return
        }
        UpdateInstallResultBus.reset()
        scope.launch {
            val sessionRes = updateManager.installApkWithPackageInstaller(apkFile)
            if (sessionRes.isFailure) {
                val fallbackRes = withContext(Dispatchers.Main) {
                    updateManager.installApkViaFileProvider(apkFile)
                }
                if (fallbackRes.isFailure) {
                    Toast.makeText(
                        context,
                        "Sistem kurulum ekranı başlatılamadı. Lütfen tekrar deneyin.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val currentSt = ApkDownloadController.state.value
        val readyFile = when (currentSt) {
            is ApkDownloadUiState.AwaitingInstallPermission -> currentSt.verifiedFile
            is ApkDownloadUiState.Completed -> currentSt.verifiedFile
            else -> null
        }
        if (canInstallUnknownSources()) {
            if (readyFile != null && readyFile.exists()) {
                launchSystemInstaller(readyFile)
            }
        } else {
            Toast.makeText(
                context,
                "Kurulum izni verilmedi. Uygulama mevcut sürümle çalışmaya devam edecek.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun openUnknownSourcesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
                unknownSourcesLauncher.launch(intent)
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "Ayarlar sayfası açılamadı. Uygulama ayarlarından yükleme iznini açın.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val isActiveDownload = state is ApkDownloadUiState.Preparing ||
        state is ApkDownloadUiState.Started ||
        state is ApkDownloadUiState.Downloading ||
        state is ApkDownloadUiState.Resuming ||
        state is ApkDownloadUiState.Verifying

    val canDismiss = !releaseInfo.isForceUpdate || isActiveDownload

    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss,
            usePlatformDefaultWidth = false
        )
    ) {
        BackHandler(enabled = !canDismiss) {}
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 500.dp)
                .padding(vertical = 20.dp)
                .testTag("standalone_update_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder),
            tonalElevation = 4.dp,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Brand Header
                BlackseaLogo(size = 52)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Blacksea Robotics",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = when (state) {
                                is ApkDownloadUiState.Preparing -> "İndirme hazırlanıyor..."
                                is ApkDownloadUiState.Started -> "İndirme başladı..."
                                is ApkDownloadUiState.Downloading -> "Yeni uygulama dosyası indiriliyor."
                                is ApkDownloadUiState.Paused -> "İndirme duraklatıldı."
                                is ApkDownloadUiState.Resuming -> "İndirme devam ettiriliyor..."
                                is ApkDownloadUiState.Verifying -> "Dosya güvenlik kontrolünden geçiriliyor..."
                                is ApkDownloadUiState.Completed -> "İndirme tamamlandı"
                                is ApkDownloadUiState.AwaitingInstallPermission -> "Kurulum izni bekleniyor"
                                is ApkDownloadUiState.Installing -> "Kurulum başlatıldı"
                                is ApkDownloadUiState.InstallSuccess -> "Kurulum tamamlandı"
                                is ApkDownloadUiState.InstallCancelled -> "Kurulum iptal edildi"
                                is ApkDownloadUiState.VerificationFailed -> "Doğrulama başarısız"
                                is ApkDownloadUiState.Failed -> "İndirme tamamlanamadı"
                                ApkDownloadUiState.Idle -> "Yeni sürüm hazır: v${releaseInfo.versionName}"
                            },
                            color = when (state) {
                                is ApkDownloadUiState.Completed,
                                is ApkDownloadUiState.InstallSuccess -> ext.emeraldText
                                is ApkDownloadUiState.VerificationFailed,
                                is ApkDownloadUiState.Failed -> ext.dangerText
                                is ApkDownloadUiState.AwaitingInstallPermission,
                                is ApkDownloadUiState.Paused,
                                is ApkDownloadUiState.InstallCancelled -> ext.amberText
                                else -> ext.accentBlue
                            },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (releaseInfo.isForceUpdate) {
                            Surface(shape = RoundedCornerShape(6.dp), color = ext.dangerSolid) {
                                Text(
                                    text = "ZORUNLU",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Compact version comparison (only shown when Idle or Failed)
                if (state is ApkDownloadUiState.Idle || state is ApkDownloadUiState.Failed) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Mevcut Sürüm", fontSize = 11.sp, color = ext.textSecondary)
                                Text(
                                    text = "v${updateManager.getCurrentVersionName()}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = ext.accentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Yeni Sürüm", fontSize = 11.sp, color = ext.accentBlue)
                                Text(
                                    text = "v${releaseInfo.versionName}",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ext.accentBlue
                                )
                            }
                        }
                    }

                    // File summary line
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Dosya: $displayFileName",
                            fontSize = 12.sp,
                            color = ext.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (formattedTotalMeta.isNotBlank()) {
                            Text(
                                text = "Boyut: $formattedTotalMeta",
                                fontSize = 12.sp,
                                color = ext.textSecondary
                            )
                        }
                    }

                    // Compact changelog card
                    if (releaseInfo.changelog.isNotBlank()) {
                        Card(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 110.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.surfaceElevated),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = "Yenilikler",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.accentBlue
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = releaseInfo.changelog,
                                    fontSize = 12.sp,
                                    color = ext.textPrimary,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                }

                // State-specific detail cards
                when (val st = state) {
                    is ApkDownloadUiState.Preparing,
                    is ApkDownloadUiState.Started,
                    is ApkDownloadUiState.Resuming -> {
                        val fileName = when (st) {
                            is ApkDownloadUiState.Preparing -> st.fileName
                            is ApkDownloadUiState.Started -> st.fileName
                            is ApkDownloadUiState.Resuming -> st.fileName
                            else -> displayFileName
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("update_download_progress_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DownloadMetaRow("Dosya", fileName)
                                DownloadMetaRow(
                                    "Durum",
                                    when (st) {
                                        is ApkDownloadUiState.Resuming -> "Kaldığı yerden devam ediliyor..."
                                        is ApkDownloadUiState.Started -> "İndirme başlatıldı"
                                        else -> "Bağlantı ve depolama kontrol ediliyor..."
                                    }
                                )
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                    color = ElectricBlue,
                                    trackColor = MaterialTheme.colorScheme.surface
                                )
                            }
                        }
                    }

                    is ApkDownloadUiState.Downloading -> {
                        val downloadedLabel = AppUpdateManager.formatApkSize(st.downloadedBytes).ifBlank { "0 KB" }
                        val totalLabel = AppUpdateManager.formatApkSize(st.totalBytes)
                        val speedLabel = ApkDownloadController.formatSpeed(st.speedBytesPerSec)
                        val etaLabel = ApkDownloadController.formatEta(st.etaSeconds)

                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("update_download_progress_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                DownloadMetaRow("Dosya", st.fileName)
                                DownloadMetaRow("İlerleme", "%${st.progressPercent}", emphasize = true)
                                DownloadMetaRow(
                                    "İndirilen",
                                    if (totalLabel.isNotBlank()) "$downloadedLabel / $totalLabel" else downloadedLabel
                                )
                                if (speedLabel.isNotBlank()) {
                                    DownloadMetaRow("İndirme hızı", speedLabel)
                                }
                                if (etaLabel.isNotBlank()) {
                                    DownloadMetaRow("Tahmini süre", etaLabel)
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                LinearProgressIndicator(
                                    progress = { (st.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                    color = ElectricBlue,
                                    trackColor = MaterialTheme.colorScheme.surface
                                )
                            }
                        }
                    }

                    is ApkDownloadUiState.Paused -> {
                        val downloadedLabel = AppUpdateManager.formatApkSize(st.downloadedBytes).ifBlank { "0 KB" }
                        val totalLabel = AppUpdateManager.formatApkSize(st.totalBytes)
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("update_download_paused_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, ext.amberText.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                DownloadMetaRow("Dosya", st.fileName)
                                DownloadMetaRow("İlerleme", "%${st.progressPercent}")
                                DownloadMetaRow(
                                    "İndirilen",
                                    if (totalLabel.isNotBlank()) "$downloadedLabel / $totalLabel" else downloadedLabel
                                )
                                LinearProgressIndicator(
                                    progress = { (st.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                    color = ext.amberText,
                                    trackColor = MaterialTheme.colorScheme.surface
                                )
                            }
                        }
                    }

                    is ApkDownloadUiState.Verifying -> {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("update_verifying_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.accentBlueContainer)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = ext.accentBlue
                                )
                                Text(
                                    text = "Dosya boyutu, paket adı, imza ve SHA-256 güvenlik kontrolleri yapılıyor...",
                                    fontSize = 12.sp,
                                    color = ext.accentBlue,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    is ApkDownloadUiState.Completed -> {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("update_completed_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.emeraldSolid.copy(alpha = 0.1f)),
                            border = BorderStroke(1.dp, ext.emeraldSolid.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = ext.emeraldText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Blacksea Robotics dosyası başarıyla indirildi ve güvenlik kontrollerinden geçti.",
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        lineHeight = 17.sp
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    VerificationPill("HTTPS")
                                    if (st.packageVerified) VerificationPill("Paket Adı")
                                    if (st.signatureVerified) VerificationPill("İmza")
                                    if (st.sha256Verified) VerificationPill("SHA-256")
                                }
                                DownloadMetaRow("Dosya", st.fileName)
                                DownloadMetaRow("Boyut", AppUpdateManager.formatApkSize(st.fileSize))
                            }
                        }
                    }

                    is ApkDownloadUiState.AwaitingInstallPermission -> {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("update_install_permission_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.amberText.copy(alpha = 0.12f)),
                            border = BorderStroke(1.dp, ext.amberText.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = null,
                                    tint = ext.amberText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Android güvenlik kuralları gereği güncellemeyi kurabilmek için 'Bilinmeyen uygulamaları yükle' iznine ihtiyacımız var. İzin vermek istemezseniz mevcut sürümü kullanmaya devam edebilirsiniz.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }

                    is ApkDownloadUiState.Installing -> {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("update_installing_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.accentBlueContainer)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = ext.accentBlue
                                )
                                Text(
                                    text = if (st.awaitingSystemConfirmation) {
                                        "Android kurulum onay ekranı açıldı. Devam etmek için kurulumu onaylayın."
                                    } else {
                                        "Kurulum ekranı hazırlanıyor..."
                                    },
                                    fontSize = 12.sp,
                                    color = ext.accentBlue,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    is ApkDownloadUiState.InstallSuccess -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.emeraldSolid.copy(alpha = 0.14f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = ext.emeraldText)
                                Text("Güncelleme başarıyla kuruldu.", fontSize = 13.sp, color = ext.emeraldText, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    is ApkDownloadUiState.InstallCancelled -> {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Text(
                                text = "Kurulum iptal edildi. Doğrulanmış dosya hazır bekliyor; istediğiniz zaman tekrar kuruluma geçebilirsiniz.",
                                fontSize = 12.sp,
                                color = ext.textSecondary,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    is ApkDownloadUiState.VerificationFailed -> {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("update_verification_failed_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.dangerSolid.copy(alpha = 0.12f)),
                            border = BorderStroke(1.dp, ext.dangerSolid.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = ext.dangerText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = st.userMessage,
                                    fontSize = 12.sp,
                                    color = ext.dangerText,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }

                    is ApkDownloadUiState.Failed -> {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("update_download_error_card"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.dangerSolid.copy(alpha = 0.12f)),
                            border = BorderStroke(1.dp, ext.dangerSolid.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = ext.dangerText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = st.userMessage,
                                    fontSize = 12.sp,
                                    color = ext.dangerText,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }

                    ApkDownloadUiState.Idle -> {
                        if (!isSignatureCompatible) {
                            Text(
                                text = "Not: Mevcut kurulumun imzası farklı olduğu için indirme güvenlik kontrolü sırasında durdurulabilir.",
                                fontSize = 11.sp,
                                color = ext.amberText,
                                textAlign = TextAlign.Center,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }

                // Action Buttons (clean, minimal, state-driven)
                when (val st = state) {
                    ApkDownloadUiState.Idle -> {
                        Button(
                            onClick = { ApkDownloadController.startOrResumeDownload(context, releaseInfo) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("direct_apk_download_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
                        ) {
                            Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (formattedTotalMeta.isNotBlank()) "İndir ($formattedTotalMeta)" else "Uygulama İçinde İndir",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        if (canDismiss) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dismiss_update_button")
                            ) {
                                Text("Daha Sonra", color = ext.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }

                    is ApkDownloadUiState.Downloading,
                    is ApkDownloadUiState.Started,
                    is ApkDownloadUiState.Preparing,
                    is ApkDownloadUiState.Resuming -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { ApkDownloadController.pauseDownload() },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("pause_download_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Duraklat", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { ApkDownloadController.cancelDownload(context) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cancel_download_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("İptal", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("minimize_download_button")
                        ) {
                            Text("Arka Planda Sürdür", color = ext.textSecondary, fontSize = 12.5.sp)
                        }
                    }

                    is ApkDownloadUiState.Paused -> {
                        Button(
                            onClick = { ApkDownloadController.startOrResumeDownload(context, releaseInfo) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("resume_download_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
                        ) {
                            Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Devam Et", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        OutlinedButton(
                            onClick = { ApkDownloadController.cancelDownload(context) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cancel_download_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("İndirmeyi İptal Et", fontSize = 13.sp)
                        }
                    }

                    is ApkDownloadUiState.Verifying -> {
                        TextButton(
                            onClick = onDismiss,
                            enabled = canDismiss,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Arka Planda Bekle", color = ext.textSecondary, fontSize = 12.5.sp)
                        }
                    }

                    is ApkDownloadUiState.Completed -> {
                        Button(
                            onClick = { launchSystemInstaller(st.verifiedFile) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("proceed_to_install_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ext.emeraldSolid, contentColor = Color.White)
                        ) {
                            Icon(imageVector = Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Kuruluma Geç", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        if (canDismiss) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dismiss_update_button")
                            ) {
                                Text("Daha Sonra", color = ext.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }

                    is ApkDownloadUiState.InstallCancelled -> {
                        Button(
                            onClick = { launchSystemInstaller(st.verifiedFile) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("proceed_to_install_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
                        ) {
                            Icon(imageVector = Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Kuruluma Geç", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        if (canDismiss) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dismiss_update_button")
                            ) {
                                Text("Daha Sonra", color = ext.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }

                    is ApkDownloadUiState.AwaitingInstallPermission -> {
                        Button(
                            onClick = { openUnknownSourcesSettings() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("grant_install_permission_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
                        ) {
                            Text("Ayarlara Git ve İzin Ver", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        if (canDismiss) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dismiss_update_button")
                            ) {
                                Text("Daha Sonra", color = ext.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }

                    is ApkDownloadUiState.Installing -> Unit

                    is ApkDownloadUiState.InstallSuccess -> {
                        Button(
                            onClick = {
                                ApkDownloadController.resetStateIfTerminal()
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ext.emeraldSolid, contentColor = Color.White)
                        ) {
                            Text("Kapat", fontWeight = FontWeight.Bold)
                        }
                    }

                    is ApkDownloadUiState.VerificationFailed -> {
                        Button(
                            onClick = { ApkDownloadController.startOrResumeDownload(context, releaseInfo) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("retry_download_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
                        ) {
                            Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Yeniden İndir", fontWeight = FontWeight.Bold)
                        }
                        if (canDismiss) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dismiss_update_button")
                            ) {
                                Text("Kapat", color = ext.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }

                    is ApkDownloadUiState.Failed -> {
                        if (st.canRetry) {
                            Button(
                                onClick = { ApkDownloadController.startOrResumeDownload(context, releaseInfo) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("retry_download_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
                            ) {
                                Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tekrar Dene", fontWeight = FontWeight.Bold)
                            }
                        }
                        if (canDismiss) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dismiss_update_button")
                            ) {
                                Text("Kapat", color = ext.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadMetaRow(
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    val ext = MaterialTheme.blackseaColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = ext.textSecondary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontSize = if (emphasize) 13.sp else 12.sp,
            fontWeight = if (emphasize) FontWeight.Black else FontWeight.SemiBold,
            color = if (emphasize) ext.accentBlue else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VerificationPill(label: String) {
    val ext = MaterialTheme.blackseaColors
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = ext.emeraldSolid.copy(alpha = 0.16f)
    ) {
        Text(
            text = "✓ $label",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = ext.emeraldText,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
