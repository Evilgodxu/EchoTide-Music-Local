package com.yichao.evilgodxu.feature.home.component.cover

import com.yichao.evilgodxu.core.data.metadata.CoverExporter
import com.yichao.evilgodxu.core.model.MusicTrack
import com.yichao.evilgodxu.core.model.RecentCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 竖屏封面区状态持有者：长按菜单、本地封面选择与保存导出 */
@OptIn(ExperimentalCoroutinesApi::class)
class PortraitCoverViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `无当前曲目时长按不弹菜单`() = runTest(dispatcher) {
        val source = FakePortraitCoverSource().apply { replaceTrack(null) }
        val viewModel = PortraitCoverViewModel(source)
        runCurrent()

        viewModel.onOpenMenu()
        runCurrent()

        assertFalse(viewModel.uiState.value.menuVisible)
    }

    @Test
    fun `有当前曲目时长按弹出并可收起菜单`() = runTest(dispatcher) {
        val source = FakePortraitCoverSource()
        val viewModel = PortraitCoverViewModel(source)
        runCurrent()

        viewModel.onOpenMenu()
        runCurrent()
        assertTrue(viewModel.uiState.value.menuVisible)

        viewModel.onDismissMenu()
        runCurrent()
        assertFalse(viewModel.uiState.value.menuVisible)
    }

    @Test
    fun `保存封面成功发出一次性提示，失败显示横幅`() = runTest(dispatcher) {
        val source = FakePortraitCoverSource().apply { exportResult = CoverExporter.Result.Saved }
        val viewModel = PortraitCoverViewModel(source)
        runCurrent()
        viewModel.onOpenMenu()

        viewModel.onSaveCover()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.menuVisible)
        assertEquals(CoverSaveToast.Saved, viewModel.uiState.value.toast)

        viewModel.onToastConsumed()
        runCurrent()
        assertNull(viewModel.uiState.value.toast)

        source.exportResult = CoverExporter.Result.Failed
        viewModel.onSaveCover()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.saveFailed)
        assertNull(viewModel.uiState.value.toast)
    }

    @Test
    fun `本地封面打开、加载候选与取消清空`() = runTest(dispatcher) {
        val source = FakePortraitCoverSource()
        val viewModel = PortraitCoverViewModel(source)
        runCurrent()

        viewModel.onLocalCover()
        viewModel.onLoadLocalCovers()
        runCurrent()
        assertTrue(viewModel.uiState.value.localVisible)
        assertFalse(viewModel.uiState.value.menuVisible)
        assertEquals(1, source.loadLocalCalls)

        viewModel.onLocalCoverCancel()
        runCurrent()
        assertFalse(viewModel.uiState.value.localVisible)
        assertNull(viewModel.uiState.value.selectedLocalCover)
        assertEquals(1, source.clearLocalCalls)
    }

    @Test
    fun `确认本地封面成功关闭对话框，失败保留并可重试`() = runTest(dispatcher) {
        val source = FakePortraitCoverSource()
        val cover = RecentCover(uri = "content://cover/1", id = 1L)
        val viewModel = PortraitCoverViewModel(source)
        runCurrent()
        viewModel.onLocalCover()
        viewModel.onLocalCoverSelected(cover)

        viewModel.onLocalCoverConfirm()
        advanceUntilIdle()

        assertEquals(listOf(cover), source.appliedCovers)
        assertFalse(viewModel.uiState.value.localVisible)
        assertFalse(viewModel.uiState.value.saveFailed)
        assertNull(viewModel.uiState.value.selectedLocalCover)

        source.applyLocalResult = false
        viewModel.onLocalCover()
        viewModel.onLocalCoverSelected(cover)
        viewModel.onLocalCoverConfirm()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.localVisible)
        assertTrue(viewModel.uiState.value.saveFailed)
        assertFalse(viewModel.uiState.value.saving)
        assertEquals(cover, viewModel.uiState.value.selectedLocalCover)

        viewModel.onDismissSaveFailed()
        runCurrent()
        assertFalse(viewModel.uiState.value.saveFailed)
    }

    @Test
    fun `切歌后旧对话框的本地封面确认作废`() = runTest(dispatcher) {
        val source = FakePortraitCoverSource()
        val cover = RecentCover(uri = "content://cover/1", id = 1L)
        val viewModel = PortraitCoverViewModel(source)
        runCurrent()
        viewModel.onLocalCover()
        viewModel.onLocalCoverSelected(cover)
        source.replaceTrack(track(2L))

        viewModel.onLocalCoverConfirm()
        runCurrent()

        assertTrue(source.appliedCovers.isEmpty())
        assertFalse(viewModel.uiState.value.saving)
    }

    private fun track(id: Long) = MusicTrack(
        id = id,
        path = "/music/$id.flac",
        audioUri = "file:///music/$id.flac",
        title = "晴天",
        artist = "周杰伦",
        duration = 1_000L,
        albumId = 1L,
    )
}

private class FakePortraitCoverSource : PortraitCoverSource {
    private val _state = MutableStateFlow(PortraitCoverUiState(currentTrack = defaultTrack()))
    val appliedCovers = mutableListOf<RecentCover>()
    var loadLocalCalls = 0
    var clearLocalCalls = 0
    var applyLocalResult = true
    var exportResult = CoverExporter.Result.Saved

    override fun snapshot(): PortraitCoverUiState = _state.value

    override fun observe(): Flow<PortraitCoverUiState> = _state

    fun replaceTrack(track: MusicTrack?) {
        _state.value = _state.value.copy(currentTrack = track)
    }

    override suspend fun loadLocalCovers() {
        loadLocalCalls++
    }

    override fun clearLocalCovers() {
        clearLocalCalls++
        _state.value = _state.value.copy(localCandidates = emptyList())
    }

    override suspend fun applyLocalCover(cover: RecentCover): Boolean {
        appliedCovers += cover
        return applyLocalResult
    }

    override suspend fun exportCover(): CoverExporter.Result = exportResult

    private companion object {
        fun defaultTrack() = MusicTrack(
            id = 1L,
            path = "/music/1.flac",
            audioUri = "file:///music/1.flac",
            title = "晴天",
            artist = "周杰伦",
            duration = 1_000L,
            albumId = 1L,
        )
    }
}