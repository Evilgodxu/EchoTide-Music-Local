package com.yichao.evilgodxu.feature.home.component.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yichao.evilgodxu.core.ui.SEARCH_BAR_BORDER_ALPHA
import com.yichao.evilgodxu.core.ui.SEARCH_BAR_FILL_ALPHA
import com.yichao.evilgodxu.core.ui.SearchInputBar
import com.yichao.evilgodxu.core.ui.verticalListEdgeFade
import com.yichao.evilgodxu.feature.home.R
import com.yichao.evilgodxu.feature.home.component.playlist.PlaylistTrackRow

// 本地搜索面板：输入框 + 本地曲库过滤结果
@Composable
internal fun LocalSearchPanel(
    uiState: LocalSearchUiState,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onKeywordClick: (String) -> Unit,
    onTrackClick: (Long) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
        ) {
            SearchInputBar(
                placeholder = stringResource(R.string.music_panel_search_placeholder),
                query = uiState.query,
                onQueryChange = onQueryChange,
                onFocusChanged = {},
                fillColor = Color.White.copy(alpha = SEARCH_BAR_FILL_ALPHA),
                borderColor = Color.White.copy(alpha = SEARCH_BAR_BORDER_ALPHA),
                textColor = Color.White,
                hintColor = Color.White.copy(alpha = 0.6f),
            )
        }
        when {
            uiState.query.isBlank() -> CenteredHint(stringResource(R.string.music_panel_search_empty_hint))
            !uiState.hasResults -> CenteredHint(stringResource(R.string.music_panel_search_no_results))
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp)
                    .verticalListEdgeFade(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (uiState.tracks.isNotEmpty()) {
                    item(key = "section_tracks") {
                        SearchSectionLabel(
                            text = stringResource(R.string.local_search_section_songs),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                    items(uiState.tracks, key = { "track_${it.id}" }) { track ->
                        PlaylistTrackRow(
                            track = track,
                            isActive = uiState.currentTrackId == track.id,
                            isPlaying = uiState.isPlaying,
                            isLiked = track.id in uiState.likedIds,
                            onClick = { onTrackClick(track.id) },
                            onLongClick = {},
                            onFavoriteClick = { onToggleFavorite(track.id) },
                        )
                    }
                }
                if (uiState.artists.isNotEmpty()) {
                    item(key = "section_artists") {
                        SearchSectionLabel(
                            text = stringResource(R.string.local_search_section_artists),
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                        )
                    }
                    items(uiState.artists, key = { "artist_$it" }) { artist ->
                        LocalSearchGroupRow(name = artist, onClick = { onKeywordClick(artist) })
                    }
                }
                if (uiState.albums.isNotEmpty()) {
                    item(key = "section_albums") {
                        SearchSectionLabel(
                            text = stringResource(R.string.local_search_section_albums),
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                        )
                    }
                    items(uiState.albums, key = { "album_$it" }) { album ->
                        LocalSearchGroupRow(name = album, onClick = { onKeywordClick(album) })
                    }
                }
                if (uiState.playlists.isNotEmpty()) {
                    item(key = "section_playlists") {
                        SearchSectionLabel(
                            text = stringResource(R.string.local_search_section_playlists),
                            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
                        )
                    }
                    items(uiState.playlists, key = { "playlist_${it.id}" }) { playlist ->
                        LocalSearchGroupRow(name = playlist.name, onClick = { onKeywordClick(playlist.name) })
                    }
                }
            }
        }
    }
}

@Composable
private fun CenteredHint(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun LocalSearchGroupRow(
    name: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.local_search_filter_action),
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}