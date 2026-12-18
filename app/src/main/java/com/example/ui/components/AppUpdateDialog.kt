package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/**
 * Dual update dialog supporting both direct GitHub Release APK download (zero-permission
 * browser Intent.ACTION_VIEW) and Google Play Store updates without REQUEST_INSTALL_PACKAGES.
 */
@Composable
fun AppUpdateDialog(
    releaseInfo: AppReleaseInfo,
    updateManager: AppUpdateManager,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val formattedSize = remember(releaseInfo.apkSize) { AppUpdateManager.formatApkSize(releaseInfo.apkSize) }
    val isSignatureCompatible = remember(releaseInfo.expectedCertSha256) {
        updateManager.isReleaseSignatureCompatible(releaseInfo)
    }

    Dialog(
        onDismissRequest = {
            if (!releaseInfo.isForceUpdate) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !releaseInfo.isForceUpdate,
            dismissOnClickOutside = !releaseInfo.isForceUpdate,
            usePlatformDefaultWidth = false
        )
    ) {
        BackHandler(enabled = releaseInfo.isForceUpdate) {}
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

                Spacer(modifier = Modifier.height(16.dp))

                if (releaseInfo.isForceUpdate) {
                    Text(
                        text = "Uygulamayı güvenle kullanmaya devam edebilmek için doğrudan APK bağlantısı veya Google Play Store üzerinden en güncel sürüme geçmeniz gerekir.",
                        fontSize = 12.sp,
                        color = ext.dangerText,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (!isSignatureCompatible) {
                    Text(
                        text = "Not: Mevcut kurulumun imzası farklıysa güncellemeden önce eski sürümü kaldırmanız gerekebilir.",
                        fontSize = 11.sp,
                        color = ext.amberText,
                        textAlign = TextAlign.Center,
                        lineHeight = 15.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Button(
                    onClick = {
                        val opened = updateManager.openDirectApkDownload(releaseInfo)
                        if (!opened) {
                            Toast.makeText(context, "İndirme bağlantısı açılamadı.", Toast.LENGTH_SHORT).show()
                        }
                    },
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
                        text = if (formattedSize.isNotBlank()) "Doğrudan APK İndir ($formattedSize)" else "Doğrudan APK İndir",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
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
