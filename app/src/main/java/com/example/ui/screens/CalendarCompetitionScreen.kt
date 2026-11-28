package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.WorkspaceRepository
import com.example.model.CalendarEventType
import com.example.model.CompetitionParticipationStatus
import com.example.model.CompetitionPrepStage
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.RobotProject
import com.example.model.TeamCalendarEvent
import com.example.model.TeamCompetition
import com.example.model.TeamInfo
import com.example.model.TeamTask
import com.example.model.TeamType
import com.example.model.UserProfile
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarCompetitionScreen(
    workspaceRepo: WorkspaceRepository,
    activeTeam: TeamInfo,
    currentUserProfile: UserProfile?,
    events: List<TeamCalendarEvent>,
    competitions: List<TeamCompetition>,
    projects: List<RobotProject>,
    tasks: List<TeamTask>,
    isManager: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    val teamId = activeTeam.id.ifBlank { PLATFORM_MAIN_TEAM_ID }
    val currentUid = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()
    val actorName = currentUserProfile?.getFullName()?.ifBlank { "Takım Üyesi" } ?: "Takım Üyesi"

    var selectedSubTab by remember { mutableIntStateOf(0) } // 0 = Takvim, 1 = Yarışmalar
    var eventRangeFilter by remember { mutableStateOf("upcoming") } // upcoming, all, past
    var eventTypeFilter by remember { mutableStateOf("all") }

    var showEventForm by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<TeamCalendarEvent?>(null) }
    var showCompetitionForm by remember { mutableStateOf(false) }
    var editingCompetition by remember { mutableStateOf<TeamCompetition?>(null) }

    val dateTimeFmt = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.forLanguageTag("tr-TR")) }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("tr-TR")) }
    val nowMs = remember(events.size, competitions.size) { System.currentTimeMillis() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("calendar_competition_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column {
                    TabRow(selectedTabIndex = selectedSubTab) {
                        Tab(
                            selected = selectedSubTab == 0,
                            onClick = { selectedSubTab = 0 },
                            text = { Text("Etkinlik Takvimi (${events.size})", fontSize = 12.sp) },
                            icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                        Tab(
                            selected = selectedSubTab == 1,
                            onClick = { selectedSubTab = 1 },
                            text = { Text("Yarışmalar (${competitions.size})", fontSize = 12.sp) },
                            icon = { Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                    }

                    if (selectedSubTab == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(selected = eventRangeFilter == "upcoming", onClick = { eventRangeFilter = "upcoming" }, label = { Text("Yaklaşan", fontSize = 11.sp) })
                            FilterChip(selected = eventRangeFilter == "all", onClick = { eventRangeFilter = "all" }, label = { Text("Tümü", fontSize = 11.sp) })
                            FilterChip(selected = eventRangeFilter == "past", onClick = { eventRangeFilter = "past" }, label = { Text("Geçmiş", fontSize = 11.sp) })
                            CalendarEventType.ALL.forEach { t ->
                                FilterChip(
                                    selected = eventTypeFilter == t,
                                    onClick = { eventTypeFilter = if (eventTypeFilter == t) "all" else t },
                                    label = { Text(CalendarEventType.displayName(t), fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }

            if (selectedSubTab == 0) {
                val filteredEvents = remember(events, eventRangeFilter, eventTypeFilter, nowMs) {
                    events.filter { ev ->
                        val matchesRange = when (eventRangeFilter) {
                            "upcoming" -> ev.isUpcoming(nowMs)
                            "past" -> !ev.isUpcoming(nowMs)
                            else -> true
                        }
                        val matchesType = eventTypeFilter == "all" || CalendarEventType.normalize(ev.eventType) == eventTypeFilter
                        matchesRange && matchesType
                    }
                }

                if (filteredEvents.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("Seçili filtrede etkinlik yok. Sağ alttan yeni toplantı, atölye günü veya robot testi ekleyin.", fontSize = 13.sp, color = ext.textSecondary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(items = filteredEvents, key = { it.id }) { ev ->
                            val canModify = isManager || (currentUid.isNotBlank() && ev.createdById == currentUid)
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ext.cardBorder),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(shape = RoundedCornerShape(8.dp), color = ext.accentBlueContainer) {
                                            Text(
                                                text = CalendarEventType.displayName(ev.eventType),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ext.accentBlue,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (canModify) {
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        editingEvent = ev
                                                        showEventForm = true
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Düzenle", tint = ext.accentBlue, modifier = Modifier.size(17.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            workspaceRepo.deleteCalendarEvent(teamId, ev.id)
                                                            Toast.makeText(context, "Etkinlik silindi.", Toast.LENGTH_SHORT).show()
                                                        }
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Sil", tint = ext.dangerText, modifier = Modifier.size(17.dp))
                                                }
                                            }
                                        }
                                    }

                                    Text(ev.title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    if (ev.description.isNotBlank()) {
                                        Text(ev.description, fontSize = 12.sp, color = ext.textSecondary)
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (ev.dateTimeMs > 0L) {
                                            Text(dateTimeFmt.format(Date(ev.dateTimeMs)), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ext.emeraldText)
                                        }
                                        if (ev.location.isNotBlank()) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Default.LocationOn, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(13.dp))
                                                Text(ev.location, fontSize = 11.sp, color = ext.textMuted)
                                            }
                                        }
                                        if (ev.projectName.isNotBlank()) {
                                            Text("Proje: ${ev.projectName}", fontSize = 11.sp, color = ext.accentBlue)
                                        }
                                        if (ev.reminderEnabled) {
                                            Icon(Icons.Default.NotificationsActive, contentDescription = "Hatırlatma Açık", tint = ext.amberText, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (competitions.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("Henüz yarışma kaydı yok. Takımınızın FRC / TEKNOFEST yarışma tarihlerini ekleyin.", fontSize = 13.sp, color = ext.textSecondary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(items = competitions, key = { it.id }) { comp ->
                            val daysLeft = comp.daysUntilCompetition(nowMs)
                            val canModify = isManager || (currentUid.isNotBlank() && comp.createdById == currentUid)
                            val linkedTasksCount = if (comp.linkedProjectId.isNotBlank()) {
                                tasks.count { it.projectId == comp.linkedProjectId }
                            } else 0
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, ext.cardBorder),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(shape = RoundedCornerShape(8.dp), color = ext.amberText.copy(alpha = 0.16f)) {
                                                Text(
                                                    text = comp.category,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ext.amberText,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                            if (daysLeft != null) {
                                                val countdownLabel = when {
                                                    daysLeft == 0L -> "Bugün!"
                                                    daysLeft > 0L -> "$daysLeft gün kaldı"
                                                    else -> "${-daysLeft} gün geçti"
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (daysLeft in 0L..7L) ext.dangerContainer else ext.accentBlueContainer
                                                ) {
                                                    Text(
                                                        text = countdownLabel,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (daysLeft in 0L..7L) ext.dangerText else ext.accentBlue,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                        if (canModify) {
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        editingCompetition = comp
                                                        showCompetitionForm = true
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Düzenle", tint = ext.accentBlue, modifier = Modifier.size(17.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            workspaceRepo.deleteCompetition(teamId, comp.id)
                                                            Toast.makeText(context, "Yarışma silindi.", Toast.LENGTH_SHORT).show()
                                                        }
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Sil", tint = ext.dangerText, modifier = Modifier.size(17.dp))
                                                }
                                            }
                                        }
                                    }

                                    Text(comp.name, fontSize = 16.sp, fontWeight = FontWeight.Black)
                                    if (comp.organizer.isNotBlank()) {
                                        Text("Düzenleyen: ${comp.organizer}", fontSize = 12.sp, color = ext.textSecondary)
                                    }
                                    if (comp.description.isNotBlank()) {
                                        Text(comp.description, fontSize = 12.sp, color = ext.textSecondary)
                                    }

                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Surface(shape = RoundedCornerShape(6.dp), color = ext.emeraldSolid.copy(alpha = 0.14f)) {
                                            Text(
                                                text = "Hazırlık: ${CompetitionPrepStage.displayName(comp.prepStage)}",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ext.emeraldText,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                            Text(
                                                text = CompetitionParticipationStatus.displayName(comp.participationStatus),
                                                fontSize = 10.5.sp,
                                                color = ext.textSecondary,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    if (comp.competitionDateMs > 0L) {
                                        Text("Yarışma Tarihi: ${dateFmt.format(Date(comp.competitionDateMs))}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    if (comp.deadlineMs > 0L) {
                                        Text("Son Başvuru / Rapor: ${dateFmt.format(Date(comp.deadlineMs))}", fontSize = 11.sp, color = ext.amberText)
                                    }
                                    if (comp.location.isNotBlank()) {
                                        Text("Konum: ${comp.location}", fontSize = 11.sp, color = ext.textMuted)
                                    }
                                    if (comp.requiredDocs.isNotBlank()) {
                                        Text("Gerekli Belgeler: ${comp.requiredDocs}", fontSize = 11.sp, color = ext.textSecondary)
                                    }
                                    if (comp.linkedProjectName.isNotBlank()) {
                                        Text(
                                            text = "Robot Projesi: ${comp.linkedProjectName}${if (linkedTasksCount > 0) " ($linkedTasksCount görev)" else ""}",
                                            fontSize = 11.sp,
                                            color = ext.accentBlue,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                if (selectedSubTab == 0) {
                    editingEvent = null
                    showEventForm = true
                } else {
                    editingCompetition = null
                    showCompetitionForm = true
                }
            },
            containerColor = ext.accentBlueSolid,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("add_calendar_or_competition_fab")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Ekle")
                Text(if (selectedSubTab == 0) "Etkinlik Ekle" else "Yarışma Ekle", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }

    if (showEventForm) {
        CalendarEventFormDialog(
            existing = editingEvent,
            projects = projects,
            defaultCreatorName = actorName,
            onDismiss = { showEventForm = false },
            onSave = { ev, notifyTeam ->
                scope.launch {
                    try {
                        val res = workspaceRepo.saveCalendarEvent(teamId, ev, notifyTeam, activeTeam.name)
                        if (res.isSuccess) {
                            showEventForm = false
                            editingEvent = null
                            Toast.makeText(context, "Etkinlik kaydedildi.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Toast.makeText(context, sanitizeUserErrorMessage(e), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showCompetitionForm) {
        CompetitionFormDialog(
            existing = editingCompetition,
            projects = projects,
            defaultCreatorName = actorName,
            onDismiss = { showCompetitionForm = false },
            onSave = { comp, notifyTeam ->
                scope.launch {
                    try {
                        val res = workspaceRepo.saveCompetition(teamId, comp, notifyTeam, activeTeam.name)
                        if (res.isSuccess) {
                            showCompetitionForm = false
                            editingCompetition = null
                            Toast.makeText(context, "Yarışma kaydedildi.", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Toast.makeText(context, sanitizeUserErrorMessage(e), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CalendarEventFormDialog(
    existing: TeamCalendarEvent?,
    projects: List<RobotProject>,
    defaultCreatorName: String,
    onDismiss: () -> Unit,
    onSave: (TeamCalendarEvent, Boolean) -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val fmt = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.forLanguageTag("tr-TR")) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var eventType by remember { mutableStateOf(CalendarEventType.normalize(existing?.eventType)) }
    var location by remember { mutableStateOf(existing?.location.orEmpty()) }
    var subTeam by remember { mutableStateOf(existing?.subTeam?.ifBlank { TeamType.GENERAL.displayName } ?: TeamType.GENERAL.displayName) }
    var projectId by remember { mutableStateOf(existing?.projectId.orEmpty()) }
    var dateTimeMs by remember {
        mutableLongStateOf(if ((existing?.dateTimeMs ?: 0L) > 0L) existing!!.dateTimeMs else System.currentTimeMillis() + 86_400_000L)
    }
    var notifyTeam by remember { mutableStateOf(existing == null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSaving) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 650.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (existing == null) "Yeni Takım Etkinliği" else "Etkinliği Düzenle", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Etkinlik Başlığı *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Açıklama") }, minLines = 2, modifier = Modifier.fillMaxWidth())

                Text("Etkinlik Türü", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CalendarEventType.ALL.forEach { t ->
                        FilterChip(selected = eventType == t, onClick = { eventType = t }, label = { Text(CalendarEventType.displayName(t), fontSize = 11.sp) })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f)) {
                        Text("Tarih: ${SimpleDateFormat("dd MMM", Locale.forLanguageTag("tr-TR")).format(Date(dateTimeMs))}", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { showTimePicker = true }, modifier = Modifier.weight(1f)) {
                        Text("Saat: ${SimpleDateFormat("HH:mm", Locale.forLanguageTag("tr-TR")).format(Date(dateTimeMs))}", fontSize = 12.sp)
                    }
                }

                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Konum / Atölye") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                if (projects.isNotEmpty()) {
                    Text("Bağlı Robot Projesi", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = projectId.isBlank(), onClick = { projectId = "" }, label = { Text("Yok", fontSize = 11.sp) })
                        projects.forEach { p ->
                            FilterChip(selected = projectId == p.id, onClick = { projectId = p.id }, label = { Text(p.name, fontSize = 11.sp) })
                        }
                    }
                }

                if (existing == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { notifyTeam = !notifyTeam }) {
                        Checkbox(checked = notifyTeam, onCheckedChange = { notifyTeam = it })
                        Text("Takım üyelerine bildirim gönder (${fmt.format(Date(dateTimeMs))})", fontSize = 12.sp)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !isSaving) { Text("İptal") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (title.trim().length < 2) return@Button
                            isSaving = true
                            val linkedProj = projects.firstOrNull { it.id == projectId }
                            val base = existing ?: TeamCalendarEvent()
                            onSave(
                                base.copy(
                                    title = title.trim(),
                                    description = description.trim(),
                                    eventType = eventType,
                                    dateTimeMs = dateTimeMs,
                                    location = location.trim(),
                                    subTeam = subTeam,
                                    projectId = linkedProj?.id.orEmpty(),
                                    projectName = linkedProj?.name.orEmpty(),
                                    createdByName = base.createdByName.ifBlank { defaultCreatorName }
                                ),
                                notifyTeam
                            )
                        },
                        enabled = !isSaving && title.trim().length >= 2,
                        colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White)
                    ) {
                        if (isSaving) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Kaydet")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = dateTimeMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { pickedDate ->
                        val oldCal = Calendar.getInstance().apply { timeInMillis = dateTimeMs }
                        val newCal = Calendar.getInstance().apply {
                            timeInMillis = pickedDate
                            set(Calendar.HOUR_OF_DAY, oldCal.get(Calendar.HOUR_OF_DAY))
                            set(Calendar.MINUTE, oldCal.get(Calendar.MINUTE))
                        }
                        dateTimeMs = newCal.timeInMillis
                    }
                    showDatePicker = false
                }) { Text("Seç") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("İptal") } }
        ) { DatePicker(state = state) }
    }

    if (showTimePicker) {
        val cal = remember(dateTimeMs) { Calendar.getInstance().apply { timeInMillis = dateTimeMs } }
        val tpState = rememberTimePickerState(initialHour = cal.get(Calendar.HOUR_OF_DAY), initialMinute = cal.get(Calendar.MINUTE), is24Hour = true)
        Dialog(onDismissRequest = { showTimePicker = false }) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(state = tpState)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showTimePicker = false }) { Text("İptal") }
                        TextButton(onClick = {
                            val updated = Calendar.getInstance().apply {
                                timeInMillis = dateTimeMs
                                set(Calendar.HOUR_OF_DAY, tpState.hour)
                                set(Calendar.MINUTE, tpState.minute)
                            }
                            dateTimeMs = updated.timeInMillis
                            showTimePicker = false
                        }) { Text("Tamam") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CompetitionFormDialog(
    existing: TeamCompetition?,
    projects: List<RobotProject>,
    defaultCreatorName: String,
    onDismiss: () -> Unit,
    onSave: (TeamCompetition, Boolean) -> Unit
) {
    val ext = MaterialTheme.blackseaColors
    val fmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("tr-TR")) }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var organizer by remember { mutableStateOf(existing?.organizer.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category?.ifBlank { "TEKNOFEST" } ?: "TEKNOFEST") }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var location by remember { mutableStateOf(existing?.location.orEmpty()) }
    var requiredDocs by remember { mutableStateOf(existing?.requiredDocs.orEmpty()) }
    var prepStage by remember { mutableStateOf(CompetitionPrepStage.normalize(existing?.prepStage)) }
    var participationStatus by remember { mutableStateOf(CompetitionParticipationStatus.normalize(existing?.participationStatus)) }
    var linkedProjectId by remember { mutableStateOf(existing?.linkedProjectId.orEmpty()) }
    var competitionDateMs by remember {
        mutableLongStateOf(if ((existing?.competitionDateMs ?: 0L) > 0L) existing!!.competitionDateMs else System.currentTimeMillis() + 14L * 86_400_000L)
    }
    var deadlineMs by remember { mutableLongStateOf(existing?.deadlineMs ?: 0L) }
    var notifyTeam by remember { mutableStateOf(existing == null) }
    var pickingTarget by remember { mutableStateOf<String?>(null) } // "comp" or "deadline"
    var isSaving by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = { if (!isSaving) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).heightIn(max = 680.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (existing == null) "Yeni Yarışma Kaydı" else "Yarışmayı Düzenle", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Yarışma Adı *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = organizer, onValueChange = { organizer = it }, label = { Text("Düzenleyen") }, singleLine = true, modifier = Modifier.weight(1.2f))
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Açıklama") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Şehir / Konum") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = requiredDocs, onValueChange = { requiredDocs = it }, label = { Text("Gerekli Belgeler / Raporlar") }, minLines = 2, modifier = Modifier.fillMaxWidth())

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickingTarget = "comp" }, modifier = Modifier.weight(1f)) {
                        Text("Yarışma: ${fmt.format(Date(competitionDateMs))}", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { pickingTarget = "deadline" }, modifier = Modifier.weight(1f)) {
                        Text(if (deadlineMs > 0L) "Son Tarih: ${fmt.format(Date(deadlineMs))}" else "Son Tarih Seç", fontSize = 11.sp)
                    }
                }

                Text("Hazırlık Aşaması", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompetitionPrepStage.ALL.forEach { st ->
                        FilterChip(selected = prepStage == st, onClick = { prepStage = st }, label = { Text(CompetitionPrepStage.displayName(st), fontSize = 11.sp) })
                    }
                }

                Text("Katılım Durumu", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompetitionParticipationStatus.ALL.forEach { st ->
                        FilterChip(selected = participationStatus == st, onClick = { participationStatus = st }, label = { Text(CompetitionParticipationStatus.displayName(st), fontSize = 11.sp) })
                    }
                }

                if (projects.isNotEmpty()) {
                    Text("Bağlı Robot Projesi", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = linkedProjectId.isBlank(), onClick = { linkedProjectId = "" }, label = { Text("Yok", fontSize = 11.sp) })
                        projects.forEach { p ->
                            FilterChip(selected = linkedProjectId == p.id, onClick = { linkedProjectId = p.id }, label = { Text(p.name, fontSize = 11.sp) })
                        }
                    }
                }

                if (existing == null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { notifyTeam = !notifyTeam }) {
                        Checkbox(checked = notifyTeam, onCheckedChange = { notifyTeam = it })
                        Text("Takım üyelerine bildirim gönder", fontSize = 12.sp)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !isSaving) { Text("İptal") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (name.trim().length < 2) return@Button
                            isSaving = true
                            val proj = projects.firstOrNull { it.id == linkedProjectId }
                            val base = existing ?: TeamCompetition()
                            onSave(
                                base.copy(
                                    name = name.trim(),
                                    organizer = organizer.trim(),
                                    category = category.trim(),
                                    description = description.trim(),
                                    location = location.trim(),
                                    requiredDocs = requiredDocs.trim(),
                                    prepStage = prepStage,
                                    participationStatus = participationStatus,
                                    competitionDateMs = competitionDateMs,
                                    deadlineMs = deadlineMs,
                                    linkedProjectId = proj?.id.orEmpty(),
                                    linkedProjectName = proj?.name.orEmpty(),
                                    createdByName = base.createdByName.ifBlank { defaultCreatorName }
                                ),
                                notifyTeam
                            )
                        },
                        enabled = !isSaving && name.trim().length >= 2,
                        colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White)
                    ) {
                        if (isSaving) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Kaydet")
                    }
                }
            }
        }
    }

    if (pickingTarget != null) {
        val initMs = if (pickingTarget == "comp") competitionDateMs else (if (deadlineMs > 0L) deadlineMs else System.currentTimeMillis())
        val state = rememberDatePickerState(initialSelectedDateMillis = initMs)
        DatePickerDialog(
            onDismissRequest = { pickingTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { picked ->
                        if (pickingTarget == "comp") competitionDateMs = picked else deadlineMs = picked
                    }
                    pickingTarget = null
                }) { Text("Seç") }
            },
            dismissButton = { TextButton(onClick = { pickingTarget = null }) { Text("İptal") } }
        ) { DatePicker(state = state) }
    }
}
