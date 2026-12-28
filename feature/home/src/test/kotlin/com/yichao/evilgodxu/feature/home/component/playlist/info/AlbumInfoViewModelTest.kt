package com.yichao.evilgodxu.feature.home.component.playlist.info

import com.yichao.evilgodxu.core.data.metadata.TagField
import com.yichao.evilgodxu.core.model.MusicTrack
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** 专辑信息栏状态持有者：本地信息读取与源快照同步 */
@OptIn(ExperimentalCoroutinesApi::class)
class AlbumInfoViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun track(id: Long = 1L) = MusicTrack(
        id = id,
        path = "/music/$id.flac",
        audioUri = "file:///music/$id.flac",
        title = "曲目$id",
        artist = "歌手",
        duration = 1_000L,
        albumId = 1L,
    )

    @Test
    fun `初始状态带曲目身份且信息未读取`() = runTest(dispatcher) {
        val source = FakeAlbumInfoSource()
        val viewModel = AlbumInfoViewModel(source, track(1L))
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(1L, state.trackId)
        assertEquals("曲目1", state.fallbackTitle)
        assertNull(state.info)
    }

    @Test
    fun `可见时读取曲目信息`() = runTest(dispatcher) {
        val source = FakeAlbumInfoSource()
        val viewModel = AlbumInfoViewModel(source, track(1L))
        runCurrent()

        viewModel.onVisible()
        runCurrent()

        assertEquals(1, source.loadCalls)
        assertEquals("标签标题", viewModel.uiState.value.info?.fields?.get(TagField.TITLE))
    }

    @Test
    fun `曲目为空时可见也不读取`() = runTest(dispatcher) {
        val source = FakeAlbumInfoSource()
        val viewModel = AlbumInfoViewModel(source, null)
        runCurrent()

        viewModel.onVisible()
        runCurrent()

        assertEquals(0, source.loadCalls)
        assertNull(viewModel.uiState.value.info)
    }
}

private class FakeAlbumInfoSource : AlbumInfoSource {
    val state = MutableStateFlow(AlbumInfoUiState())
    var loadCalls = 0

    private val info = AlbumTrackInfo(
        fields = mapOf(TagField.TITLE to "标签标题"),
        durationMs = 1_000L,
        path = "/music/1.flac",
        codec = "FLAC",
        format = null,
    )

    override fun snapshot(): AlbumInfoUiState = state.value

    override fun observe(): Flow<AlbumInfoUiState> = state

    override suspend fun loadInfo(track: MusicTrack): AlbumTrackInfo {
        loadCalls++
        return info
    }
}