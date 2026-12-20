package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.membership.MembershipComparisonRow
import com.example.membership.MembershipEntitlementService
import com.example.membership.MembershipPlanCatalog
import com.example.membership.MembershipPricing
import com.example.membership.PlanCatalogItem
import com.example.membership.PurchaseAvailability
import com.example.membership.SubscriptionPlanId
import com.example.ui.theme.blackseaColors

/**
 * Blacksea Robotics Membership screen displaying the Plus and Pro plans, centralized symbolic
 * pricing (`X TL / Ay` and `2X TL / Ay`), the Free vs Plus vs Pro comparison table, and an
 * informational dialog for inactive purchases.
 *
 * Strictly NO real payments, card inputs, billing SDKs, or fake plan activations are performed.
 */
@Composable
fun MembershipScreen(
    onBack: () -> Unit,
    entitlementService: MembershipEntitlementService = remember { MembershipEntitlementService() },
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    val pricing = entitlementService.pricing
    var showPurchaseInactiveDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = true) {
        onBack()
    }

    val handleBuyClick: (SubscriptionPlanId) -> Unit = { planId ->
        when (entitlementService.checkPurchaseAvailability(planId)) {
            PurchaseAvailability.NotActiveYet -> showPurchaseInactiveDialog = true
            PurchaseAvailability.Available -> showPurchaseInactiveDialog = true
            PurchaseAvailability.NotApplicableForFreePlan -> Unit
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("membership_screen")
    ) {
        // Inline Top Navigation Bar (keeps outer scaffold chrome unchanged)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = if (ext.isDark) 4.dp else 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("membership_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Geri",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Üyelik",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                HorizontalDivider(color = ext.cardBorder)
            }
        }

        // Scrollable body centered cleanly on larger tablets
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1 & 2. Blacksea Premium Hero Header & Short Intro
                MembershipHeroHeader()

                // 3. Plus Plan Card
                MembershipPlanCard(
                    item = MembershipPlanCatalog.PLUS_CARD,
                    priceText = pricing.formatPeriodicPrice(SubscriptionPlanId.PLUS),
                    isHighlighted = false,
                    featureIcons = listOf(
                        Icons.Default.Block,
                        Icons.Default.Groups,
                        Icons.Default.ManageAccounts
                    ),
                    ctaTestTag = "membership_buy_plus_button",
                    cardTestTag = "membership_plus_card",
                    onBuyClick = { handleBuyClick(SubscriptionPlanId.PLUS) }
                )

                // 4. Pro Plan Card
                MembershipPlanCard(
                    item = MembershipPlanCatalog.PRO_CARD,
                    priceText = pricing.formatPeriodicPrice(SubscriptionPlanId.PRO),
                    isHighlighted = true,
                    featureIcons = listOf(
                        Icons.Default.CheckCircle,
                        Icons.Default.AllInclusive,
                        Icons.Default.Handshake
                    ),
                    ctaTestTag = "membership_buy_pro_button",
                    cardTestTag = "membership_pro_card",
                    onBuyClick = { handleBuyClick(SubscriptionPlanId.PRO) }
                )

                // 5. Comparison Table (Free vs Plus vs Pro)
                MembershipComparisonCard(
                    rows = MembershipPlanCatalog.COMPARISON_ROWS,
                    pricing = pricing
                )

                // 6. Honest inactive-status notice
                MembershipInactiveNoticeCard()

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showPurchaseInactiveDialog) {
        AlertDialog(
            onDismissRequest = { showPurchaseInactiveDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = ext.accentBlue,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "Satın Alma Henüz Aktif Değil",
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Text(
                    text = "Üyelik satın alma sistemi şu anda kullanıma açık değildir. Bu özellik ilerleyen güncellemelerde aktif edilecektir.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.textSecondary,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showPurchaseInactiveDialog = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.accentBlueSolid,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("membership_inactive_dialog_ok_button")
                ) {
                    Text(text = "Anladım", fontWeight = FontWeight.Bold)
                }
            },
            modifier = Modifier.testTag("membership_purchase_inactive_dialog")
        )
    }
}

@Composable
private fun MembershipHeroHeader() {
    val ext = MaterialTheme.blackseaColors
    val gradient = Brush.linearGradient(colors = ext.bannerGradientColors)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(gradient)
            .padding(20.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = "Blacksea Premium",
                            tint = ext.bannerMottoColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Blacksea Premium",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = ext.bannerTitleColor
                    )
                    Text(
                        text = "Üyelik Paketleri",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.bannerMottoColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Text(
                text = "Blacksea Robotics'in mevcut takım çalışma özellikleri tüm kullanıcılar için ücretsiz kalmaya devam eder. Plus ve Pro paketleri, gelecekte sunulacak isteğe bağlı ek avantajları bir araya getirir.",
                style = MaterialTheme.typography.bodyMedium,
                color = ext.bannerSubtitleColor,
                lineHeight = 20.sp
            )
        }
    }
}

@Composable
private fun MembershipPlanCard(
    item: PlanCatalogItem,
    priceText: String,
    isHighlighted: Boolean,
    featureIcons: List<ImageVector>,
    ctaTestTag: String,
    cardTestTag: String,
    onBuyClick: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val accentColor = if (isHighlighted) ext.amberText else ext.accentBlue
    val badgeBg = if (isHighlighted) {
        accentColor.copy(alpha = if (ext.isDark) 0.2f else 0.14f)
    } else {
        ext.accentBlueContainer
    }
    val borderColor = if (isHighlighted) {
        accentColor.copy(alpha = if (ext.isDark) 0.65f else 0.55f)
    } else {
        ext.cardBorder
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(cardTestTag),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(if (isHighlighted) 1.5.dp else 1.dp, borderColor),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isHighlighted) 4.dp else if (ext.isDark) 2.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header row: Badge + Plan Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isHighlighted) Icons.Default.WorkspacePremium else Icons.Default.Star,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = item.badgeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentColor
                        )
                    }
                }

                if (isHighlighted) {
                    Text(
                        text = "En Kapsamlı",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.textSecondary,
                    lineHeight = 20.sp
                )
            }

            // Prominent price display
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Aylık Fiyat",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.textSecondary
                    )
                    Text(
                        text = priceText,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider(color = ext.cardBorder)

            // Features list
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item.features.forEachIndexed { index, feature ->
                    val icon = featureIcons.getOrElse(index) { Icons.Default.CheckCircle }
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = badgeBg,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = feature.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (feature.subtitle.isNotBlank()) {
                                Text(
                                    text = feature.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textSecondary,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Purchase button (always opens the "not active yet" informational dialog)
            if (isHighlighted) {
                Button(
                    onClick = onBuyClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.accentBlueSolid,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(ctaTestTag)
                ) {
                    Text(
                        text = item.ctaLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onBuyClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, ext.accentBlue),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.accentBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(ctaTestTag)
                ) {
                    Text(
                        text = item.ctaLabel,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun MembershipComparisonCard(
    rows: List<MembershipComparisonRow>,
    pricing: MembershipPricing
) {
    val ext = MaterialTheme.blackseaColors

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("membership_comparison_card"),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (ext.isDark) 2.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        ) {
            Text(
                text = "Paket Özellikleri Karşılaştırması",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Plus: ${pricing.formatCompactPrice(SubscriptionPlanId.PLUS)} / Ay  •  Pro: ${pricing.formatCompactPrice(SubscriptionPlanId.PRO)} / Ay",
                style = MaterialTheme.typography.bodySmall,
                color = ext.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Table Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Özellik",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1.7f)
                )
                ComparisonHeaderCell(label = "Ücretsiz", color = ext.textSecondary, modifier = Modifier.weight(1f))
                ComparisonHeaderCell(label = "Plus", color = ext.accentBlue, modifier = Modifier.weight(1f))
                ComparisonHeaderCell(label = "Pro", color = ext.amberText, modifier = Modifier.weight(1f))
            }

            rows.forEachIndexed { index, row ->
                val bg = if (index % 2 == 1) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                } else {
                    Color.Transparent
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = row.featureLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 16.sp,
                        modifier = Modifier
                            .weight(1.7f)
                            .padding(end = 6.dp)
                    )
                    ComparisonValueCell(
                        value = row.freeValue,
                        positiveColor = ext.emeraldText,
                        mutedColor = ext.textMuted,
                        modifier = Modifier.weight(1f)
                    )
                    ComparisonValueCell(
                        value = row.plusValue,
                        positiveColor = ext.accentBlue,
                        mutedColor = ext.textMuted,
                        modifier = Modifier.weight(1f)
                    )
                    ComparisonValueCell(
                        value = row.proValue,
                        positiveColor = ext.amberText,
                        mutedColor = ext.textMuted,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (index < rows.lastIndex) {
                    HorizontalDivider(color = ext.cardBorder.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun ComparisonHeaderCell(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = color,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

@Composable
private fun ComparisonValueCell(
    value: String,
    positiveColor: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier
) {
    val isCheck = value == "✓"
    val isDash = value == "-"
    Text(
        text = value,
        style = if (isCheck) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelSmall,
        fontWeight = if (isCheck || (!isDash && value != "Mevcut haklar")) FontWeight.Bold else FontWeight.Normal,
        color = when {
            isCheck -> positiveColor
            isDash -> mutedColor
            else -> MaterialTheme.colorScheme.onSurface
        },
        textAlign = TextAlign.Center,
        lineHeight = 14.sp,
        modifier = modifier.padding(horizontal = 2.dp)
    )
}

@Composable
private fun MembershipInactiveNoticeCard() {
    val ext = MaterialTheme.blackseaColors

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("membership_inactive_notice_card"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(containerColor = ext.accentBlueContainer.copy(alpha = if (ext.isDark) 0.35f else 0.6f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = ext.accentBlue,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Bilgilendirme",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Üyelik satın alma sistemi henüz aktif değildir. Şu anda tüm kullanıcılar ücretsiz olarak mevcut takım özelliklerinin tamamından yararlanmaya devam etmektedir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textSecondary,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
