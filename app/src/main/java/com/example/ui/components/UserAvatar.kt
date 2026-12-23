package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.blackseaColors

enum class AvatarGender(val label: String) {
    GIRL("Kız"),
    BOY("Erkek")
}

data class AvatarPreset(
    val key: String,
    val label: String,
    val gender: AvatarGender,
    @param:DrawableRes val drawableRes: Int,
    val cropScale: Float = 1f
)

object PresetAvatars {
    const val KEY_PREFIX = "preset:"
    const val DEVELOPER_KEY = "preset:developer"

    val DEVELOPER: AvatarPreset = AvatarPreset(
        key = DEVELOPER_KEY,
        label = "Geliştirici",
        gender = AvatarGender.BOY,
        drawableRes = R.drawable.img_avatar_developer_badge_1798033444494,
        cropScale = 1.0f
    )

    val ALL: List<AvatarPreset> = listOf(
        AvatarPreset("preset:girl_1", "Mira", AvatarGender.GIRL, R.drawable.img_avatar_girl_1, cropScale = 1.22f),
        AvatarPreset("preset:girl_2", "Elif", AvatarGender.GIRL, R.drawable.img_avatar_girl_2, cropScale = 1.22f),
        AvatarPreset("preset:girl_3", "Zeynep", AvatarGender.GIRL, R.drawable.img_avatar_girl_3, cropScale = 1.26f),
        AvatarPreset("preset:girl_4", "Defne", AvatarGender.GIRL, R.drawable.img_avatar_girl_4, cropScale = 1.22f),
        AvatarPreset("preset:girl_5", "Selin", AvatarGender.GIRL, R.drawable.img_avatar_girl_5, cropScale = 1.22f),
        AvatarPreset("preset:boy_1", "Kerem", AvatarGender.BOY, R.drawable.img_avatar_boy_1, cropScale = 1.0f),
        AvatarPreset("preset:boy_2", "Arda", AvatarGender.BOY, R.drawable.img_avatar_boy_2, cropScale = 1.0f),
        AvatarPreset("preset:boy_3", "Mert", AvatarGender.BOY, R.drawable.img_avatar_boy_3, cropScale = 1.0f),
        AvatarPreset("preset:boy_4", "Emre", AvatarGender.BOY, R.drawable.img_avatar_boy_4, cropScale = 1.0f),
        AvatarPreset("preset:boy_5", "Deniz", AvatarGender.BOY, R.drawable.img_avatar_boy_5, cropScale = 1.0f)
    )

    val GIRLS: List<AvatarPreset> = ALL.filter { it.gender == AvatarGender.GIRL }
    val BOYS: List<AvatarPreset> = ALL.filter { it.gender == AvatarGender.BOY }

    fun resolve(photoUrl: String?): AvatarPreset? {
        val clean = photoUrl?.trim().orEmpty()
        if (!clean.startsWith(KEY_PREFIX)) return null
        if (clean == DEVELOPER_KEY) return DEVELOPER
        return ALL.firstOrNull { it.key == clean }
    }
}

/**
 * Renders a circular user avatar from:
 * 1) Bundled preset avatar key ("preset:girl_1".."preset:boy_5"),
 * 2) HTTPS image URL via Coil, or
 * 3) Initial fallback inside an accent circle.
 */
@Composable
fun UserAvatarImage(
    photoUrl: String?,
    fallbackInitial: String,
    contentDescription: String,
    size: Dp,
    initialFontSize: TextUnit = 16.sp,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    val preset = remember(photoUrl) { PresetAvatars.resolve(photoUrl) }
    val remoteUrl = remember(photoUrl, preset) {
        if (preset == null) {
            photoUrl?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(ext.accentBlueContainer),
        contentAlignment = Alignment.Center
    ) {
        when {
            preset != null -> {
                Image(
                    painter = painterResource(id = preset.drawableRes),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = preset.cropScale
                            scaleY = preset.cropScale
                        }
                )
            }
            remoteUrl != null -> {
                AsyncImage(
                    model = remoteUrl,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Text(
                    text = fallbackInitial.take(1).uppercase().ifBlank { "U" },
                    fontSize = initialFontSize,
                    fontWeight = FontWeight.Bold,
                    color = ext.accentBlue
                )
            }
        }
    }
}

@Composable
fun AvatarPickerDialog(
    currentPhotoUrl: String?,
    isSaving: Boolean,
    isDeveloperAccount: Boolean = false,
    onPickFromGallery: (() -> Unit)? = null,
    onSelectAndSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val initialPreset = remember(currentPhotoUrl) { PresetAvatars.resolve(currentPhotoUrl) }
    var selectedTab by remember {
        mutableIntStateOf(if (initialPreset?.gender == AvatarGender.BOY && initialPreset.key != PresetAvatars.DEVELOPER_KEY) 1 else 0)
    }
    var selectedKey by remember(currentPhotoUrl) {
        mutableStateOf(initialPreset?.key.orEmpty())
    }
    val displayedAvatars = if (selectedTab == 0) PresetAvatars.GIRLS else PresetAvatars.BOYS

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = "Profil Resmi Seç",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("avatar_picker_dialog"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isDeveloperAccount) {
                        "Geliştirici rozetini seç, galerinden özel bir görsel yükle veya hazır avatarlardan birini kullan."
                    } else {
                        "Toplulukta ve profilinde görünecek hazır avatarlardan birini seç."
                    },
                    fontSize = 12.5.sp,
                    color = ext.textSecondary
                )

                if (isDeveloperAccount) {
                    val isDevSelected = selectedKey == PresetAvatars.DEVELOPER_KEY
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isDevSelected) ext.accentBlueContainer.copy(alpha = 0.6f) else Color.Transparent,
                            border = BorderStroke(
                                width = if (isDevSelected) 2.dp else 1.dp,
                                color = if (isDevSelected) ext.accentBlue else ext.cardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = !isSaving) {
                                    selectedKey = PresetAvatars.DEVELOPER_KEY
                                }
                                .testTag("avatar_option_developer")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UserAvatarImage(
                                    photoUrl = PresetAvatars.DEVELOPER_KEY,
                                    fallbackInitial = "G",
                                    contentDescription = "Geliştirici avatarı",
                                    size = 38.dp
                                )
                                Text(
                                    text = "Geliştirici",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDevSelected) ext.accentBlue else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (onPickFromGallery != null) {
                            OutlinedButton(
                                onClick = onPickFromGallery,
                                enabled = !isSaving,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ext.accentBlue),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .testTag("avatar_gallery_pick_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = "Galeriden seç",
                                    tint = ext.accentBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = "Galeriden",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.accentBlue,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = ext.accentBlue
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("avatar_tab_girls"),
                        text = {
                            Text(
                                text = "Kız (5)",
                                fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("avatar_tab_boys"),
                        text = {
                            Text(
                                text = "Erkek (5)",
                                fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }

                // 2 compact rows (3 + 2) so all 5 avatars are clearly visible without cramped scrolling.
                val rows = displayedAvatars.chunked(3)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                        ) {
                            rowItems.forEach { avatar ->
                                val isSelected = selectedKey == avatar.key
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) ext.accentBlueContainer.copy(alpha = 0.55f) else Color.Transparent,
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) ext.accentBlue else ext.cardBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = !isSaving) { selectedKey = avatar.key }
                                        .testTag("avatar_option_${avatar.key}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .aspectRatio(1f),
                                            contentAlignment = Alignment.BottomEnd
                                        ) {
                                            UserAvatarImage(
                                                photoUrl = avatar.key,
                                                fallbackInitial = avatar.label.take(1),
                                                contentDescription = avatar.label,
                                                size = 64.dp,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .border(
                                                        width = if (isSelected) 2.dp else 0.dp,
                                                        color = if (isSelected) ext.accentBlue else Color.Transparent,
                                                        shape = CircleShape
                                                    )
                                            )
                                            if (isSelected) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(ext.accentBlueSolid),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Seçili",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = avatar.label,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) ext.accentBlue else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (rowItems.size < 3) {
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelectAndSave(selectedKey) },
                enabled = !isSaving && selectedKey.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.accentBlueSolid,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("avatar_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Kaydet", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!currentPhotoUrl.isNullOrBlank()) {
                    TextButton(
                        onClick = { onSelectAndSave("") },
                        enabled = !isSaving,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("avatar_clear_button")
                    ) {
                        Text("Kaldır", color = ext.dangerText)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("İptal")
                }
            }
        }
    )
}
