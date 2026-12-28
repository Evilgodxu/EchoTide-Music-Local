package com.yichao.evilgodxu.feature.home.component.playlist.info

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yichao.evilgodxu.core.model.MusicTrack
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 专辑信息栏数据出口：读标签与规格，生产实现桥接播放状态与文件读写 */
internal interface AlbumInfoSource {
    fun snapshot(): AlbumInfoUiState

    fun observe(): Flow<AlbumInfoUiState>

    suspend fun loadInfo(track: MusicTrack): AlbumTrackInfo
}

/** 专辑信息栏状态持有者：文件读取上收，组件只渲染快照 */
internal class AlbumInfoViewModel(
    private val source: AlbumInfoSource,
    private val track: MusicTrack?,
) : ViewModel() {

    private data class LocalState(
        val info: AlbumTrackInfo? = null,
    )

    private val local = MutableStateFlow(LocalState())

    val uiState: StateFlow<AlbumInfoUiState> = combine(source.observe(), local) { state, local ->
        state.copy(
            trackId = track?.id,
            fallbackTitle = track?.title.orEmpty(),
            info = local.info,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        source.snapshot().copy(trackId = track?.id, fallbackTitle = track?.title.orEmpty()),
    )

    // 信息页可见时重读；不可见时不读文件（两页常驻合成树）
    fun onVisible() {
        val target = track ?: return
        viewModelScope.launch {
            val loaded = source.loadInfo(target)
            local.update { it.copy(info = loaded) }
        }
    }
}