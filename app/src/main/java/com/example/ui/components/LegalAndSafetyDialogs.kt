package com.example.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CURRENT_UGC_TERMS_VERSION
import com.example.model.TeamMembership
import com.example.model.UgcReportTargetType
import com.example.ui.theme.blackseaColors

val UGC_REPORT_REASONS = listOf(
    "Hakaret veya taciz",
    "Spam veya reklam",
    "Zararlı / tehlikeli içerik",
    "Kişisel veri paylaşımı",
    "Uygunsuz görsel / dosya",
    "Diğer"
)

val AI_REPORT_REASONS = listOf(
    "Hatalı veya tehlikeli teknik bilgi",
    "Uygunsuz veya zararlı ifade",
    "Konu dışı / yanıltıcı çıktı",
    "Diğer"
)

@Composable
fun UgcTermsAcceptanceDialog(
    isSubmitting: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.Gavel,
                contentDescription = "Topluluk Kuralları",
                tint = ext.accentBlue,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Topluluk Kuralları ve İçerik Güvenliği",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "BlackSea Robotics çalışma alanlarında mesaj, dosya, fikir veya yorum paylaşmadan önce aşağıdaki sıfır tolerans kurallarını onaylamanız gerekir (Sürüm $CURRENT_UGC_TERMS_VERSION):",
                    fontSize = 13.sp,
                    color = ext.textPrimary,
                    lineHeight = 18.sp
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ext.dangerContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "• Hakaret, tehdit, taciz, nefret söylemi, spam ve izinsiz kişisel veri paylaşımına sıfır tolerans uygulanır.\n" +
                            "• Uygunsuz içerikleri gizli olarak bildirebilir ve istenmeyen kullanıcıları anında engelleyebilirsiniz.\n" +
                            "• Kural ihlallerinde içerikler kaldırılır ve hesap erişimi askıya alınabilir.",
                        fontSize = 12.sp,
                        color = ext.textPrimary,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ugc_terms_accept_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("Okudum ve Kabul Ediyorum", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ugc_terms_dismiss_button")
            ) {
                Text("Şimdi Değil")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UgcReportDialog(
    targetType: String,
    targetAuthorName: String,
    targetPreview: String,
    isSubmitting: Boolean,
    onSubmit: (reason: String, details: String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    var selectedReason by remember { mutableStateOf(UGC_REPORT_REASONS.first()) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.Flag,
                contentDescription = "İçeriği Bildir",
                tint = ext.dangerText,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "${UgcReportTargetType.displayName(targetType)} Bildir",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Bu bildirim gizli tutulur; yalnızca takım yöneticileri ve platform moderatörleri görebilir. Bildirilen kişi kimliğinizi görmez.",
                    fontSize = 12.sp,
                    color = ext.textSecondary,
                    lineHeight = 17.sp
                )
                if (targetPreview.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            if (targetAuthorName.isNotBlank()) {
                                Text(
                                    text = targetAuthorName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.accentBlue
                                )
                            }
                            Text(
                                text = targetPreview.take(180),
                                fontSize = 12.sp,
                                color = ext.textPrimary
                            )
                        }
                    }
                }
                Text(
                    text = "Bildirim Gerekçesi:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UGC_REPORT_REASONS.forEach { reason ->
                        FilterChip(
                            selected = selectedReason == reason,
                            onClick = { if (!isSubmitting) selectedReason = reason },
                            label = { Text(reason, fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 1000) details = it },
                    label = { Text("Ek Açıklama (İsteğe bağlı)") },
                    placeholder = { Text("Yöneticilerin incelemesine yardımcı olacak ayrıntıları yazın...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedReason, details) },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ugc_report_submit_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("Gizlice Bildir", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("İptal")
            }
        }
    )
}

@Composable
fun BlockUserConfirmDialog(
    targetUserName: String,
    isSubmitting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.Block,
                contentDescription = "Kullanıcıyı Engelle",
                tint = ext.dangerText,
                modifier = Modifier.size(30.dp)
            )
        },
        title = { Text("Kullanıcıyı Engelle", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                text = "$targetUserName adlı kullanıcının tüm mesajlarını, fikirlerini, yorumlarını ve dosyalarını kendi ekranınızdan gizlemek istiyor musunuz? Engeli istediğiniz zaman Profil ayarlarından kaldırabilirsiniz.",
                fontSize = 13.sp,
                color = ext.textSecondary,
                lineHeight = 19.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_block_user_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("Evet, Engelle", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("İptal")
            }
        }
    )
}

@Composable
fun BlockedUsersDialog(
    blockedUserIds: List<String>,
    knownMemberships: List<TeamMembership>,
    onUnblockUser: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val namesById = remember(knownMemberships) {
        knownMemberships.associate { it.userId to it.userName.ifBlank { it.userEmail.ifBlank { it.userId } } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Block,
                contentDescription = "Engellenen Kullanıcılar",
                tint = ext.accentBlue,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text("Engellenen Kullanıcılar (${blockedUserIds.size})", fontWeight = FontWeight.Bold) },
        text = {
            if (blockedUserIds.isEmpty()) {
                Text(
                    text = "Henüz engellediğiniz bir kullanıcı bulunmuyor.",
                    fontSize = 13.sp,
                    color = ext.textSecondary
                )
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    blockedUserIds.forEach { targetId ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, ext.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = namesById[targetId] ?: "Kullanıcı (${targetId.take(8)})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = { onUnblockUser(targetId) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Engeli Kaldır", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Kapat", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiReportDialog(
    promptPreview: String,
    responsePreview: String,
    isSubmitting: Boolean,
    onSubmit: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    var selectedReason by remember { mutableStateOf(AI_REPORT_REASONS.first()) }
    var customNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.Flag,
                contentDescription = "AI Yanıtını Bildir",
                tint = ext.dangerText,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text("Yapay Zeka Yanıtını Bildir", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Yanıltıcı, hatalı veya güvensiz bulduğunuz AI yanıtını platform moderatörlerine bildirin.",
                    fontSize = 12.sp,
                    color = ext.textSecondary
                )
                if (promptPreview.isNotBlank() || responsePreview.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = responsePreview.take(180).ifBlank { promptPreview.take(180) },
                            fontSize = 12.sp,
                            color = ext.textPrimary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AI_REPORT_REASONS.forEach { reason ->
                        FilterChip(
                            selected = selectedReason == reason,
                            onClick = { if (!isSubmitting) selectedReason = reason },
                            label = { Text(reason, fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                if (selectedReason == "Diğer") {
                    OutlinedTextField(
                        value = customNote,
                        onValueChange = { if (it.length <= 120) customNote = it },
                        label = { Text("Kısa Açıklama") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalReason = if (selectedReason == "Diğer" && customNote.isNotBlank()) {
                        customNote.trim()
                    } else {
                        selectedReason
                    }
                    onSubmit(finalReason)
                },
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(containerColor = ext.dangerSolid, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("ai_report_submit_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("Bildir", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("İptal")
            }
        }
    )
}

@Composable
fun PrivacyPolicyDialog(onDismiss: () -> Unit) {
    val ext = MaterialTheme.blackseaColors
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.PrivacyTip,
                contentDescription = "Gizlilik Politikası",
                tint = ext.accentBlue,
                modifier = Modifier.size(30.dp)
            )
        },
        title = { Text("Gizlilik Politikası", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "BlackSea Robotics (Sürüm $CURRENT_UGC_TERMS_VERSION) aşağıdaki verileri yalnızca robotik takım yönetimi ve güvenli iletişim amacıyla işler:",
                    fontSize = 12.sp,
                    color = ext.textSecondary
                )
                Text(
                    text = "• Kimlik ve Hesap: Google ile Giriş üzerinden ad-soyad, e-posta ve UID yalnızca oturum doğrulama ve takım üyeliği için kullanılır.\n" +
                        "• Takım İzolasyonu: Sohbetler, projeler, görevler, envanter, takvim ve dosyalar takım kimliğine (teamId) göre izole edilir.\n" +
                        "• Bildirimler (FCM): Anlık bildirimler için cihaz belirteci tutulur; çıkış veya hesap silmede kaldırılır.\n" +
                        "• Yapay Zeka ve Güvenlik: Firebase App Check uygulama bütünlüğünü doğrular; AI Asistanı yalnızca aktif takım özetini kullanır (e-posta/UID paylaşmaz).\n" +
                        "• Hesap Silme: Profil ekranındaki 'Hesabımı Kalıcı Olarak Sil' seçeneği ile tüm hesap verilerinizi kalıcı olarak silebilirsiniz.",
                    fontSize = 12.sp,
                    color = ext.textPrimary,
                    lineHeight = 18.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Anladım", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun TermsOfUseDialog(onDismiss: () -> Unit) {
    val ext = MaterialTheme.blackseaColors
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = "Kullanım Koşulları",
                tint = ext.accentBlue,
                modifier = Modifier.size(30.dp)
            )
        },
        title = { Text("Kullanım Koşulları", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "• Topluluk Kuralları: Hakaret, taciz, nefret söylemi, spam ve izinsiz veri paylaşımı yasaktır.\n" +
                        "• Moderasyon: Şikayet edilen mesaj, dosya, fikir ve yorumlar takım ve platform yöneticileri tarafından gizlilik içinde incelenir.\n" +
                        "• Yapay Zeka: AI önerileri mühendislik planlaması içindir; fiziksel robot güvenliği ve yarışma kuralları takım sorumluluğundadır.",
                    fontSize = 12.sp,
                    color = ext.textPrimary,
                    lineHeight = 18.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Kapat", fontWeight = FontWeight.Bold)
            }
        }
    )
}
