package com.flowermanager.ui.screens.detail

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.flowermanager.ui.components.FertilizeIcon
import com.flowermanager.ui.components.GardenPhoto
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.HealthBadge
import com.flowermanager.ui.components.LightboxItem
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.PhotoLightboxDialog
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class ReminderPickerTarget { WATER, FERTILIZE }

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

    var careSheetType by remember { mutableStateOf<String?>(null) }
    var careSubmitting by remember { mutableStateOf(false) }
    var reminderPickerTarget by remember { mutableStateOf<ReminderPickerTarget?>(null) }
    var deletePlantConfirm by remember { mutableStateOf(false) }
    var deletingPlant by remember { mutableStateOf(false) }
    var deletePhotoTarget by remember { mutableStateOf<Photo?>(null) }
    var addPhotoSheetOpen by remember { mutableStateOf(false) }
    var draftPhotos by remember { mutableStateOf<List<DraftPhotoItem>>(emptyList()) }
    var savingPhotos by remember { mutableStateOf(false) }
    var lightboxIndex by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        containerColor = GardenColors.Background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GardenColors.Background,
                    scrolledContainerColor = GardenColors.Background,
                    titleContentColor = GardenColors.TextPrimary,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    if (plant != null) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = plant.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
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
                                style = MaterialTheme.typography.bodySmall,
                                color = GardenColors.TextMuted,
                                maxLines = 1,
                            )
                        }
                    }
                },
                actions = {
                    if (plant != null) {
                        IconButton(onClick = { onEdit(plant.id) }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "编辑", tint = GardenColors.TextPrimary)
                        }
                        IconButton(onClick = { deletePlantConfirm = true }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "删除",
                                tint = GardenColors.Destructive,
                            )
                        }
                    }
                },
            )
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

        val photos = remember(snapshot.photos, plantId) { snapshot.photosFor(plantId) }
        val coverPhoto = remember(snapshot, plantId) { snapshot.coverPhotoFor(plantId) }
        val logs = remember(snapshot.careLogs, plantId) { snapshot.careLogsFor(plantId) }
        val waterOverdue = DateUtils.isOverdueDate(plant.nextWaterDate)
        val fertOverdue = DateUtils.isOverdueDate(plant.nextFertilizeDate)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Photos section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = if (photos.isNotEmpty()) "照片 · ${photos.size}" else "照片",
                        trailing = {
                            TextButton(
                                onClick = {
                                    draftPhotos = emptyList()
                                    addPhotoSheetOpen = true
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text("添加", color = GardenColors.Primary)
                            }
                        },
                    )
                    if (photos.isEmpty()) {
                        GroupedSurface(contentPadding = 16.dp) {
                            Text(
                                text = "暂无照片",
                                style = MaterialTheme.typography.bodySmall,
                                color = GardenColors.TextMuted,
                            )
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(photos, key = { _, p -> p.id }) { index, photo ->
                                val file = if (snapshot.hasImage(photo.filePath)) {
                                    container.mediaStore.resolveImageFile(photo.filePath)
                                } else {
                                    null
                                }
                                val isCover = coverPhoto?.id == photo.id
                                Surface(
                                    modifier = Modifier
                                        .size(width = 148.dp, height = 192.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { lightboxIndex = index },
                                    shape = RoundedCornerShape(14.dp),
                                    color = GardenColors.SurfaceSecondary,
                                    border = BorderStroke(
                                        width = if (isCover) 2.dp else 0.5.dp,
                                        color = if (isCover) GardenColors.Primary else GardenColors.Border,
                                    ),
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        if (file != null) {
                                            GardenPhoto(
                                                file = file,
                                                contentDescription = photo.stage.ifBlank { plant.name },
                                                maxPx = 420,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }

                                        if (photo.stage.isNotBlank()) {
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(8.dp),
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color.Black.copy(alpha = 0.55f),
                                            ) {
                                                Text(
                                                    text = photo.stage,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .background(Color.Black.copy(alpha = 0.48f))
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        scope.launch {
                                                            container.repository.setCoverPhoto(plant.id, photo.id)
                                                            onMessage("已设为封面")
                                                        }
                                                    }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (isCover) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                                    contentDescription = "封面",
                                                    tint = if (isCover) Color(0xFFFFD166) else Color.White,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                                Text(
                                                    text = if (isCover) " 封面" else " 设封面",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                )
                                            }

                                            IconButton(
                                                onClick = { deletePhotoTarget = photo },
                                                modifier = Modifier.size(26.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DeleteOutline,
                                                    contentDescription = "删除照片",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Quick actions
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                        Icon(Icons.Outlined.WaterDrop, null, modifier = Modifier.size(16.dp))
                        Text(" 浇水")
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
                        FertilizeIcon(fontSize = 15.sp)
                        Text(" 施肥")
                    }
                }
            }

            // 3. Reminders
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("提醒")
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

            // 4. Care timeline
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(if (logs.isNotEmpty()) "养护记录 · ${logs.size}" else "养护记录")
                    GroupedSurface {
                        if (logs.isEmpty()) {
                            Text(
                                text = "暂无记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = GardenColors.TextMuted,
                                modifier = Modifier.padding(16.dp),
                            )
                        } else {
                            logs.forEachIndexed { index, log ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (log.isWater) GardenColors.Water else GardenColors.Fertilize,
                                            ),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = buildString {
                                                append(if (log.isWater) "浇水" else "施肥")
                                                if (log.fertilizerSummary.isNotBlank()) {
                                                    append(" · ${log.fertilizerSummary}")
                                                }
                                            },
                                            style = MaterialTheme.typography.titleSmall,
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
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GardenColors.TextMuted,
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                container.repository.deleteCareLog(log.id)
                                                onMessage("已删除记录")
                                            }
                                        },
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "删除记录",
                                            tint = GardenColors.TextMuted,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                if (index < logs.lastIndex) {
                                    ListHairlineDivider()
                                }
                            }
                        }
                    }
                }
            }

            // 5. Stats (trend + inline-expandable calendar)
            if (logs.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("养护统计")
                        GroupedSurface(contentPadding = 14.dp) {
                            CareTrendChart(logs = logs)
                            Spacer(Modifier.height(14.dp))
                            ListHairlineDivider(startIndent = 0.dp)
                            Spacer(Modifier.height(10.dp))
                            CareCalendarCardContent(logs = logs)
                        }
                    }
                }
            }

            // 6. Basic archive + inline status
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("档案")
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
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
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
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("备注", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                                Text(plant.notes, style = MaterialTheme.typography.bodyMedium, color = GardenColors.TextPrimary)
                            }
                        }

                        ListHairlineDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("状态", style = MaterialTheme.typography.bodyMedium, color = GardenColors.TextMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GardenConstants.HEALTH_STATUSES.forEach { status ->
                                    FilterChip(
                                        selected = plant.healthStatus == status,
                                        onClick = {
                                            if (plant.healthStatus != status) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                scope.launch {
                                                    container.repository.updatePlant(plant.id) {
                                                        it.copy(healthStatus = status)
                                                    }
                                                    onMessage("状态已改为「$status」")
                                                }
                                            }
                                        },
                                        label = { Text(status) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = GardenColors.PrimarySoft,
                                            selectedLabelColor = GardenColors.Primary,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Single-level care log bottom sheet
        val activeCareType = careSheetType
        if (activeCareType != null) {
            CareLogDialog(
                initialType = activeCareType,
                title = "${if (activeCareType == GardenConstants.CARE_WATER) "浇水" else "施肥"} · ${plant.name}",
                fertilizers = snapshot.fertilizers,
                submitting = careSubmitting,
                onDismiss = { careSheetType = null },
                onSubmit = { type, date, notes, fertTypes ->
                    careSubmitting = true
                    scope.launch {
                        runCatching {
                            container.repository.logCare(
                                plantIds = listOf(plant.id),
                                careType = type,
                                date = date,
                                notes = notes,
                                fertilizerTypes = fertTypes,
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

        // Single-level reminder date picker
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

        // Single-level add photo bottom sheet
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
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = GardenColors.TextPrimary)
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
