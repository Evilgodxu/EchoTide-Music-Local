package com.yichao.evilgodxu.core.data.playback.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSignalPathStateTest {

    private fun newState() = AudioSignalPathState(
        scope = { CoroutineScope(Dispatchers.Unconfined) },
        context = { null },
        currentTrack = { null },
    )

    @Test
    fun `响度均衡生效读数随上报更新且拆流清空`() {
        val state = newState()

        state.recordVolumeGainApplied(true)
        assertTrue(state.volumeGainApplied)

        state.clearChainReadings()
        assertFalse(state.volumeGainApplied)
    }
}
