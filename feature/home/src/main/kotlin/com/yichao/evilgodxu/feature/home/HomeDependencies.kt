package com.yichao.evilgodxu.feature.home

import androidx.compose.runtime.staticCompositionLocalOf
import com.yichao.evilgodxu.core.data.library.PlaylistRefresher
import com.yichao.evilgodxu.core.data.metadata.MetadataEnricher
import com.yichao.evilgodxu.core.data.playback.state.MusicPlaybackState
import com.yichao.evilgodxu.core.data.playlist.AlbumOrderStore
import com.yichao.evilgodxu.core.data.playlist.ArtistOrderStore
import com.yichao.evilgodxu.core.data.playlist.FavoriteOrderStore
import com.yichao.evilgodxu.core.data.playlist.PlaylistStore
import com.yichao.evilgodxu.core.data.repository.SettingsRepository

// 首页内部流程依赖：由 HomeScreen 根入口以显式参数接收后提供，内部子组件按能力读取而不层层穿参
internal class HomeDependencies(
    val playbackState: MusicPlaybackState,
    val playlistStore: PlaylistStore,
    val artistOrderStore: ArtistOrderStore,
    val albumOrderStore: AlbumOrderStore,
    val favoriteOrderStore: FavoriteOrderStore,
    val metadataEnricher: MetadataEnricher,
    val playlistRefresher: PlaylistRefresher,
    val settingsRepository: SettingsRepository,
)

internal val LocalHomeDependencies = staticCompositionLocalOf<HomeDependencies> {
    error("HomeDependencies is not provided")
}