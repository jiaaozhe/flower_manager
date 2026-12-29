package com.flowermanager.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.flowermanager.AppContainer
import com.flowermanager.data.backup.WebDavClient
import com.flowermanager.data.prefs.AppPreferences
import com.flowermanager.data.prefs.WebDavConfig
import com.flowermanager.ui.components.GroupFooterText
import com.flowermanager.ui.components.GroupedSurface
import com.flowermanager.ui.components.ListHairlineDivider
import com.flowermanager.ui.components.NativeInlineInputRow
import com.flowermanager.ui.components.NativeSubPageTopBar
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebDavConfigScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val prefs by container.prefsStore.preferencesFlow.collectAsState(initial = AppPreferences())

    var hydrated by remember { mutableStateOf(false) }
    var davUrl by remember { mutableStateOf("") }
    var davUser by remember { mutableStateOf("") }
    var davPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var davRemoteDir by remember { mutableStateOf("flower-manager-backups") }
    var testing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(prefs.webDav) {
        if (!hydrated && (prefs.webDav.url.isNotEmpty() || prefs.webDav.username.isNotEmpty() || prefs.webDav.enabled)) {
            davUrl = prefs.webDav.url
            davUser = prefs.webDav.username
            davRemoteDir = prefs.webDav.remoteDir
            hydrated = true
        }
    }

    fun buildConfig(): WebDavConfig {
        val trimmedUrl = davUrl.trim()
        val trimmedPassword = davPassword.trim()
        val resolvedPassword = if (trimmedPassword.isNotEmpty()) trimmedPassword else prefs.webDav.password
        return prefs.webDav.copy(
            enabled = trimmedUrl.isNotEmpty(),
            url = trimmedUrl,
            username = davUser.trim(),
            password = resolvedPassword,
            remoteDir = WebDavClient.cleanRemoteDir(davRemoteDir).ifEmpty { "flower-manager-backups" },
            autoBackup = prefs.webDav.autoBackup && trimmedUrl.isNotEmpty(),
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = GardenColors.Background,
        topBar = {
            NativeSubPageTopBar(
                title = "服务器与账号",
                onBack = onBack,
                scrollBehavior = scrollBehavior,
                actions = {
                    TextButton(
                        onClick = {
                            if (saving || testing) return@TextButton
                            val cfg = buildConfig()
                            saving = true
                            scope.launch {
                                runCatching {
                                    container.prefsStore.saveWebDavConfig(cfg)
                                    container.workScheduler.syncAutoBackup(cfg)
                                }.onSuccess {
                                    onMessage("配置已保存")
                                    onBack()
                                }.onFailure { err ->
                                    onMessage(err.message ?: "保存失败")
                                    saving = false
                                }
                            }
                        },
                        enabled = !saving && !testing,
                    ) {
                        Text(
                            text = if (saving) "保存中" else "保存",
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupedSurface {
                        NativeInlineInputRow(
                            label = "服务器",
                            value = davUrl,
                            onValueChange = { davUrl = it },
                            placeholder = "https://dav.jianguoyun.com/dav/",
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                autoCorrectEnabled = false,
                            ),
                        )
                        ListHairlineDivider()
                        NativeInlineInputRow(
                            label = "账号",
                            value = davUser,
                            onValueChange = { davUser = it },
                            placeholder = "登录邮箱或用户名",
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                autoCorrectEnabled = false,
                            ),
                        )
                        ListHairlineDivider()
                        NativeInlineInputRow(
                            label = "密码",
                            value = davPassword,
                            onValueChange = { davPassword = it },
                            placeholder = if (prefs.webDav.hasPassword) "已加密保存，留空不变" else "应用专用密码",
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                autoCorrectEnabled = false,
                            ),
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailing = {
                                IconButton(
                                    onClick = { showPassword = !showPassword },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = if (showPassword) {
                                            Icons.Outlined.VisibilityOff
                                        } else {
                                            Icons.Outlined.Visibility
                                        },
                                        contentDescription = "显示密码",
                                        tint = GardenColors.TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                        )
                        ListHairlineDivider()
                        NativeInlineInputRow(
                            label = "目录",
                            value = davRemoteDir,
                            onValueChange = { davRemoteDir = it },
                            placeholder = "flower-manager-backups",
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                autoCorrectEnabled = false,
                            ),
                        )
                    }
                    GroupFooterText("凭证经 Android Keystore AES-256-GCM 加密保存在本机，恢复备份不会覆盖。")
                }
            }

            item {
                GroupedSurface {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !testing && !saving && davUrl.isNotBlank()) {
                                val cfg = buildConfig()
                                testing = true
                                scope.launch {
                                    runCatching { container.backupManager.testConnection(cfg) }
                                        .onSuccess { onMessage("连接成功") }
                                        .onFailure { onMessage(it.message ?: "连接失败") }
                                    testing = false
                                }
                            }
                            .padding(vertical = 15.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (testing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = GardenColors.Primary,
                                )
                                Text(
                                    text = "正在测试连接...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = GardenColors.TextMuted,
                                )
                            }
                        } else {
                            Text(
                                text = "测试连接",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = if (davUrl.isNotBlank()) GardenColors.Primary else GardenColors.TextMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}
