package com.yichao.evilgodxu.core.data.metadata

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.yichao.evilgodxu.core.common.CrashLogManager
import com.yichao.evilgodxu.core.data.playback.state.MusicPlaybackState
import com.yichao.evilgodxu.core.model.MusicTrack
import com.yichao.evilgodxu.core.model.RecentCover
import com.yichao.evilgodxu.core.permission.hasAllFilesAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// 本地歌词同步内嵌进音频文件，缓存丢失仍可恢复
suspend fun embedLyricsText(context: Context, track: MusicTrack, lyricsText: String) {
    if (lyricsText.isBlank()) return
    MusicMetadataWriter.writeLyricsToSource(context, track, lyricsText)
}

/** 应用本地相册封面：写回文件并作废旧缩略图 */
suspend fun applyLocalCover(
    context: Context,
    playbackState: MusicPlaybackState,
    track: MusicTrack,
    cover: RecentCover,
): Boolean = withContext(Dispatchers.IO) {
    try {
        // 写音频文件需全部文件访问，缺权限则放弃
        if (!hasAllFilesAccess()) return@withContext false
        val bytes = context.contentResolver.openInputStream(cover.uri.toUri())?.use { it.readBytes() } ?: return@withContext false
        // 写入文件后系统重建缩略图，并作废旧缩略图
        val writeSuccess = MusicMetadataWriter.writeCover(context, track, bytes)
        if (!writeSuccess) return@withContext false
        withContext(Dispatchers.Main) {
            playbackState.coverCache.bumpCoverRevision()
            playbackState.setLocalCoverCandidates(emptyList())
        }
        true
    } catch (e: Exception) {
        CrashLogManager.logException("LocalMediaApply", "应用本地封面失败: 歌曲=${track.title} 路径=${track.path}", e)
        false
    }
}

/** 导入本地歌词文件：解析后落盘缓存并内嵌到音频文件 */
suspend fun applyLocalLyrics(
    context: Context,
    playbackState: MusicPlaybackState,
    track: MusicTrack,
    uri: Uri,
): Boolean {
    return try {
        val updated = withContext(Dispatchers.IO) {
            val text = context.contentResolver.openInputStream(uri)
                ?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: return@withContext null
            val lines = MusicMetadataCache.parseLyricsText(text)
            if (lines.isEmpty()) return@withContext null
            val path = MusicMetadataCache.saveLyrics(context, track.title, track.artist, lines).orEmpty()
            if (path.isBlank()) return@withContext null
            embedLyricsText(context, track, MusicMetadataCache.encodeLyrics(lines))
            track.copy(lyricCachePath = path, lyricLines = lines, lyricFailed = false)
        } ?: return false
        withContext(Dispatchers.Main) {
            playbackState.updateTrack(updated)
        }
        true
    } catch (e: Exception) {
        CrashLogManager.logException("LocalMediaApply", "导入本地歌词失败: 歌曲=${track.title}", e)
        false
    }
}