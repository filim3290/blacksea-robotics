package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BlackseaRepository
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.UserProfile
import com.example.ui.components.TeamDiscoveryDialogsHost
import com.example.ui.components.buildCategorizedTeamsState
import com.example.ui.components.filterDiscoverableTeams
import com.example.ui.components.teamDiscoveryListItems
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.launch

/**
 * Full-screen Teams tab for switching active teams, discovering/joining other teams,
 * watching blocked teams, appealing suspensions, and creating a new team.
 */
@Composable
fun TeamsScreen(
    currentUserId: String,
    currentUserProfile: UserProfile?,
    activeTeamId: String?,
    approvedTeams: List<TeamInfo>,
    myKnownTeams: List<TeamInfo>,
    myMemberships: List<TeamMembership>,
    myTeamApplications: List<TeamInfo>,
    watchedTeamIds: Set<String>,
    repository: BlackseaRepository,
    onSelectTeam: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedSchoolFilter by rememberSaveable { mutableStateOf("Tümü") }
    var joinTargetTeam by remember { mutableStateOf<TeamInfo?>(null) }
    var appealTargetPair by remember { mutableStateOf<Pair<TeamInfo, TeamMembership>?>(null) }
    var showCreateTeamOverlay by rememberSaveable { mutableStateOf(false) }
    var showCreateTeamSuccessDialog by rememberSaveable { mutableStateOf(false) }
    var watchUpdatingTeamIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    BackHandler(enabled = showCreateTeamOverlay) {
        showCreateTeamOverlay = false
    }

    val categorized = remember(approvedTeams, myKnownTeams, myMemberships) {
        buildCategorizedTeamsState(approvedTeams, myKnownTeams, myMemberships)
    }
    val discoverableTeams = remember(categorized.allDiscoverableBase, searchQuery, selectedSchoolFilter) {
        filterDiscoverableTeams(categorized.allDiscoverableBase, searchQuery, selectedSchoolFilter)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("teams_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = ext.accentBlueContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = "Takımlar",
                        tint = ext.accentBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Takımlar",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Aktif takımını seç, yeni takımlar keşfet veya kendi ekibini kur",
                    fontSize = 12.sp,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        HorizontalDivider(color = ext.cardBorder)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "create_team_cta") {
                Button(
                    onClick = { showCreateTeamOverlay = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("teams_create_team_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ext.accentBlueSolid,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.AddCircleOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Kendi Ekibini Oluştur", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            teamDiscoveryListItems(
                activeTeamId = activeTeamId,
                myActiveTeams = categorized.myActiveTeams,
                mySuspendedTeams = categorized.mySuspendedTeams,
                myTeamApplications = myTeamApplications,
                discoverableTeams = discoverableTeams,
                availableSchools = categorized.availableSchools,
                membershipByTeamId = categorized.membershipByTeamId,
                watchedTeamIds = watchedTeamIds,
                watchUpdatingTeamIds = watchUpdatingTeamIds,
                searchQuery = searchQuery,
                selectedSchoolFilter = selectedSchoolFilter,
                onSearchQueryChange = { searchQuery = it },
                onSchoolFilterChange = { selectedSchoolFilter = it },
                onEnterTeam = { teamId -> onSelectTeam(teamId) },
                onAppealClick = { team, mem -> appealTargetPair = team to mem },
                onApplyClick = { team -> joinTargetTeam = team },
                onToggleWatchClick = { team ->
                    if (!watchUpdatingTeamIds.contains(team.id)) {
                        val nextWatch = !watchedTeamIds.contains(team.id)
                        watchUpdatingTeamIds = watchUpdatingTeamIds + team.id
                        scope.launch {
                            val res = repository.setTeamReopenWatch(team, nextWatch)
                            watchUpdatingTeamIds = watchUpdatingTeamIds - team.id
                            if (res.isSuccess) {
                                Toast.makeText(
                                    context,
                                    if (nextWatch) {
                                        "${team.name} çalışma alanı açıldığında size bildirim gönderilecek."
                                    } else {
                                        "${team.name} için açılış bildirimi takibi iptal edildi."
                                    },
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    sanitizeUserErrorMessage(res.exceptionOrNull(), "İşlem tamamlanamadı."),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }
            )
        }
    }

    TeamDiscoveryDialogsHost(
        currentUserId = currentUserId,
        currentUserProfile = currentUserProfile,
        repository = repository,
        membershipByTeamId = categorized.membershipByTeamId,
        joinTargetTeam = joinTargetTeam,
        onDismissJoin = { joinTargetTeam = null },
        appealTargetPair = appealTargetPair,
        onDismissAppeal = { appealTargetPair = null },
        showCreateTeamOverlay = showCreateTeamOverlay,
        onDismissCreateTeam = { showCreateTeamOverlay = false },
        onTeamCreatedSuccess = {
            showCreateTeamOverlay = false
            showCreateTeamSuccessDialog = true
        },
        showCreateTeamSuccessDialog = showCreateTeamSuccessDialog,
        onDismissCreateTeamSuccess = { showCreateTeamSuccessDialog = false }
    )
}
