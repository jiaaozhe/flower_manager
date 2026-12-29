package com.flowermanager.ui.screens.fertilizers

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowermanager.AppContainer
import com.flowermanager.data.repository.DraftPhotoItem
import com.flowermanager.domain.Fertilizer
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.ui.components.ConfirmDialog
import com.flowermanager.ui.components.DraftPhotoPicker
import com.flowermanager.ui.components.FertilizeIcon
import com.flowermanager.ui.components.FertilizerTagPill
import com.flowermanager.ui.components.GardenPhoto
import com.flowermanager.ui.components.GardenSkeleton
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.LightboxItem
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.PhotoLightboxDialog
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.io.File

private val TAG_SPLIT_REGEX = Regex("[，,、\\s]+")

private fun parseCustomTags(raw: String): List<String> =
    raw.split(TAG_SPLIT_REGEX)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FertilizersScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val usageCounts = remember(snapshot.careLogs) { snapshot.fertilizerUsageCounts() }

    var editorOpen by remember { mutableStateOf(false) }
    var editingTarget by remember { mutableStateOf<Fertilizer?>(null) }
    var deleteTarget by remember { mutableStateOf<Fertilizer?>(null) }
    var previewItem by remember { mutableStateOf<LightboxItem?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(GardenColors.Background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = statusTop + 16.dp,
            bottom = navBottom + 104.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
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
                        text = "肥料",
                        style = MaterialTheme.typography.headlineMedium,
                        color = GardenColors.TextPrimary,
                    )
                    if (snapshot.isLoaded && snapshot.fertilizers.isNotEmpty()) {
                        Text(
                            text = snapshot.fertilizers.size.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            color = GardenColors.TextMuted,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                }
                TextButton(
                    onClick = {
                        editingTarget = null
                        editorOpen = true
                    },
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(" 添加", color = GardenColors.Primary)
                }
            }
        }

        item {
            if (!snapshot.isLoaded) {
                GardenSkeleton(modifier = Modifier.fillMaxWidth().height(240.dp))
            } else if (snapshot.fertilizers.isEmpty()) {
                GroupedSurface(contentPadding = 24.dp) {
                    Text(
                        text = "暂无肥料，点击右上角添加",
                        style = MaterialTheme.typography.bodyMedium,
                        color = GardenColors.TextMuted,
                    )
                }
            } else {
                GroupedSurface {
                    snapshot.fertilizers.forEachIndexed { index, fert ->
                        val imgFile = if (snapshot.hasImage(fert.photoPath)) {
                            container.mediaStore.resolveImageFile(fert.photoPath)
                        } else {
                            null
                        }
                        val count = usageCounts[fert.name] ?: 0
                        val hasTags = fert.dilutionRatio.isNotBlank() || fert.tags.isNotEmpty()
                        val hasNotes = fert.notes.isNotBlank()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editingTarget = fert
                                    editorOpen = true
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = if (hasTags || hasNotes) Alignment.Top else Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (imgFile != null) {
                                GardenPhoto(
                                    file = imgFile,
                                    contentDescription = fert.name,
                                    maxPx = 140,
                                    modifier = Modifier
                                        .padding(top = if (hasTags || hasNotes) 2.dp else 0.dp)
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GardenColors.SurfaceSecondary)
                                        .clickable {
                                            previewItem = LightboxItem(file = imgFile, title = fert.name)
                                        },
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .padding(top = if (hasTags || hasNotes) 2.dp else 0.dp)
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(GardenColors.FertilizeSoft),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    FertilizeIcon(fontSize = 20.sp)
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = fert.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = GardenColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (count > 0) {
                                        Text(
                                            text = "· 用过 $count 次",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = GardenColors.TextMuted,
                                            maxLines = 1,
                                        )
                                    }
                                }

                                if (hasTags) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        if (fert.dilutionRatio.isNotBlank()) {
                                            FertilizerTagPill(text = fert.dilutionRatio, accent = true)
                                        }
                                        fert.tags.forEach { tag ->
                                            FertilizerTagPill(text = tag, accent = false)
                                        }
                                    }
                                }

                                if (hasNotes) {
                                    Text(
                                        text = fert.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GardenColors.TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            IconButton(
                                onClick = { deleteTarget = fert },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "删除 ${fert.name}",
                                    tint = GardenColors.TextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        if (index < snapshot.fertilizers.lastIndex) {
                            ListHairlineDivider(startIndent = 70.dp)
                        }
                    }
                }
            }
        }
    }

    if (editorOpen) {
        val current = editingTarget
        val existingPhotoFile = remember(current?.photoPath, snapshot.existingImages) {
            if (current != null && snapshot.hasImage(current.photoPath)) {
                container.mediaStore.resolveImageFile(current.photoPath)
            } else {
                null
            }
        }
        FertilizerEditorSheet(
            container = container,
            editing = current,
            existingPhotoFile = existingPhotoFile,
            existingNames = snapshot.fertilizers
                .filter { it.id != current?.id }
                .map { it.name }
                .toSet(),
            onDismiss = { editorOpen = false },
            onSaved = { msg ->
                editorOpen = false
                onMessage(msg)
            },
            onError = onMessage,
        )
    }

    val target = deleteTarget
    if (target != null) {
        ConfirmDialog(
            title = "删除肥料",
            message = "确定删除「${target.name}」？历史施肥记录会保留。",
            confirmText = "删除",
            danger = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                scope.launch {
                    container.repository.deleteFertilizer(target.id)
                    deleteTarget = null
                    onMessage("已删除")
                }
            },
        )
    }

    val activePreview = previewItem
    if (activePreview != null) {
        PhotoLightboxDialog(
            items = listOf(activePreview),
            initialIndex = 0,
            onDismiss = { previewItem = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FertilizerEditorSheet(
    container: AppContainer,
    editing: Fertilizer?,
    existingPhotoFile: File?,
    existingNames: Set<String>,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val isEdit = editing != null

    var name by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
    var nameError by remember(editing?.id) { mutableStateOf<String?>(null) }
    var dilutionRatio by remember(editing?.id) { mutableStateOf(editing?.dilutionRatio ?: "") }
    var selectedTags by remember(editing?.id) { mutableStateOf(editing?.tags ?: emptyList()) }
    var customTagInput by remember(editing?.id) { mutableStateOf("") }
    var notes by remember(editing?.id) { mutableStateOf(editing?.notes ?: "") }
    var draftPhotos by remember(editing?.id) { mutableStateOf<List<DraftPhotoItem>>(emptyList()) }
    var removeExistingPhoto by remember(editing?.id) { mutableStateOf(false) }
    var submitting by remember(editing?.id) { mutableStateOf(false) }

    val tagOptions = remember(selectedTags) {
        (GardenConstants.FERTILIZER_EFFECT_SUGGESTIONS + selectedTags).distinct()
    }

    fun appendCustomTags() {
        val parsed = parseCustomTags(customTagInput)
        if (parsed.isNotEmpty()) {
            selectedTags = (selectedTags + parsed).distinct()
            customTagInput = ""
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!submitting) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GardenColors.Surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (isEdit) "编辑肥料" else "添加肥料",
                style = MaterialTheme.typography.titleLarge,
                color = GardenColors.TextPrimary,
            )

            if (existingPhotoFile != null && !removeExistingPhoto && draftPhotos.isEmpty()) {
                Surface(
                    modifier = Modifier.size(width = 96.dp, height = 112.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = GardenColors.SurfaceMuted,
                    border = BorderStroke(1.dp, GardenColors.Border),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        GardenPhoto(
                            file = existingPhotoFile,
                            contentDescription = name,
                            maxPx = 320,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(24.dp),
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.6f),
                        ) {
                            IconButton(
                                onClick = { removeExistingPhoto = true },
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "移除照片",
                                    modifier = Modifier.size(14.dp),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                }
            }

            DraftPhotoPicker(
                container = container,
                drafts = draftPhotos,
                onDraftsChange = { draftPhotos = it },
                maxPhotos = 1,
                onError = onError,
            )

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (nameError != null) nameError = null
                },
                label = { Text("名称 *") },
                placeholder = { Text("例如：花多多 2 号") },
                isError = nameError != null,
                supportingText = nameError?.let { msg -> { Text(msg) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "适宜比例",
                    style = MaterialTheme.typography.labelMedium,
                    color = GardenColors.TextMuted,
                )
                OutlinedTextField(
                    value = dilutionRatio,
                    onValueChange = { dilutionRatio = it },
                    placeholder = { Text("例如：1:1000、每盆 5g") },
                    singleLine = true,
                    trailingIcon = if (dilutionRatio.isNotEmpty()) {
                        {
                            IconButton(onClick = { dilutionRatio = "" }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "清空比例",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(GardenConstants.FERTILIZER_RATIO_SUGGESTIONS) { preset ->
                        val active = dilutionRatio.trim() == preset
                        FilterChip(
                            selected = active,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                dilutionRatio = if (active) "" else preset
                            },
                            label = { Text(preset) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GardenColors.FertilizeSoft,
                                selectedLabelColor = GardenColors.Fertilize,
                            ),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "作用标签",
                    style = MaterialTheme.typography.labelMedium,
                    color = GardenColors.TextMuted,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    tagOptions.forEach { tag ->
                        val active = tag in selectedTags
                        FilterChip(
                            selected = active,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedTags = if (active) {
                                    selectedTags.filterNot { it == tag }
                                } else {
                                    selectedTags + tag
                                }
                            },
                            label = { Text(tag) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GardenColors.PrimarySoft,
                                selectedLabelColor = GardenColors.Primary,
                            ),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customTagInput,
                        onValueChange = { customTagInput = it },
                        placeholder = { Text("自定义标签，如：高磷钾") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { appendCustomTags() }),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { appendCustomTags() },
                        enabled = customTagInput.isNotBlank(),
                    ) {
                        Text("添加", color = if (customTagInput.isNotBlank()) GardenColors.Primary else GardenColors.TextMuted)
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("备注") },
                placeholder = { Text("用法、频率或注意事项（选填）") },
                singleLine = false,
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "名称不能为空"
                        return@Button
                    }
                    if (trimmed in existingNames) {
                        nameError = "该肥料已存在"
                        return@Button
                    }
                    val finalTags = (selectedTags + parseCustomTags(customTagInput)).distinct()
                    submitting = true
                    scope.launch {
                        runCatching {
                            if (editing != null) {
                                container.repository.updateFertilizer(
                                    id = editing.id,
                                    name = trimmed,
                                    tags = finalTags,
                                    dilutionRatio = dilutionRatio,
                                    notes = notes,
                                    draftPhoto = draftPhotos.firstOrNull(),
                                    removeExistingPhoto = removeExistingPhoto,
                                )
                            } else {
                                container.repository.addFertilizer(
                                    name = trimmed,
                                    tags = finalTags,
                                    dilutionRatio = dilutionRatio,
                                    notes = notes,
                                    draftPhoto = draftPhotos.firstOrNull(),
                                )
                            }
                        }.onSuccess {
                            onSaved(if (isEdit) "已保存" else "已添加")
                        }.onFailure { err ->
                            nameError = err.message ?: "保存失败"
                        }
                        submitting = false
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

            Spacer(Modifier.height(12.dp))
        }
    }
}
