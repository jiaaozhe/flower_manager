package com.flowermanager.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.ui.components.ConfirmDialog
import com.flowermanager.ui.components.GroupFooterText
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.NativeSubPageTopBar
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoStagesScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val stages = snapshot.settings.photoStages

    var addSheetOpen by remember { mutableStateOf(false) }
    var newStage by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = GardenColors.Background,
        topBar = {
            NativeSubPageTopBar(
                title = "照片阶段标签",
                onBack = onBack,
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(
                        onClick = {
                            newStage = ""
                            inputError = null
                            addSheetOpen = true
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "添加标签",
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                GroupedSurface {
                    stages.forEachIndexed { index, stage ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 50.dp)
                                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stage,
                                style = MaterialTheme.typography.bodyLarge,
                                color = GardenColors.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            if (stages.size > 1) {
                                IconButton(
                                    onClick = { deleteTarget = stage },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "删除 $stage",
                                        tint = GardenColors.TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        if (index < stages.lastIndex) {
                            ListHairlineDivider()
                        }
                    }
                }
            }

            item {
                GroupFooterText("至少保留 1 个标签；删除后已标注的照片不受影响。")
            }
        }
    }

    if (addSheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { addSheetOpen = false },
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
                Text("添加阶段标签", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = newStage,
                    onValueChange = {
                        newStage = it
                        if (inputError != null) inputError = null
                    },
                    placeholder = { Text("例如：花苞期、换盆后") },
                    isError = inputError != null,
                    supportingText = inputError?.let { msg -> { Text(msg) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val trimmed = newStage.trim()
                        if (trimmed.isEmpty()) {
                            inputError = "标签名称不能为空"
                            return@Button
                        }
                        if (trimmed in stages) {
                            inputError = "该标签已存在"
                            return@Button
                        }
                        scope.launch {
                            runCatching { container.repository.savePhotoStages(stages + trimmed) }
                                .onSuccess {
                                    addSheetOpen = false
                                    onMessage("已添加「$trimmed」")
                                }.onFailure { err ->
                                    inputError = err.message ?: "保存失败"
                                }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("添加")
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    val toDelete = deleteTarget
    if (toDelete != null) {
        ConfirmDialog(
            title = "删除标签",
            message = "确定删除「$toDelete」？已标注的照片不受影响。",
            confirmText = "删除",
            danger = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                scope.launch {
                    val remaining = stages.filterNot { it == toDelete }
                    container.repository.savePhotoStages(remaining)
                    deleteTarget = null
                    onMessage("已删除")
                }
            },
        )
    }
}
