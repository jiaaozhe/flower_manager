package com.flowermanager.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import java.io.File

/**
 * 面向列表与画廊优化的本地图片组件：按目标像素尺寸直接降采样解码，避免为缩略图分配全尺寸位图。
 */
@Composable
fun GardenPhoto(
    file: File,
    contentDescription: String?,
    maxPx: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val request = remember(file.path, maxPx) {
        ImageRequest.Builder(context)
            .data(file)
            .size(Size(maxPx, maxPx))
            .precision(Precision.INEXACT)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
    )
}
