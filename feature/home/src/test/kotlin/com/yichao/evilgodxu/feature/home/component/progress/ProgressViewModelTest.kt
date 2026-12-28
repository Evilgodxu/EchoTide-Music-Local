package com.yichao.evilgodxu.feature.home.component.progress

import com.yichao.evilgodxu.core.model.AudioOutputDevice
import com.yichao.evilgodxu.core.model.AudioSignalPathFormat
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 进度区状态持有者：快照桥接与拖动跳转换算 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModelTest {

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
    fun `初始状态取源当前快照`() = runTest(dispatcher) {
        val source = FakeProgressSource()
        val viewModel = ProgressViewModel(source)
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(1L, state.displayTrackId)
        assertEquals(200_000L, state.durationMs)
        assertEquals(50_000L, state.positionMs)
        assertEquals(190_000L, state.seekableDurationMs)
        assertEquals("audio/flac", state.format?.format)
        assertEquals(AudioOutputDevice.Bluetooth, state.outputDevice)
    }

    @Test
    fun `源快照变化后界面状态同步更新`() = runTest(dispatcher) {
        val source = FakeProgressSource()
        val viewModel = ProgressViewModel(source)
        runCurrent()

        source.replace(source.state.value.copy(positionMs = 61_000L))
        runCurrent()

        assertEquals(61_000L, viewModel.uiState.value.positionMs)
    }

    @Test
    fun `松手按比例换算为目标位置并跳转`() = runTest(dispatcher) {
        val source = FakeProgressSource()
        val viewModel = ProgressViewModel(source)

        viewModel.onSeek(0.5f)

        assertEquals(listOf(95_000L), source.seeks)
    }

    @Test
    fun `比例越界时钳制在总时长范围内`() = runTest(dispatcher) {
        val source = FakeProgressSource()
        val viewModel = ProgressViewModel(source)

        viewModel.onSeek(-0.3f)
        viewModel.onSeek(1.4f)

        assertEquals(listOf(0L, 190_000L), source.seeks)
    }

    @Test
    fun `播放器总时长未知时不跳转`() = runTest(dispatcher) {
        val source = FakeProgressSource().apply {
            replace(state.value.copy(seekableDurationMs = 0L))
        }
        val viewModel = ProgressViewModel(source)

        viewModel.onSeek(0.5f)

        assertTrue(source.seeks.isEmpty())
    }
}

private class FakeProgressSource : ProgressSource {
    val state = MutableStateFlow(
        ProgressUiState(
            displayTrackId = 1L,
            durationMs = 200_000L,
            positionMs = 50_000L,
            seekableDurationMs = 190_000L,
            format = AudioSignalPathFormat(
                format = "audio/flac",
                sampleRate = 44_100,
                outputRate = 48_000,
                bitDepth = 16,
                channels = 2,
                bitrate = 900,
            ),
            outputDevice = AudioOutputDevice.Bluetooth,
        )
    )
    val seeks = mutableListOf<Long>()

    fun replace(value: ProgressUiState) {
        state.value = value
    }

    override fun snapshot(): ProgressUiState = state.value

    override fun observe(): Flow<ProgressUiState> = state

    override fun seekTo(positionMs: Long) {
        seeks += positionMs
    }
}