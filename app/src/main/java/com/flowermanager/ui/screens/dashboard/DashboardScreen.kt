package com.flowermanager.ui.screens.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.domain.DateUtils
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.ui.components.CareCalendarCardContent
import com.flowermanager.ui.components.GardenPhoto
import com.flowermanager.ui.components.GardenSkeleton
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch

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
    val stats = remember(snapshot) { snapshot.computeStats() }
    val recentLogs = remember(snapshot) { snapshot.recentCareLogs(5) }
    val dueWater = remember(snapshot) { snapshot.dueWaterPlants() }
    val dueFert = remember(snapshot) { snapshot.dueFertilizePlants() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(GardenColors.Background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = statusTop + 16.dp,
            bottom = navBottom + 168.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Text(
                text = "花卉管家",
                style = MaterialTheme.typography.headlineMedium,
                color = GardenColors.TextPrimary,
            )
        }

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
                            text = "点击添加第一盆花，或在设置中从 WebDAV 恢复",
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
                        label = if (stats.monthWater > 0) "浇水 · 本月${stats.monthWater}" else "浇水",
                        valueColor = GardenColors.Water,
                        modifier = Modifier.weight(1f),
                    )
                    MetricCell(
                        value = stats.totalFertilize.toString(),
                        label = if (stats.monthFertilize > 0) "施肥 · 本月${stats.monthFertilize}" else "施肥",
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

        // 2. Due Care (compact v0.1 summary card)
        if (dueWater.isNotEmpty() || dueFert.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("待养护")
                    GroupedSurface {
                        if (dueWater.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPlant(dueWater.first().id) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${dueWater.size} 盆待浇水",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = GardenColors.Water,
                                    )
                                    Text(
                                        text = dueWater.take(3).joinToString("、") { it.name },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GardenColors.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            runCatching {
                                                container.repository.logCare(
                                                    plantIds = dueWater.map { it.id },
                                                    careType = GardenConstants.CARE_WATER,
                                                )
                                            }.onSuccess {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onMessage("已记录 ${dueWater.size} 盆浇水")
                                            }.onFailure {
                                                onMessage(it.message ?: "记录失败")
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = GardenColors.Water,
                                        contentColor = Color.White,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                ) {
                                    Text("浇水", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        if (dueWater.isNotEmpty() && dueFert.isNotEmpty()) {
                            ListHairlineDivider()
                        }
                        if (dueFert.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenPlant(dueFert.first().id) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${dueFert.size} 盆待施肥",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = GardenColors.Fertilize,
                                    )
                                    Text(
                                        text = dueFert.take(3).joinToString("、") { it.name },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GardenColors.TextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                TextButton(onClick = { onOpenPlant(dueFert.first().id) }) {
                                    Text("查看", color = GardenColors.Fertilize)
                                }
                            }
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
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(GardenColors.SurfaceSecondary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (coverFile != null) {
                                        GardenPhoto(
                                            file = coverFile,
                                            contentDescription = snapshot.plantName(log.plantId),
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
                                            if (log.fertilizerSummary.isNotBlank()) {
                                                append(" · ${log.fertilizerSummary}")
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
                            }

                            if (index < recentLogs.lastIndex) {
                                ListHairlineDivider(startIndent = 68.dp)
                            }
                        }
                    }
                }
            }
        }

        // 4. Care Calendar (with inline day expansion)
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
