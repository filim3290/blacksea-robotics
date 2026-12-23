package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BlackseaRepository
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.TeamAppealStatus
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.TeamStatus
import com.example.model.TeamType
import com.example.model.UserProfile
import com.example.ui.screens.TeamCreationApplicationCard
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Computes categorized team lists from memberships and known/approved teams.
 */
data class CategorizedTeamsState(
    val membershipByTeamId: Map<String, TeamMembership>,
    val myActiveTeams: List<Pair<TeamInfo, TeamMembership>>,
    val mySuspendedTeams: List<Pair<TeamInfo, TeamMembership>>,
    val allDiscoverableBase: List<TeamInfo>,
    val availableSchools: List<String>
)

fun buildCategorizedTeamsState(
    approvedTeams: List<TeamInfo>,
    myKnownTeams: List<TeamInfo>,
    myMemberships: List<TeamMembership>
): CategorizedTeamsState {
    val membershipByTeamId = myMemberships.associateBy { it.teamId }
    val activeMemberships = myMemberships.filter { it.isActive() }
    val revokedMemberships = myMemberships.filter { it.isRevoked() }

    val teamMap = approvedTeams.associateBy { it.id }.toMutableMap()
    myKnownTeams.forEach { team ->
        val isValidTeam = team.isMainTeam || team.id == PLATFORM_MAIN_TEAM_ID || (!team.isRejected() && !team.isPending())
        if (team.id.isNotBlank() && isValidTeam) {
            teamMap[team.id] = team
        }
    }
    if (!teamMap.containsKey(PLATFORM_MAIN_TEAM_ID)) {
        teamMap[PLATFORM_MAIN_TEAM_ID] = TeamInfo.mainBlackseaTeam()
    }

    val myActiveTeams = activeMemberships.mapNotNull { mem ->
        val team = teamMap[mem.teamId]
            ?: if (mem.teamId == PLATFORM_MAIN_TEAM_ID) TeamInfo.mainBlackseaTeam() else null
        if (team != null) team to mem else null
    }.sortedWith(
        compareByDescending<Pair<TeamInfo, TeamMembership>> {
            it.first.isMainTeam || it.first.id == PLATFORM_MAIN_TEAM_ID
        }.thenBy { it.first.name.lowercase() }
    )

    val mySuspendedTeams = revokedMemberships.mapNotNull { mem ->
        val team = teamMap[mem.teamId]
            ?: if (mem.teamId == PLATFORM_MAIN_TEAM_ID) TeamInfo.mainBlackseaTeam() else null
        if (team != null) team to mem else null
    }.sortedBy { it.first.name.lowercase() }

    val excludedIds = (myActiveTeams.map { it.first.id } + mySuspendedTeams.map { it.first.id }).toSet()
    val allApproved = if (approvedTeams.any { it.id == PLATFORM_MAIN_TEAM_ID || it.isMainTeam }) {
        approvedTeams
    } else {
        listOf(TeamInfo.mainBlackseaTeam()) + approvedTeams
    }
    val allDiscoverableBase = allApproved.filter { !excludedIds.contains(it.id) }
    val availableSchools = allDiscoverableBase
        .map { it.schoolName.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .sorted()

    return CategorizedTeamsState(
        membershipByTeamId = membershipByTeamId,
        myActiveTeams = myActiveTeams,
        mySuspendedTeams = mySuspendedTeams,
        allDiscoverableBase = allDiscoverableBase,
        availableSchools = availableSchools
    )
}

fun filterDiscoverableTeams(
    baseTeams: List<TeamInfo>,
    searchQuery: String,
    selectedSchoolFilter: String
): List<TeamInfo> {
    val query = searchQuery.trim().lowercase()
    return baseTeams
        .filter { team ->
            selectedSchoolFilter == "Tümü" || team.schoolName.trim().equals(selectedSchoolFilter, ignoreCase = true)
        }
        .filter { team ->
            if (query.isBlank()) true
            else {
                team.name.lowercase().contains(query) ||
                    team.shortCode.lowercase().contains(query) ||
                    team.schoolName.lowercase().contains(query) ||
                    team.city.lowercase().contains(query) ||
                    team.competition.lowercase().contains(query) ||
                    team.description.lowercase().contains(query)
            }
        }
        .sortedWith(compareBy<TeamInfo> { it.schoolName.lowercase() }.thenBy { it.name.lowercase() })
}

/**
 * Reusable modal switcher for changing active team, applying to join teams,
 * watching blocked teams, appealing member suspensions, or creating a new team.
 * Contains zero duplicate Profile / Updates / Support / Sign-Out sections.
 */
@Composable
fun TeamSwitcherModal(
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
    onDismiss: () -> Unit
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

    val categorized = remember(approvedTeams, myKnownTeams, myMemberships) {
        buildCategorizedTeamsState(approvedTeams, myKnownTeams, myMemberships)
    }
    val discoverableTeams = remember(categorized.allDiscoverableBase, searchQuery, selectedSchoolFilter) {
        filterDiscoverableTeams(categorized.allDiscoverableBase, searchQuery, selectedSchoolFilter)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            when {
                showCreateTeamOverlay -> showCreateTeamOverlay = false
                else -> onDismiss()
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 580.dp)
                .heightIn(min = 380.dp, max = 720.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("team_switcher_modal"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, ext.cardBorder),
            tonalElevation = 6.dp,
            shadowElevation = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ext.accentBlueContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Takım Değiştir",
                                tint = ext.accentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Takım Seç & Keşfet",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Aktif çalışma alanınızı değiştirin veya yeni takıma katılın",
                            fontSize = 11.sp,
                            color = ext.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_team_switcher_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Kapat",
                            tint = ext.textMuted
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
                    item {
                        Button(
                            onClick = { showCreateTeamOverlay = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("team_switcher_create_team_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ext.accentBlueSolid,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(imageVector = Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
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
                        onEnterTeam = { teamId ->
                            onSelectTeam(teamId)
                            onDismiss()
                        },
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

/**
 * Shared LazyColumn items for active memberships, suspended memberships, pending team applications,
 * and searchable discoverable teams. Used by both [TeamSwitcherModal] and [com.example.ui.screens.HomeScreen].
 */
fun LazyListScope.teamDiscoveryListItems(
    activeTeamId: String?,
    myActiveTeams: List<Pair<TeamInfo, TeamMembership>>,
    mySuspendedTeams: List<Pair<TeamInfo, TeamMembership>>,
    myTeamApplications: List<TeamInfo>,
    discoverableTeams: List<TeamInfo>,
    availableSchools: List<String>,
    membershipByTeamId: Map<String, TeamMembership>,
    watchedTeamIds: Set<String>,
    watchUpdatingTeamIds: Set<String>,
    searchQuery: String,
    selectedSchoolFilter: String,
    onSearchQueryChange: (String) -> Unit,
    onSchoolFilterChange: (String) -> Unit,
    onEnterTeam: (String) -> Unit,
    onAppealClick: (TeamInfo, TeamMembership) -> Unit,
    onApplyClick: (TeamInfo) -> Unit,
    onToggleWatchClick: (TeamInfo) -> Unit
) {
    val totalMyTeamCount = myActiveTeams.size + mySuspendedTeams.size
    if (totalMyTeamCount > 0) {
        item(key = "section_my_teams_header") {
            Text(
                text = "Üyesi Olduğum Takımlar ($totalMyTeamCount)",
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        items(
            items = myActiveTeams,
            key = { (team, _) -> "my_team_${team.id}" }
        ) { (team, membership) ->
            MyActiveTeamCard(
                team = team,
                membership = membership,
                isCurrentlyActive = activeTeamId == team.id,
                onEnterClick = { onEnterTeam(team.id) }
            )
        }
        items(
            items = mySuspendedTeams,
            key = { (team, _) -> "suspended_team_${team.id}" }
        ) { (team, membership) ->
            MySuspendedTeamCard(
                team = team,
                membership = membership,
                onAppealClick = { onAppealClick(team, membership) }
            )
        }
    }

    if (myTeamApplications.isNotEmpty()) {
        item(key = "section_my_apps_header") {
            Text(
                text = "Takım Kurma Başvurularım (${myTeamApplications.size})",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        items(
            items = myTeamApplications,
            key = { "my_app_${it.id}" }
        ) { appTeam ->
            MyTeamApplicationStatusCard(team = appTeam)
        }
    }

    item(key = "section_discover_teams_header") {
        val ext = MaterialTheme.blackseaColors
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Diğer Takımları Keşfet",
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp)
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Takım, okul, şehir veya yarışma ara...", fontSize = 13.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Ara",
                        tint = ext.textMuted
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Temizle",
                                tint = ext.textMuted
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("team_discovery_search_input")
            )

            if (availableSchools.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedSchoolFilter == "Tümü",
                            onClick = { onSchoolFilterChange("Tümü") },
                            label = { Text("Tüm Okullar", fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    items(availableSchools) { school ->
                        FilterChip(
                            selected = selectedSchoolFilter == school,
                            onClick = {
                                onSchoolFilterChange(if (selectedSchoolFilter == school) "Tümü" else school)
                            },
                            leadingIcon = {
                                Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(14.dp))
                            },
                            label = { Text(school, fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }

    if (discoverableTeams.isEmpty()) {
        item(key = "section_discover_empty") {
            val ext = MaterialTheme.blackseaColors
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ext.cardBorder),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) {
                        "Aramanızla eşleşen takım bulunamadı."
                    } else {
                        "Platformdaki diğer takımlara zaten üyesiniz."
                    },
                    fontSize = 13.sp,
                    color = ext.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                )
            }
        }
    } else {
        items(
            items = discoverableTeams,
            key = { "other_team_${it.id}" }
        ) { team ->
            DiscoverableTeamCard(
                team = team,
                membership = membershipByTeamId[team.id],
                isWatching = watchedTeamIds.contains(team.id),
                isWatchUpdating = watchUpdatingTeamIds.contains(team.id),
                onApplyClick = { onApplyClick(team) },
                onToggleWatchClick = { onToggleWatchClick(team) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeamDiscoveryDialogsHost(
    currentUserId: String,
    currentUserProfile: UserProfile?,
    repository: BlackseaRepository,
    membershipByTeamId: Map<String, TeamMembership>,
    joinTargetTeam: TeamInfo?,
    onDismissJoin: () -> Unit,
    appealTargetPair: Pair<TeamInfo, TeamMembership>?,
    onDismissAppeal: () -> Unit,
    showCreateTeamOverlay: Boolean,
    onDismissCreateTeam: () -> Unit,
    onTeamCreatedSuccess: () -> Unit,
    showCreateTeamSuccessDialog: Boolean,
    onDismissCreateTeamSuccess: () -> Unit,
    accountMembership: com.example.membership.AccountMembership? = null,
    currentOwnedTeamsCount: Int = 0
) {
    val context = LocalContext.current
    val ext = MaterialTheme.blackseaColors
    val scope = rememberCoroutineScope()

    joinTargetTeam?.let { targetTeam ->
        val existingMembership = membershipByTeamId[targetTeam.id]
        var selectedSubTeam by remember(targetTeam.id) {
            mutableStateOf(
                existingMembership?.subTeam?.takeIf { it.isNotBlank() } ?: TeamType.SOFTWARE.displayName
            )
        }
        var joinNote by remember(targetTeam.id) { mutableStateOf("") }
        var isSubmitting by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { if (!isSubmitting) onDismissJoin() },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TeamLogoBadge(team = targetTeam, size = 38)
                    Column {
                        Text(text = targetTeam.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(text = "Katılma Başvurusu", fontSize = 12.sp, color = ext.textSecondary)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Katılmak istediğiniz alt ekibi seçin:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TeamType.entries.forEach { teamType ->
                            FilterChip(
                                selected = selectedSubTeam == teamType.displayName,
                                onClick = { if (!isSubmitting) selectedSubTeam = teamType.displayName },
                                label = { Text(teamType.displayName, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ext.accentBlueContainer,
                                    selectedLabelColor = ext.accentBlue
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = joinNote,
                        onValueChange = { if (it.length <= 250) joinNote = it },
                        label = { Text("Başvuru Notu (Opsiyonel)") },
                        placeholder = { Text("Deneyiminizden veya ilginizden kısaca bahsedin...") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val fallbackUser = repository.currentAuthUser
                        val profile = currentUserProfile ?: UserProfile(
                            id = currentUserId,
                            userId = currentUserId,
                            displayName = fallbackUser?.displayName ?: "Öğrenci",
                            email = fallbackUser?.email.orEmpty(),
                            photoUrl = fallbackUser?.photoUrl?.toString().orEmpty()
                        )
                        isSubmitting = true
                        scope.launch {
                            val res = repository.requestJoinTeam(
                                team = targetTeam,
                                profile = profile,
                                subTeam = selectedSubTeam,
                                joinNote = joinNote
                            )
                            isSubmitting = false
                            if (res.isSuccess) {
                                onDismissJoin()
                                Toast.makeText(
                                    context,
                                    "${targetTeam.name} takımına başvurunuz gönderildi.",
                                    Toast.LENGTH_LONG
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    sanitizeUserErrorMessage(
                                        res.exceptionOrNull() ?: IllegalStateException("Başvuru gönderilemedi.")
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !isSubmitting,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_join_team_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Başvuruyu Gönder", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissJoin, enabled = !isSubmitting, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("İptal")
                }
            }
        )
    }

    appealTargetPair?.let { (targetTeam, targetMembership) ->
        var memberAppealText by remember(targetTeam.id) { mutableStateOf("") }
        var isSubmittingMemberAppeal by remember { mutableStateOf(false) }
        val trimmedAppeal = memberAppealText.trim()
        val isAppealValid = trimmedAppeal.length >= 10

        AlertDialog(
            onDismissRequest = { if (!isSubmittingMemberAppeal) onDismissAppeal() },
            icon = {
                Icon(
                    imageVector = Icons.Default.Gavel,
                    contentDescription = "İtiraz",
                    tint = ext.accentBlue,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = "${targetTeam.name} • Askıya Alma İtirazı",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (targetMembership.suspensionReason.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ext.dangerContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Gerekçe: ${targetMembership.suspensionReason}",
                                fontSize = 12.sp,
                                color = ext.dangerText,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Text(
                        text = "Yeniden üyelik başvurusu yapmanıza gerek yoktur. Askıya alma kararına itirazınızı takım yetkililerine doğrudan iletebilirsiniz.",
                        fontSize = 12.sp,
                        color = ext.textSecondary,
                        lineHeight = 18.sp
                    )
                    OutlinedTextField(
                        value = memberAppealText,
                        onValueChange = { if (it.length <= 1000) memberAppealText = it },
                        label = { Text("İtiraz Açıklamanız (En az 10 karakter)") },
                        placeholder = { Text("Durumla ilgili açıklamanızı yazın...") },
                        minLines = 3,
                        maxLines = 6,
                        isError = memberAppealText.isNotBlank() && !isAppealValid,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("member_appeal_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isSubmittingMemberAppeal = true
                        val fallbackUser = repository.currentAuthUser
                        val displayName = currentUserProfile?.getFullName()?.ifBlank { null }
                            ?: fallbackUser?.displayName
                            ?: targetMembership.userName.ifBlank { "Takım Üyesi" }
                        scope.launch {
                            try {
                                val res = repository.submitMembershipAppeal(
                                    team = targetTeam,
                                    memberName = displayName,
                                    appealText = trimmedAppeal
                                )
                                if (res.isSuccess) {
                                    onDismissAppeal()
                                    Toast.makeText(
                                        context,
                                        "İtirazınız ${targetTeam.name} yetkililerine gönderildi.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        sanitizeUserErrorMessage(res.exceptionOrNull(), "İtiraz gönderilemedi."),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } finally {
                                isSubmittingMemberAppeal = false
                            }
                        }
                    },
                    enabled = isAppealValid && !isSubmittingMemberAppeal,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_member_appeal_button")
                ) {
                    if (isSubmittingMemberAppeal) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("İtirazı Gönder", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissAppeal,
                    enabled = !isSubmittingMemberAppeal,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Vazgeç")
                }
            }
        )
    }

    if (showCreateTeamOverlay) {
        val firebaseUser = repository.currentAuthUser
        Dialog(
            onDismissRequest = onDismissCreateTeam,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(colors = ext.authGradientColors))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(16.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TeamCreationApplicationCard(
                        repository = repository,
                        connectedEmail = currentUserProfile?.email?.ifBlank { null }
                            ?: firebaseUser?.email.orEmpty(),
                        defaultManagerName = currentUserProfile?.getFullName()?.ifBlank { null }
                            ?: firebaseUser?.displayName.orEmpty(),
                        founderPhotoUrl = currentUserProfile?.photoUrl?.ifBlank { null }
                            ?: firebaseUser?.photoUrl?.toString().orEmpty(),
                        accountMembership = accountMembership,
                        currentOwnedTeamsCount = currentOwnedTeamsCount,
                        onBackClick = onDismissCreateTeam,
                        onSubmitted = onTeamCreatedSuccess
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }

    if (showCreateTeamSuccessDialog) {
        AlertDialog(
            onDismissRequest = onDismissCreateTeamSuccess,
            icon = {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Ekip Oluşturuldu",
                    tint = ext.emeraldText,
                    modifier = Modifier.size(34.dp)
                )
            },
            title = { Text("Ekibiniz Hazır!", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Ekibiniz hemen oluşturuldu ve aktif hale getirildi. Topluluk > Kullanıcılar sekmesinden üyelere davet gönderebilir ve çalışma alanınızı kullanmaya başlayabilirsiniz.",
                    fontSize = 13.sp,
                    color = ext.textSecondary,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = onDismissCreateTeamSuccess,
                    colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Harika", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyActiveTeamCard(
    team: TeamInfo,
    membership: TeamMembership,
    isCurrentlyActive: Boolean = false,
    onEnterClick: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val accent = parseTeamColor(team.accentColorHex, ext.accentBlue)
    val isBlocked = team.isWorkspaceBlocked()
    val canAppealBlocked = membership.isManagerInTeam()
    val blockColor = if (team.isSuspended()) ext.dangerText else ext.amberText

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEnterClick() }
            .testTag("my_team_card_${team.id}"),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isCurrentlyActive) 2.dp else 1.2.dp,
            color = when {
                isCurrentlyActive -> accent
                isBlocked -> blockColor.copy(alpha = 0.55f)
                else -> accent.copy(alpha = 0.45f)
            }
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TeamLogoBadge(team = team, size = 50)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = team.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (team.shortCode.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(6.dp), color = accent.copy(alpha = 0.16f)) {
                                Text(
                                    text = team.shortCode,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (isCurrentlyActive) {
                            Surface(shape = RoundedCornerShape(6.dp), color = ext.emeraldSolid.copy(alpha = 0.16f)) {
                                Text(
                                    text = "Aktif",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.emeraldText,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    val loc = listOf(team.schoolName, team.city).filter { it.isNotBlank() }.joinToString(" • ")
                    if (loc.isNotBlank()) {
                        Text(
                            text = loc,
                            fontSize = 12.sp,
                            color = ext.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (team.competition.isNotBlank()) {
                        Text(
                            text = team.competition,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TeamBadge(teamName = membership.subTeam.ifBlank { TeamType.GENERAL.displayName })
                if (!team.isMainTeam) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            text = com.example.model.TeamCategory.displayName(team.teamCategory),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ext.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (team.isInGracePeriod()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = ext.amberText.copy(alpha = 0.16f)) {
                        Text(
                            text = "Ek Süre: ${team.remainingGraceDays()} gün",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ext.amberText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (isBlocked) {
                    Surface(shape = RoundedCornerShape(8.dp), color = blockColor.copy(alpha = 0.14f)) {
                        Text(
                            text = TeamStatus.displayName(team.status),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = blockColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                if (membership.isManagerInTeam()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = ext.adminRedSolid.copy(alpha = 0.14f)) {
                        Text(
                            text = "Yetkili Öğretmen / Kaptan",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ext.adminRedText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (membership.role.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            text = membership.role,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = ext.textSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (isBlocked && team.moderationReason.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = blockColor.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Durum Notu: ${team.moderationReason}",
                        fontSize = 12.sp,
                        color = blockColor,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                onClick = onEnterClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isBlocked) blockColor else accent,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = when {
                        isBlocked && canAppealBlocked -> "Durumu Görüntüle / İtiraz Et"
                        isBlocked -> "Çalışma Alanı Kapalı (Durumu Gör)"
                        isCurrentlyActive -> "Bu Takımdasınız (Aç)"
                        else -> "Bu Takıma Geç"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = if (isBlocked) Icons.Default.PauseCircle else Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun MySuspendedTeamCard(
    team: TeamInfo,
    membership: TeamMembership,
    onAppealClick: () -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val isPendingAppeal = membership.hasPendingAppeal()
    val isRejectedAppeal = membership.appealStatus.equals(TeamAppealStatus.REJECTED, ignoreCase = true)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("my_suspended_team_card_${team.id}"),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, ext.dangerText.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TeamLogoBadge(team = team, size = 48)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = team.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = membership.subTeam.ifBlank { TeamType.GENERAL.displayName },
                        fontSize = 12.sp,
                        color = ext.textSecondary
                    )
                }
                Surface(shape = RoundedCornerShape(8.dp), color = ext.dangerContainer) {
                    Text(
                        text = "Üyelik Askıda",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ext.dangerText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ext.dangerContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Askıya Alma Gerekçesi",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ext.dangerText
                    )
                    Text(
                        text = membership.suspensionReason.ifBlank { "Takım yetkilisi tarafından erişiminiz geçici olarak askıya alındı." },
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 18.sp
                    )
                }
            }

            if (membership.appealText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isPendingAppeal) ext.accentBlueContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (isPendingAppeal) ext.accentBlue.copy(alpha = 0.35f) else ext.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = when {
                                isPendingAppeal -> "İtirazınız İnceleniyor"
                                isRejectedAppeal -> "Önceki İtiraz Reddedildi"
                                else -> "Gönderilen İtiraz"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isPendingAppeal) ext.accentBlue else if (isRejectedAppeal) ext.dangerText else ext.textMuted
                        )
                        Text(
                            text = membership.appealText,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Button(
                onClick = onAppealClick,
                enabled = !isPendingAppeal,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("member_appeal_button_${team.id}"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ext.accentBlueSolid,
                    contentColor = Color.White
                )
            ) {
                Icon(imageVector = Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        isPendingAppeal -> "İtiraz İnceleniyor"
                        isRejectedAppeal -> "Yeniden İtiraz Et"
                        else -> "İtiraz Et"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@Composable
fun DiscoverableTeamCard(
    team: TeamInfo,
    membership: TeamMembership?,
    isWatching: Boolean = false,
    isWatchUpdating: Boolean = false,
    onApplyClick: () -> Unit,
    onToggleWatchClick: () -> Unit = {}
) {
    val ext = MaterialTheme.blackseaColors
    val accent = parseTeamColor(team.accentColorHex, ext.accentBlue)
    val isPending = membership?.isPending() == true
    val isRejected = membership?.isRejected() == true
    val isBlocked = team.isWorkspaceBlocked()
    val blockColor = if (team.isSuspended()) ext.dangerText else ext.amberText

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("other_team_card_${team.id}"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isBlocked) 1.2.dp else 1.dp,
            color = if (isBlocked) blockColor.copy(alpha = 0.45f) else ext.cardBorder
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TeamLogoBadge(team = team, size = 48)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = team.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (team.shortCode.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(6.dp), color = accent.copy(alpha = 0.14f)) {
                                Text(
                                    text = team.shortCode,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (isBlocked) {
                            Surface(shape = RoundedCornerShape(6.dp), color = blockColor.copy(alpha = 0.14f)) {
                                Text(
                                    text = TeamStatus.displayName(team.status),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = blockColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (team.schoolName.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Icon(imageVector = Icons.Default.School, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(13.dp))
                                Text(
                                    text = team.schoolName,
                                    fontSize = 11.sp,
                                    color = ext.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (team.city.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(imageVector = Icons.Default.LocationOn, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(13.dp))
                                Text(
                                    text = team.city,
                                    fontSize = 11.sp,
                                    color = ext.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (team.competition.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(imageVector = Icons.Default.EmojiEvents, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                            Text(
                                text = team.competition,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (team.description.isNotBlank()) {
                Text(
                    text = team.description,
                    fontSize = 12.5.sp,
                    color = ext.textSecondary,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isBlocked) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = blockColor.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, blockColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blocked_team_notice_${team.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = blockColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Çalışma Alanı Kullanılamıyor",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = blockColor
                            )
                        }
                        Text(
                            text = "Şu anda bu çalışma alanı kullanılamıyor. Açıldığında haber almak istiyorsanız Haber Et tuşuna basınız.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 17.sp
                        )
                        if (team.moderationReason.isNotBlank()) {
                            Text(
                                text = "Durum Notu: ${team.moderationReason}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = blockColor,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${team.memberCount.coerceAtLeast(0L)} Üye",
                    fontSize = 11.sp,
                    color = ext.textMuted,
                    fontWeight = FontWeight.Medium
                )

                when {
                    isBlocked -> {
                        if (isWatching) {
                            OutlinedButton(
                                onClick = onToggleWatchClick,
                                enabled = !isWatchUpdating,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.2.dp, ext.emeraldSolid),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.emeraldText),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("watch_team_button_${team.id}")
                            ) {
                                if (isWatchUpdating) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = ext.emeraldText, strokeWidth = 2.dp)
                                } else {
                                    Icon(imageVector = Icons.Default.NotificationsOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Haber Alınacak (İptal)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            Button(
                                onClick = onToggleWatchClick,
                                enabled = !isWatchUpdating,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("watch_team_button_${team.id}")
                            ) {
                                if (isWatchUpdating) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Icon(imageVector = Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Haber Et", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    isPending -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ext.amberText.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ext.amberText.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HourglassTop,
                                    contentDescription = null,
                                    tint = ext.amberText,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Onay Bekliyor",
                                    color = ext.amberText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    else -> {
                        OutlinedButton(
                            onClick = onApplyClick,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, accent),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("apply_team_button_${team.id}")
                        ) {
                            Text(
                                text = if (isRejected) "Yeniden Başvur" else "Katılma Başvurusu Yap",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MyTeamApplicationStatusCard(team: TeamInfo) {
    val ext = MaterialTheme.blackseaColors
    val (statusBg, statusFg) = when {
        team.isApproved() -> ext.emeraldSolid.copy(alpha = 0.14f) to ext.emeraldText
        team.isSuspended() || team.isRejected() -> ext.dangerSolid.copy(alpha = 0.14f) to ext.dangerText
        else -> ext.amberText.copy(alpha = 0.14f) to ext.amberText
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ext.cardBorder),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    TeamLogoBadge(team = team, size = 36)
                    Column {
                        Text(
                            text = team.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${team.schoolName} • ${team.city}",
                            fontSize = 11.sp,
                            color = ext.textSecondary
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                    Text(
                        text = TeamStatus.displayName(team.status),
                        color = statusFg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            if (team.isRejected() && team.rejectionReason.isNotBlank()) {
                Text(
                    text = "Red Nedeni: ${team.rejectionReason}",
                    fontSize = 12.sp,
                    color = ext.dangerText
                )
            }
        }
    }
}
