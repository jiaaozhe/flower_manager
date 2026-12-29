package com.flowermanager.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.data.backup.RemoteBackup
import com.flowermanager.data.prefs.AppPreferences
import com.flowermanager.data.prefs.BackupStatus
import com.flowermanager.data.prefs.SCHEDULE_DAILY
import com.flowermanager.data.prefs.SCHEDULE_WEEKLY
import com.flowermanager.data.prefs.WebDavConfig
import com.flowermanager.ui.components.ConfirmDialog
import com.flowermanager.ui.components.GardenMotion
import com.flowermanager.ui.components.GardenSkeleton
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.NativeNavRow
import com.flowermanager.ui.components.NativeSegmentedControl
import com.flowermanager.ui.components.NativeSubPageTopBar
import com.flowermanager.ui.components.NativeSwitchRow
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.net.URI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebDavBackupScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenConfig: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val prefs by container.prefsStore.preferencesFlow.collectAsState(initial = AppPreferences())
    val config = prefs.webDav
    val status = prefs.backupStatus
    val configured = config.url.isNotBlank()

    var backingUp by remember { mutableStateOf(false) }
    var loadingRemoteList by remember { mutableStateOf(false) }
    var remoteBackups by remember { mutableStateOf<List<RemoteBackup>>(emptyList()) }
    var remoteError by remember { mutableStateOf<String?>(null) }
    var restoreTarget by remember { mutableStateOf<RemoteBackup?>(null) }
    var deleteTarget by remember { mutableStateOf<RemoteBackup?>(null) }
    var actionBusy by remember { mutableStateOf(false) }
    var timePickerOpen by remember { mutableStateOf(false) }

    fun refreshRemoteList() {
        if (!configured) return
        loadingRemoteList = true
        remoteError = null
        scope.launch {
            runCatching { container.backupManager.listRemoteBackups() }
                .onSuccess { list -> remoteBackups = list }
                .onFailure { err -> remoteError = err.message ?: "获取云端列表失败" }
            loadingRemoteList = false
        }
    }

    fun persistConfig(updated: WebDavConfig) {
        scope.launch {
            runCatching {
                container.prefsStore.saveWebDavConfig(updated)
                container.workScheduler.syncAutoBackup(updated)
            }.onFailure { err ->
                onMessage(err.message ?: "保存设置失败")
            }
        }
    }

    LaunchedEffect(config.url, config.username, config.remoteDir) {
        if (config.url.isNotBlank()) {
            refreshRemoteList()
        } else {
            remoteBackups = emptyList()
            remoteError = null
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = GardenColors.Background,
        topBar = {
            NativeSubPageTopBar(
                title = "WebDAV 备份",
                onBack = onBack,
                scrollBehavior = scrollBehavior,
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
            if (!configured) {
                item {
                    GroupedSurface(contentPadding = 24.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "尚未配置 WebDAV",
                                style = MaterialTheme.typography.titleMedium,
                                color = GardenColors.TextPrimary,
                            )
                            Text(
                                text = "支持坚果云、Nextcloud、群晖等标准服务，完整备份数据库与全部照片。",
                                style = MaterialTheme.typography.bodySmall,
                                color = GardenColors.TextMuted,
                            )
                            Spacer(Modifier.height(2.dp))
                            Button(
                                onClick = onOpenConfig,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("配置服务器与账号")
                            }
                        }
                    }
                }
                return@LazyColumn
            }

            // 1. Server summary & immediate backup
            item {
                val hostLabel = remember(config.url) {
                    runCatching { URI(config.url).host }.getOrNull().orEmpty().ifBlank { config.url }
                }
                GroupedSurface {
                    NativeNavRow(
                        title = "服务器与账号",
                        subtitle = listOfNotNull(
                            config.username.takeIf(String::isNotBlank),
                            "$hostLabel/${config.remoteDir}",
                        ).joinToString(" · "),
                        value = "配置",
                        onClick = onOpenConfig,
                    )
                    ListHairlineDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val statusText = when {
                            status.lastStatus == "success" ->
                                "上次备份：${formatSettingsIsoTime(status.lastBackupAt)} (${formatSettingsBytes(status.lastBackupSize)})"
                            status.lastStatus == "error" ->
                                "上次失败：${status.lastError}"
                            else -> "尚未执行过云端备份"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status.lastStatus == "error") {
                                GardenColors.Destructive
                            } else {
                                GardenColors.TextMuted
                            },
                        )
                        Button(
                            onClick = {
                                if (backingUp || actionBusy) return@Button
                                backingUp = true
                                scope.launch {
                                    runCatching { container.backupManager.runWebDavBackup("manual") }
                                        .onSuccess { res ->
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onMessage("已备份 (${formatSettingsBytes(res.backup.size)})")
                                            refreshRemoteList()
                                        }.onFailure { err ->
                                            onMessage(err.message ?: "备份失败")
                                        }
                                    backingUp = false
                                }
                            },
                            enabled = !backingUp && !actionBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            if (backingUp) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White,
                                )
                                Text("  正在备份...")
                            } else {
                                Text("立即备份")
                            }
                        }
                    }
                }
            }

            // 2. Auto backup schedule
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("定时备份")
                    GroupedSurface {
                        NativeSwitchRow(
                            title = "自动备份",
                            subtitle = if (config.autoBackup) {
                                "${if (config.schedule == SCHEDULE_WEEKLY) "每周日" else "每天"} ${config.scheduleTime} 自动上传"
                            } else {
                                null
                            },
                            checked = config.autoBackup,
                            onCheckedChange = { enabled ->
                                persistConfig(config.copy(autoBackup = enabled))
                            },
                        )
                        AnimatedVisibility(
                            visible = config.autoBackup,
                            enter = GardenMotion.softExpand(),
                            exit = GardenMotion.softCollapse(),
                        ) {
                            Column {
                                ListHairlineDivider()
                                Column(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                ) {
                                    NativeSegmentedControl(
                                        options = listOf(
                                            SCHEDULE_DAILY to "每天",
                                            SCHEDULE_WEEKLY to "每周日",
                                        ),
                                        selected = config.schedule,
                                        onSelect = { next ->
                                            persistConfig(config.copy(schedule = next))
                                        },
                                    )
                                }
                                ListHairlineDivider()
                                NativeNavRow(
                                    title = "备份时间",
                                    value = config.scheduleTime,
                                    onClick = { timePickerOpen = true },
                                )
                                ListHairlineDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "保留份数",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = GardenColors.TextPrimary,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val next = (config.keepCount - 1).coerceAtLeast(0)
                                                persistConfig(config.copy(keepCount = next))
                                            },
                                            enabled = config.keepCount > 0,
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Remove,
                                                contentDescription = "减少",
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        Text(
                                            text = if (config.keepCount == 0) "不限" else "${config.keepCount} 份",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = GardenColors.TextPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp),
                                        )
                                        IconButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                val next = (config.keepCount + 1).coerceAtMost(100)
                                                persistConfig(config.copy(keepCount = next))
                                            },
                                            enabled = config.keepCount < 100,
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Add,
                                                contentDescription = "增加",
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Cloud backup history
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = if (remoteBackups.isNotEmpty()) "云端历史 · ${remoteBackups.size}" else "云端历史",
                        trailing = {
                            TextButton(
                                onClick = { refreshRemoteList() },
                                enabled = !loadingRemoteList && !actionBusy,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text("刷新", color = GardenColors.Primary)
                            }
                        },
                    )
                    GroupedSurface {
                        when {
                            loadingRemoteList -> {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    GardenSkeleton(modifier = Modifier.fillMaxWidth().height(42.dp))
                                    GardenSkeleton(modifier = Modifier.fillMaxWidth().height(42.dp))
                                }
                            }
                            remoteError != null -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { refreshRemoteList() }
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = remoteError!!,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = GardenColors.Destructive,
                                    )
                                    Text(
                                        text = "点击重试",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = GardenColors.Primary,
                                    )
                                }
                            }
                            remoteBackups.isEmpty() -> {
                                Text(
                                    text = "云端暂无备份",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = GardenColors.TextMuted,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                            else -> {
                                remoteBackups.forEachIndexed { index, item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !actionBusy && !backingUp) {
                                                restoreTarget = item
                                            }
                                            .padding(start = 16.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = GardenColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "${formatSettingsBytes(item.size)} · ${formatSettingsIsoTime(item.modifiedAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GardenColors.TextMuted,
                                            )
                                        }
                                        TextButton(
                                            onClick = { restoreTarget = item },
                                            enabled = !actionBusy && !backingUp,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        ) {
                                            Text("恢复", color = GardenColors.Primary)
                                        }
                                        IconButton(
                                            onClick = { deleteTarget = item },
                                            enabled = !actionBusy && !backingUp,
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = "删除备份",
                                                tint = GardenColors.TextMuted,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    if (index < remoteBackups.lastIndex) {
                                        ListHairlineDivider()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (timePickerOpen) {
        val (initHour, initMinute) = BackupStatus.parseClock(config.scheduleTime)
        val timeState = rememberTimePickerState(
            initialHour = initHour,
            initialMinute = initMinute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { timePickerOpen = false },
            containerColor = GardenColors.Surface,
            title = { Text("自动备份时间", style = MaterialTheme.typography.titleMedium) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clock = "%02d:%02d".format(timeState.hour, timeState.minute)
                        persistConfig(config.copy(scheduleTime = clock))
                        timePickerOpen = false
                        onMessage("自动备份时间已设为 $clock")
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { timePickerOpen = false }) { Text("取消") }
            },
        )
    }

    val toRestore = restoreTarget
    if (toRestore != null) {
        ConfirmDialog(
            title = "恢复备份",
            message = "用「${toRestore.name}」替换当前手机上的植物、记录与照片？WebDAV 配置会保留。",
            confirmText = "恢复",
            danger = true,
            loading = actionBusy,
            onDismiss = { restoreTarget = null },
            onConfirm = {
                actionBusy = true
                scope.launch {
                    runCatching { container.backupManager.restoreFromWebDav(toRestore.name) }
                        .onSuccess { res ->
                            restoreTarget = null
                            val c = res.manifest.counts
                            onMessage("已恢复 ${c.plants} 植物、${c.imageFiles} 张照片")
                        }.onFailure { err ->
                            onMessage("恢复失败：${err.message}")
                        }
                    actionBusy = false
                }
            },
        )
    }

    val toDelete = deleteTarget
    if (toDelete != null) {
        ConfirmDialog(
            title = "删除云端备份",
            message = "确定从 WebDAV 删除「${toDelete.name}」？",
            confirmText = "删除",
            danger = true,
            loading = actionBusy,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                actionBusy = true
                scope.launch {
                    runCatching { container.backupManager.deleteRemoteBackup(toDelete.name) }
                        .onSuccess {
                            deleteTarget = null
                            onMessage("已删除")
                            refreshRemoteList()
                        }.onFailure { err ->
                            onMessage("删除失败：${err.message}")
                        }
                    actionBusy = false
                }
            },
        )
    }
}
