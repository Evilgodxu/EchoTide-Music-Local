package com.yichao.evilgodxu.feature.home.component.progress

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yichao.evilgodxu.feature.home.LocalHomeDependencies
import com.yichao.evilgodxu.feature.home.component.player.TrackFormatInfoSection

// 音频信息条接线（横屏播放器等直接展示它的场景）：工厂在非组合上下文执行，依赖先取出
@Composable
internal fun TrackFormatInfoSectionHost(
    modifier: Modifier = Modifier,
    contentColor: Color? = null,
) {
    val playbackState = LocalHomeDependencies.current.playbackState
    val viewModel: ProgressViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                ProgressViewModel(PlaybackProgressSource(playbackState))
            }
        },
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    TrackFormatInfoSection(
        format = uiState.format,
        outputDevice = uiState.outputDevice,
        modifier = modifier,
        contentColor = contentColor,
    )
}