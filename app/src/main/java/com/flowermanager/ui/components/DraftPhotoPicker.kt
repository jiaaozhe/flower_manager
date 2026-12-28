package com.flowermanager.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import com.flowermanager.AppContainer
import com.flowermanager.data.repository.DraftPhotoItem
import com.flowermanager.ui.theme.GardenColors
import kotlinx.coroutines.launch
import java.io.File

/**
 * 通用草稿照片选取与端侧一键抠图组件，供「添加/编辑植物」「添加照片」「添加肥料」复用。
 */
@Composable
fun DraftPhotoPicker(
    container: AppContainer,
    drafts: List<DraftPhotoItem>,
    onDraftsChange: (List<DraftPhotoItem>) -> Unit,
    modifier: Modifier = Modifier,
    maxPhotos: Int = 9,
    stages: List<String> = emptyList(),
    showStagePicker: Boolean = false,
    onError: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedStage by remember(stages) { mutableStateOf(stages.firstOrNull().orEmpty()) }
    var mattingIds by remember { mutableStateOf(setOf<String>()) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    val remaining = (maxPhotos - drafts.size).coerceAtLeast(0)

    val singlePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                container.repository.prepareDraftFromUri(
                    contentResolver = context.contentResolver,
                    cacheDir = context.cacheDir,
                    uri = uri,
                    defaultStage = if (showStagePicker) selectedStage else "",
                )
            }.onSuccess { draft ->
                onDraftsChange((drafts + draft).take(maxPhotos))
            }.onFailure { err ->
                onError(err.message ?: "读取照片失败")
            }
        }
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxPhotos.coerceAtLeast(2)),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val added = mutableListOf<DraftPhotoItem>()
            for (uri in uris.take(remaining)) {
                runCatching {
                    container.repository.prepareDraftFromUri(
                        contentResolver = context.contentResolver,
                        cacheDir = context.cacheDir,
                        uri = uri,
                        defaultStage = if (showStagePicker) selectedStage else "",
                    )
                }.onSuccess { added += it }
                    .onFailure { onError(it.message ?: "读取部分照片失败") }
            }
            if (added.isNotEmpty()) {
                onDraftsChange((drafts + added).take(maxPhotos))
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (!success || file == null || !file.exists()) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                container.repository.prepareDraftFromFile(
                    cacheDir = context.cacheDir,
                    sourceFile = file,
                    defaultStage = if (showStagePicker) selectedStage else "",
                )
            }.onSuccess { draft ->
                onDraftsChange((drafts + draft).take(maxPhotos))
            }.onFailure { err ->
                onError(err.message ?: "处理拍摄照片失败")
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showStagePicker && stages.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(stages) { stage ->
                    FilterChip(
                        selected = selectedStage == stage,
                        onClick = { selectedStage = stage },
                        label = { Text(stage) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GardenColors.PrimarySoft,
                            selectedLabelColor = GardenColors.Primary,
                        ),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    if (maxPhotos <= 1 || remaining <= 1) {
                        singlePhotoPicker.launch(request)
                    } else {
                        multiPhotoPicker.launch(request)
                    }
                },
                enabled = remaining > 0,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = " 相册",
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            OutlinedButton(
                onClick = {
                    runCatching {
                        val file = container.mediaStore.createCameraCaptureFile(context.cacheDir)
                        pendingCameraFile = file
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                        cameraLauncher.launch(uri)
                    }.onFailure {
                        onError("无法启动相机：${it.message}")
                    }
                },
                enabled = remaining > 0,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CameraAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = " 拍照",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        if (drafts.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(drafts, key = { it.id }) { draft ->
                    val isBusy = draft.id in mattingIds
                    Surface(
                        modifier = Modifier.size(width = 112.dp, height = 140.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = GardenColors.SurfaceMuted,
                        border = BorderStroke(1.dp, GardenColors.Border),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = draft.file,
                                contentDescription = draft.stage,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )

                            // Remove button
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(24.dp),
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.6f),
                            ) {
                                IconButton(
                                    onClick = {
                                        if (!isBusy) onDraftsChange(drafts.filterNot { it.id == draft.id })
                                    },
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

                            if (draft.stage.isNotBlank()) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    color = GardenColors.Primary.copy(alpha = 0.88f),
                                ) {
                                    Text(
                                        text = draft.stage,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }

                            // One-click matting button
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(6.dp),
                                shape = RoundedCornerShape(8.dp),
                                color = if (draft.isMatted) {
                                    GardenColors.Primary.copy(alpha = 0.9f)
                                } else {
                                    Color.Black.copy(alpha = 0.65f)
                                },
                                onClick = {
                                    if (isBusy || draft.isMatted) return@Surface
                                    mattingIds = mattingIds + draft.id
                                    scope.launch {
                                        runCatching {
                                            val src = container.mediaStore.decodeFileBitmap(draft.file)
                                            val matted = try {
                                                container.mattingEngine.removeBackground(src)
                                            } finally {
                                                src.recycle()
                                            }
                                            try {
                                                container.repository.replaceDraftWithBitmap(
                                                    cacheDir = context.cacheDir,
                                                    draft = draft,
                                                    bitmap = matted,
                                                    asPng = true,
                                                    isMatted = true,
                                                )
                                            } finally {
                                                matted.recycle()
                                            }
                                        }.onSuccess { updated ->
                                            onDraftsChange(drafts.map { if (it.id == draft.id) updated else it })
                                        }.onFailure { err ->
                                            onError("抠图失败：${err.message}")
                                        }
                                        mattingIds = mattingIds - draft.id
                                    }
                                },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 1.5.dp,
                                            color = Color.White,
                                        )
                                        Text(
                                            text = " 抠图中",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoFixHigh,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = Color.White,
                                        )
                                        Text(
                                            text = if (draft.isMatted) " 已抠图" else " 抠图",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
