package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.CURRENT_UGC_TERMS_VERSION
import com.example.model.LEGAL_BUNDLE_VERSION
import com.example.model.LEGAL_EFFECTIVE_DATE
import com.example.model.LegalDocumentType
import com.example.model.LegalDocumentsRepository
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirstUseLegalConsentGateScreen(
    isSubmitting: Boolean,
    errorMessage: String?,
    onAcceptAndContinue: (optionalOptIn: Boolean) -> Unit,
    onDeclineAndSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    var termsAndCommunityAccepted by rememberSaveable { mutableStateOf(false) }
    var privacyAndAiNoticeRead by rememberSaveable { mutableStateOf(false) }
    var optionalOptIn by rememberSaveable { mutableStateOf(false) }
    var activeDocToRead by remember { mutableStateOf<LegalDocumentType?>(null) }

    val canProceed = termsAndCommunityAccepted && privacyAndAiNoticeRead && !isSubmitting

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .testTag("first_use_legal_gate")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ext.accentBlueContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = "Yasal Aydınlatma ve Onay",
                                tint = ext.accentBlue,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Kullanım Koşulları ve KVKK Aydınlatması",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Sürüm $LEGAL_BUNDLE_VERSION • Yürürlük: $LEGAL_EFFECTIVE_DATE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.textSecondary
                                )
                            }
                        }
                        Text(
                            text = "BlackSea Robotics çalışma alanlarına geçmeden önce hizmet koşullarını inceleyip onaylamanız, kişisel veri işleme ve yapay zeka bilgilendirmelerini ise okumanız gerekir.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Özet Bilgilendirme",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.accentBlue
                        )
                        Text(
                            text = "• Kimlik & Hesap: Google ile Giriş (Firebase Auth) üzerinden yalnızca ad, e-posta ve UID oturum güvenliği için işlenir.\n" +
                                "• Takım İzolasyonu: Mesaj, görev, proje, envanter, takvim ve dosyalar yalnızca üyesi olduğunuz takım (teamId) içinde tutulur.\n" +
                                "• Yapay Zeka (Gemini): Teknik sorularınız e-posta/UID olmadan kimliksiz takım özetiyle işlenir; kişisel veri yazılmamalıdır.\n" +
                                "• Öğrenci Güvenliği & Sıfır Tolerans: Hakaret, taciz, spam veya kişisel veri paylaşımı yasaktır; gizli bildirim ve engelleme her ekranda mevcuttur.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textPrimary,
                            lineHeight = 19.sp
                        )

                        HorizontalDivider(color = ext.cardBorder)

                        Text(
                            text = "Belgeleri Oku",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            LegalDocumentsRepository.FIRST_USE_REQUIRED_DOCS.forEach { docType ->
                                OutlinedButton(
                                    onClick = { activeDocToRead = docType },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("read_doc_${docType.firestoreDocType}")
                                ) {
                                    Icon(
                                        imageVector = when (docType) {
                                            LegalDocumentType.AI_NOTICE -> Icons.Default.AutoAwesome
                                            LegalDocumentType.PRIVACY_KVKK_NOTICE -> Icons.Default.PrivacyTip
                                            LegalDocumentType.COMMUNITY_RULES -> Icons.Default.Gavel
                                            else -> Icons.AutoMirrored.Filled.MenuBook
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = docType.shortLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LegalCheckboxRow(
                            checked = termsAndCommunityAccepted,
                            enabled = !isSubmitting,
                            onCheckedChange = { termsAndCommunityAccepted = it },
                            title = "Kullanım Koşulları ve Topluluk Kuralları'nı okudum ve kabul ediyorum.",
                            subtitle = "Zorunlu — Platform sözleşmesi ve sıfır tolerans içerik güvenliği kuralları.",
                            testTag = "consent_checkbox_terms"
                        )

                        HorizontalDivider(color = ext.cardBorder)

                        LegalCheckboxRow(
                            checked = privacyAndAiNoticeRead,
                            enabled = !isSubmitting,
                            onCheckedChange = { privacyAndAiNoticeRead = it },
                            title = "Gizlilik Politikası, KVKK Aydınlatma Metni ve Yapay Zeka Bilgilendirmesi'ni okudum.",
                            subtitle = "Zorunlu bilgilendirme okundu onayı — İsteğe bağlı rıza şartı değildir; yalnızca aydınlatma metinlerinin sunulduğunu doğrular.",
                            testTag = "consent_checkbox_privacy_read"
                        )

                        HorizontalDivider(color = ext.cardBorder)

                        LegalCheckboxRow(
                            checked = optionalOptIn,
                            enabled = !isSubmitting,
                            onCheckedChange = { optionalOptIn = it },
                            title = "Uygulama deneyimi iyileştirme bildirim ve tercihlerini isteğe bağlı olarak onaylıyorum.",
                            subtitle = "İsteğe bağlı — İşaretlenmeden de uygulamayı tam olarak kullanabilirsiniz.",
                            testTag = "consent_checkbox_optional"
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.dangerContainer,
                        border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.dangerText,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onAcceptAndContinue(optionalOptIn) },
                        enabled = canProceed,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.accentBlueSolid,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("legal_accept_continue_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Onay Kaydediliyor...", fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                text = "Kabul Ediyorum ve Devam Et",
                                fontWeight = FontWeight.Bold,
                                maxLines = 2
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onDeclineAndSignOut,
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ext.dangerText.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.dangerText),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("legal_decline_button")
                    ) {
                        Text(
                            text = "Kabul Etmiyorum",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }

    activeDocToRead?.let { docType ->
        LegalDocumentReaderDialog(
            docType = docType,
            onDismiss = { activeDocToRead = null }
        )
    }
}

@Composable
private fun LegalCheckboxRow(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    subtitle: String,
    testTag: String
) {
    val ext = MaterialTheme.blackseaColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = if (enabled) onCheckedChange else null
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ext.textSecondary
            )
        }
    }
}

@Composable
fun LegalDocumentReaderDialog(
    docType: LegalDocumentType,
    onDismiss: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val doc = remember(docType) { LegalDocumentsRepository.getDocument(docType) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .testTag("legal_document_reader_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = when (docType) {
                            LegalDocumentType.PRIVACY_KVKK_NOTICE -> Icons.Default.PrivacyTip
                            LegalDocumentType.AI_NOTICE -> Icons.Default.AutoAwesome
                            LegalDocumentType.COMMUNITY_RULES -> Icons.Default.Gavel
                            else -> Icons.Default.Shield
                        },
                        contentDescription = null,
                        tint = ext.accentBlue,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = doc.type.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Sürüm ${doc.type.version} • Yürürlük: ${doc.effectiveDate}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textSecondary
                        )
                    }
                }

                Text(
                    text = doc.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.accentBlue,
                    fontWeight = FontWeight.SemiBold
                )

                HorizontalDivider(color = ext.cardBorder)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    doc.sections.forEach { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = section.heading,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = section.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }

                HorizontalDivider(color = ext.cardBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ext.accentBlueSolid,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("legal_document_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Geri Dön", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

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
    LegalDocumentReaderDialog(
        docType = LegalDocumentType.PRIVACY_KVKK_NOTICE,
        onDismiss = onDismiss
    )
}

@Composable
fun TermsOfUseDialog(onDismiss: () -> Unit) {
    LegalDocumentReaderDialog(
        docType = LegalDocumentType.TERMS_OF_USE,
        onDismiss = onDismiss
    )
}

