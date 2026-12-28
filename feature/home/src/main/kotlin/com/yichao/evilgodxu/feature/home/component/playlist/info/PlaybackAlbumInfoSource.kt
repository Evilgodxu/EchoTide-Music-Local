package com.yichao.evilgodxu.feature.home.component.playlist.info

import android.content.Context
import com.yichao.evilgodxu.core.data.metadata.TagField
import com.yichao.evilgodxu.core.data.metadata.TrackMetadataEditor
import com.yichao.evilgodxu.core.data.playback.format.TrackAudioInfoReader
import com.yichao.evilgodxu.core.data.playback.state.MusicPlaybackState
import com.yichao.evilgodxu.core.model.MusicTrack
import com.yichao.evilgodxu.core.ui.observeSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

internal class PlaybackAlbumInfoSource(
    private val playbackState: MusicPlaybackState,
    private val context: Context,
) : AlbumInfoSource {

    override fun snapshot(): AlbumInfoUiState = AlbumInfoUiState()

    override fun observe(): Flow<AlbumInfoUiState> =
        observeSnapshot(playbackState.stateFlow, playbackState.searchPanelState) { snapshot() }

    override suspend fun loadInfo(track: MusicTrack): AlbumTrackInfo = readAlbumTrackInfo(context, track)
}

// 标签读内嵌值，规格读容器头与平台元数据
private suspend fun readAlbumTrackInfo(context: Context, track: MusicTrack): AlbumTrackInfo {
    val tags = TrackMetadataEditor.read(context, track)?.fields
    val format = withContext(Dispatchers.IO) { TrackAudioInfoReader.readIdleFormat(context, track) }
    val fields = TagField.entries.mapNotNull { field ->
        // 标题/艺术家/专辑回落口径与编辑页一致
        val value = when (field) {
            TagField.TITLE -> tags?.get(field)?.takeIf { it.isNotBlank() } ?: track.title.takeIf { it.isNotBlank() }
            TagField.ARTIST -> tags?.get(field)?.takeIf { it.isNotBlank() } ?: track.artist.takeIf { it.isNotBlank() }
            TagField.ALBUM -> tags?.get(field)?.takeIf { it.isNotBlank() } ?: track.albumName.takeIf { it.isNotBlank() }
            else -> tags?.get(field)
        }
        value?.takeIf { it.isNotBlank() }?.let { field to it }
    }.toMap()
    // 容器头与 mime 都读不出时用扩展名兜底
    val codec = format?.format?.takeIf { it.isNotBlank() }
        ?: track.path.substringAfterLast('.', "").takeIf { it.isNotBlank() }?.uppercase()
    return AlbumTrackInfo(
        fields = fields,
        durationMs = track.duration,
        path = track.path.ifBlank { track.audioUri },
        codec = codec,
        format = format,
    )
}