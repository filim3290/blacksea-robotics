package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.BlackseaRepository
import com.example.data.WorkspaceRepository
import com.example.model.InventoryCategory
import com.example.model.InventoryItem
import com.example.model.PLATFORM_MAIN_TEAM_ID
import com.example.model.TeamInfo
import com.example.model.TeamMembership
import com.example.model.UserProfile
import com.example.ui.components.resolveMediaImageModel
import com.example.ui.theme.blackseaColors
import com.example.util.sanitizeUserErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InventoryScreen(
    workspaceRepo: WorkspaceRepository,
    activeTeam: TeamInfo,
    currentUserProfile: UserProfile?,
    items: List<InventoryItem>,
    members: List<TeamMembership>,
    isManager: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    val teamId = activeTeam.id.ifBlank { PLATFORM_MAIN_TEAM_ID }
    val currentUid = currentUserProfile?.userId?.ifBlank { currentUserProfile.id }.orEmpty()
    val actorName = currentUserProfile?.getFullName()?.ifBlank { "Takım Üyesi" } ?: "Takım Üyesi"
    val approvedMembers = remember(members) { members.filter { it.isActive() } }

    var selectedSubTab by remember { mutableIntStateOf(0) } // 0 = Stok, 1 = İşlem Geçmişi
    var searchQuery by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("all") }
    var onlyLowStock by remember { mutableStateOf(false) }

    var showItemForm by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var lendReturnTarget by remember { mutableStateOf<Pair<InventoryItem, Boolean>?>(null) } // item to isReturning

    val logs by remember(teamId) {
        workspaceRepo.observeInventoryLogs(teamId)
    }.collectAsState(initial = emptyList())

    val filteredItems = remember(items, searchQuery, categoryFilter, onlyLowStock) {
        val q = searchQuery.trim().lowercase(Locale.forLanguageTag("tr-TR"))
        items.filter { item ->
            val matchesQ = q.isBlank() ||
                item.name.lowercase(Locale.forLanguageTag("tr-TR")).contains(q) ||
                item.storageLocation.lowercase(Locale.forLanguageTag("tr-TR")).contains(q) ||
                item.loanedToName.lowercase(Locale.forLanguageTag("tr-TR")).contains(q)
            val matchesCat = categoryFilter == "all" || item.category.equals(categoryFilter, ignoreCase = true)
            val matchesLow = !onlyLowStock || item.isLowStock()
            matchesQ && matchesCat && matchesLow
        }
    }

    val totalUnits = remember(items) { items.sumOf { it.quantity.coerceAtLeast(0L) } }
    val lowStockCount = remember(items) { items.count { it.isLowStock() } }
    val loanedUnits = remember(items) { items.sumOf { it.loanedQuantity.coerceAtLeast(0L) } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("inventory_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Column(modifier = Modifier.padding(bottom = 6.dp)) {
                    TabRow(selectedTabIndex = selectedSubTab) {
                        Tab(
                            selected = selectedSubTab == 0,
                            onClick = { selectedSubTab = 0 },
                            text = { Text("Envanter (${items.size})", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            icon = { Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                        Tab(
                            selected = selectedSubTab == 1,
                            onClick = { selectedSubTab = 1 },
                            text = { Text("Geçmiş (${logs.size})", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            icon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                    }

                    if (selectedSubTab == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            InventoryMiniMetric("Çeşit", "${items.size}", ext.accentBlue, Modifier.weight(1f))
                            InventoryMiniMetric("Toplam", "$totalUnits", ext.emeraldText, Modifier.weight(1f))
                            InventoryMiniMetric("Kritik", "$lowStockCount", if (lowStockCount > 0) ext.dangerText else ext.textMuted, Modifier.weight(1f))
                            InventoryMiniMetric("Ödünçte", "$loanedUnits", ext.amberText, Modifier.weight(1f))
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Malzeme, raf veya ödünç alan ara...", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Ara", tint = ext.textMuted) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Temizle")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = onlyLowStock,
                                onClick = { onlyLowStock = !onlyLowStock },
                                label = { Text("Kritik Stok ($lowStockCount)", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ext.dangerContainer,
                                    selectedLabelColor = ext.dangerText
                                )
                            )
                            FilterChip(
                                selected = categoryFilter == "all",
                                onClick = { categoryFilter = "all" },
                                label = { Text("Tümü", fontSize = 11.sp) }
                            )
                            InventoryCategory.ALL.forEach { cat ->
                                FilterChip(
                                    selected = categoryFilter == cat,
                                    onClick = { categoryFilter = if (categoryFilter == cat) "all" else cat },
                                    label = { Text(cat, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }

            if (selectedSubTab == 0) {
                if (filteredItems.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (items.isEmpty()) "Envanter henüz boş. Atölye malzemelerini ve stok eşiklerini ekleyin." else "Filtreye uygun malzeme bulunamadı.",
                            fontSize = 13.sp,
                            color = ext.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(items = filteredItems, key = { it.id }) { item ->
                            val isLow = item.isLowStock()
                            val available = item.availableQuantity()
                            val canDelete = isManager || (currentUid.isNotBlank() && item.createdById == currentUid)
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inventory_item_${item.id}"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, if (isLow) ext.dangerText.copy(alpha = 0.45f) else ext.cardBorder),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        if (item.photoUrl.isNotBlank()) {
                                            val photoModel = remember(item.photoUrl) { resolveMediaImageModel(item.photoUrl) }
                                            if (photoModel != null) {
                                                AsyncImage(
                                                    model = photoModel,
                                                    contentDescription = item.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(52.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(shape = RoundedCornerShape(6.dp), color = ext.accentBlueContainer) {
                                                    Text(item.category, fontSize = 10.sp, color = ext.accentBlue, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                                if (isLow) {
                                                    Surface(shape = RoundedCornerShape(6.dp), color = ext.dangerContainer) {
                                                        Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                            Icon(Icons.Default.Warning, contentDescription = null, tint = ext.dangerText, modifier = Modifier.size(11.dp))
                                                            Text("Kritik Stok", fontSize = 10.sp, color = ext.dangerText, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                }
                                            }
                                            Text(item.name, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                            if (item.storageLocation.isNotBlank()) {
                                                Text("Konum: ${item.storageLocation}", fontSize = 11.sp, color = ext.textMuted)
                                            }
                                        }
                                        if (canDelete) {
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        editingItem = item
                                                        showItemForm = true
                                                    }
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = "Düzenle", tint = ext.accentBlue, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            val res = workspaceRepo.deleteInventoryItem(teamId, item.id)
                                                            if (res.isSuccess) Toast.makeText(context, "Malzeme silindi.", Toast.LENGTH_SHORT).show()
                                                            else Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Sil", tint = ext.dangerText, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }

                                    if (item.description.isNotBlank()) {
                                        Text(item.description, fontSize = 12.sp, color = ext.textSecondary)
                                    }

                                    if (item.loanedQuantity > 0L) {
                                        Surface(shape = RoundedCornerShape(8.dp), color = ext.amberText.copy(alpha = 0.14f)) {
                                            Text(
                                                text = "Ödünç: ${item.loanedQuantity} ${item.unit} • Alan: ${item.loanedToName.ifBlank { "Takım Üyesi" }}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ext.amberText,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column {
                                            Text("Stok: ${item.quantity} ${item.unit}", fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (isLow) ext.dangerText else MaterialTheme.colorScheme.onSurface)
                                            Text("Müsait: $available ${item.unit} • Min Eşik: ${item.minStockThreshold}", fontSize = 10.5.sp, color = ext.textMuted)
                                        }

                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clickable(enabled = item.quantity > item.loanedQuantity) {
                                                        scope.launch {
                                                            val res = workspaceRepo.adjustInventoryStock(teamId, item.id, -1L, actorName, teamName = activeTeam.name)
                                                            if (res.isFailure) Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.Remove, contentDescription = "Stok Azalt", modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = ext.accentBlueContainer,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clickable {
                                                        scope.launch {
                                                            val res = workspaceRepo.adjustInventoryStock(teamId, item.id, +1L, actorName, teamName = activeTeam.name)
                                                            if (res.isFailure) Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.Add, contentDescription = "Stok Artır", tint = ext.accentBlue, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { lendReturnTarget = item to false },
                                                enabled = available > 0L,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Ödünç", fontSize = 12.sp)
                                            }
                                            if (item.loanedQuantity > 0L) {
                                                Button(
                                                    onClick = { lendReturnTarget = item to true },
                                                    colors = ButtonDefaults.buttonColors(containerColor = ext.emeraldSolid, contentColor = Color.White),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("İade Al", fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("tr-TR")) }
                if (logs.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("Henüz envanter hareketi kaydedilmedi.", fontSize = 13.sp, color = ext.textSecondary)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(items = logs, key = { it.id }) { log ->
                            val timeStr = log.createdAt?.toDate()?.let { fmt.format(it) }.orEmpty()
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ext.cardBorder),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(log.itemName, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = when (log.actionType) {
                                                "add" -> "Yeni (+${log.deltaQuantity})"
                                                "increment" -> "Giriş (+${log.deltaQuantity})"
                                                "decrement" -> "Çıkış (${log.deltaQuantity})"
                                                "lend" -> "Ödünç (${log.deltaQuantity})"
                                                "return" -> "İade (+${log.deltaQuantity})"
                                                else -> log.actionType
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (log.deltaQuantity >= 0) ext.emeraldText else ext.amberText
                                        )
                                    }
                                    if (log.note.isNotBlank()) Text(log.note, fontSize = 12.sp, color = ext.textSecondary)
                                    Text("${log.actorName} • Güncel stok: ${log.resultingQuantity} • $timeStr", fontSize = 10.5.sp, color = ext.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedSubTab == 0) {
            FloatingActionButton(
                onClick = {
                    editingItem = null
                    showItemForm = true
                },
                containerColor = ext.accentBlueSolid,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(18.dp)
                    .testTag("add_inventory_item_fab")
            ) {
                Row(modifier = Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Add, contentDescription = "Malzeme Ekle")
                    Text("Malzeme Ekle", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }

    if (showItemForm) {
        val storagePrefix = if (teamId == PLATFORM_MAIN_TEAM_ID) "" else "teams/$teamId/"
        InventoryItemFormDialog(
            existing = editingItem,
            actorName = actorName,
            baseRepo = workspaceRepo.baseRepo,
            storagePrefix = storagePrefix,
            onDismiss = { showItemForm = false },
            onSave = { item ->
                scope.launch {
                    try {
                        val res = workspaceRepo.saveInventoryItemDetails(teamId, item, actorName, activeTeam.name)
                        if (res.isSuccess) {
                            showItemForm = false
                            editingItem = null
                            Toast.makeText(context, "Malzeme kaydedildi.", Toast.LENGTH_SHORT).show()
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

    if (lendReturnTarget != null) {
        val (targetItem, isReturning) = lendReturnTarget!!
        LendOrReturnDialog(
            item = targetItem,
            isReturning = isReturning,
            members = approvedMembers,
            defaultBorrowerId = currentUid,
            defaultBorrowerName = actorName,
            onDismiss = { lendReturnTarget = null },
            onConfirm = { amount, borrowerId, borrowerName, note ->
                scope.launch {
                    val res = workspaceRepo.lendOrReturnInventoryItem(
                        teamId = teamId,
                        itemId = targetItem.id,
                        isReturning = isReturning,
                        amount = amount,
                        borrowerUserId = borrowerId,
                        borrowerName = borrowerName,
                        actorName = actorName,
                        note = note
                    )
                    if (res.isSuccess) {
                        lendReturnTarget = null
                        Toast.makeText(context, if (isReturning) "İade kaydedildi." else "Ödünç verildi.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, sanitizeUserErrorMessage(res.exceptionOrNull()), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

@Composable
private fun InventoryMiniMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val ext = MaterialTheme.blackseaColors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Black, color = color)
            Text(label, fontSize = 10.sp, color = ext.textMuted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InventoryItemFormDialog(
    existing: InventoryItem?,
    actorName: String,
    baseRepo: BlackseaRepository,
    storagePrefix: String,
    onDismiss: () -> Unit,
    onSave: (InventoryItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = MaterialTheme.blackseaColors
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category?.ifBlank { "Elektronik" } ?: "Elektronik") }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var quantityText by remember { mutableStateOf((existing?.quantity ?: 1L).toString()) }
    var unit by remember { mutableStateOf(existing?.unit?.ifBlank { "Adet" } ?: "Adet") }
    var storageLocation by remember { mutableStateOf(existing?.storageLocation.orEmpty()) }
    var thresholdText by remember { mutableStateOf((existing?.minStockThreshold ?: 2L).toString()) }
    var photoUrl by remember { mutableStateOf(existing?.photoUrl.orEmpty()) }
    var photoStoragePath by remember { mutableStateOf(existing?.photoStoragePath.orEmpty()) }
    var isUploadingPhoto by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isUploadingPhoto = true
                try {
                    val res = baseRepo.uploadFile(
                        context = context,
                        uri = uri,
                        folder = "${storagePrefix}inventory_photos"
                    )
                    photoUrl = res.downloadUrl
                    photoStoragePath = res.remoteStoragePath.ifBlank { res.storagePath }
                    Toast.makeText(context, "Malzeme fotoğrafı yüklendi.", Toast.LENGTH_SHORT).show()
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Toast.makeText(context, sanitizeUserErrorMessage(e, "Fotoğraf yüklenemedi."), Toast.LENGTH_SHORT).show()
                } finally {
                    isUploadingPhoto = false
                }
            }
        }
    }

    Dialog(onDismissRequest = { if (!isSaving && !isUploadingPhoto) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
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
                Text(if (existing == null) "Yeni Malzeme Ekle" else "Malzemeyi Düzenle", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Malzeme Adı *") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Kategori", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    InventoryCategory.ALL.forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat, fontSize = 11.sp) })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = { quantityText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Miktar") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Birim") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { thresholdText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Min Eşik") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(value = storageLocation, onValueChange = { storageLocation = it }, label = { Text("Dolap / Raf Konumu") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Teknik Özellik / Not") }, minLines = 2, modifier = Modifier.fillMaxWidth())

                Text("Malzeme Fotoğrafı (İsteğe Bağlı)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ext.textSecondary)
                if (photoUrl.isNotBlank()) {
                    val previewModel = remember(photoUrl) { resolveMediaImageModel(photoUrl) }
                    if (previewModel != null) {
                        AsyncImage(
                            model = previewModel,
                            contentDescription = "Malzeme Önizleme",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isUploadingPhoto && !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("inventory_pick_photo_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isUploadingPhoto) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Yükleniyor...", fontSize = 12.sp)
                        } else {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Malzeme Fotoğrafı Seç", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (photoUrl.isBlank()) "Galeriden Fotoğraf Seç" else "Fotoğrafı Değiştir", fontSize = 12.sp)
                        }
                    }
                    if (photoUrl.isNotBlank()) {
                        TextButton(
                            onClick = {
                                photoUrl = ""
                                photoStoragePath = ""
                            },
                            enabled = !isUploadingPhoto && !isSaving,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Kaldır", color = ext.dangerText, fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = photoUrl,
                    onValueChange = {
                        photoUrl = it
                        if (photoStoragePath.isNotBlank()) photoStoragePath = ""
                    },
                    label = { Text("Görsel URL (İsteğe Bağlı)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !isSaving && !isUploadingPhoto) { Text("İptal") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (name.trim().length < 2) return@Button
                            isSaving = true
                            val qty = quantityText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                            val threshold = thresholdText.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                            val base = existing ?: InventoryItem()
                            onSave(
                                base.copy(
                                    name = name.trim(),
                                    category = category,
                                    description = description.trim(),
                                    quantity = qty,
                                    unit = unit.trim().ifBlank { "Adet" },
                                    storageLocation = storageLocation.trim(),
                                    minStockThreshold = threshold,
                                    photoUrl = photoUrl.trim(),
                                    photoStoragePath = photoStoragePath.trim(),
                                    createdByName = base.createdByName.ifBlank { actorName }
                                )
                            )
                        },
                        enabled = !isSaving && !isUploadingPhoto && name.trim().length >= 2,
                        colors = ButtonDefaults.buttonColors(containerColor = ext.accentBlueSolid, contentColor = Color.White)
                    ) {
                        if (isSaving) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Kaydet")
                    }
                }
            }
        }
    }
}

@Composable
private fun LendOrReturnDialog(
    item: InventoryItem,
    isReturning: Boolean,
    members: List<TeamMembership>,
    defaultBorrowerId: String,
    defaultBorrowerName: String,
    onDismiss: () -> Unit,
    onConfirm: (amount: Long, borrowerId: String, borrowerName: String, note: String) -> Unit
) {
    val maxAmount = if (isReturning) item.loanedQuantity else item.availableQuantity()
    var amountText by remember { mutableStateOf("1") }
    var selectedBorrowerId by remember { mutableStateOf(defaultBorrowerId) }
    var selectedBorrowerName by remember { mutableStateOf(defaultBorrowerName) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isReturning) "Malzeme İade Al: ${item.name}" else "Ödünç Ver: ${item.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isReturning) "Aktif ödünç: ${item.loanedQuantity} ${item.unit}" else "Müsait stok: ${item.availableQuantity()} ${item.unit}", fontSize = 12.sp)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Miktar (Maks: $maxAmount)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isReturning && members.isNotEmpty()) {
                    Text("Ödünç Alan Üye", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        members.forEach { m ->
                            val mName = m.userName.ifBlank { m.userEmail.substringBefore("@") }
                            FilterChip(
                                selected = selectedBorrowerId == m.userId,
                                onClick = {
                                    selectedBorrowerId = m.userId
                                    selectedBorrowerName = mName
                                },
                                label = { Text(mName, fontSize = 11.sp) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Açıklama (İsteğe Bağlı)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val amt = amountText.toLongOrNull() ?: 0L
            Button(
                onClick = { onConfirm(amt, selectedBorrowerId, selectedBorrowerName, note.trim()) },
                enabled = amt in 1L..maxAmount
            ) { Text(if (isReturning) "İade Al" else "Ödünç Ver") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } }
    )
}
