package com.flowermanager.ui.screens.gallery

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.domain.DateUtils
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.domain.Plant
import com.flowermanager.domain.healthStatusMeta
import com.flowermanager.ui.components.CareLogDialog
import com.flowermanager.ui.components.GardenPhoto
import com.flowermanager.ui.components.GardenSkeleton
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.HealthBadge
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun GalleryScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    onOpenPlant: (Long) -> Unit,
    onAddPlant: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var speciesFilter by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var monthFilter by remember { mutableStateOf<String?>(null) }

    var speciesMenuOpen by remember { mutableStateOf(false) }
    var statusMenuOpen by remember { mutableStateOf(false) }
    var monthMenuOpen by remember { mutableStateOf(false) }

    var batchMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var batchFertDialogOpen by remember { mutableStateOf(false) }
    var batchSubmitting by remember { mutableStateOf(false) }

    val knownSpecies = remember(snapshot.plants) { snapshot.knownSpecies() }
    val knownMonths = remember(snapshot.plants) {
        snapshot.plants
            .mapNotNull { DateUtils.parseLocalDate(it.purchaseDate) }
            .map { "${it.year}-${it.monthValue}" to "${it.year}年${it.monthValue}月" }
            .distinctBy { it.first }
            .sortedByDescending { it.first }
    }

    val filteredPlants = remember(snapshot.plants, searchQuery, speciesFilter, statusFilter, monthFilter) {
        val term = searchQuery.trim().lowercase()
        snapshot.plants.filter { plant ->
            if (term.isNotEmpty()) {
                val hitName = plant.name.lowercase().contains(term)
                val hitSpecies = plant.species.lowercase().contains(term)
                val hitLocation = plant.location.lowercase().contains(term)
                if (!hitName && !hitSpecies && !hitLocation) return@filter false
            }
            if (speciesFilter != null && plant.species != speciesFilter) return@filter false
            if (statusFilter != null) {
                val displayText = plant.healthStatusMeta().text
                if (plant.healthStatus != statusFilter && displayText != statusFilter) return@filter false
            }
            if (monthFilter != null) {
                val d = DateUtils.parseLocalDate(plant.purchaseDate) ?: return@filter false
                if ("${d.year}-${d.monthValue}" != monthFilter) return@filter false
            }
            true
        }
    }

    val visibleIdSet = remember(filteredPlants) { filteredPlants.map { it.id }.toSet() }
    val visibleSelected = remember(selectedIds, visibleIdSet) { selectedIds.intersect(visibleIdSet) }
    val allSelected = filteredPlants.isNotEmpty() && visibleSelected.size == filteredPlants.size

    fun exitBatchMode() {
        batchMode = false
        selectedIds = emptySet()
    }

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        modifier = Modifier
            .fillMaxSize()
            .background(GardenColors.Background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalItemSpacing = 12.dp,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "植物",
                            style = MaterialTheme.typography.headlineMedium,
                            color = GardenColors.TextPrimary,
                        )
                        if (snapshot.isLoaded && snapshot.plants.isNotEmpty()) {
                            Text(
                                text = filteredPlants.size.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                color = GardenColors.TextMuted,
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                    }
                    TextButton(
                        onClick = { if (batchMode) exitBatchMode() else batchMode = true },
                    ) {
                        Text(
                            text = if (batchMode) "完成" else "批量养护",
                            color = GardenColors.Primary,
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索植物或品种") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = GardenColors.TextMuted,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "清空",
                                    tint = GardenColors.TextMuted,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = GardenColors.Surface,
                        unfocusedContainerColor = GardenColors.Surface,
                        focusedBorderColor = GardenColors.Primary,
                        unfocusedBorderColor = GardenColors.Border,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Box {
                            FilterChip(
                                selected = speciesFilter != null,
                                onClick = { speciesMenuOpen = true },
                                label = { Text(speciesFilter ?: "品种") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GardenColors.PrimarySoft,
                                    selectedLabelColor = GardenColors.Primary,
                                ),
                            )
                            DropdownMenu(
                                expanded = speciesMenuOpen,
                                onDismissRequest = { speciesMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("全部品种") },
                                    onClick = {
                                        speciesFilter = null
                                        speciesMenuOpen = false
                                    },
                                )
                                knownSpecies.forEach { sp ->
                                    DropdownMenuItem(
                                        text = { Text(sp) },
                                        onClick = {
                                            speciesFilter = sp
                                            speciesMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Box {
                            FilterChip(
                                selected = statusFilter != null,
                                onClick = { statusMenuOpen = true },
                                label = { Text(statusFilter ?: "状态") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GardenColors.PrimarySoft,
                                    selectedLabelColor = GardenColors.Primary,
                                ),
                            )
                            DropdownMenu(
                                expanded = statusMenuOpen,
                                onDismissRequest = { statusMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("全部状态") },
                                    onClick = {
                                        statusFilter = null
                                        statusMenuOpen = false
                                    },
                                )
                                (GardenConstants.HEALTH_STATUSES + "缺水").forEach { st ->
                                    DropdownMenuItem(
                                        text = { Text(st) },
                                        onClick = {
                                            statusFilter = st
                                            statusMenuOpen = false
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (knownMonths.isNotEmpty()) {
                        item {
                            Box {
                                val monthLabel = knownMonths.firstOrNull { it.first == monthFilter }?.second
                                FilterChip(
                                    selected = monthFilter != null,
                                    onClick = { monthMenuOpen = true },
                                    label = { Text(monthLabel ?: "月份") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GardenColors.PrimarySoft,
                                        selectedLabelColor = GardenColors.Primary,
                                    ),
                                )
                                DropdownMenu(
                                    expanded = monthMenuOpen,
                                    onDismissRequest = { monthMenuOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("全部月份") },
                                        onClick = {
                                            monthFilter = null
                                            monthMenuOpen = false
                                        },
                                    )
                                    knownMonths.forEach { (key, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = {
                                                monthFilter = key
                                                monthMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (speciesFilter != null || statusFilter != null || monthFilter != null) {
                        item {
                            FilterChip(
                                selected = false,
                                onClick = {
                                    speciesFilter = null
                                    statusFilter = null
                                    monthFilter = null
                                },
                                label = { Text("清除") },
                            )
                        }
                    }
                }

                if (batchMode) {
                    GroupedSurface {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedIds = if (allSelected) emptySet() else visibleIdSet
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = allSelected,
                                    onCheckedChange = {
                                        selectedIds = if (allSelected) emptySet() else visibleIdSet
                                    },
                                )
                                Text(
                                    text = "已选 ${visibleSelected.size} 盆",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = GardenColors.TextPrimary,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (visibleSelected.isEmpty() || batchSubmitting) return@Button
                                        batchSubmitting = true
                                        scope.launch {
                                            runCatching {
                                                container.repository.logCare(
                                                    plantIds = visibleSelected.toList(),
                                                    careType = GardenConstants.CARE_WATER,
                                                )
                                            }.onSuccess {
                                                onMessage("已记录 ${visibleSelected.size} 盆浇水")
                                                exitBatchMode()
                                            }.onFailure {
                                                onMessage(it.message ?: "操作失败")
                                            }
                                            batchSubmitting = false
                                        }
                                    },
                                    enabled = visibleSelected.isNotEmpty() && !batchSubmitting,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = GardenColors.Water,
                                        contentColor = Color.White,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text("浇水", style = MaterialTheme.typography.labelMedium)
                                }
                                Button(
                                    onClick = { batchFertDialogOpen = true },
                                    enabled = visibleSelected.isNotEmpty() && !batchSubmitting,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = GardenColors.Fertilize,
                                        contentColor = Color.White,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text("施肥", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!snapshot.isLoaded) {
            items(4) { idx ->
                GardenSkeleton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (idx % 2 == 0) 240.dp else 200.dp),
                    shape = RoundedCornerShape(14.dp),
                )
            }
        } else if (snapshot.plants.isEmpty()) {
            item(span = StaggeredGridItemSpan.FullLine) {
                GroupedSurface(contentPadding = 24.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("还没有植物", style = MaterialTheme.typography.titleMedium)
                        Button(onClick = onAddPlant) { Text("添加植物") }
                    }
                }
            }
        } else if (filteredPlants.isEmpty()) {
            item(span = StaggeredGridItemSpan.FullLine) {
                GroupedSurface(contentPadding = 24.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("没有匹配的植物", style = MaterialTheme.typography.bodyMedium, color = GardenColors.TextMuted)
                    }
                }
            }
        } else {
            items(filteredPlants, key = { it.id }) { plant ->
                val coverPath = snapshot.coverPhotoFor(plant.id)?.filePath
                val coverFile = if (snapshot.hasImage(coverPath)) {
                    container.mediaStore.resolveImageFile(coverPath)
                } else {
                    null
                }
                val aspectRatio = snapshot.aspectRatioFor(coverPath)
                val lastWater = snapshot.lastCareLog(plant.id, GardenConstants.CARE_WATER)
                val lastFert = snapshot.lastCareLog(plant.id, GardenConstants.CARE_FERTILIZE)
                val isSelected = plant.id in visibleSelected

                PlantMasonryCard(
                    plant = plant,
                    coverFile = coverFile,
                    aspectRatio = aspectRatio,
                    lastWaterDate = lastWater?.date,
                    lastFertDate = lastFert?.date,
                    batchMode = batchMode,
                    selected = isSelected,
                    onClick = {
                        if (batchMode) {
                            selectedIds = if (isSelected) selectedIds - plant.id else selectedIds + plant.id
                        } else {
                            onOpenPlant(plant.id)
                        }
                    },
                )
            }
        }
    }

    if (batchFertDialogOpen) {
        CareLogDialog(
            initialType = GardenConstants.CARE_FERTILIZE,
            title = "批量养护 (${visibleSelected.size} 盆)",
            fertilizers = snapshot.fertilizers,
            allowTypeSwitch = true,
            submitting = batchSubmitting,
            onDismiss = { batchFertDialogOpen = false },
            onSubmit = { type, date, notes, fertType ->
                batchSubmitting = true
                scope.launch {
                    runCatching {
                        container.repository.logCare(
                            plantIds = visibleSelected.toList(),
                            careType = type,
                            date = date,
                            notes = notes,
                            fertilizerType = fertType,
                        )
                    }.onSuccess {
                        val label = if (type == GardenConstants.CARE_WATER) "浇水" else "施肥"
                        onMessage("已记录 ${visibleSelected.size} 盆$label")
                        batchFertDialogOpen = false
                        exitBatchMode()
                    }.onFailure {
                        onMessage(it.message ?: "记录失败")
                    }
                    batchSubmitting = false
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlantMasonryCard(
    plant: Plant,
    coverFile: File?,
    aspectRatio: Float,
    lastWaterDate: String?,
    lastFertDate: String?,
    batchMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = GardenColors.Surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 0.5.dp,
            color = if (selected) GardenColors.Primary else GardenColors.Border,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio)
                    .background(GardenColors.SurfaceSecondary),
                contentAlignment = Alignment.Center,
            ) {
                if (coverFile != null) {
                    GardenPhoto(
                        file = coverFile,
                        contentDescription = plant.name,
                        maxPx = 540,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.LocalFlorist,
                        contentDescription = null,
                        tint = GardenColors.TextMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(32.dp),
                    )
                }

                // Badges are for exceptions: 健康植物不贴绿标，缺水/虚弱/休眠自动高亮
                HealthBadge(
                    plant = plant,
                    overlay = true,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                )

                if (batchMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(
                                if (selected) GardenColors.Primary else Color.White.copy(alpha = 0.9f),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "已选中",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = plant.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = GardenColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (plant.species.isNotBlank()) {
                    Text(
                        text = plant.species,
                        style = MaterialTheme.typography.bodySmall,
                        color = GardenColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // 只在有养护记录时展示，用浇水/施肥语义图标替代文字，节省卡片横向空间
                val waterText = lastWaterDate?.let(DateUtils::formatRelativeDay)?.takeIf(String::isNotEmpty)
                val fertText = lastFertDate?.let(DateUtils::formatRelativeDay)?.takeIf(String::isNotEmpty)
                if (waterText != null || fertText != null) {
                    FlowRow(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (waterText != null) {
                            CareStamp(
                                icon = Icons.Outlined.WaterDrop,
                                tint = GardenColors.Water,
                                contentDescription = "上次浇水",
                                text = waterText,
                            )
                        }
                        if (fertText != null) {
                            CareStamp(
                                icon = Icons.Outlined.Science,
                                tint = GardenColors.Fertilize,
                                contentDescription = "上次施肥",
                                text = fertText,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CareStamp(
    icon: ImageVector,
    tint: Color,
    contentDescription: String,
    text: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = GardenColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
