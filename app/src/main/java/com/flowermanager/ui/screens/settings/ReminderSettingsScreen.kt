package com.flowermanager.ui.screens.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.data.prefs.AppPreferences
import com.flowermanager.data.prefs.ReminderConfig
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.ui.components.GroupFooterText
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.NativeNavRow
import com.flowermanager.ui.components.NativeSubPageTopBar
import com.flowermanager.ui.components.NativeSwitchRow
import com.flowermanager.ui.theme.GardenColors
import com.flowermanager.worker.CareReminderWorker
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSettingsScreen(
    container: AppContainer,
    snapshot: GardenSnapshot,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val prefs by container.prefsStore.preferencesFlow.collectAsState(initial = AppPreferences())

    var timePickerOpen by remember { mutableStateOf(false) }
    var hasNotifPermission by remember {
        mutableStateOf(CareReminderWorker.hasNotificationPermission(context))
    }
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPermission = granted
        onMessage(if (granted) "已开启通知权限" else "未获得通知权限")
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = GardenColors.Background,
        topBar = {
            NativeSubPageTopBar(
                title = "养护提醒",
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(GardenColors.Background)
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupedSurface {
                        NativeSwitchRow(
                            title = "每日养护提醒",
                            subtitle = "每天按设定时间检查到期或超期植物",
                            checked = prefs.reminder.enabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                scope.launch {
                                    val next = prefs.reminder.copy(enabled = enabled)
                                    container.prefsStore.saveReminderConfig(next)
                                    container.workScheduler.syncCareReminder(next)
                                }
                            },
                        )
                        ListHairlineDivider()
                        NativeNavRow(
                            title = "提醒时间",
                            value = prefs.reminder.formattedTime,
                            enabled = prefs.reminder.enabled,
                            onClick = { timePickerOpen = true },
                        )
                    }
                    GroupFooterText("提醒完全在手机本地运行，不依赖网络。")
                }
            }

            item {
                GroupedSurface {
                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        NativeNavRow(
                            title = "系统通知权限",
                            value = "去授权",
                            valueColor = GardenColors.Destructive,
                            onClick = {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                        )
                        ListHairlineDivider()
                    }
                    NativeNavRow(
                        title = "发送测试通知",
                        value = "发送",
                        valueColor = GardenColors.Primary,
                        showChevron = false,
                        onClick = {
                            val posted = CareReminderWorker.postNotification(
                                context = context,
                                title = "花园养护提醒",
                                content = "通知正常，当前共记录 ${snapshot.plants.size} 盆植物。",
                            )
                            onMessage(if (posted) "已发送测试通知" else "请先开启通知权限")
                        },
                    )
                }
            }
        }
    }

    if (timePickerOpen) {
        val timeState = rememberTimePickerState(
            initialHour = prefs.reminder.hour,
            initialMinute = prefs.reminder.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { timePickerOpen = false },
            containerColor = GardenColors.Surface,
            title = { Text("提醒时间", style = MaterialTheme.typography.titleMedium) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val next = ReminderConfig(
                            enabled = prefs.reminder.enabled,
                            hour = timeState.hour,
                            minute = timeState.minute,
                        )
                        scope.launch {
                            container.prefsStore.saveReminderConfig(next)
                            container.workScheduler.syncCareReminder(next)
                            onMessage("提醒时间已设为 ${next.formattedTime}")
                        }
                        timePickerOpen = false
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { timePickerOpen = false }) { Text("取消") }
            },
        )
    }
}
