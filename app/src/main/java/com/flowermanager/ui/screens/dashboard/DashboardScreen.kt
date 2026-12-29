package com.flowermanager.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.domain.DateUtils
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.domain.Plant
import com.flowermanager.ui.components.CareCalendarCardContent
import com.flowermanager.ui.components.CareLogDialog
import com.flowermanager.ui.components.GardenPhoto
import com.flowermanager.ui.components.GardenSkeleton
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.NativeLargeTopBar
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    onOpenPlant: (Long) -> Unit,
    onAddPlant: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val stats = remember(snapshot) { snapshot.computeStats() }
    val recentLogs = remember(snapshot) { snapshot.recentCareLogs(5) }
    val dueWater = remember(snapshot) { snapshot.dueWaterPlants() }
    val dueFert = remember(snapshot) { snapshot.dueFertilizePlants() }

    var quickFertPlant by remember { mutableStateOf<Plant?>(null) }
    var quickSubmitting by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = GardenColors.Background,
        topBar = {
            NativeLargeTopBar(
                title = "花园",
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onAddPlant) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "添加植物",
                            tint = GardenColors.Primary,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(GardenColors.Background)
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (!snapshot.isLoaded) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GardenSkeleton(modifier = Modifier.fillMaxWidth().height(84.dp))
                        GardenSkeleton(modifier = Modifier.fillMaxWidth().height(220.dp))
                    }
                }
                return@LazyColumn
            }

            if (snapshot.plants.isEmpty()) {
                item {
                    GroupedSurface(contentPadding = 24.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("还没有植物", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "点击右上角 + 添加第一盆花，或在设置中从 WebDAV 恢复",
                                style = MaterialTheme.typography.bodySmall,
                                color = GardenColors.TextMuted,
                            )
                            Spacer(Modifier.height(2.dp))
                            Button(onClick = onAddPlant) { Text("添加植物") }
                        }
                    }
                }
                return@LazyColumn
            }

            // 1. Summary Metrics
            item {
                GroupedSurface {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 16.dp),
                    ) {
                        MetricCell(
                            value = stats.total.toString(),
                            label = "植物",
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            value = stats.companionDays.toString(),
                            label = "天数",
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            value = stats.totalWater.toString(),
                            label = if (stats.monthWater > 0) "浇水 · 月${stats.monthWater}" else "浇水",
                            valueColor = GardenColors.Water,
                            modifier = Modifier.weight(1f),
                        )
                        MetricCell(
                            value = stats.totalFertilize.toString(),
                            label = if (stats.monthFertilize > 0) "施肥 · 月${stats.monthFertilize}" else "施肥",
                            valueColor = GardenColors.Fertilize,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (stats.unhealthy > 0) {
                        ListHairlineDivider(startIndent = 0.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(GardenColors.Destructive),
                            )
                            Text(
                                text = "${stats.unhealthy} 盆处于虚弱或休眠状态",
                                style = MaterialTheme.typography.bodySmall,
                                color = GardenColors.Destructive,
                            )
                        }
                    }
                }
            }

            // 2. Due Care (actionable per-plant rows)
            if (dueWater.isNotEmpty() || dueFert.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = "待养护",
                            trailing = if (dueWater.size > 1) {
                                {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    container.repository.logCare(
                                                        plantIds = dueWater.map { it.id },
                                                        careType = GardenConstants.CARE_WATER,
                                                    )
                                                }.onSuccess {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onMessage("已为 ${dueWater.size} 盆浇水")
                                                }.onFailure {
                                                    onMessage(it.message ?: "记录失败")
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    ) {
                                        Text("全部浇水", color = GardenColors.Water)
                                    }
                                }
                            } else {
                                null
                            },
                        )

                        GroupedSurface {
                            val shownWater = dueWater.take(5)
                            val shownFert = dueFert.take(5)
                            val rowsCount = shownWater.size + shownFert.size
                            var rendered = 0

                            shownWater.forEach { plant ->
                                val coverPath = snapshot.coverPhotoFor(plant.id)?.filePath
                                val coverFile = if (snapshot.hasImage(coverPath)) {
                                    container.mediaStore.resolveImageFile(coverPath)
                                } else {
                                    null
                                }
                                DuePlantRow(
                                    plant = plant,
                                    coverFile = coverFile,
                                    subtitle = "待浇水 · ${DateUtils.formatDisplayDate(plant.nextWaterDate)}",
                                    actionLabel = "浇水",
                                    accentColor = GardenColors.Water,
                                    accentSoft = GardenColors.WaterSoft,
                                    isWater = true,
                                    onOpen = { onOpenPlant(plant.id) },
                                    onQuickAction = {
                                        scope.launch {
                                            runCatching {
                                                container.repository.logCare(
                                                    plantIds = listOf(plant.id),
                                                    careType = GardenConstants.CARE_WATER,
                                                )
                                            }.onSuccess {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onMessage("已为「${plant.name}」浇水")
                                            }.onFailure {
                                                onMessage(it.message ?: "记录失败")
                                            }
                                        }
                                    },
                                )
                                rendered++
                                if (rendered < rowsCount) ListHairlineDivider(startIndent = 66.dp)
                            }

                            shownFert.forEach { plant ->
                                val coverPath = snapshot.coverPhotoFor(plant.id)?.filePath
                                val coverFile = if (snapshot.hasImage(coverPath)) {
                                    container.mediaStore.resolveImageFile(coverPath)
                                } else {
                                    null
                                }
                                DuePlantRow(
                                    plant = plant,
                                    coverFile = coverFile,
                                    subtitle = "待施肥 · ${DateUtils.formatDisplayDate(plant.nextFertilizeDate)}",
                                    actionLabel = "施肥",
                                    accentColor = GardenColors.Fertilize,
                                    accentSoft = GardenColors.FertilizeSoft,
                                    isWater = false,
                                    onOpen = { onOpenPlant(plant.id) },
                                    onQuickAction = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        quickFertPlant = plant
                                    },
                                )
                                rendered++
                                if (rendered < rowsCount) ListHairlineDivider(startIndent = 66.dp)
                            }
                        }
                    }
                }
            }

            // 3. Recent Care Logs
            if (recentLogs.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("最近养护")
                        GroupedSurface {
                            recentLogs.forEachIndexed { index, log ->
                                val coverPath = snapshot.coverPhotoFor(log.plantId)?.filePath
                                val coverFile = if (snapshot.hasImage(coverPath)) {
                                    container.mediaStore.resolveImageFile(coverPath)
                                } else {
                                    null
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenPlant(log.plantId) }
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    PlantMiniThumb(
                                        coverFile = coverFile,
                                        contentDescription = snapshot.plantName(log.plantId),
                                    )

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = snapshot.plantName(log.plantId),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = GardenColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (log.isWater) GardenColors.Water else GardenColors.Fertilize,
                                                    ),
                                            )
                                            val actionText = buildString {
                                                append(if (log.isWater) "浇水" else "施肥")
                                                if (log.fertilizerType.isNotBlank()) {
                                                    append(" · ${log.fertilizerType}")
                                                }
                                            }
                                            Text(
                                                text = actionText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = GardenColors.TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }

                                    Text(
                                        text = DateUtils.formatRelativeDay(log.date),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GardenColors.TextMuted,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = GardenColors.TextMuted.copy(alpha = 0.5f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }

                                if (index < recentLogs.lastIndex) {
                                    ListHairlineDivider(startIndent = 68.dp)
                                }
                            }
                        }
                    }
                }
            }

            // 4. Care Calendar (with inline day panel)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("养护日历")
                    GroupedSurface(contentPadding = 12.dp) {
                        CareCalendarCardContent(
                            logs = snapshot.careLogs,
                            plantNameResolver = snapshot::plantName,
                            onOpenPlant = onOpenPlant,
                        )
                    }
                }
            }
        }
    }

    val fertTarget = quickFertPlant
    if (fertTarget != null) {
        CareLogDialog(
            initialType = GardenConstants.CARE_FERTILIZE,
            title = "施肥 · ${fertTarget.name}",
            fertilizers = snapshot.fertilizers,
            submitting = quickSubmitting,
            onDismiss = { quickFertPlant = null },
            onSubmit = { type, date, notes, fertType ->
                quickSubmitting = true
                scope.launch {
                    runCatching {
                        container.repository.logCare(
                            plantIds = listOf(fertTarget.id),
                            careType = type,
                            date = date,
                            notes = notes,
                            fertilizerType = fertType,
                        )
                    }.onSuccess {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onMessage("已记录「${fertTarget.name}」施肥")
                        quickFertPlant = null
                    }.onFailure {
                        onMessage(it.message ?: "记录失败")
                    }
                    quickSubmitting = false
                }
            },
        )
    }
}

@Composable
private fun DuePlantRow(
    plant: Plant,
    coverFile: File?,
    subtitle: String,
    actionLabel: String,
    accentColor: Color,
    accentSoft: Color,
    isWater: Boolean,
    onOpen: () -> Unit,
    onQuickAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlantMiniThumb(coverFile = coverFile, contentDescription = plant.name)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = plant.name,
                style = MaterialTheme.typography.titleSmall,
                color = GardenColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            onClick = onQuickAction,
            shape = RoundedCornerShape(18.dp),
            color = accentSoft,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (isWater) Icons.Outlined.WaterDrop else Icons.Outlined.Science,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = accentColor,
                )
            }
        }
    }
}

@Composable
private fun PlantMiniThumb(
    coverFile: File?,
    contentDescription: String,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(GardenColors.SurfaceSecondary),
        contentAlignment = Alignment.Center,
    ) {
        if (coverFile != null) {
            GardenPhoto(
                file = coverFile,
                contentDescription = contentDescription,
                maxPx = 140,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.LocalFlorist,
                contentDescription = null,
                tint = GardenColors.TextMuted.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun MetricCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueColor: Color = GardenColors.TextPrimary,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = GardenColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
