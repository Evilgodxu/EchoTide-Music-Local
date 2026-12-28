package com.yichao.evilgodxu.core.data.library

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.yichao.evilgodxu.core.common.CrashLogManager
import com.yichao.evilgodxu.core.common.ignoreFailure
import com.yichao.evilgodxu.core.common.sanitizeFileName
import com.yichao.evilgodxu.core.data.metadata.MusicMetadataCache
import com.yichao.evilgodxu.core.data.metadata.remapCoverCaches
import com.yichao.evilgodxu.core.data.persistence.StoragePaths
import com.yichao.evilgodxu.core.data.playback.state.MusicPlaybackState
import com.yichao.evilgodxu.core.model.TrackSwitchKind
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// 本地文件统一「标题 - 艺术家.扩展名」命名
fun audioFileName(title: String, artist: String, extension: String): String =
    "${sanitizeFileName(title)} - ${sanitizeFileName(artist)}.$extension"

// 外部打开音频的落盘结果；路径未知时为 null
data class CachedOpenedAudio(val audioUri: String, val path: String?)

/**
 * 应用外部打开的音频复制到公共下载目录，命名沿用「标题 - 艺术家.扩展名」。
 * 同目录同名已发布文件直接复用，不重复复制；失败返回 null。
 * onProgress 在 IO 线程回调，进度按百分比取整去重，大小未知时回调 null。
 */
suspend fun cacheOpenedAudioToDownloads(
    context: Context,
    sourceUri: Uri,
    title: String,
    artist: String,
    extension: String,
    onProgress: (Float?) -> Unit = {},
): CachedOpenedAudio? = withContext(Dispatchers.IO) {
    try {
        val fileName = audioFileName(title, artist, extension)
        val existingUri = findExistingDownload(context, fileName)
        if (existingUri != null) {
            return@withContext CachedOpenedAudio(existingUri, queryMediaPath(context, existingUri.toUri()))
        }
        cleanupStaleTempFiles(context)
        val tempFile = File.createTempFile("download", ".$extension", context.cacheDir)
        // 源与落盘两段复制等量计权，大小已知时整段进度可算
        val sourceBytes = resolveAudioSize(context, sourceUri).takeIf { it > 0L }
        val totalWork = sourceBytes?.times(2) ?: -1L
        var lastPercent = Int.MIN_VALUE
        val reportProgress: (Float?) -> Unit = { progress ->
            val percent = progress?.let { (it * 100).toInt() } ?: -1
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(progress)
            }
        }
        val audioUri = try {
            val copied = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                tempFile.outputStream().use { output ->
                    copyWithProgress(
                        input,
                        output,
                        offsetBytes = 0L,
                        totalBytes = totalWork,
                        onProgress = reportProgress,
                    )
                }
                tempFile.length() > 0L
            } ?: false
            if (!copied) return@withContext null
            // 写入期间标 pending，半截条目不会被复用命中
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val uri = context.contentResolver.insert(
                collection,
                ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, audioMimeType(extension))
                    put(MediaStore.Downloads.RELATIVE_PATH, audioCachedRelativePath())
                    put(MediaStore.Downloads.IS_PENDING, 1)
                },
            ) ?: return@withContext null
            try {
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    tempFile.inputStream().use { input ->
                        copyWithProgress(
                            input,
                            os,
                            offsetBytes = sourceBytes ?: 0L,
                            totalBytes = totalWork,
                            onProgress = reportProgress,
                        )
                    }
                } ?: throw IllegalStateException("无法打开下载条目输出流: $uri")
                context.contentResolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                    null,
                    null,
                )
                uri.toString()
            } catch (e: Exception) {
                ignoreFailure { context.contentResolver.delete(uri, null, null) }
                throw e
            }
        } finally {
            tempFile.delete()
        }
        val path = queryMediaPath(context, audioUri.toUri())
        path?.let { scanAndAwait(context, it) }
        CachedOpenedAudio(audioUri, path)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (e: Exception) {
        CrashLogManager.logException("ExternalAudioImport", "外部打开音频复制失败: $sourceUri", e)
        null
    }
}

// 入库并刷新列表；按真实路径重新定位迁移条目，返回磁盘路径
suspend fun registerCachedFileAsLocal(
    context: Context,
    playbackState: MusicPlaybackState,
    trackId: Long,
    audioUri: String,
    playlistRefresher: PlaylistRefresher,
): String? {
    val path = queryMediaPath(context, audioUri.toUri()) ?: return null
    scanAndAwait(context, path)
    playlistRefresher.refresh(context, playbackState, restoreCurrent = true)
    withContext(Dispatchers.Main) {
        val current = playbackState.currentTrack ?: return@withContext
        if (current.id != trackId) return@withContext
        val migratedIndex = playbackState.playlist.indexOfFirst { it.path == path }
        if (migratedIndex >= 0 && playbackState.playlist[migratedIndex].id != trackId) {
            val migrated = playbackState.playlist[migratedIndex]
            // 封面地址换到本地条目：先迁内存缩略图、取色与当前曲封面，再换 currentTrack
            if (current.audioUri != migrated.audioUri) {
                withContext(Dispatchers.IO) { remapCoverCaches(context, current.audioUri, migrated.audioUri) }
                playbackState.backgroundColors.remapUri(current.audioUri, migrated.audioUri)
            }
            playbackState.beginTrackSwitch(TrackSwitchKind.SameContent)
            playbackState.currentIndex = migratedIndex
            playbackState.currentTrack = migrated
        }
        // 用本地文件补齐信息条，避免空白
        playbackState.refreshTrackFormatInfoFromLocal(context)
    }
    return path
}

/**
 * 复制流并按累计字节上报整体进度；totalBytes ≤ 0 表示总量未知，回调传入 null。
 * offsetBytes 供分阶段复制把本段字节接到整体进度上。
 */
fun copyWithProgress(
    input: InputStream,
    output: OutputStream,
    offsetBytes: Long,
    totalBytes: Long,
    onProgress: (Float?) -> Unit,
): Long {
    val buffer = ByteArray(STREAM_BUFFER_SIZE)
    var copied = 0L
    while (true) {
        val read = input.read(buffer)
        if (read <= 0) break
        output.write(buffer, 0, read)
        copied += read
        val progress = if (totalBytes > 0L) {
            ((offsetBytes + copied).toFloat() / totalBytes).coerceIn(0f, 1f)
        } else {
            null
        }
        onProgress(progress)
    }
    return copied
}

// 源音频大小，供复制进度换算；读取不到时返回 -1
fun resolveAudioSize(context: Context, uri: Uri): Long {
    val queried = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index < 0 || cursor.isNull(index)) null else cursor.getLong(index)
        }
    }.getOrNull()
    if (queried != null && queried > 0L) return queried
    // file 协议不经 ContentProvider，退回文件长度
    if (uri.scheme == "file") {
        val length = runCatching { File(uri.path.orEmpty()).length() }.getOrNull()
        if (length != null && length > 0L) return length
    }
    return -1L
}

private val MIME_TO_AUDIO_EXTENSION = mapOf(
    "audio/mpeg" to "mp3",
    "audio/mp3" to "mp3",
    "audio/flac" to "flac",
    "audio/x-flac" to "flac",
    "audio/ogg" to "ogg",
    "audio/vorbis" to "ogg",
    "audio/mp4" to "m4a",
    "audio/x-m4a" to "m4a",
    "audio/wav" to "wav",
    "audio/x-wav" to "wav",
    "audio/wave" to "wav",
    "audio/aiff" to "aiff",
    "audio/x-aiff" to "aiff",
    "audio/aac" to "aac",
    "audio/opus" to "opus",
)

// 扩展名优先取显示名与路径段，其次按 MIME 推断；都识别不了记 mp3
fun audioExtensionOf(displayName: String?, mimeType: String?, pathSegment: String?): String {
    listOfNotNull(displayName, pathSegment).forEach { name ->
        val extension = name.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        if (extension in AUDIO_EXTENSIONS) return extension
    }
    mimeType?.lowercase()?.let { type -> MIME_TO_AUDIO_EXTENSION[type]?.let { return it } }
    return "mp3"
}

fun resolveAudioExtension(context: Context, uri: Uri): String {
    val displayName = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
    val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
    return audioExtensionOf(displayName, mimeType, uri.lastPathSegment)
}

// 缓存相对路径，与统计端共用同一份事实
private fun audioCachedRelativePath(): String =
    "${Environment.DIRECTORY_DOWNLOADS}/${MusicMetadataCache.CACHE_DIR_NAME}/${StoragePaths.AUDIO_DIR_NAME}"

// 扫描后等完成，否则 IS_MUSIC 缺失会少歌
private suspend fun scanAndAwait(context: Context, path: String) {
    withTimeoutOrNull(SCAN_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, _ ->
                cont.resume(Unit)
            }
        }
    }
}

// 查询媒体库条目的真实路径
private fun queryMediaPath(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0).takeIf { it.isNotBlank() } else null
    }
}.getOrNull()

// 支持的扩展名
private val AUDIO_EXTENSIONS = setOf("mp3", "flac", "ogg", "m4a", "wav", "aif", "aiff", "aifc", "aac", "opus")

// 流式复制缓冲大小
private const val STREAM_BUFFER_SIZE = 64 * 1024

// 扫描等待上限，超时由后续刷新兜底
private const val SCAN_TIMEOUT_MS = 10_000L

// 临时文件前缀统一登记；冷启动按前缀回收
// 超 30 分钟未删即视为异常残留
private const val TEMP_STALE_MS = 30 * 60 * 1000L
// 清理节流 60s，避免频繁遍历目录
private const val TEMP_CLEANUP_INTERVAL_MS = 60 * 1000L

@Volatile
private var lastTempCleanupAt = 0L

// 避免缓存目录被半截文件长期占用
private fun cleanupStaleTempFiles(context: Context) {
    val now = System.currentTimeMillis()
    if (now - lastTempCleanupAt < TEMP_CLEANUP_INTERVAL_MS) return
    lastTempCleanupAt = now
    ignoreFailure {
        context.cacheDir.listFiles { f -> StoragePaths.TEMP_FILE_PREFIXES.any { f.name.startsWith(it) } }
            ?.forEach { f -> if (now - f.lastModified() > TEMP_STALE_MS) f.delete() }
    }
}

private fun audioMimeType(extension: String): String = when (extension) {
    "flac" -> "audio/flac"
    "ogg" -> "audio/ogg"
    "m4a" -> "audio/mp4"
    "wav" -> "audio/x-wav"
    "aif", "aiff", "aifc" -> "audio/x-aiff"
    "aac" -> "audio/aac"
    "opus" -> "audio/opus"
    else -> "audio/mpeg"
}

suspend fun findExistingDownload(
    context: Context,
    fileName: String,
): String? = withContext(Dispatchers.IO) {
    try {
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Downloads._ID)
        // 只认已发布条目，pending 内容不完整
        val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ? AND " +
                "${MediaStore.Downloads.RELATIVE_PATH} = ? AND " +
                "${MediaStore.Downloads.IS_PENDING} = 0"
        val args = arrayOf(fileName, Environment.DIRECTORY_DOWNLOADS + "/YiChao/Audio/")
        context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return@withContext Uri.withAppendedPath(collection, id.toString()).toString()
            }
        }
    } catch (e: Exception) {
        CrashLogManager.logException("ExternalAudioImport", "查询已导入文件失败", e)
    }
    null
}