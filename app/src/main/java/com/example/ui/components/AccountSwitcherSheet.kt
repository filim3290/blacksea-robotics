package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.accounts.AddAccountResult
import com.example.accounts.MAX_SAVED_ACCOUNTS
import com.example.accounts.MultiAccountManager
import com.example.accounts.SavedAccount
import com.example.ui.screens.findActivity
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Instagram-style compact pill trigger displayed in the Profile header so users can
 * switch between saved accounts with a single tap and see unread alerts on other accounts.
 */
@Composable
fun ProfileAccountSwitcherPill(
    label: String,
    inactiveUnreadCount: Int,
    accountCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ext.accentBlueContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, ext.accentBlue.copy(alpha = 0.28f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag("profile_account_switcher_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label.ifBlank { "Hesap Değiştir" },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = ext.accentBlue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (inactiveUnreadCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = ext.dangerSolid
                ) {
                    Text(
                        text = if (inactiveUnreadCount > 9) "9+" else "$inactiveUnreadCount",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            } else if (accountCount > 1) {
                Surface(
                    shape = CircleShape,
                    color = ext.accentBlue.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "$accountCount",
                        color = ext.accentBlue,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Hesapları Aç",
                tint = ext.accentBlue,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Instagram-style bottom sheet listing all saved Google/Firebase accounts on this device.
 * Supports instant zero-popup switching, adding a new Google account without signing out,
 * removing an inactive account, and displaying live unread notification badges per account.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSwitcherSheet(
    accounts: List<SavedAccount>,
    activeUid: String?,
    unreadByUid: Map<String, Int>,
    onDismiss: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onAccountAdded: (SavedAccount) -> Unit,
    onRemoveAccount: (SavedAccount) -> Unit
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isAddingAccount by remember { mutableStateOf(false) }
    var accountPendingRemoval by remember { mutableStateOf<SavedAccount?>(null) }
    var addError by remember { mutableStateOf<String?>(null) }

    val canAddMore = accounts.size < MAX_SAVED_ACCOUNTS

    ModalBottomSheet(
        onDismissRequest = { if (!isAddingAccount) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("account_switcher_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Hesaplarım",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "${accounts.size} / $MAX_SAVED_ACCOUNTS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ext.textSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { acct ->
                    val isActive = acct.uid == activeUid
                    val unread = if (isActive) 0 else (unreadByUid[acct.uid] ?: 0)
                    AccountRowItem(
                        account = acct,
                        isActive = isActive,
                        unreadCount = unread,
                        enabled = !isAddingAccount,
                        onClick = {
                            if (isActive) {
                                onDismiss()
                            } else {
                                onSwitchAccount(acct.uid)
                                onDismiss()
                            }
                        },
                        onRemoveClick = if (!isActive) {
                            { accountPendingRemoval = acct }
                        } else null
                    )
                }
            }

            if (addError != null) {
                Text(
                    text = addError.orEmpty(),
                    color = ext.dangerText,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider(color = ext.cardBorder)

            // Add another Google account without logging out of existing accounts
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (canAddMore) ext.accentBlueContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(
                    1.dp,
                    if (canAddMore) ext.accentBlue.copy(alpha = 0.35f) else ext.cardBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = canAddMore && !isAddingAccount) {
                        val activity = context.findActivity()
                        val clientId = try {
                            context.getString(R.string.default_web_client_id)
                        } catch (_: Exception) {
                            ""
                        }
                        if (activity == null || clientId.isBlank()) {
                            addError = "Google giriş yapılandırması bulunamadı."
                            return@clickable
                        }
                        isAddingAccount = true
                        addError = null
                        scope.launch {
                            try {
                                val credentialManager = CredentialManager.create(context)
                                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                                val request = GetCredentialRequest.Builder()
                                    .addCredentialOption(signInOption)
                                    .build()
                                val result = credentialManager.getCredential(activity, request)
                                val credential = result.credential
                                if (credential is CustomCredential &&
                                    credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                ) {
                                    val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                                    when (val added = MultiAccountManager.addAccountWithGoogleIdToken(
                                        context = context,
                                        googleIdToken = idToken,
                                        activateImmediately = true
                                    )) {
                                        is AddAccountResult.Success -> {
                                            Toast.makeText(
                                                context,
                                                if (added.alreadyExisted) {
                                                    "${added.account.shortLabel()} hesabına geçildi."
                                                } else {
                                                    "${added.account.shortLabel()} hesabı eklendi."
                                                },
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            onAccountAdded(added.account)
                                            onDismiss()
                                        }
                                        is AddAccountResult.LimitReached -> {
                                            addError = "En fazla ${added.maxAccounts} hesap ekleyebilirsiniz."
                                        }
                                        is AddAccountResult.Error -> {
                                            addError = added.message
                                        }
                                    }
                                } else {
                                    addError = "Google kimlik doğrulaması geçersiz."
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: GetCredentialCancellationException) {
                                // User dismissed Google picker — no error banner needed.
                            } catch (e: Exception) {
                                addError = sanitizeUserErrorMessage(e, "Hesap eklenemedi. Lütfen tekrar deneyin.")
                            } finally {
                                isAddingAccount = false
                            }
                        }
                    }
                    .testTag("add_account_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (canAddMore) ext.accentBlueSolid else ext.textMuted.copy(alpha = 0.25f),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isAddingAccount) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Hesap ekle",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAddingAccount) "Hesap ekleniyor..." else "Hesap Ekle",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (canAddMore) ext.accentBlue else ext.textMuted
                        )
                        Text(
                            text = if (canAddMore) {
                                "Mevcut hesabınızdan çıkmadan yeni Google hesabı ekleyin"
                            } else {
                                "En fazla $MAX_SAVED_ACCOUNTS hesap eklenebilir"
                            },
                            fontSize = 11.sp,
                            color = ext.textSecondary,
                            lineHeight = 14.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = ext.accentBlue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Ekli tüm hesaplarınız için bildirimler aynı anda açık kalır. Bildirime dokunduğunuzda ilgili hesaba otomatik geçilir.",
                    fontSize = 11.sp,
                    color = ext.textSecondary,
                    lineHeight = 15.sp
                )
            }
        }
    }

    accountPendingRemoval?.let { target ->
        AlertDialog(
            onDismissRequest = { accountPendingRemoval = null },
            title = { Text("Hesabı Cihazdan Kaldır", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${target.displayTitle()} (${target.email.ifBlank { target.shortLabel() }}) hesabından bu cihazda çıkış yapılsın mı? Diğer hesaplarınız açık kalmaya devam eder.",
                    fontSize = 13.sp,
                    color = ext.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        accountPendingRemoval = null
                        onRemoveAccount(target)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.dangerSolid,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Çıkış Yap", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { accountPendingRemoval = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Vazgeç")
                }
            }
        )
    }
}

@Composable
private fun AccountRowItem(
    account: SavedAccount,
    isActive: Boolean,
    unreadCount: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    onRemoveClick: (() -> Unit)?
) {
    val ext = MaterialTheme.blackseaColors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) ext.accentBlueContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) ext.accentBlue else ext.cardBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("account_row_${account.uid}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .then(
                        if (isActive) {
                            Modifier
                                .border(2.dp, ext.accentBlue, CircleShape)
                                .padding(2.dp)
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                UserAvatarImage(
                    photoUrl = account.photoUrl,
                    fallbackInitial = account.displayTitle().take(1).uppercase(),
                    contentDescription = account.displayTitle(),
                    size = if (isActive) 40.dp else 44.dp,
                    initialFontSize = 16.sp
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.displayTitle(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildString {
                    if (account.username.isNotBlank()) {
                        append("@${account.username}")
                        if (account.email.isNotBlank()) append(" • ")
                    }
                    if (account.email.isNotBlank()) append(account.email)
                }.ifBlank { "Google Hesabı" }
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (unreadCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = ext.dangerSolid
                ) {
                    Text(
                        text = if (unreadCount > 99) "99+" else "$unreadCount",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (isActive) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Aktif hesap",
                    tint = ext.accentBlue,
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(24.dp)
                )
            } else if (onRemoveClick != null) {
                IconButton(
                    onClick = onRemoveClick,
                    enabled = enabled,
                    modifier = Modifier.testTag("remove_account_${account.uid}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = "Bu hesaptan çıkış yap",
                        tint = ext.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
