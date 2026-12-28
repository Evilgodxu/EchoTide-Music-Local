package com.yichao.evilgodxu.feature.home.component.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yichao.evilgodxu.feature.home.LocalHomeDependencies

// 首页本地搜索页生命周期接线：工厂在非组合上下文执行，依赖先取出
@Composable
internal fun localSearchViewModel(): LocalSearchViewModel {
    val deps = LocalHomeDependencies.current
    val context = LocalContext.current.applicationContext
    return viewModel(
        factory = viewModelFactory {
            initializer {
                LocalSearchViewModel(
                    PlaybackLocalSearchSource(
                        context = context,
                        playbackState = deps.playbackState,
                        playlistStore = deps.playlistStore,
                    ),
                )
            }
        },
    )
}

@Composable
internal fun LocalSearchPanelHost(modifier: Modifier = Modifier) {
    val viewModel = localSearchViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LocalSearchPanel(
        uiState = uiState,
        onQueryChange = viewModel::onQueryChange,
        onClearQuery = viewModel::onClearQuery,
        onKeywordClick = viewModel::onKeywordClick,
        onTrackClick = viewModel::onTrackClick,
        onToggleFavorite = viewModel::onToggleFavorite,
        modifier = modifier,
    )
}