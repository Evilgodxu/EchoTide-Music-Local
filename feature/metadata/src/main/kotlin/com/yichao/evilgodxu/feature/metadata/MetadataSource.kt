package com.yichao.evilgodxu.feature.metadata

import com.yichao.evilgodxu.core.model.MusicTrack

/** 元数据页的播放侧数据出口：曲目查询与写回；生产实现桥接播放状态，测试可替换为 fake */
internal interface MetadataSource {
    // 目标曲目：先在队列查，再查曲库
    fun track(): MusicTrack?

    // 同专辑封面扫描的来源：队列与曲库原样合并，由调用方去重
    fun allTracks(): List<MusicTrack>

    // 标签写回后同步曲目内存态，并按需作废封面缓存
    suspend fun onTrackWritten(track: MusicTrack, coverChanged: Boolean)

    // 交播放作用域继续执行，离开页面也不取消
    fun launchInPlaybackScope(block: suspend () -> Unit)
}