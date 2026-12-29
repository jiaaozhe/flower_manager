package com.flowermanager.ui.screens.detail

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.data.repository.DraftPhotoItem
import com.flowermanager.domain.DateUtils
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.domain.Photo
import com.flowermanager.ui.components.CareCalendarCardContent
import com.flowermanager.ui.components.CareLogDialog
import com.flowermanager.ui.components.CareTrendChart
import com.flowermanager.ui.components.ConfirmDialog
import com.flowermanager.ui.components.DraftPhotoPicker
import com.flowermanager.ui.components.GardenPhoto
import com.flowermanager.ui.components.GroupFooterText
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.HealthBadge
import com.flowermanager.ui.components.LightboxItem
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.NativeNavRow
import com.flowermanager.ui.components.NativeSegmentedControl
import com.flowermanager.ui.components.PhotoLightboxDialog
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.components.SwipeToDeleteRow
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class ReminderPickerTarget { WATER, FERTILIZE }
private enum class DetailTab { CARE, STATS, PROFILE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantDetailScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    plantId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onDeleted: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val plant = snapshot.plantById(plantId)
    val listState = rememberLazyListState()

    var selectedTab by remember { mutableStateOf(DetailTab.CARE) }
    var careSheetType by remember { mutableStateOf<String?>(null) }
    var careSubmitting by remember { mutableStateOf(false) }
    var reminderPickerTarget by remember { mutableStateOf<ReminderPickerTarget?>(null) }
    var moreSheetOpen by remember { mutableStateOf(false) }
    var deletePlantConfirm by remember { mutableStateOf(false) }
    var deletingPlant by remember { mutableStateOf(false) }
    var deletePhotoTarget by remember { mutableStateOf<Photo?>(null) }
    var addPhotoSheetOpen by remember { mutableStateOf(false) }
    var draftPhotos by remember { mutableStateOf<List<DraftPhotoItem>>(emptyList()) }
    var savingPhotos by remember { mutableStateOf(false) }
    var lightboxIndex by remember { mutableStateOf<Int?>(null) }

    val photos = remember(snapshot.photos, plantId) { snapshot.photosFor(plantId) }
    val coverPhoto = remember(snapshot, plantId) { snapshot.coverPhotoFor(plantId) }
    val logs = remember(snapshot.careLogs, plantId) { snapshot.careLogsFor(plantId) }

    val pagerState = rememberPagerState(pageCount = { photos.size.coerceAtLeast(1) })
    val activePhoto = photos.getOrNull(pagerState.currentPage)

    val isHeaderSolid by remember(photos.size) {
        derivedStateOf {
            photos.isEmpty() ||
                listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > 380
        }
    }
    val topBarBg by animateColorAsState(
        targetValue = if (isHeaderSolid) GardenColors.Surface else Color.Transparent,
        animationSpec = tween(180),
        label = "detailTopBarBg",
    )

    Scaffold(
        containerColor = GardenColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (plant != null) {
                Surface(
                    color = GardenColors.Surface,
                    tonalElevation = 0.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                    ) {
                        HorizontalDivider(thickness = 0.5.dp, color = GardenColors.Border)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    careSheetType = GardenConstants.CARE_WATER
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GardenColors.Water,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Outlined.WaterDrop, null, modifier = Modifier.size(17.dp))
                                Text(" 浇水", style = MaterialTheme.typography.labelLarge)
                            }
                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    careSheetType = GardenConstants.CARE_FERTILIZE
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GardenColors.Fertilize,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Icon(Icons.Outlined.Science, null, modifier = Modifier.size(17.dp))
                                Text(" 施肥", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        if (plant == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text("植物不存在", style = MaterialTheme.typography.bodyMedium, color = GardenColors.TextMuted)
            }
            return@Scaffold
        }

        val waterOverdue = DateUtils.isOverdueDate(plant.nextWaterDate)
        val fertOverdue = DateUtils.isOverdueDate(plant.nextFertilizeDate)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(GardenColors.Background),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Immersive Hero Photo Pager
                item {
                    if (photos.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(340.dp)
                                .background(GardenColors.SurfaceSecondary),
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize(),
                            ) { page ->
                                val photo = photos[page]
                                val file = if (snapshot.hasImage(photo.filePath)) {
                                    container.mediaStore.resolveImageFile(photo.filePath)
                                } else {
                                    null
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable { lightboxIndex = page },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (file != null) {
                                        GardenPhoto(
                                            file = file,
                                            contentDescription = photo.stage.ifBlank { plant.name },
                                            maxPx = 1080,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }

                            // Top scrim for legibility of floating icons over light photos
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .align(Alignment.TopCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.42f),
                                                Color.Transparent,
                                            ),
                                        ),
                                    ),
                            )

                            // Bottom overlay pills: stage + cover toggle + pager index
                            val currentPhoto = activePhoto
                            val isCurrentCover = currentPhoto != null && coverPhoto?.id == currentPhoto.id
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.45f),
                                            ),
                                        ),
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (!currentPhoto?.stage.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color.Black.copy(alpha = 0.52f),
                                        ) {
                                            Text(
                                                text = currentPhoto!!.stage,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                    if (currentPhoto != null) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color.Black.copy(alpha = 0.52f),
                                            onClick = {
                                                if (!isCurrentCover) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    scope.launch {
                                                        container.repository.setCoverPhoto(plant.id, currentPhoto.id)
                                                        onMessage("已设为封面")
                                                    }
                                                }
                                            },
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (isCurrentCover) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                                    contentDescription = "封面",
                                                    tint = if (isCurrentCover) Color(0xFFFFD166) else Color.White,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                                Text(
                                                    text = if (isCurrentCover) "封面" else "设封面",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (photos.size > 1) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color.Black.copy(alpha = 0.52f),
                                    ) {
                                        Text(
                                            text = "${pagerState.currentPage + 1} / ${photos.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(top = 56.dp, start = 16.dp, end = 16.dp),
                        ) {
                            GroupedSurface {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            draftPhotos = emptyList()
                                            addPhotoSheetOpen = true
                                        }
                                        .padding(vertical = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocalFlorist,
                                        contentDescription = null,
                                        tint = GardenColors.TextMuted.copy(alpha = 0.45f),
                                        modifier = Modifier.size(28.dp),
                                    )
                                    Text(
                                        text = "添加第一张照片",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = GardenColors.Primary,
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Identity & Segmented Switcher
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = plant.name,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = GardenColors.TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                HealthBadge(plant = plant)
                            }
                            val sub = listOfNotNull(
                                plant.species.takeIf(String::isNotBlank),
                                plant.location.takeIf(String::isNotBlank),
                                "已养 ${DateUtils.daysSince(plant.purchaseDate)} 天",
                            ).joinToString(" · ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodyMedium,
                                color = GardenColors.TextMuted,
                            )
                        }

                        NativeSegmentedControl(
                            options = listOf(
                                DetailTab.CARE to "养护",
                                DetailTab.STATS to "统计",
                                DetailTab.PROFILE to "档案",
                            ),
                            selected = selectedTab,
                            onSelect = { selectedTab = it },
                        )
                    }
                }

                // 3. Tab content
                when (selectedTab) {
                    DetailTab.CARE -> {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SectionHeader("下次提醒")
                                GroupedSurface {
                                    ReminderRow(
                                        label = "下次浇水",
                                        dateText = DateUtils.formatDisplayDate(plant.nextWaterDate).ifBlank { "未设置" },
                                        overdue = waterOverdue,
                                        hasValue = !plant.nextWaterDate.isNullOrBlank(),
                                        onClick = { reminderPickerTarget = ReminderPickerTarget.WATER },
                                        onClear = {
                                            scope.launch {
                                                container.repository.updatePlant(plant.id) { it.copy(nextWaterDate = null) }
                                                onMessage("已清除浇水提醒")
                                            }
                                        },
                                    )
                                    ListHairlineDivider()
                                    ReminderRow(
                                        label = "下次施肥",
                                        dateText = DateUtils.formatDisplayDate(plant.nextFertilizeDate).ifBlank { "未设置" },
                                        overdue = fertOverdue,
                                        hasValue = !plant.nextFertilizeDate.isNullOrBlank(),
                                        onClick = { reminderPickerTarget = ReminderPickerTarget.FERTILIZE },
                                        onClear = {
                                            scope.launch {
                                                container.repository.updatePlant(plant.id) { it.copy(nextFertilizeDate = null) }
                                                onMessage("已清除施肥提醒")
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SectionHeader(if (logs.isNotEmpty()) "养护记录 · ${logs.size}" else "养护记录")
                                GroupedSurface {
                                    if (logs.isEmpty()) {
                                        Text(
                                            text = "暂无记录，点击底部浇水或施肥按钮开始记录",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = GardenColors.TextMuted,
                                            modifier = Modifier.padding(16.dp),
                                        )
                                    } else {
                                        logs.forEachIndexed { index, log ->
                                            SwipeToDeleteRow(
                                                immediate = true,
                                                onDelete = {
                                                    scope.launch {
                                                        container.repository.deleteCareLog(log.id)
                                                        onMessage("已删除记录")
                                                    }
                                                },
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (log.isWater) GardenColors.Water else GardenColors.Fertilize,
                                                            ),
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = buildString {
                                                                append(if (log.isWater) "浇水" else "施肥")
                                                                if (log.fertilizerType.isNotBlank()) {
                                                                    append(" · ${log.fertilizerType}")
                                                                }
                                                            },
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            color = GardenColors.TextPrimary,
                                                        )
                                                        if (log.notes.isNotBlank()) {
                                                            Text(
                                                                text = log.notes,
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = GardenColors.TextMuted,
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = DateUtils.formatDisplayDate(log.date),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = GardenColors.TextMuted,
                                                    )
                                                }
                                            }
                                            if (index < logs.lastIndex) {
                                                ListHairlineDivider(startIndent = 34.dp)
                                            }
                                        }
                                    }
                                }
                                if (logs.isNotEmpty()) {
                                    GroupFooterText("左滑可删除单条记录")
                                }
                            }
                        }
                    }

                    DetailTab.STATS -> {
                        if (logs.isEmpty()) {
                            item {
                                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    GroupedSurface(contentPadding = 24.dp) {
                                        Text(
                                            text = "暂无养护数据，记录一次浇水或施肥后即可查看趋势与月历。",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = GardenColors.TextMuted,
                                        )
                                    }
                                }
                            }
                        } else {
                            item {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SectionHeader("近 30 天趋势")
                                    GroupedSurface(contentPadding = 14.dp) {
                                        CareTrendChart(logs = logs)
                                    }
                                }
                            }
                            item {
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SectionHeader("养护月历")
                                    GroupedSurface(contentPadding = 12.dp) {
                                        CareCalendarCardContent(logs = logs)
                                    }
                                }
                            }
                        }
                    }

                    DetailTab.PROFILE -> {
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SectionHeader("当前状态")
                                    NativeSegmentedControl(
                                        options = GardenConstants.HEALTH_STATUSES.map { it to it },
                                        selected = plant.healthStatus,
                                        onSelect = { status ->
                                            if (plant.healthStatus != status) {
                                                scope.launch {
                                                    container.repository.updatePlant(plant.id) {
                                                        it.copy(healthStatus = status)
                                                    }
                                                    onMessage("状态已改为「$status」")
                                                }
                                            }
                                        },
                                    )
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SectionHeader("基本信息")
                                    GroupedSurface {
                                        val rows = listOf(
                                            "品种" to plant.species.ifBlank { "未填" },
                                            "购买日期" to DateUtils.formatDisplayDate(plant.purchaseDate).ifBlank { "未填" },
                                            "来源" to plant.source.ifBlank { "未填" },
                                            "位置" to plant.location.ifBlank { "未填" },
                                            "初始状态" to plant.initialState.ifBlank { "未填" },
                                        )
                                        rows.forEachIndexed { idx, (label, value) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(label, style = MaterialTheme.typography.bodyMedium, color = GardenColors.TextMuted)
                                                Text(value, style = MaterialTheme.typography.bodyMedium, color = GardenColors.TextPrimary)
                                            }
                                            if (idx < rows.lastIndex) ListHairlineDivider()
                                        }
                                        if (plant.notes.isNotBlank()) {
                                            ListHairlineDivider()
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text("备注", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                                                Text(plant.notes, style = MaterialTheme.typography.bodyMedium, color = GardenColors.TextPrimary)
                                            }
                                        }
                                    }
                                }

                                GroupedSurface {
                                    NativeNavRow(
                                        title = "编辑档案",
                                        leadingIcon = Icons.Outlined.Edit,
                                        onClick = { onEdit(plant.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating / collapsing native overlay top bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(topBarBg)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HeroActionIconButton(
                        onClick = onBack,
                        solid = isHeaderSolid,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "返回",
                            tint = if (isHeaderSolid) GardenColors.TextPrimary else Color.White,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    if (isHeaderSolid) {
                        Text(
                            text = plant.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = GardenColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HeroActionIconButton(
                            onClick = {
                                draftPhotos = emptyList()
                                addPhotoSheetOpen = true
                            },
                            solid = isHeaderSolid,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddAPhoto,
                                contentDescription = "添加照片",
                                tint = if (isHeaderSolid) GardenColors.TextPrimary else Color.White,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        HeroActionIconButton(
                            onClick = { moreSheetOpen = true },
                            solid = isHeaderSolid,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = "更多操作",
                                tint = if (isHeaderSolid) GardenColors.TextPrimary else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                if (isHeaderSolid) {
                    HorizontalDivider(thickness = 0.5.dp, color = GardenColors.Border)
                }
            }
        }

        // Native Action Sheet for More options (replaces exposed red trash icon in header)
        if (moreSheetOpen) {
            ModalBottomSheet(
                onDismissRequest = { moreSheetOpen = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = GardenColors.Surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GroupedSurface {
                        NativeNavRow(
                            title = "添加照片",
                            leadingIcon = Icons.Outlined.AddAPhoto,
                            showChevron = false,
                            onClick = {
                                moreSheetOpen = false
                                draftPhotos = emptyList()
                                addPhotoSheetOpen = true
                            },
                        )
                        if (activePhoto != null) {
                            ListHairlineDivider(startIndent = 58.dp)
                            NativeNavRow(
                                title = "设为封面照片",
                                leadingIcon = Icons.Outlined.StarBorder,
                                showChevron = false,
                                onClick = {
                                    moreSheetOpen = false
                                    scope.launch {
                                        container.repository.setCoverPhoto(plant.id, activePhoto.id)
                                        onMessage("已设为封面")
                                    }
                                },
                            )
                            ListHairlineDivider(startIndent = 58.dp)
                            NativeNavRow(
                                title = "删除当前照片",
                                leadingIcon = Icons.Outlined.DeleteOutline,
                                iconTint = GardenColors.Destructive,
                                iconBg = GardenColors.DestructiveSoft,
                                showChevron = false,
                                onClick = {
                                    moreSheetOpen = false
                                    deletePhotoTarget = activePhoto
                                },
                            )
                        }
                        ListHairlineDivider(startIndent = 58.dp)
                        NativeNavRow(
                            title = "编辑植物档案",
                            leadingIcon = Icons.Outlined.Edit,
                            showChevron = false,
                            onClick = {
                                moreSheetOpen = false
                                onEdit(plant.id)
                            },
                        )
                    }

                    GroupedSurface {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    moreSheetOpen = false
                                    deletePlantConfirm = true
                                }
                                .padding(vertical = 15.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "删除这盆植物",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = GardenColors.Destructive,
                            )
                        }
                    }
                }
            }
        }

        val activeCareType = careSheetType
        if (activeCareType != null) {
            CareLogDialog(
                initialType = activeCareType,
                title = "${if (activeCareType == GardenConstants.CARE_WATER) "浇水" else "施肥"} · ${plant.name}",
                fertilizers = snapshot.fertilizers,
                submitting = careSubmitting,
                onDismiss = { careSheetType = null },
                onSubmit = { type, date, notes, fertType ->
                    careSubmitting = true
                    scope.launch {
                        runCatching {
                            container.repository.logCare(
                                plantIds = listOf(plant.id),
                                careType = type,
                                date = date,
                                notes = notes,
                                fertilizerType = fertType,
                            )
                        }.onSuccess {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onMessage("已记录${if (type == GardenConstants.CARE_WATER) "浇水" else "施肥"}")
                            careSheetType = null
                        }.onFailure {
                            onMessage(it.message ?: "记录失败")
                        }
                        careSubmitting = false
                    }
                },
            )
        }

        val pickerTarget = reminderPickerTarget
        if (pickerTarget != null) {
            val currentRaw = if (pickerTarget == ReminderPickerTarget.WATER) {
                plant.nextWaterDate
            } else {
                plant.nextFertilizeDate
            }
            val initialMillis = (DateUtils.parseLocalDate(currentRaw) ?: LocalDate.now())
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
            val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
            DatePickerDialog(
                onDismissRequest = { reminderPickerTarget = null },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val selected = pickerState.selectedDateMillis?.let { millis ->
                                Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            }
                            scope.launch {
                                container.repository.updatePlant(plant.id) { cur ->
                                    if (pickerTarget == ReminderPickerTarget.WATER) {
                                        cur.copy(nextWaterDate = selected?.let(DateUtils::formatDate))
                                    } else {
                                        cur.copy(nextFertilizeDate = selected?.let(DateUtils::formatDate))
                                    }
                                }
                                onMessage("提醒已更新")
                            }
                            reminderPickerTarget = null
                        },
                    ) { Text("确定") }
                },
                dismissButton = {
                    TextButton(onClick = { reminderPickerTarget = null }) { Text("取消") }
                },
            ) {
                DatePicker(state = pickerState)
            }
        }

        if (addPhotoSheetOpen) {
            ModalBottomSheet(
                onDismissRequest = { if (!savingPhotos) addPhotoSheetOpen = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = GardenColors.Surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text("添加照片", style = MaterialTheme.typography.titleLarge)
                    DraftPhotoPicker(
                        container = container,
                        drafts = draftPhotos,
                        onDraftsChange = { draftPhotos = it },
                        stages = snapshot.settings.photoStages,
                        showStagePicker = true,
                        onError = onMessage,
                    )
                    Button(
                        onClick = {
                            if (draftPhotos.isEmpty() || savingPhotos) return@Button
                            savingPhotos = true
                            scope.launch {
                                runCatching {
                                    container.repository.addPhotos(plant.id, draftPhotos)
                                }.onSuccess { added ->
                                    onMessage("已保存 ${added.size} 张照片")
                                    draftPhotos = emptyList()
                                    addPhotoSheetOpen = false
                                }.onFailure {
                                    onMessage(it.message ?: "保存失败")
                                }
                                savingPhotos = false
                            }
                        },
                        enabled = draftPhotos.isNotEmpty() && !savingPhotos,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (savingPhotos) "保存中..." else "保存 (${draftPhotos.size})")
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        if (deletePlantConfirm) {
            ConfirmDialog(
                title = "删除植物",
                message = "确定删除「${plant.name}」及其全部记录和照片？",
                confirmText = "删除",
                danger = true,
                loading = deletingPlant,
                onDismiss = { deletePlantConfirm = false },
                onConfirm = {
                    deletingPlant = true
                    scope.launch {
                        runCatching { container.repository.deletePlant(plant.id) }
                            .onSuccess {
                                deletePlantConfirm = false
                                onMessage("已删除")
                                onDeleted()
                            }.onFailure {
                                onMessage(it.message ?: "删除失败")
                                deletingPlant = false
                            }
                    }
                },
            )
        }

        val photoToDelete = deletePhotoTarget
        if (photoToDelete != null) {
            ConfirmDialog(
                title = "删除照片",
                message = "确定删除这张照片？",
                confirmText = "删除",
                danger = true,
                onDismiss = { deletePhotoTarget = null },
                onConfirm = {
                    scope.launch {
                        container.repository.deletePhoto(photoToDelete.id)
                        deletePhotoTarget = null
                        onMessage("照片已删除")
                    }
                },
            )
        }

        val activeLightbox = lightboxIndex
        if (activeLightbox != null) {
            val lightboxItems = photos.mapNotNull { photo ->
                if (!snapshot.hasImage(photo.filePath)) return@mapNotNull null
                val f = container.mediaStore.resolveImageFile(photo.filePath) ?: return@mapNotNull null
                LightboxItem(
                    file = f,
                    title = photo.stage.ifBlank { plant.name },
                    subtitle = listOfNotNull(
                        DateUtils.formatDisplayDate(photo.takenAt).takeIf(String::isNotBlank),
                        photo.caption.takeIf(String::isNotBlank),
                    ).joinToString(" · "),
                )
            }
            PhotoLightboxDialog(
                items = lightboxItems,
                initialIndex = activeLightbox,
                onDismiss = { lightboxIndex = null },
            )
        }
    }
}

@Composable
private fun HeroActionIconButton(
    onClick: () -> Unit,
    solid: Boolean,
    content: @Composable () -> Unit,
) {
    val bg = if (solid) Color.Transparent else Color.Black.copy(alpha = 0.34f)
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun ReminderRow(
    label: String,
    dateText: String,
    overdue: Boolean,
    hasValue: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = GardenColors.TextPrimary)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = if (overdue) "$dateText · 已超期" else dateText,
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    overdue -> GardenColors.Destructive
                    hasValue -> GardenColors.TextPrimary
                    else -> GardenColors.TextMuted
                },
            )
            if (hasValue) {
                IconButton(onClick = onClear, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "清除",
                        tint = GardenColors.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
