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
import com.yichao.evilgodxu.feature.home.component.player.ProgressSection

// 进度区接线：工厂在非组合上下文执行，依赖先取出
@Composable
internal fun ProgressSectionHost(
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
    ProgressSection(
        displayTrackId = uiState.displayTrackId,
        durationMs = uiState.durationMs,
        positionMs = uiState.positionMs,
        format = uiState.format,
        outputDevice = uiState.outputDevice,
        onSeek = viewModel::onSeek,
        modifier = modifier,
        contentColor = contentColor,
    )
}