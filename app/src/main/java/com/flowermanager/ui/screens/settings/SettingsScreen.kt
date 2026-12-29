package com.flowermanager.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.BuildConfig
import com.flowermanager.data.prefs.AppPreferences
import com.flowermanager.data.update.AppUpdateManager
import com.flowermanager.data.update.ReleaseUpdateInfo
import com.flowermanager.data.update.UpdateCheckResult
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.ui.components.GroupFooterText
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.NativeLargeTopBar
import com.flowermanager.ui.components.NativeNavRow
import com.flowermanager.ui.components.SectionHeader
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    onOpenWebDav: () -> Unit,
    onOpenReminder: () -> Unit,
    onOpenPhotoStages: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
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

    val webDavValue = when {
        prefs.webDav.url.isBlank() -> "未配置"
        prefs.backupStatus.lastStatus == "error" -> "上次失败"
        prefs.webDav.autoBackup -> "自动备份"
        else -> "已配置"
    }
    val webDavValueColor = when {
        prefs.webDav.url.isBlank() -> GardenColors.TextMuted
        prefs.backupStatus.lastStatus == "error" -> GardenColors.Destructive
        prefs.webDav.autoBackup -> GardenColors.Primary
        else -> GardenColors.TextMuted
    }

    val reminderValue = if (prefs.reminder.enabled) {
        "每天 ${prefs.reminder.formattedTime}"
    } else {
        "已关闭"
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = GardenColors.Background,
        topBar = {
            NativeLargeTopBar(
                title = "设置",
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(GardenColors.Background)
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("数据与养护")
                    GroupedSurface {
                        NativeNavRow(
                            title = "WebDAV 备份",
                            leadingIcon = Icons.Outlined.CloudUpload,
                            iconTint = GardenColors.Water,
                            iconBg = GardenColors.WaterSoft,
                            value = webDavValue,
                            valueColor = webDavValueColor,
                            onClick = onOpenWebDav,
                        )
                        ListHairlineDivider(startIndent = 58.dp)
                        NativeNavRow(
                            title = "养护提醒",
                            leadingIcon = Icons.Outlined.Notifications,
                            iconTint = GardenColors.Fertilize,
                            iconBg = GardenColors.FertilizeSoft,
                            value = reminderValue,
                            onClick = onOpenReminder,
                        )
                        ListHairlineDivider(startIndent = 58.dp)
                        NativeNavRow(
                            title = "照片阶段标签",
                            leadingIcon = Icons.AutoMirrored.Outlined.Label,
                            iconTint = GardenColors.Primary,
                            iconBg = GardenColors.PrimarySoft,
                            value = "${snapshot.settings.photoStages.size} 个",
                            onClick = onOpenPhotoStages,
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("应用")
                    GroupedSurface {
                        NativeNavRow(
                            title = "检查更新",
                            leadingIcon = Icons.Outlined.SystemUpdate,
                            iconTint = GardenColors.Primary,
                            iconBg = GardenColors.PrimarySoft,
                            showBadgeDot = availableUpdate != null && !checkingUpdate,
                            value = if (availableUpdate != null) {
                                "新版本 v${availableUpdate!!.versionName}"
                            } else {
                                "v${BuildConfig.VERSION_NAME}"
                            },
                            valueColor = if (availableUpdate != null) {
                                GardenColors.Primary
                            } else {
                                GardenColors.TextMuted
                            },
                            enabled = !checkingUpdate,
                            trailing = if (checkingUpdate) {
                                {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = GardenColors.Primary,
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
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
                            },
                        )
                    }
                }
            }

            item {
                GroupFooterText(
                    text = "花卉管家 · ${snapshot.plants.size} 植物 · ${snapshot.careLogs.size} 记录 · ${snapshot.photos.size} 照片 · ${snapshot.fertilizers.size} 肥料",
                    textAlign = TextAlign.Center,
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
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp),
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
                            text = formatSettingsBytes(activeUpdate.sizeBytes),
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
                                text = "正在下载 ${formatSettingsBytes(downloadedBytes)} / ${formatSettingsBytes(downloadTotalBytes)}",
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
                                text = "正在下载 ${formatSettingsBytes(downloadedBytes)}",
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
}

internal fun formatSettingsBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    return "%.2f MB".format(mb)
}

internal fun formatSettingsIsoTime(raw: String): String {
    if (raw.isBlank()) return ""
    return runCatching {
        OffsetDateTime.parse(raw)
            .atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }.getOrDefault(raw)
}
