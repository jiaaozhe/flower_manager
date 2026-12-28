package com.flowermanager.ui.screens.form

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.data.repository.DraftPhotoItem
import com.flowermanager.domain.DateUtils
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.ui.components.DatePickerField
import com.flowermanager.ui.components.DraftPhotoPicker
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.time.LocalDate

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
    var submitting by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = GardenColors.Background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = GardenColors.Background,
                    titleContentColor = GardenColors.TextPrimary,
                ),
                navigationIcon = {
                    IconButton(onClick = onCancel, enabled = !submitting) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭")
                    }
                },
                title = {
                    Text(
                        text = if (isEdit) "编辑植物" else "添加植物",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(GardenColors.Background)
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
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
                    GroupedSurface(contentPadding = 16.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = {
                                    name = it
                                    if (nameError != null) nameError = null
                                },
                                label = { Text("名称 *") },
                                isError = nameError != null,
                                supportingText = nameError?.let { msg -> { Text(msg) } },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = species,
                                    onValueChange = { species = it },
                                    label = { Text("品种") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (knownSpecies.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(knownSpecies) { suggestion ->
                                            SuggestionChip(
                                                onClick = { species = suggestion },
                                                label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) },
                                            )
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("购买日期", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                                DatePickerField(
                                    value = purchaseDate,
                                    onChange = { purchaseDate = it },
                                    placeholder = DateUtils.formatDate(LocalDate.now()),
                                    allowClear = true,
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

                            OutlinedTextField(
                                value = location,
                                onValueChange = { location = it },
                                label = { Text("位置") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                label = { Text("备注") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            if (isEdit) {
                                ListHairlineDivider(startIndent = 0.dp)
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("状态", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GardenConstants.HEALTH_STATUSES.forEach { status ->
                                            FilterChip(
                                                selected = healthStatus == status,
                                                onClick = { healthStatus = status },
                                                label = { Text(status) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = GardenColors.PrimarySoft,
                                                    selectedLabelColor = GardenColors.Primary,
                                                ),
                                            )
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("下次浇水", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                                    DatePickerField(
                                        value = nextWaterDate,
                                        onChange = { nextWaterDate = it },
                                        placeholder = "未设置",
                                        allowClear = true,
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("下次施肥", style = MaterialTheme.typography.labelMedium, color = GardenColors.TextMuted)
                                    DatePickerField(
                                        value = nextFertilizeDate,
                                        onChange = { nextFertilizeDate = it },
                                        placeholder = "未设置",
                                        allowClear = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isEmpty()) {
                            nameError = "名称不能为空"
                            return@Button
                        }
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
                    },
                    enabled = !submitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(if (submitting) "保存中..." else "保存")
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
