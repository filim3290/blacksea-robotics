package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BlackseaRepository
import com.example.model.TeamInfo
import com.example.model.UserProfile
import com.example.ui.theme.blackseaColors

/**
 * Combined "Materyaller" screen merging team Files ("Dosyalar") and Ideas ("Fikirler")
 * into a single destination without removing any existing feature from either screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaterialsScreen(
    repository: BlackseaRepository,
    currentUserProfile: UserProfile?,
    activeTeam: TeamInfo,
    initialSectionKey: String = "files",
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    val initialIndex = if (initialSectionKey.equals("ideas", ignoreCase = true)) 1 else 0
    var selectedTabIndex by rememberSaveable(activeTeam.id) { mutableIntStateOf(initialIndex) }

    LaunchedEffect(initialSectionKey) {
        selectedTabIndex = if (initialSectionKey.equals("ideas", ignoreCase = true)) 1 else 0
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("materials_screen")
    ) {
        PrimaryTabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = ext.accentBlue,
            divider = { HorizontalDivider(color = ext.cardBorder) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Tab(
                selected = selectedTabIndex == 0,
                onClick = { selectedTabIndex = 0 },
                selectedContentColor = ext.accentBlue,
                unselectedContentColor = ext.textMuted,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("materials_tab_files"),
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Dosyalar",
                            fontSize = 13.sp,
                            fontWeight = if (selectedTabIndex == 0) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            )
            Tab(
                selected = selectedTabIndex == 1,
                onClick = { selectedTabIndex = 1 },
                selectedContentColor = ext.accentBlue,
                unselectedContentColor = ext.textMuted,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("materials_tab_ideas"),
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lightbulb,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Fikirler",
                            fontSize = 13.sp,
                            fontWeight = if (selectedTabIndex == 1) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTabIndex) {
                0 -> FilesScreen(
                    repository = repository,
                    currentUserProfile = currentUserProfile,
                    activeTeam = activeTeam
                )
                else -> IdeasScreen(
                    repository = repository,
                    currentUserProfile = currentUserProfile,
                    activeTeam = activeTeam
                )
            }
        }
    }
}
