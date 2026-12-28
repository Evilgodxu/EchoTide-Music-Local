package com.yichao.evilgodxu.feature.home.component.progress

import androidx.compose.runtime.Immutable
import com.yichao.evilgodxu.core.model.AudioOutputDevice
import com.yichao.evilgodxu.core.model.AudioSignalPathFormat

/** 进度条与音频信息条的界面快照：时间读数随轮询节奏刷新，格式随播放状态变化 */
@Immutable
internal data class ProgressUiState(
    // 展示曲目标识，作为进度动画作用域
    val displayTrackId: Long? = null,
    // 展示用总时长
    val durationMs: Long = 0L,
    // 展示用当前位置；播放器未就绪时为 0
    val positionMs: Long = 0L,
    // 可拖动跳转的播放器真实时长
    val seekableDurationMs: Long = 0L,
    // 归属当前曲目与音源的源格式，不符时为 null
    val format: AudioSignalPathFormat? = null,
    val outputDevice: AudioOutputDevice = AudioOutputDevice.Speaker,
)