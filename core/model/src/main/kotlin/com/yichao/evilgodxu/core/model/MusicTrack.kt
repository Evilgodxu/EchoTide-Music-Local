package com.yichao.evilgodxu.core.model

data class MusicTrack(
    val id: Long,
    val path: String,
    val audioUri: String,
    val title: String,
    val artist: String,
    val duration: Long,
    val albumId: Long,
    val albumName: String = "",
    val lyricCachePath: String = "",
    // 跨模块可见：惰性加载的歌词行，不落盘
    val lyricLines: List<LyricLine> = emptyList(),
    val isFavorite: Boolean = false,
    // 歌词时间轴偏移（毫秒），用于微调持久化
    val lyricOffsetMs: Long = 0L,
    // 歌词自动匹配已尝试且失败：不再重复拉取
    val lyricFailed: Boolean = false,
    // 本地文件修改时间，供排序；外部条目为 0
    val fileModifiedMs: Long = 0L,
) {
    val isLocalAudioSource: Boolean
        get() = path.isNotBlank() || audioUri.startsWith("content:") || audioUri.startsWith("file:")
}

// 播放模式
// 新值只能追加末尾：按 ordinal 落盘，插入会错位
enum class PlayMode { RepeatOne, RepeatAll, Shuffle }