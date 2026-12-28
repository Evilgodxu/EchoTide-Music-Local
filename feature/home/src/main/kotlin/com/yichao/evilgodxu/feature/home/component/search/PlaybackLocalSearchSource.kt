package com.yichao.evilgodxu.feature.home.component.search

import android.content.Context
import com.yichao.evilgodxu.core.data.metadata.parseTrackArtists
import com.yichao.evilgodxu.core.data.playback.state.MusicPlaybackState
import com.yichao.evilgodxu.core.data.playback.state.playTrackAt
import com.yichao.evilgodxu.core.data.playlist.PlaylistStore
import com.yichao.evilgodxu.core.model.MusicTrack
import com.yichao.evilgodxu.core.model.Playlist
import com.yichao.evilgodxu.core.ui.observeSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

// 本地搜索数据源：过滤本地曲库与歌单，起播走播放状态
internal class PlaybackLocalSearchSource(
    private val context: Context,
    private val playbackState: MusicPlaybackState,
    private val playlistStore: PlaylistStore,
) : LocalSearchSource {

    override fun snapshot(): LocalSearchUiState = buildState()

    override fun observe(): Flow<LocalSearchUiState> =
        observeSnapshot(playbackState.stateFlow, playbackState.searchPanelState, playlistStore.state) {
            buildState()
        }

    private fun buildState(): LocalSearchUiState {
        val base = filterLocalSearch(
            tracks = playbackState.libraryTracks,
            playlists = playlistStore.playlists,
            rawQuery = playbackState.searchQuery,
        )
        return base.copy(
            currentTrackId = playbackState.currentTrack?.id,
            isPlaying = playbackState.isPlaying,
            likedIds = playbackState.likedIds,
        )
    }

    override fun setQuery(query: String) {
        playbackState.setSearchQuery(query)
    }

    override fun setResultsVisible(visible: Boolean) {
        playbackState.setSearchResultsVisible(visible)
    }

    override fun playTrack(trackId: Long) {
        val exists = playbackState.libraryTracks.any { it.id == trackId }
        if (!exists) return
        // 当前队列是过滤结果时先回到完整曲库，避免找不到目标曲目
        if (playbackState.playlist.none { it.id == trackId }) {
            playbackState.queueFilter = null
            playbackState.playlist = playbackState.defaultPlaylist
            playbackState.followPlaybackQueue()
        }
        val index = playbackState.playlist.indexOfFirst { it.id == trackId }
        if (index < 0) return
        playbackState.playbackScope.launch {
            playTrackAt(context, playbackState, index)
        }
        playbackState.returnToPlayerRequested = true
    }

    override fun toggleFavorite(trackId: Long) {
        playbackState.toggleFavorite(trackId)
    }
}

/** 本地曲库过滤：歌曲 / 艺人 / 专辑 / 歌单 */
internal fun filterLocalSearch(
    tracks: List<MusicTrack>,
    playlists: List<Playlist>,
    rawQuery: String,
): LocalSearchUiState {
    val query = rawQuery.trim()
    if (query.isEmpty()) return LocalSearchUiState(query = rawQuery)
    val matchedTracks = tracks.filter { track ->
        track.title.contains(query, ignoreCase = true) ||
            track.artist.contains(query, ignoreCase = true) ||
            track.albumName.contains(query, ignoreCase = true)
    }.take(MAX_TRACK_RESULTS)
    val matchedArtists = tracks.asSequence()
        .flatMap { parseTrackArtists(it.artist).asSequence() }
        .map { it.trim() }
        .filter { it.isNotBlank() && it.contains(query, ignoreCase = true) }
        .distinct()
        .take(MAX_GROUP_RESULTS)
        .toList()
    val matchedAlbums = tracks.asSequence()
        .map { it.albumName.trim() }
        .filter { it.isNotBlank() && it.contains(query, ignoreCase = true) }
        .distinct()
        .take(MAX_GROUP_RESULTS)
        .toList()
    val matchedPlaylists = playlists.filter { it.name.contains(query, ignoreCase = true) }
        .take(MAX_GROUP_RESULTS)
    return LocalSearchUiState(
        query = rawQuery,
        tracks = matchedTracks,
        artists = matchedArtists,
        albums = matchedAlbums,
        playlists = matchedPlaylists,
    )
}

private const val MAX_TRACK_RESULTS = 100
private const val MAX_GROUP_RESULTS = 20