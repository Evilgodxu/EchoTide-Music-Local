package com.yichao.evilgodxu.feature.home.component.search

import com.yichao.evilgodxu.core.model.MusicTrack
import com.yichao.evilgodxu.core.model.Playlist
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 本地搜索：按歌曲/艺人/专辑/歌单过滤本地曲库，并驱动界面状态 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalSearchViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun track(
        id: Long,
        title: String,
        artist: String = "周杰伦",
        album: String = "叶惠美",
    ) = MusicTrack(
        id = id,
        path = "/music/$id.flac",
        audioUri = "file:///music/$id.flac",
        title = title,
        artist = artist,
        duration = 1_000L,
        albumId = 1L,
        albumName = album,
    )

    private val tracks = listOf(
        track(1L, "晴天"),
        track(2L, "七里香", album = "七里香"),
        track(3L, "夜曲", artist = "周杰伦 / 费玉清"),
    )
    private val playlists = listOf(Playlist(id = 10L, name = "晴天歌单", trackIds = listOf(1L), createdAt = 0L))

    @Test
    fun `空关键词返回空结果并保留原输入`() {
        val state = filterLocalSearch(tracks, playlists, "   ")

        assertFalse(state.hasResults)
        assertEquals("   ", state.query)
    }

    @Test
    fun `关键词命中歌曲标题、艺人、专辑与歌单`() {
        val state = filterLocalSearch(tracks, playlists, "晴天")

        assertEquals(listOf(1L), state.tracks.map { it.id })
        assertEquals(listOf("晴天歌单"), state.playlists.map { it.name })
    }

    @Test
    fun `多艺人按分隔符拆分后参与过滤`() {
        val state = filterLocalSearch(tracks, playlists, "费玉清")

        assertEquals(listOf(3L), state.tracks.map { it.id })
        assertTrue(state.artists.contains("费玉清"))
    }

    @Test
    fun `大小写不敏感匹配标题`() {
        val english = listOf(track(4L, "Hello World", artist = "Adele"))
        val state = filterLocalSearch(english, emptyList(), "hello")

        assertEquals(listOf(4L), state.tracks.map { it.id })
    }

    @Test
    fun `输入驱动搜索并切换结果展示，清空复位`() = runTest(dispatcher) {
        val source = FakeLocalSearchSource()
        source.replace(LocalSearchUiState(tracks = tracks, playlists = playlists))
        val viewModel = LocalSearchViewModel(source)
        runCurrent()

        viewModel.onQueryChange("晴天")
        runCurrent()
        assertEquals("晴天", source.query)
        assertTrue(source.resultsVisible)
        assertEquals(listOf(1L), viewModel.uiState.value.tracks.map { it.id })

        viewModel.onClearQuery()
        runCurrent()
        assertEquals("", source.query)
        assertFalse(source.resultsVisible)
    }

    @Test
    fun `曲目信息发起搜索直接展示结果`() = runTest(dispatcher) {
        val source = FakeLocalSearchSource()
        val viewModel = LocalSearchViewModel(source)
        runCurrent()

        viewModel.onSearchFor("周杰伦")
        runCurrent()

        assertEquals("周杰伦", source.query)
        assertTrue(source.resultsVisible)
    }

    @Test
    fun `点击曲目与收藏转发到数据源`() = runTest(dispatcher) {
        val source = FakeLocalSearchSource()
        val viewModel = LocalSearchViewModel(source)
        runCurrent()

        viewModel.onTrackClick(2L)
        viewModel.onToggleFavorite(3L)
        runCurrent()

        assertEquals(listOf(2L), source.playedTrackIds)
        assertEquals(listOf(3L), source.toggledFavorites)
    }
}

private class FakeLocalSearchSource : LocalSearchSource {
    private val state = MutableStateFlow(LocalSearchUiState())
    private val allTracks = mutableListOf<MusicTrack>()
    private val allPlaylists = mutableListOf<Playlist>()
    var query: String = ""
        private set
    var resultsVisible: Boolean = false
        private set
    val playedTrackIds = mutableListOf<Long>()
    val toggledFavorites = mutableListOf<Long>()

    fun replace(value: LocalSearchUiState) {
        allTracks.clear()
        allTracks += value.tracks
        allPlaylists.clear()
        allPlaylists += value.playlists
        recompute()
    }

    private fun recompute() {
        val base = filterLocalSearch(allTracks, allPlaylists, query)
        state.value = base.copy(currentTrackId = state.value.currentTrackId)
    }

    override fun snapshot(): LocalSearchUiState = state.value

    override fun observe(): Flow<LocalSearchUiState> = state

    override fun setQuery(query: String) {
        this.query = query
        recompute()
    }

    override fun setResultsVisible(visible: Boolean) {
        resultsVisible = visible
    }

    override fun playTrack(trackId: Long) {
        playedTrackIds += trackId
    }

    override fun toggleFavorite(trackId: Long) {
        toggledFavorites += trackId
    }
}