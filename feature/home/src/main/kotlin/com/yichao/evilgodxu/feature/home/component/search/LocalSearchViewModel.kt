package com.yichao.evilgodxu.feature.home.component.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yichao.evilgodxu.core.model.MusicTrack
import com.yichao.evilgodxu.core.model.Playlist
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** 本地搜索界面状态：只包含本地曲库过滤结果 */
internal data class LocalSearchUiState(
    val query: String = "",
    val tracks: List<MusicTrack> = emptyList(),
    val artists: List<String> = emptyList(),
    val albums: List<String> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val currentTrackId: Long? = null,
    val isPlaying: Boolean = false,
    val likedIds: Set<Long> = emptySet(),
) {
    val hasResults: Boolean
        get() = tracks.isNotEmpty() || artists.isNotEmpty() || albums.isNotEmpty() || playlists.isNotEmpty()
}

/** 本地搜索面板的数据出口：状态读取与动作转发 */
internal interface LocalSearchSource {
    fun snapshot(): LocalSearchUiState

    fun observe(): Flow<LocalSearchUiState>

    fun setQuery(query: String)

    fun setResultsVisible(visible: Boolean)

    fun playTrack(trackId: Long)

    fun toggleFavorite(trackId: Long)
}

/** 本地搜索面板状态持有者：界面只拿 uiState 与回调 */
internal class LocalSearchViewModel(
    private val source: LocalSearchSource,
) : ViewModel() {

    val uiState: StateFlow<LocalSearchUiState> = source.observe()
        .stateIn(viewModelScope, SharingStarted.Eagerly, source.snapshot())

    fun onQueryChange(query: String) {
        source.setQuery(query)
        source.setResultsVisible(query.isNotBlank())
    }

    // 由曲目信息发起搜索：写入关键词并切到结果视图
    fun onSearchFor(query: String) {
        source.setQuery(query)
        source.setResultsVisible(true)
    }

    fun onClearQuery() {
        onQueryChange("")
    }

    // 点击艺人/专辑/歌单结果，把关键词收敛到该名称继续过滤
    fun onKeywordClick(keyword: String) {
        onQueryChange(keyword)
    }

    fun onTrackClick(trackId: Long) {
        source.playTrack(trackId)
    }

    fun onToggleFavorite(trackId: Long) {
        source.toggleFavorite(trackId)
    }
}