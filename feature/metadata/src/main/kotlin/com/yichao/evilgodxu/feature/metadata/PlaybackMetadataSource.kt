package com.yichao.evilgodxu.feature.metadata

import com.yichao.evilgodxu.core.data.playback.state.MusicPlaybackState
import com.yichao.evilgodxu.core.model.MusicTrack
import kotlinx.coroutines.launch

internal class PlaybackMetadataSource(
    private val playbackState: MusicPlaybackState,
    private val trackId: Long,
) : MetadataSource {

    override fun track(): MusicTrack? =
        playbackState.playlist.firstOrNull { it.id == trackId }
            ?: playbackState.libraryTracks.firstOrNull { it.id == trackId }

    override fun allTracks(): List<MusicTrack> = playbackState.playlist + playbackState.libraryTracks

    override suspend fun onTrackWritten(track: MusicTrack, coverChanged: Boolean) {
        playbackState.updateTrack(track)
        if (coverChanged) playbackState.coverCache.bumpCoverRevision()
    }

    override fun launchInPlaybackScope(block: suspend () -> Unit) {
        playbackState.playbackScope.launch { block() }
    }
}