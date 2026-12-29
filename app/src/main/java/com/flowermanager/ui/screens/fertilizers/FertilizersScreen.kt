package com.flowermanager.ui.screens.fertilizers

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.data.repository.DraftPhotoItem
import com.flowermanager.domain.Fertilizer
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.ui.components.ConfirmDialog
import com.flowermanager.ui.components.DraftPhotoPicker
import com.flowermanager.ui.components.GardenPhoto
import com.flowermanager.ui.components.GardenSkeleton
import com.flowermanager.ui.components.GroupFooterText
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.LightboxItem
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.NativeLargeTopBar
import com.flowermanager.ui.components.PhotoLightboxDialog
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.components.SwipeToDeleteRow
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FertilizersScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val usageCounts = remember(snapshot.careLogs) { snapshot.fertilizerUsageCounts() }
    val quickSuggestions = remember(snapshot.fertilizers) {
        val existing = snapshot.fertilizers.map { it.name }.toSet()
        GardenConstants.DEFAULT_FERTILIZER_TYPES.filterNot { it in existing }
    }

    var addSheetOpen by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var draftPhotos by remember { mutableStateOf<List<DraftPhotoItem>>(emptyList()) }
    var submitting by remember { mutableStateOf(false) }

    var deleteTarget by remember { mutableStateOf<Fertilizer?>(null) }
    var previewItem by remember { mutableStateOf<LightboxItem?>(null) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = GardenColors.Background,
        topBar = {
            NativeLargeTopBar(
                title = "肥料",
                subtitleCount = if (snapshot.isLoaded) snapshot.fertilizers.size else null,
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(
                        onClick = {
                            newName = ""
                            nameError = null
                            draftPhotos = emptyList()
                            addSheetOpen = true
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "添加肥料",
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (quickSuggestions.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionHeader("快速添加")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(quickSuggestions) { preset ->
                                SuggestionChip(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        scope.launch {
                                            runCatching { container.repository.addFertilizer(preset) }
                                                .onSuccess { onMessage("已添加「$preset」") }
                                                .onFailure { onMessage(it.message ?: "添加失败") }
                                        }
                                    },
                                    label = { Text("+ $preset") },
                                )
                            }
                        }
                    }
                }
            }

            item {
                if (!snapshot.isLoaded) {
                    GardenSkeleton(modifier = Modifier.fillMaxWidth().height(240.dp))
                } else if (snapshot.fertilizers.isEmpty()) {
                    GroupedSurface(contentPadding = 24.dp) {
                        Text(
                            text = "暂无肥料，点击右上角 + 添加",
                            style = MaterialTheme.typography.bodyMedium,
                            color = GardenColors.TextMuted,
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GroupedSurface {
                            snapshot.fertilizers.forEachIndexed { index, fert ->
                                val imgFile = if (snapshot.hasImage(fert.photoPath)) {
                                    container.mediaStore.resolveImageFile(fert.photoPath)
                                } else {
                                    null
                                }
                                val count = usageCounts[fert.name] ?: 0

                                SwipeToDeleteRow(
                                    onDelete = { deleteTarget = fert },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = imgFile != null) {
                                                if (imgFile != null) {
                                                    previewItem = LightboxItem(file = imgFile, title = fert.name)
                                                }
                                            }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        if (imgFile != null) {
                                            GardenPhoto(
                                                file = imgFile,
                                                contentDescription = fert.name,
                                                maxPx = 140,
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(GardenColors.SurfaceSecondary),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(GardenColors.FertilizeSoft),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Science,
                                                    contentDescription = null,
                                                    tint = GardenColors.Fertilize,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = fert.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = GardenColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (count > 0) {
                                                Text(
                                                    text = "用过 $count 次",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = GardenColors.Fertilize,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (index < snapshot.fertilizers.lastIndex) {
                                    ListHairlineDivider(startIndent = 70.dp)
                                }
                            }
                        }
                        GroupFooterText("左滑可删除肥料，历史施肥记录会保留。")
                    }
                }
            }
        }
    }

    if (addSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { if (!submitting) addSheetOpen = false },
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
                Text("添加肥料", style = MaterialTheme.typography.titleLarge)
                DraftPhotoPicker(
                    container = container,
                    drafts = draftPhotos,
                    onDraftsChange = { draftPhotos = it },
                    maxPhotos = 1,
                    onError = onMessage,
                )
                OutlinedTextField(
                    value = newName,
                    onValueChange = {
                        newName = it
                        if (nameError != null) nameError = null
                    },
                    label = { Text("名称 *") },
                    isError = nameError != null,
                    supportingText = nameError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isEmpty()) {
                            nameError = "名称不能为空"
                            return@Button
                        }
                        if (snapshot.fertilizers.any { it.name == trimmed }) {
                            nameError = "该肥料已存在"
                            return@Button
                        }
                        submitting = true
                        scope.launch {
                            runCatching {
                                container.repository.addFertilizer(
                                    name = trimmed,
                                    draftPhoto = draftPhotos.firstOrNull(),
                                )
                            }.onSuccess {
                                onMessage("已添加")
                                addSheetOpen = false
                            }.onFailure { err ->
                                nameError = err.message ?: "添加失败"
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
