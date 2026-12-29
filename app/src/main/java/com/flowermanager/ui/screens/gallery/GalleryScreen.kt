package com.flowermanager.ui.screens.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.flowermanager.ui.components.NativeLargeTopBar
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GalleryScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    onOpenPlant: (Long) -> Unit,
    onAddPlant: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var searchQuery by remember { mutableStateOf("") }
    var speciesFilter by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var monthFilter by remember { mutableStateOf<String?>(null) }
    var filterSheetOpen by remember { mutableStateOf(false) }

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

    val activeFilterCount = listOfNotNull(speciesFilter, statusFilter, monthFilter).size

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

    BackHandler(enabled = batchMode) {
        exitBatchMode()
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = GardenColors.Background,
        topBar = {
            if (batchMode) {
                TopAppBar(
                    title = {
                        Text(
                            text = "已选 ${visibleSelected.size} 盆",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { exitBatchMode() }) {
                            Icon(Icons.Outlined.Close, contentDescription = "退出多选")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIds = if (allSelected) emptySet() else visibleIdSet
                            },
                        ) {
                            Text(
                                text = if (allSelected) "取消全选" else "全选",
                                color = GardenColors.Primary,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = GardenColors.Surface,
                        titleContentColor = GardenColors.TextPrimary,
                    ),
                )
            } else {
                NativeLargeTopBar(
                    title = "植物",
                    subtitleCount = if (snapshot.isLoaded) filteredPlants.size else null,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        if (snapshot.plants.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    batchMode = true
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Checklist,
                                    contentDescription = "批量养护",
                                    tint = GardenColors.TextPrimary,
                                )
                            }
                            IconButton(onClick = { filterSheetOpen = true }) {
                                Box {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "筛选",
                                        tint = if (activeFilterCount > 0) GardenColors.Primary else GardenColors.TextPrimary,
                                    )
                                    if (activeFilterCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(GardenColors.Primary),
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(onClick = onAddPlant) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = "添加植物",
                                tint = GardenColors.Primary,
                            )
                        }
                    },
                )
            }
        },
        bottomBar = {
            AnimatedVisibility(
                visible = batchMode,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                Surface(
                    color = GardenColors.Surface,
                    tonalElevation = 0.dp,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(thickness = 0.5.dp, color = GardenColors.Border)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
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
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onMessage("已记录 ${visibleSelected.size} 盆浇水")
                                            exitBatchMode()
                                        }.onFailure {
                                            onMessage(it.message ?: "操作失败")
                                        }
                                        batchSubmitting = false
                                    }
                                },
                                enabled = visibleSelected.isNotEmpty() && !batchSubmitting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GardenColors.Water,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Outlined.WaterDrop, null, modifier = Modifier.size(16.dp))
                                Text(" 浇水 (${visibleSelected.size})")
                            }
                            Button(
                                onClick = { batchFertDialogOpen = true },
                                enabled = visibleSelected.isNotEmpty() && !batchSubmitting,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GardenColors.Fertilize,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Outlined.Science, null, modifier = Modifier.size(16.dp))
                                Text(" 施肥 (${visibleSelected.size})")
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .background(GardenColors.Background)
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalItemSpacing = 12.dp,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (snapshot.plants.isNotEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Slim native pill search bar (no heavy 56dp web outline)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = GardenColors.SurfaceMuted,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = GardenColors.TextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "搜索植物、品种或位置",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = GardenColors.TextMuted.copy(alpha = 0.7f),
                                            maxLines = 1,
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = GardenColors.TextPrimary,
                                        ),
                                        cursorBrush = SolidColor(GardenColors.Primary),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(24.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "清空",
                                            tint = GardenColors.TextMuted,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (activeFilterCount > 0) {
                            val monthLabel = knownMonths.firstOrNull { it.first == monthFilter }?.second
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (speciesFilter != null) {
                                    item {
                                        InputChip(
                                            selected = true,
                                            onClick = { speciesFilter = null },
                                            label = { Text(speciesFilter!!) },
                                            trailingIcon = {
                                                Icon(Icons.Outlined.Close, null, modifier = Modifier.size(14.dp))
                                            },
                                        )
                                    }
                                }
                                if (statusFilter != null) {
                                    item {
                                        InputChip(
                                            selected = true,
                                            onClick = { statusFilter = null },
                                            label = { Text(statusFilter!!) },
                                            trailingIcon = {
                                                Icon(Icons.Outlined.Close, null, modifier = Modifier.size(14.dp))
                                            },
                                        )
                                    }
                                }
                                if (monthLabel != null) {
                                    item {
                                        InputChip(
                                            selected = true,
                                            onClick = { monthFilter = null },
                                            label = { Text(monthLabel) },
                                            trailingIcon = {
                                                Icon(Icons.Outlined.Close, null, modifier = Modifier.size(14.dp))
                                            },
                                        )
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
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "没有匹配的植物",
                                style = MaterialTheme.typography.bodyMedium,
                                color = GardenColors.TextMuted,
                            )
                            if (activeFilterCount > 0 || searchQuery.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        searchQuery = ""
                                        speciesFilter = null
                                        statusFilter = null
                                        monthFilter = null
                                    },
                                ) {
                                    Text("清除筛选", color = GardenColors.Primary)
                                }
                            }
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
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedIds = if (isSelected) selectedIds - plant.id else selectedIds + plant.id
                            } else {
                                onOpenPlant(plant.id)
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            batchMode = true
                            selectedIds = selectedIds + plant.id
                        },
                    )
                }
            }
        }
    }

    // Native Filter BottomSheet (replaces desktop DropdownMenus)
    if (filterSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { filterSheetOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GardenColors.Surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("筛选", style = MaterialTheme.typography.titleLarge)
                    if (activeFilterCount > 0) {
                        TextButton(
                            onClick = {
                                speciesFilter = null
                                statusFilter = null
                                monthFilter = null
                            },
                        ) {
                            Text("重置", color = GardenColors.TextMuted)
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("状态", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        (GardenConstants.HEALTH_STATUSES + "缺水").forEach { st ->
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    statusFilter = if (statusFilter == st) null else st
                                },
                                label = { Text(st) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GardenColors.PrimarySoft,
                                    selectedLabelColor = GardenColors.Primary,
                                ),
                            )
                        }
                    }
                }

                if (knownSpecies.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("品种", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            knownSpecies.forEach { sp ->
                                FilterChip(
                                    selected = speciesFilter == sp,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        speciesFilter = if (speciesFilter == sp) null else sp
                                    },
                                    label = { Text(sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GardenColors.PrimarySoft,
                                        selectedLabelColor = GardenColors.Primary,
                                    ),
                                )
                            }
                        }
                    }
                }

                if (knownMonths.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("购入月份", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            knownMonths.forEach { (key, label) ->
                                FilterChip(
                                    selected = monthFilter == key,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        monthFilter = if (monthFilter == key) null else key
                                    },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GardenColors.PrimarySoft,
                                        selectedLabelColor = GardenColors.Primary,
                                    ),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (activeFilterCount > 0) {
                        OutlinedButton(
                            onClick = {
                                speciesFilter = null
                                statusFilter = null
                                monthFilter = null
                                filterSheetOpen = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("全部显示")
                        }
                    }
                    Button(
                        onClick = { filterSheetOpen = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("查看结果 (${filteredPlants.size})")
                    }
                }
                Spacer(Modifier.height(12.dp))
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
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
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
    onLongClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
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
