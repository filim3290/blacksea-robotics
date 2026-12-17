package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BlackseaRepository
import com.example.model.AiResponseReport
import com.example.model.UgcReport
import com.example.model.UgcReportStatus
import com.example.model.UgcReportTargetType
import com.example.model.UserProfile
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UgcModerationTab(
    reports: List<UgcReport>,
    repository: BlackseaRepository,
    currentUserProfile: UserProfile?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()

    var statusFilter by remember { mutableStateOf("all") }
    var reportToResolve by remember { mutableStateOf<UgcReport?>(null) }
    var isUpdating by remember { mutableStateOf(false) }

    val filteredReports = remember(reports, statusFilter) {
        if (statusFilter == "all") reports
        else reports.filter { it.status.equals(statusFilter, ignoreCase = true) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("ugc_moderation_tab"),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = ext.accentBlueContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.25f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "İçerik Güvenliği ve Gizli Moderasyon",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Bildirilen mesaj, fikir, yorum ve dosyaları inceleyebilirsiniz. Gizlilik gereği bildiren kullanıcının kimliği gizli tutulur.",
                        fontSize = 12.sp,
                        color = ext.textSecondary,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        item {
            val filters = listOf(
                "all" to "Tümü (${reports.size})",
                UgcReportStatus.OPEN to "Açık (${reports.count { it.status == UgcReportStatus.OPEN }})",
                UgcReportStatus.REVIEWING to "İnceleniyor",
                UgcReportStatus.RESOLVED to "Çözüldü",
                UgcReportStatus.DISMISSED to "Reddedildi"
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filters) { (key, label) ->
                    FilterChip(
                        selected = statusFilter == key,
                        onClick = { statusFilter = key },
                        label = { Text(label, fontSize = 11.sp) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        if (filteredReports.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Bu filtrede incelenecek içerik bildirimi bulunmuyor.",
                            fontSize = 13.sp,
                            color = ext.textMuted
                        )
                    }
                }
            }
        } else {
            items(filteredReports, key = { it.id.ifBlank { it.targetId + it.reason } }) { report ->
                val (statusFg, statusBg) = when (report.status.lowercase()) {
                    UgcReportStatus.RESOLVED -> ext.emeraldText to ext.emeraldSolid.copy(alpha = 0.14f)
                    UgcReportStatus.REVIEWING -> ext.amberText to ext.amberText.copy(alpha = 0.16f)
                    UgcReportStatus.DISMISSED -> ext.textMuted to MaterialTheme.colorScheme.surfaceVariant
                    else -> ext.dangerText to ext.dangerContainer
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ugc_report_card_${report.id}"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Flag,
                                    contentDescription = null,
                                    tint = ext.dangerText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = UgcReportTargetType.displayName(report.targetType),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                                Text(
                                    text = UgcReportStatus.displayName(report.status),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "Gerekçe: ${report.reason}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ext.dangerText
                        )

                        if (report.reportedUserName.isNotBlank()) {
                            Text(
                                text = "Bildirilen Kullanıcı: ${report.reportedUserName}",
                                fontSize = 12.sp,
                                color = ext.textSecondary
                            )
                        }

                        if (report.targetPreview.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = report.targetPreview,
                                    fontSize = 12.sp,
                                    color = ext.textPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (report.details.isNotBlank()) {
                            Text(
                                text = "Ek Açıklama: ${report.details}",
                                fontSize = 12.sp,
                                color = ext.textSecondary
                            )
                        }

                        if (report.resolutionNote.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ext.accentBlueContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "Karar Notu (${report.resolvedByName.ifBlank { "Yönetici" }})",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.accentBlue
                                    )
                                    Text(
                                        text = report.resolutionNote,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = ext.cardBorder)

                        OutlinedButton(
                            onClick = { reportToResolve = report },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("resolve_ugc_report_${report.id}"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("İncele / Sonuçlandır", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    reportToResolve?.let { target ->
        var chosenStatus by remember(target.id) {
            mutableStateOf(
                if (target.status == UgcReportStatus.OPEN) UgcReportStatus.RESOLVED else target.status
            )
        }
        var resolutionNote by remember(target.id) { mutableStateOf(target.resolutionNote) }

        AlertDialog(
            onDismissRequest = { if (!isUpdating) reportToResolve = null },
            title = { Text("Moderasyon Kararı", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${UgcReportTargetType.displayName(target.targetType)} • ${target.reason}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.textSecondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UgcReportStatus.ALL.forEach { st ->
                            FilterChip(
                                selected = chosenStatus == st,
                                onClick = { if (!isUpdating) chosenStatus = st },
                                label = { Text(UgcReportStatus.displayName(st), fontSize = 11.sp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = resolutionNote,
                        onValueChange = { if (it.length <= 1000) resolutionNote = it },
                        label = { Text("Karar Açıklaması / Alınan Önlem") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isUpdating = true
                        val resolverId = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()
                        val resolverName = currentUserProfile?.getFullName()?.ifBlank { "Yönetici" } ?: "Yönetici"
                        scope.launch {
                            try {
                                val res = repository.resolveUgcReport(
                                    reportId = target.id,
                                    status = chosenStatus,
                                    resolutionNote = resolutionNote,
                                    resolverId = resolverId,
                                    resolverName = resolverName
                                )
                                if (res.isSuccess) {
                                    reportToResolve = null
                                    Toast.makeText(context, "Moderasyon durumu güncellendi.", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_LONG).show()
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } finally {
                                isUpdating = false
                            }
                        }
                    },
                    enabled = !isUpdating,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    if (isUpdating) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Kaydet", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { reportToResolve = null },
                    enabled = !isUpdating,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("İptal")
                }
            }
        )
    }
}

@Composable
fun AiReportsAdminTab(
    reports: List<AiResponseReport>,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("ai_reports_admin_tab"),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = ext.accentBlueContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.25f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Yapay Zeka Yanıt Bildirimleri",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Kullanıcıların Gemini AI asistanı hakkında bildirdiği yanıt kayıtları (kimlik bilgileri gizli tutulur).",
                        fontSize = 12.sp,
                        color = ext.textSecondary
                    )
                }
            }
        }

        if (reports.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Henüz bildirilmiş bir AI yanıtı bulunmuyor.",
                            fontSize = 13.sp,
                            color = ext.textMuted
                        )
                    }
                }
            }
        } else {
            items(reports, key = { it.id.ifBlank { it.reason + it.promptPreview } }) { report ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = ext.accentBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = report.reason,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.dangerText
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ext.dangerContainer
                            ) {
                                Text(
                                    text = if (report.status == "open") "Açık" else report.status,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.dangerText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (report.promptPreview.isNotBlank()) {
                            Text(
                                text = "İstem: ${report.promptPreview}",
                                fontSize = 12.sp,
                                color = ext.textSecondary
                            )
                        }

                        if (report.responsePreview.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = report.responsePreview,
                                    fontSize = 12.sp,
                                    color = ext.textPrimary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
