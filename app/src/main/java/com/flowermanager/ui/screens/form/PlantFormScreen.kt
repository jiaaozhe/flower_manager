package com.flowermanager.ui.screens.form

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.data.repository.DraftPhotoItem
import com.flowermanager.domain.DateUtils
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.ui.components.DraftPhotoPicker
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.NativeInlineInputRow
import com.flowermanager.ui.components.NativeNavRow
import com.flowermanager.ui.components.NativeSegmentedControl
import com.flowermanager.ui.components.NativeSubPageTopBar
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private enum class FormDateField { PURCHASE, NEXT_WATER, NEXT_FERT }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlantFormScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    editPlantId: Long?,
    onCancel: () -> Unit,
    onSaved: (Long) -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val isEdit = editPlantId != null
    val existing = remember(snapshot.plants, editPlantId) {
        editPlantId?.let(snapshot::plantById)
    }
    val knownSpecies = remember(snapshot.plants) { snapshot.knownSpecies() }

    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var species by remember(existing?.id) { mutableStateOf(existing?.species ?: "") }
    var purchaseDate by remember(existing?.id) {
        mutableStateOf(DateUtils.parseLocalDate(existing?.purchaseDate))
    }
    var source by remember(existing?.id) { mutableStateOf(existing?.source ?: "") }
    var initialState by remember(existing?.id) { mutableStateOf(existing?.initialState ?: "") }
    var location by remember(existing?.id) { mutableStateOf(existing?.location ?: "") }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes ?: "") }
    var healthStatus by remember(existing?.id) {
        mutableStateOf(existing?.healthStatus?.ifBlank { GardenConstants.HEALTH_HEALTHY } ?: GardenConstants.HEALTH_HEALTHY)
    }
    var nextWaterDate by remember(existing?.id) {
        mutableStateOf(DateUtils.parseLocalDate(existing?.nextWaterDate))
    }
    var nextFertilizeDate by remember(existing?.id) {
        mutableStateOf(DateUtils.parseLocalDate(existing?.nextFertilizeDate))
    }
    var draftPhotos by remember { mutableStateOf<List<DraftPhotoItem>>(emptyList()) }
    var activeDateField by remember { mutableStateOf<FormDateField?>(null) }
    var submitting by remember { mutableStateOf(false) }

    fun submitForm() {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            nameError = "名称不能为空"
            return
        }
        if (submitting) return
        submitting = true
        scope.launch {
            runCatching {
                if (editPlantId != null) {
                    container.repository.updatePlant(editPlantId) { cur ->
                        cur.copy(
                            name = trimmed,
                            species = species.trim(),
                            purchaseDate = (purchaseDate ?: LocalDate.now()).let(DateUtils::formatDate),
                            source = source,
                            initialState = initialState,
                            location = location.trim(),
                            notes = notes.trim(),
                            healthStatus = healthStatus,
                            nextWaterDate = nextWaterDate?.let(DateUtils::formatDate),
                            nextFertilizeDate = nextFertilizeDate?.let(DateUtils::formatDate),
                        )
                    }
                } else {
                    container.repository.createPlant(
                        name = trimmed,
                        species = species.trim(),
                        purchaseDate = purchaseDate?.let(DateUtils::formatDate),
                        source = source,
                        initialState = initialState,
                        location = location.trim(),
                        notes = notes.trim(),
                        healthStatus = healthStatus,
                        draftPhotos = draftPhotos,
                    )
                }
            }.onSuccess { saved ->
                onMessage(if (isEdit) "已保存" else "已添加")
                onSaved(saved.id)
            }.onFailure { err ->
                onMessage(err.message ?: "保存失败")
                submitting = false
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = GardenColors.Background,
        topBar = {
            NativeSubPageTopBar(
                title = if (isEdit) "编辑植物" else "添加植物",
                onBack = { if (!submitting) onCancel() },
                scrollBehavior = scrollBehavior,
                navigationIcon = Icons.Outlined.Close,
                navigationDescription = "关闭",
                actions = {
                    TextButton(
                        onClick = { submitForm() },
                        enabled = !submitting,
                    ) {
                        Text(
                            text = if (submitting) "保存中" else "保存",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = GardenColors.Primary,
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
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (!isEdit) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("照片")
                        GroupedSurface(contentPadding = 14.dp) {
                            DraftPhotoPicker(
                                container = container,
                                drafts = draftPhotos,
                                onDraftsChange = { draftPhotos = it },
                                stages = snapshot.settings.photoStages,
                                showStagePicker = true,
                                onError = onMessage,
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("基本信息")
                    GroupedSurface {
                        NativeInlineInputRow(
                            label = "名称 *",
                            value = name,
                            onValueChange = {
                                name = it
                                if (nameError != null) nameError = null
                            },
                            placeholder = "例如：果汁阳台",
                            errorText = nameError,
                        )
                        ListHairlineDivider()
                        NativeInlineInputRow(
                            label = "品种",
                            value = species,
                            onValueChange = { species = it },
                            placeholder = "例如：月季、蝴蝶兰",
                        )
                        if (knownSpecies.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(knownSpecies) { suggestion ->
                                    SuggestionChip(
                                        onClick = { species = suggestion },
                                        label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                            }
                        }
                        ListHairlineDivider()
                        FormDateRow(
                            label = "购买日期",
                            value = purchaseDate,
                            placeholder = DateUtils.formatDate(LocalDate.now()),
                            onPick = { activeDateField = FormDateField.PURCHASE },
                            onClear = { purchaseDate = null },
                        )
                        ListHairlineDivider()
                        NativeInlineInputRow(
                            label = "位置",
                            value = location,
                            onValueChange = { location = it },
                            placeholder = "例如：南阳台、客厅窗台",
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("来源与备注")
                    GroupedSurface {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("来源", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                GardenConstants.SOURCES.forEach { option ->
                                    FilterChip(
                                        selected = source == option,
                                        onClick = { source = if (source == option) "" else option },
                                        label = { Text(option) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = GardenColors.PrimarySoft,
                                            selectedLabelColor = GardenColors.Primary,
                                        ),
                                    )
                                }
                            }
                        }
                        ListHairlineDivider()
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("初始状态", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GardenConstants.INITIAL_STATES.forEach { state ->
                                    FilterChip(
                                        selected = initialState == state,
                                        onClick = { initialState = if (initialState == state) "" else state },
                                        label = { Text(state) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = GardenColors.PrimarySoft,
                                            selectedLabelColor = GardenColors.Primary,
                                        ),
                                    )
                                }
                            }
                        }
                        ListHairlineDivider()
                        NativeInlineInputRow(
                            label = "备注",
                            value = notes,
                            onValueChange = { notes = it },
                            placeholder = "配土、习性或其他记录",
                            singleLine = false,
                            minLines = 2,
                            maxLines = 4,
                        )
                    }
                }
            }

            if (isEdit) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("状态与提醒")
                        GroupedSurface {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("健康状态", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                                NativeSegmentedControl(
                                    options = GardenConstants.HEALTH_STATUSES.map { it to it },
                                    selected = healthStatus,
                                    onSelect = { healthStatus = it },
                                )
                            }
                            ListHairlineDivider()
                            FormDateRow(
                                label = "下次浇水",
                                value = nextWaterDate,
                                placeholder = "未设置",
                                onPick = { activeDateField = FormDateField.NEXT_WATER },
                                onClear = { nextWaterDate = null },
                            )
                            ListHairlineDivider()
                            FormDateRow(
                                label = "下次施肥",
                                value = nextFertilizeDate,
                                placeholder = "未设置",
                                onPick = { activeDateField = FormDateField.NEXT_FERT },
                                onClear = { nextFertilizeDate = null },
                            )
                        }
                    }
                }
            }
        }
    }

    val field = activeDateField
    if (field != null) {
        val current = when (field) {
            FormDateField.PURCHASE -> purchaseDate
            FormDateField.NEXT_WATER -> nextWaterDate
            FormDateField.NEXT_FERT -> nextFertilizeDate
        }
        val initialMillis = (current ?: LocalDate.now())
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { activeDateField = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = pickerState.selectedDateMillis?.let { millis ->
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        when (field) {
                            FormDateField.PURCHASE -> purchaseDate = selected
                            FormDateField.NEXT_WATER -> nextWaterDate = selected
                            FormDateField.NEXT_FERT -> nextFertilizeDate = selected
                        }
                        activeDateField = null
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { activeDateField = null }) { Text("取消") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun FormDateRow(
    label: String,
    value: LocalDate?,
    placeholder: String,
    onPick: () -> Unit,
    onClear: () -> Unit,
) {
    NativeNavRow(
        title = label,
        onClick = onPick,
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = value?.let(DateUtils::formatDate) ?: placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (value != null) GardenColors.TextPrimary else GardenColors.TextMuted,
                )
                if (value != null) {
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
        },
    )
}
