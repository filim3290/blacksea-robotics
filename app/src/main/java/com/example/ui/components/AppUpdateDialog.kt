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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shop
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.blackseaColors
import com.example.update.AppReleaseInfo
import com.example.update.AppUpdateManager
import com.example.update.InstallResultState
import com.example.update.UpdateDownloadState
import com.example.update.UpdateInstallResultBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Dual update dialog supporting direct in-app APK download & PackageInstaller installation
 * (without browser redirection) as well as Google Play Store updates.
 */
@Composable
fun AppUpdateDialog(
    releaseInfo: AppReleaseInfo,
    updateManager: AppUpdateManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()
    val formattedSize = remember(releaseInfo.apkSize) { AppUpdateManager.formatApkSize(releaseInfo.apkSize) }
    val isSignatureCompatible = remember(releaseInfo.expectedCertSha256) {
        updateManager.isReleaseSignatureCompatible(releaseInfo)
    }

    var downloadState by remember(releaseInfo.tagName) { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
    var downloadedApkFile by remember(releaseInfo.tagName) { mutableStateOf<File?>(null) }
    var needsInstallPermission by remember(releaseInfo.tagName) { mutableStateOf(false) }
    var isVerifying by remember(releaseInfo.tagName) { mutableStateOf(false) }
    val installState by UpdateInstallResultBus.state.collectAsState()

    DisposableEffect(releaseInfo.tagName) {
        UpdateInstallResultBus.reset()
        onDispose {
            UpdateInstallResultBus.reset()
        }
    }

    fun canInstallPackages(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun launchInstaller(apkFile: File) {
        if (!canInstallPackages()) {
            needsInstallPermission = true
            return
        }
        needsInstallPermission = false
        scope.launch {
            val sessionRes = updateManager.installApkWithPackageInstaller(apkFile)
            if (sessionRes.isFailure) {
                val fallbackRes = withContext(Dispatchers.Main) {
                    updateManager.installApkViaFileProvider(apkFile)
                }
                if (fallbackRes.isFailure) {
                    Toast.makeText(
                        context,
                        "Kurulum ekranı başlatılamadı. Lütfen tekrar deneyin.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (canInstallPackages()) {
            needsInstallPermission = false
            val readyFile = downloadedApkFile
            if (readyFile != null && readyFile.exists()) {
                launchInstaller(readyFile)
            }
        } else {
            needsInstallPermission = true
            Toast.makeText(
                context,
                "Uygulama içi kurulum için yükleme izni verilmedi.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun openUnknownSourcesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
                unknownSourcesLauncher.launch(settingsIntent)
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    "Ayarlar ekranı açılamadı. Uygulama ayarlarından yükleme iznini etkinleştirin.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    fun startInAppDownload() {
        if (downloadState is UpdateDownloadState.Downloading || isVerifying) return
        needsInstallPermission = false
        UpdateInstallResultBus.reset()
        scope.launch {
            val existing = downloadedApkFile
            if (existing != null && existing.exists() && existing.length() > 0L) {
                downloadState = UpdateDownloadState.Ready(existing)
                launchInstaller(existing)
                return@launch
            }
            downloadState = UpdateDownloadState.Downloading(0, 0L, releaseInfo.apkSize)
            val file = updateManager.downloadApk(releaseInfo) { state ->
                scope.launch(Dispatchers.Main) {
                    if (state is UpdateDownloadState.Downloading &&
                        state.totalBytes > 0L &&
                        state.downloadedBytes >= state.totalBytes
                    ) {
                        isVerifying = true
                    }
                    downloadState = state
                    if (state is UpdateDownloadState.Ready || state is UpdateDownloadState.Error) {
                        isVerifying = false
                    }
                }
            }
            isVerifying = false
            if (file != null && file.exists()) {
                downloadedApkFile = file
                launchInstaller(file)
            }
        }
    }

    val isDownloading = downloadState is UpdateDownloadState.Downloading
    val isInstalling = installState is InstallResultState.Installing ||
        installState is InstallResultState.PendingUserAction
    val isDismissAllowed = !releaseInfo.isForceUpdate && !isDownloading && !isVerifying

    Dialog(
        onDismissRequest = {
            if (isDismissAllowed) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = isDismissAllowed,
            dismissOnClickOutside = isDismissAllowed,
            usePlatformDefaultWidth = false
        )
    ) {
        BackHandler(enabled = !isDismissAllowed) {}
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .padding(vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder),
            shadowElevation = 12.dp,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = ElectricBlue.copy(alpha = 0.16f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.RocketLaunch,
                            contentDescription = "Yeni Güncelleme",
                            tint = ext.accentBlue,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "BLACKSEA ROBOTICS",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Yeni sürüm yayınlandı: v${releaseInfo.versionName}",
                        color = ext.accentBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (releaseInfo.isForceUpdate) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ext.dangerSolid
                        ) {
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

                Spacer(modifier = Modifier.height(18.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Mevcut Sürüm", fontSize = 11.sp, color = ext.textSecondary)
                            Spacer(modifier = Modifier.height(2.dp))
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
                            tint = ext.amberText,
                            modifier = Modifier.size(18.dp)
                        )

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Yeni Sürüm", fontSize = 11.sp, color = ext.accentBlue)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "v${releaseInfo.versionName}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ext.accentBlue
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = ext.surfaceElevated),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "Bu Güncellemede Yapılanlar:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ext.amberText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = releaseInfo.changelog,
                            fontSize = 12.sp,
                            color = ext.textPrimary,
                            lineHeight = 17.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (releaseInfo.isForceUpdate) {
                    Text(
                        text = "Uygulamayı güvenle kullanmaya devam edebilmek için uygulama içinden doğrudan APK indirerek veya Google Play Store üzerinden en güncel sürüme geçin.",
                        fontSize = 12.sp,
                        color = ext.dangerText,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (!isSignatureCompatible && downloadState !is UpdateDownloadState.Error) {
                    Text(
                        text = "Not: Mevcut kurulumun imzası farklıysa güncellemeden önce eski sürümü kaldırmanız gerekebilir.",
                        fontSize = 11.sp,
                        color = ext.amberText,
                        textAlign = TextAlign.Center,
                        lineHeight = 15.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Live in-app download & installation status card
                when (val ds = downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_download_progress_card"),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.accentBlueContainer),
                            border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isVerifying) "Paket doğrulanıyor..." else "Uygulama içinde indiriliyor...",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.accentBlue
                                    )
                                    Text(
                                        text = if (ds.totalBytes > 0L) "%${ds.progressPercent}" else "...",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Black,
                                        color = ext.accentBlue
                                    )
                                }
                                if (ds.totalBytes > 0L && !isVerifying) {
                                    LinearProgressIndicator(
                                        progress = { (ds.progressPercent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = ElectricBlue,
                                        trackColor = MaterialTheme.colorScheme.surface
                                    )
                                    Text(
                                        text = "${AppUpdateManager.formatApkSize(ds.downloadedBytes)} / ${AppUpdateManager.formatApkSize(ds.totalBytes)}",
                                        fontSize = 11.sp,
                                        color = ext.textSecondary
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp)),
                                        color = ElectricBlue,
                                        trackColor = MaterialTheme.colorScheme.surface
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    is UpdateDownloadState.Error -> {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_download_error_card"),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = ext.dangerSolid.copy(alpha = 0.12f)),
                            border = BorderStroke(1.dp, ext.dangerSolid.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = ext.dangerText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = ds.message,
                                    fontSize = 12.sp,
                                    color = ext.dangerText,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    is UpdateDownloadState.Ready -> {
                        if (needsInstallPermission) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_install_permission_card"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = ext.amberText.copy(alpha = 0.12f)),
                                border = BorderStroke(1.dp, ext.amberText.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Security,
                                            contentDescription = null,
                                            tint = ext.amberText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "APK indirildi! Kurulumu başlatmak için 'Bilinmeyen uygulamaları yükle' iznini açın.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            lineHeight = 16.sp
                                        )
                                    }
                                    Button(
                                        onClick = { openUnknownSourcesSettings() },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("grant_install_permission_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricBlue,
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text("Yükleme İzni Ver", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        } else {
                            when (val ist = installState) {
                                is InstallResultState.Installing,
                                is InstallResultState.PendingUserAction -> {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("update_installing_card"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = ext.accentBlueContainer)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = ext.accentBlue
                                            )
                                            Text(
                                                text = if (ist is InstallResultState.PendingUserAction) {
                                                    "Sistem kurulum onay ekranı açıldı. Güncellemeyi onaylayın."
                                                } else {
                                                    "Kurulum hazırlanıyor..."
                                                },
                                                fontSize = 12.sp,
                                                color = ext.accentBlue,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                is InstallResultState.Success -> {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = ext.emeraldSolid.copy(alpha = 0.14f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = ext.emeraldSolid,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Güncelleme başarıyla kuruldu!",
                                                fontSize = 12.sp,
                                                color = ext.emeraldSolid,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                is InstallResultState.Error -> {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("update_install_error_card"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = ext.dangerSolid.copy(alpha = 0.12f)),
                                        border = BorderStroke(1.dp, ext.dangerSolid.copy(alpha = 0.45f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ErrorOutline,
                                                contentDescription = null,
                                                tint = ext.dangerText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = ist.userMessage,
                                                fontSize = 12.sp,
                                                color = ext.dangerText,
                                                lineHeight = 16.sp
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                InstallResultState.Idle -> Unit
                            }
                        }
                    }

                    UpdateDownloadState.Idle -> Unit
                }

                val primaryButtonText = when {
                    isVerifying -> "Doğrulanıyor..."
                    isDownloading -> "İndiriliyor..."
                    isInstalling -> "Kurulum Başlatıldı..."
                    downloadState is UpdateDownloadState.Ready -> "Yüklemeyi Başlat"
                    downloadState is UpdateDownloadState.Error -> "Tekrar İndir ve Kur"
                    formattedSize.isNotBlank() -> "Uygulama İçinden İndir ve Kur ($formattedSize)"
                    else -> "Uygulama İçinden İndir ve Kur"
                }

                val primaryButtonIcon = when {
                    downloadState is UpdateDownloadState.Ready -> Icons.Default.InstallMobile
                    downloadState is UpdateDownloadState.Error -> Icons.Default.Refresh
                    else -> Icons.Default.Download
                }

                Button(
                    onClick = { startInAppDownload() },
                    enabled = !isDownloading && !isVerifying && !isInstalling,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("direct_apk_download_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
                ) {
                    Icon(imageVector = primaryButtonIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = primaryButtonText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        val opened = updateManager.openPlayStoreListing()
                        if (!opened) {
                            Toast.makeText(context, "Google Play Store bağlantısı açılamadı.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("now_update_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.65f))
                ) {
                    Icon(imageVector = Icons.Default.Shop, contentDescription = null, tint = ext.accentBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Google Play Store'da Güncelle",
                        color = ext.accentBlue,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        val notesUrl = updateManager.getReleaseNotesUrl(releaseInfo.tagName)
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(notesUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        } catch (_: Exception) {
                            Toast.makeText(context, "Tarayıcı açılamadı.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("view_release_notes_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sürüm Notlarını Gör", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                if (!releaseInfo.isForceUpdate) {
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isDownloading && !isVerifying,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("dismiss_update_button")
                    ) {
                        Text("Daha Sonra", color = ext.textSecondary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
