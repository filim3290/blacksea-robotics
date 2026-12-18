package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.blackseaColors
import com.example.update.ApkDownloadController
import com.example.update.ApkDownloadUiState
import com.example.update.AppReleaseInfo

/**
 * Compact persistent banner shown inside MainScreen when an in-app APK download is active,
 * paused, or ready to install after the user minimizes the update dialog.
 */
@Composable
fun ApkDownloadStatusBanner(
    onOpenDialog: (AppReleaseInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    val state by ApkDownloadController.state.collectAsState()
    val activeRelease = ApkDownloadController.getActiveRelease() ?: return

    val bannerData = when (val st = state) {
        is ApkDownloadUiState.Preparing -> Triple("Güncelleme hazırlanıyor...", null, false)
        is ApkDownloadUiState.Started -> Triple("İndirme başladı...", null, false)
        is ApkDownloadUiState.Resuming -> Triple("İndirme devam ettiriliyor • %${st.progressPercent}", st.progressPercent, false)
        is ApkDownloadUiState.Downloading -> {
            val speed = ApkDownloadController.formatSpeed(st.speedBytesPerSec)
            val label = if (speed.isNotBlank()) {
                "Güncelleme indiriliyor • %${st.progressPercent} • $speed"
            } else {
                "Güncelleme indiriliyor • %${st.progressPercent}"
            }
            Triple(label, st.progressPercent, false)
        }
        is ApkDownloadUiState.Paused -> Triple("İndirme duraklatıldı • %${st.progressPercent}", st.progressPercent, false)
        is ApkDownloadUiState.Verifying -> Triple("Dosya doğrulanıyor...", null, false)
        is ApkDownloadUiState.Completed -> Triple("İndirme tamamlandı • Kuruluma hazır", 100, true)
        is ApkDownloadUiState.AwaitingInstallPermission -> Triple("Kurulum izni bekleniyor • Dokunun", 100, true)
        is ApkDownloadUiState.Installing -> Triple("Kurulum başlatıldı...", null, true)
        else -> return
    }

    val (title, percent, isReady) = bannerData

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .heightIn(min = 48.dp)
            .clickable { onOpenDialog(activeRelease) }
            .testTag("apk_download_status_banner"),
        shape = RoundedCornerShape(12.dp),
        color = if (isReady) ext.emeraldSolid.copy(alpha = 0.14f) else ext.accentBlueContainer,
        border = BorderStroke(
            1.dp,
            if (isReady) ext.emeraldSolid.copy(alpha = 0.45f) else ext.accentBlue.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (isReady) Icons.Default.VerifiedUser else Icons.Default.Download,
                    contentDescription = null,
                    tint = if (isReady) ext.emeraldText else ext.accentBlue,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isReady) ext.emeraldText else ext.accentBlue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Aç",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isReady) ext.emeraldText else ext.accentBlue
                )
            }
            if (percent != null && !isReady) {
                LinearProgressIndicator(
                    progress = { (percent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = ElectricBlue,
                    trackColor = MaterialTheme.colorScheme.surface
                )
            }
        }
    }
}
