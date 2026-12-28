package com.yichao.evilgodxu.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

// 本地内容 URI 图片：解码与淡入都收口在此
@Composable
public fun LocalImage(
    url: String?,
    contentDescription: String?,
    targetSize: Dp,
    modifier: Modifier = Modifier,
    // 取图期间垫底色，默认透明
    placeholderColor: Color = Color.Transparent,
    fadeInMillis: Int = COVER_FADE_IN_MS,
) {
    val density = LocalDensity.current
    val targetPx = remember(targetSize, density) { coverThumbnailSize(density, targetSize) }
    val coverVisuals = LocalCoverVisuals.current
    var bitmap by remember(url, targetPx) {
        mutableStateOf(url?.let { coverVisuals.peekLocalImage(it, targetPx) })
    }
    LaunchedEffect(url, targetPx) {
        val pending = url ?: return@LaunchedEffect
        // 首帧已命中的不再重复取图
        if (bitmap == null) bitmap = coverVisuals.loadLocalImage(pending, targetPx)
    }
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    CoverTransition(
        bitmap = image,
        contentDescription = contentDescription,
        placeholderColor = placeholderColor,
        modifier = modifier,
        // 占位交由父容器表现
        placeholderIconSize = null,
        fadeInMillis = fadeInMillis,
    )
}