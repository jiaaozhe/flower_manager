package com.flowermanager.ui.screens.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.BuildConfig
import com.flowermanager.data.backup.RemoteBackup
import com.flowermanager.data.backup.WebDavClient
import com.flowermanager.data.prefs.AppPreferences
import com.flowermanager.data.prefs.ReminderConfig
import com.flowermanager.data.prefs.SCHEDULE_DAILY
import com.flowermanager.data.prefs.SCHEDULE_WEEKLY
import com.flowermanager.data.prefs.WebDavConfig
import com.flowermanager.data.update.AppUpdateManager
import com.flowermanager.data.update.ReleaseUpdateInfo
import com.flowermanager.data.update.UpdateCheckResult
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.ui.components.ConfirmDialog
import com.flowermanager.ui.components.GardenSkeleton
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.theme.GardenColors
import com.flowermanager.worker.CareReminderWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by container.prefsStore.preferencesFlow.collectAsState(initial = AppPreferences())
    val availableUpdate by container.updateManager.availableUpdate.collectAsState()

    var checkingUpdate by remember { mutableStateOf(false) }
    var updateSheetInfo by remember { mutableStateOf<ReleaseUpdateInfo?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var downloadingApk by remember { mutableStateOf(false) }
    var downloadedBytes by remember { mutableStateOf(0L) }
    var downloadTotalBytes by remember { mutableStateOf(0L) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var waitingInstallPermission by remember { mutableStateOf(false) }

    fun launchApkInstaller(apkFile: File) {
        runCatching {
            context.startActivity(AppUpdateManager.buildInstallIntent(context, apkFile))
        }.onFailure { err ->
            onMessage(err.message ?: "无法拉起系统安装程序")
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        val granted = AppUpdateManager.canInstallPackages(context)
        waitingInstallPermission = !granted
        val readyFile = downloadedApkFile
        if (granted && readyFile != null && readyFile.isFile) {
            launchApkInstaller(readyFile)
        }
    }

    fun openUpdateSheet(info: ReleaseUpdateInfo) {
        downloadJob?.cancel()
        downloadJob = null
        downloadingApk = false
        downloadedBytes = 0L
        downloadTotalBytes = info.sizeBytes
        downloadedApkFile = null
        downloadError = null
        waitingInstallPermission = false
        updateSheetInfo = info
    }

    fun dismissUpdateSheet() {
        downloadJob?.cancel()
        downloadJob = null
        downloadingApk = false
        waitingInstallPermission = false
        updateSheetInfo = null
    }

    var newStage by remember { mutableStateOf("") }
    var deleteStageTarget by remember { mutableStateOf<String?>(null) }

    var hydratedWebDav by remember { mutableStateOf(false) }
    var davUrl by remember { mutableStateOf("") }
    var davUser by remember { mutableStateOf("") }
    var davPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var davRemoteDir by remember { mutableStateOf("flower-manager-backups") }
    var davAutoBackup by remember { mutableStateOf(false) }
    var davSchedule by remember { mutableStateOf(SCHEDULE_DAILY) }
    var davScheduleTime by remember { mutableStateOf("03:00") }
    var davKeepCount by remember { mutableStateOf("10") }

    LaunchedEffect(prefs.webDav) {
        if (!hydratedWebDav && (prefs.webDav.url.isNotEmpty() || prefs.webDav.username.isNotEmpty() || prefs.webDav.enabled)) {
            davUrl = prefs.webDav.url
            davUser = prefs.webDav.username
            davRemoteDir = prefs.webDav.remoteDir
            davAutoBackup = prefs.webDav.autoBackup
            davSchedule = prefs.webDav.schedule
            davScheduleTime = prefs.webDav.scheduleTime
            davKeepCount = prefs.webDav.keepCount.toString()
            hydratedWebDav = true
        }
    }

    var davBusy by remember { mutableStateOf(false) }
    var loadingRemoteList by remember { mutableStateOf(false) }
    var remoteBackups by remember { mutableStateOf<List<RemoteBackup>>(emptyList()) }
    var listLoaded by remember { mutableStateOf(false) }
    var restoreWebDavTarget by remember { mutableStateOf<RemoteBackup?>(null) }
    var deleteWebDavTarget by remember { mutableStateOf<RemoteBackup?>(null) }

    var hasNotifPermission by remember {
        mutableStateOf(CareReminderWorker.hasNotificationPermission(context))
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPermission = granted
        onMessage(if (granted) "已开启通知权限" else "未获得通知权限")
    }

    fun buildCurrentWebDavConfig(): WebDavConfig {
        val trimmedUrl = davUrl.trim()
        val trimmedPassword = davPassword.trim()
        val resolvedPassword = if (trimmedPassword.isNotEmpty()) trimmedPassword else prefs.webDav.password
        return WebDavConfig(
            enabled = trimmedUrl.isNotEmpty(),
            url = trimmedUrl,
            username = davUser.trim(),
            password = resolvedPassword,
            remoteDir = WebDavClient.cleanRemoteDir(davRemoteDir).ifEmpty { "flower-manager-backups" },
            autoBackup = davAutoBackup && trimmedUrl.isNotEmpty(),
            schedule = davSchedule,
            scheduleTime = davScheduleTime.trim().ifEmpty { "03:00" },
            keepCount = (davKeepCount.toIntOrNull() ?: 10).coerceIn(0, 100),
        )
    }

    fun refreshRemoteList() {
        davBusy = true
        loadingRemoteList = true
        scope.launch {
            runCatching { container.backupManager.listRemoteBackups() }
                .onSuccess { list ->
                    remoteBackups = list
                    listLoaded = true
                }.onFailure { err ->
                    onMessage(err.message ?: "获取列表失败")
                }
            loadingRemoteList = false
            davBusy = false
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(GardenColors.Background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Text(
                text = "设置",
                style = MaterialTheme.typography.headlineMedium,
                color = GardenColors.TextPrimary,
            )
        }

        // 1. WebDAV Backup
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("WebDAV 备份")
                GroupedSurface {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedTextField(
                            value = davUrl,
                            onValueChange = { davUrl = it },
                            label = { Text("服务器地址") },
                            placeholder = { Text("https://dav.jianguoyun.com/dav/") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                autoCorrectEnabled = false,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = davUser,
                            onValueChange = { davUser = it },
                            label = { Text("账号") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                autoCorrectEnabled = false,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = davPassword,
                            onValueChange = { davPassword = it },
                            label = {
                                Text(
                                    if (prefs.webDav.hasPassword && davPassword.isEmpty()) "密码（已保存，留空不变）" else "密码",
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false,
                            ),
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = "显示密码",
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = davRemoteDir,
                            onValueChange = { davRemoteDir = it },
                            label = { Text("目录") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                autoCorrectEnabled = false,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val cfg = buildCurrentWebDavConfig()
                                    davBusy = true
                                    scope.launch {
                                        runCatching { container.backupManager.testConnection(cfg) }
                                            .onSuccess { onMessage("连接成功") }
                                            .onFailure { onMessage(it.message ?: "连接失败") }
                                        davBusy = false
                                    }
                                },
                                enabled = !davBusy && davUrl.isNotBlank(),
                                modifier = Modifier.weight(1f),
                            ) { Text("测试") }
                            Button(
                                onClick = {
                                    val cfg = buildCurrentWebDavConfig()
                                    davBusy = true
                                    scope.launch {
                                        runCatching {
                                            container.prefsStore.saveWebDavConfig(cfg)
                                            container.workScheduler.syncAutoBackup(cfg)
                                        }.onSuccess {
                                            davPassword = ""
                                            hydratedWebDav = true
                                            onMessage("配置已保存")
                                            if (cfg.url.isNotBlank()) refreshRemoteList()
                                            else davBusy = false
                                        }.onFailure {
                                            onMessage(it.message ?: "保存失败")
                                            davBusy = false
                                        }
                                    }
                                },
                                enabled = !davBusy,
                                modifier = Modifier.weight(1f),
                            ) { Text("保存") }
                        }
                    }

                    ListHairlineDivider(startIndent = 0.dp)

                    // Full-row clickable auto-backup toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { davAutoBackup = !davAutoBackup }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("自动备份", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = davAutoBackup,
                            onCheckedChange = { davAutoBackup = it },
                        )
                    }

                    if (davAutoBackup) {
                        Column(
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = davSchedule == SCHEDULE_DAILY,
                                    onClick = { davSchedule = SCHEDULE_DAILY },
                                    label = { Text("每天") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GardenColors.PrimarySoft,
                                        selectedLabelColor = GardenColors.Primary,
                                    ),
                                )
                                FilterChip(
                                    selected = davSchedule == SCHEDULE_WEEKLY,
                                    onClick = { davSchedule = SCHEDULE_WEEKLY },
                                    label = { Text("每周日") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = GardenColors.PrimarySoft,
                                        selectedLabelColor = GardenColors.Primary,
                                    ),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = davScheduleTime,
                                    onValueChange = { davScheduleTime = it },
                                    label = { Text("时间") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = davKeepCount,
                                    onValueChange = { davKeepCount = it.filter(Char::isDigit).take(3) },
                                    label = { Text("保留份数") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    ListHairlineDivider(startIndent = 0.dp)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                davBusy = true
                                scope.launch {
                                    runCatching { container.backupManager.runWebDavBackup("manual") }
                                        .onSuccess { res ->
                                            onMessage("已备份 (${formatBytes(res.backup.size)})")
                                            refreshRemoteList()
                                        }.onFailure { err ->
                                            onMessage(err.message ?: "备份失败")
                                            davBusy = false
                                        }
                                }
                            },
                            enabled = !davBusy && prefs.webDav.url.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) { Text("立即备份") }
                        OutlinedButton(
                            onClick = { refreshRemoteList() },
                            enabled = !davBusy && prefs.webDav.url.isNotBlank(),
                            modifier = Modifier.weight(1f),
                        ) { Text("云端列表") }
                    }

                    val status = prefs.backupStatus
                    if (status.lastStatus.isNotEmpty()) {
                        ListHairlineDivider(startIndent = 0.dp)
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (status.lastStatus == "success") {
                                    "上次备份：${formatIsoTime(status.lastBackupAt)} (${formatBytes(status.lastBackupSize)})"
                                } else {
                                    "上次备份失败：${status.lastError}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (status.lastStatus == "success") GardenColors.TextMuted else GardenColors.Destructive,
                            )
                        }
                    }

                    if (loadingRemoteList) {
                        ListHairlineDivider(startIndent = 0.dp)
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GardenSkeleton(modifier = Modifier.fillMaxWidth().height(40.dp))
                            GardenSkeleton(modifier = Modifier.fillMaxWidth().height(40.dp))
                        }
                    } else if (listLoaded) {
                        ListHairlineDivider(startIndent = 0.dp)
                        if (remoteBackups.isEmpty()) {
                            Text(
                                text = "云端暂无备份",
                                style = MaterialTheme.typography.bodySmall,
                                color = GardenColors.TextMuted,
                                modifier = Modifier.padding(16.dp),
                            )
                        } else {
                            remoteBackups.forEachIndexed { index, item ->
                                // Full row clickable -> restore confirm
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !davBusy) { restoreWebDavTarget = item }
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
                                            text = "${formatBytes(item.size)} · ${formatIsoTime(item.modifiedAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GardenColors.TextMuted,
                                        )
                                    }
                                    Text(
                                        text = "恢复",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = GardenColors.Primary,
                                    )
                                    IconButton(
                                        onClick = { deleteWebDavTarget = item },
                                        enabled = !davBusy,
                                        modifier = Modifier.size(28.dp),
                                    ) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = "删除",
                                            tint = GardenColors.TextMuted,
                                            modifier = Modifier.size(16.dp),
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

        // 2. Care reminder notifications — full-row clickable switch
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("养护提醒")
                GroupedSurface {
                    val toggleReminder: (Boolean) -> Unit = { enabled ->
                        if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        scope.launch {
                            val next = prefs.reminder.copy(enabled = enabled)
                            container.prefsStore.saveReminderConfig(next)
                            container.workScheduler.syncCareReminder(next)
                            onMessage(if (enabled) "已开启提醒" else "已关闭提醒")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { toggleReminder(!prefs.reminder.enabled) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("每日提醒", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "每天 ${prefs.reminder.formattedTime} 检查到期植物",
                                style = MaterialTheme.typography.bodySmall,
                                color = GardenColors.TextMuted,
                            )
                        }
                        Switch(
                            checked = prefs.reminder.enabled,
                            onCheckedChange = toggleReminder,
                        )
                    }

                    ListHairlineDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(8 to "08:00", 9 to "09:00", 12 to "12:00", 19 to "19:00").forEach { (hour, label) ->
                            FilterChip(
                                selected = prefs.reminder.hour == hour && prefs.reminder.minute == 0,
                                onClick = {
                                    scope.launch {
                                        val next = ReminderConfig(enabled = prefs.reminder.enabled, hour = hour, minute = 0)
                                        container.prefsStore.saveReminderConfig(next)
                                        container.workScheduler.syncCareReminder(next)
                                        onMessage("提醒时间已设为 $label")
                                    }
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = GardenColors.PrimarySoft,
                                    selectedLabelColor = GardenColors.Primary,
                                ),
                            )
                        }
                    }

                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ListHairlineDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("通知权限", style = MaterialTheme.typography.bodyMedium)
                            Text("去授权", style = MaterialTheme.typography.labelMedium, color = GardenColors.Primary)
                        }
                    }

                    ListHairlineDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val posted = CareReminderWorker.postNotification(
                                    context = context,
                                    title = "花园养护提醒",
                                    content = "通知正常，当前共记录 ${snapshot.plants.size} 盆植物。",
                                )
                                onMessage(if (posted) "已发送测试通知" else "请先开启通知权限")
                            }
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("测试通知", style = MaterialTheme.typography.bodyMedium)
                        Text("发送", style = MaterialTheme.typography.labelMedium, color = GardenColors.Primary)
                    }
                }
            }
        }

        // 4. Photo stages
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("照片阶段标签")
                GroupedSurface(contentPadding = 16.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            snapshot.settings.photoStages.forEach { stage ->
                                InputChip(
                                    selected = false,
                                    onClick = {
                                        if (snapshot.settings.photoStages.size <= 1) {
                                            onMessage("至少保留一个标签")
                                        } else {
                                            deleteStageTarget = stage
                                        }
                                    },
                                    label = { Text(stage) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "删除 $stage",
                                            modifier = Modifier.size(15.dp),
                                        )
                                    },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = newStage,
                                onValueChange = { newStage = it },
                                placeholder = { Text("添加标签") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    val trimmed = newStage.trim()
                                    if (trimmed.isEmpty()) return@TextButton
                                    if (trimmed in snapshot.settings.photoStages) {
                                        onMessage("标签已存在")
                                        return@TextButton
                                    }
                                    scope.launch {
                                        runCatching {
                                            container.repository.savePhotoStages(snapshot.settings.photoStages + trimmed)
                                        }.onSuccess {
                                            newStage = ""
                                            onMessage("已添加「$trimmed」")
                                        }.onFailure {
                                            onMessage(it.message ?: "保存失败")
                                        }
                                    }
                                },
                                enabled = newStage.isNotBlank(),
                            ) {
                                Text("添加")
                            }
                        }
                    }
                }
            }
        }

        // 5. About & GitHub Releases updater
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("关于")
                GroupedSurface {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !checkingUpdate) {
                                val cached = availableUpdate
                                if (cached != null) {
                                    openUpdateSheet(cached)
                                } else {
                                    checkingUpdate = true
                                    scope.launch {
                                        runCatching { container.updateManager.checkForUpdate() }
                                            .onSuccess { result ->
                                                when (result) {
                                                    UpdateCheckResult.UpToDate ->
                                                        onMessage("已是最新版本 (v${BuildConfig.VERSION_NAME})")
                                                    is UpdateCheckResult.UpdateAvailable ->
                                                        openUpdateSheet(result.info)
                                                }
                                            }.onFailure { err ->
                                                onMessage(err.message ?: "检查更新失败")
                                            }
                                        checkingUpdate = false
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "检查更新",
                            style = MaterialTheme.typography.bodyMedium,
                            color = GardenColors.TextPrimary,
                        )
                        when {
                            checkingUpdate -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = GardenColors.Primary,
                                )
                            }
                            availableUpdate != null -> {
                                Text(
                                    text = "新版本 v${availableUpdate!!.versionName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GardenColors.Primary,
                                )
                            }
                            else -> {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = GardenColors.TextMuted,
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "${snapshot.plants.size} 植物 · ${snapshot.careLogs.size} 记录 · ${snapshot.photos.size} 照片 · ${snapshot.fertilizers.size} 肥料",
                    style = MaterialTheme.typography.labelSmall,
                    color = GardenColors.TextMuted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }

    val activeUpdate = updateSheetInfo
    if (activeUpdate != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { dismissUpdateSheet() },
            sheetState = sheetState,
            containerColor = GardenColors.Surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "发现新版本 v${activeUpdate.versionName}",
                        style = MaterialTheme.typography.titleLarge,
                        color = GardenColors.TextPrimary,
                    )
                    if (activeUpdate.sizeBytes > 0L) {
                        Text(
                            text = formatBytes(activeUpdate.sizeBytes),
                            style = MaterialTheme.typography.bodySmall,
                            color = GardenColors.TextMuted,
                        )
                    }
                }

                if (activeUpdate.releaseNotes.isNotBlank()) {
                    Text(
                        text = activeUpdate.releaseNotes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = GardenColors.TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }

                if (downloadingApk) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (downloadTotalBytes > 0L) {
                            val fraction = (downloadedBytes.toFloat() / downloadTotalBytes.toFloat())
                                .coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth(),
                                color = GardenColors.Primary,
                                trackColor = GardenColors.PrimarySoft,
                            )
                            Text(
                                text = "正在下载 ${formatBytes(downloadedBytes)} / ${formatBytes(downloadTotalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GardenColors.TextMuted,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = GardenColors.Primary,
                                trackColor = GardenColors.PrimarySoft,
                            )
                            Text(
                                text = "正在下载 ${formatBytes(downloadedBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GardenColors.TextMuted,
                            )
                        }
                    }
                }

                val err = downloadError
                if (err != null) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = GardenColors.Destructive,
                    )
                }

                if (waitingInstallPermission) {
                    Text(
                        text = "请在系统设置中允许安装未知应用，返回后自动继续",
                        style = MaterialTheme.typography.bodySmall,
                        color = GardenColors.TextMuted,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(AppUpdateManager.buildBrowserIntent(activeUpdate.htmlUrl))
                            }.onFailure {
                                onMessage("无法打开浏览器")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("浏览器打开")
                    }

                    val readyFile = downloadedApkFile
                    val canInstall = AppUpdateManager.canInstallPackages(context)
                    Button(
                        onClick = {
                            if (readyFile != null && readyFile.isFile) {
                                if (AppUpdateManager.canInstallPackages(context)) {
                                    launchApkInstaller(readyFile)
                                } else {
                                    waitingInstallPermission = true
                                    unknownSourcesLauncher.launch(
                                        AppUpdateManager.buildUnknownSourcesSettingsIntent(context),
                                    )
                                }
                                return@Button
                            }

                            downloadError = null
                            waitingInstallPermission = false
                            downloadingApk = true
                            downloadedBytes = 0L
                            downloadTotalBytes = activeUpdate.sizeBytes
                            downloadJob = scope.launch {
                                try {
                                    val file = container.updateManager.downloadApk(activeUpdate) { done, total ->
                                        downloadedBytes = done
                                        if (total > 0L) downloadTotalBytes = total
                                    }
                                    downloadedApkFile = file
                                    downloadingApk = false
                                    if (AppUpdateManager.canInstallPackages(context)) {
                                        launchApkInstaller(file)
                                    } else {
                                        waitingInstallPermission = true
                                        unknownSourcesLauncher.launch(
                                            AppUpdateManager.buildUnknownSourcesSettingsIntent(context),
                                        )
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Throwable) {
                                    downloadingApk = false
                                    downloadError = e.message ?: "下载失败"
                                }
                            }
                        },
                        enabled = !downloadingApk,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            when {
                                downloadingApk -> "下载中..."
                                readyFile != null && readyFile.isFile ->
                                    if (canInstall) "立即安装" else "去授权安装"
                                else -> "下载并安装"
                            },
                        )
                    }
                }
            }
        }
    }

    val stageToDelete = deleteStageTarget
    if (stageToDelete != null) {
        ConfirmDialog(
            title = "删除标签",
            message = "确定删除「$stageToDelete」？已标注的照片不受影响。",
            confirmText = "删除",
            danger = true,
            onDismiss = { deleteStageTarget = null },
            onConfirm = {
                scope.launch {
                    val remaining = snapshot.settings.photoStages.filterNot { it == stageToDelete }
                    container.repository.savePhotoStages(remaining)
                    deleteStageTarget = null
                    onMessage("已删除")
                }
            },
        )
    }

    val restoreTarget = restoreWebDavTarget
    if (restoreTarget != null) {
        ConfirmDialog(
            title = "恢复备份",
            message = "用「${restoreTarget.name}」替换当前手机上的植物、记录与照片？WebDAV 配置会保留。",
            confirmText = "恢复",
            danger = true,
            loading = davBusy,
            onDismiss = { restoreWebDavTarget = null },
            onConfirm = {
                davBusy = true
                scope.launch {
                    runCatching { container.backupManager.restoreFromWebDav(restoreTarget.name) }
                        .onSuccess { res ->
                            restoreWebDavTarget = null
                            val c = res.manifest.counts
                            onMessage("已恢复 ${c.plants} 植物、${c.imageFiles} 张照片")
                        }.onFailure { err ->
                            onMessage("恢复失败：${err.message}")
                        }
                    davBusy = false
                }
            },
        )
    }

    val deleteRemote = deleteWebDavTarget
    if (deleteRemote != null) {
        ConfirmDialog(
            title = "删除云端备份",
            message = "确定从 WebDAV 删除「${deleteRemote.name}」？",
            confirmText = "删除",
            danger = true,
            loading = davBusy,
            onDismiss = { deleteWebDavTarget = null },
            onConfirm = {
                davBusy = true
                scope.launch {
                    runCatching { container.backupManager.deleteRemoteBackup(deleteRemote.name) }
                        .onSuccess {
                            deleteWebDavTarget = null
                            onMessage("已删除")
                            refreshRemoteList()
                        }.onFailure { err ->
                            onMessage("删除失败：${err.message}")
                            davBusy = false
                        }
                }
            },
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    return "%.2f MB".format(mb)
}

private fun formatIsoTime(raw: String): String {
    if (raw.isBlank()) return ""
    return runCatching {
        OffsetDateTime.parse(raw)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }.getOrDefault(raw)
}
