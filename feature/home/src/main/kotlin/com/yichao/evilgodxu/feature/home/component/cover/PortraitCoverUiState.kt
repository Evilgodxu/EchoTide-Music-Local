package com.yichao.evilgodxu.feature.home.component.cover

import androidx.compose.runtime.Immutable
import com.yichao.evilgodxu.core.model.MusicTrack
import com.yichao.evilgodxu.core.model.RecentCover
import com.yichao.evilgodxu.core.model.TrackSwitchKind

// 保存封面到相册的成功提示，界面消费后清空
internal enum class CoverSaveToast { Saved, NoEmbeddedCover }

/** 竖屏封面区的界面快照：展示曲目、长按菜单与本地封面选择 */
@Immutable
internal data class PortraitCoverUiState(
    // 展示曲目，用于封面切换动画
    val displayTrack: MusicTrack? = null,
    val displayTrackSwitchKind: TrackSwitchKind = TrackSwitchKind.Select,
    // 当前曲目，各对话框的操作对象
    val currentTrack: MusicTrack? = null,
    val menuVisible: Boolean = false,
    val localVisible: Boolean = false,
    // 本地相册候选
    val localCandidates: List<RecentCover> = emptyList(),
    val selectedLocalCover: RecentCover? = null,
    val saving: Boolean = false,
    // 保存失败横幅
    val saveFailed: Boolean = false,
    val toast: CoverSaveToast? = null,
)