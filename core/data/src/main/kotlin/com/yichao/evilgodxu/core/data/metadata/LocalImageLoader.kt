package com.yichao.evilgodxu.core.data.metadata

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.scale
import androidx.core.net.toUri
import java.io.InputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

// 本地内容 URI 图片取图入口：相册与最近封面候选，不访问网络
object LocalImageLoader {

    // 8MB 可放二十余张候选封面，不随堆比例放大
    private const val MEMORY_CACHE_BYTES = 8 * 1024 * 1024

    private val cache = LinkedHashMap<String, Bitmap>(64, 0.75f, true)
    private var cacheBytes = 0L
    private val cacheLock = Any()

    // 同键并发只取一次图，避免重复解码
    private val lock = Mutex()
    private val inflight = mutableMapOf<String, Deferred<Bitmap?>>()
    // 在飞取图不随调用方取消，结果仍被他人共享
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // 内存缓存命中查询，未命中返回 null
    // 供组合期同步调用，使首帧直接落图；不上锁不取图
    fun peek(url: String, targetPx: Int): Bitmap? = synchronized(cacheLock) {
        cache[cacheKey(url, targetPx)]
    }

    // 取图并按最长边收口到 targetPx，失败返回 null
    suspend fun load(context: Context, url: String, targetPx: Int): Bitmap? {
        val key = cacheKey(url, targetPx)
        peek(url, targetPx)?.let { return it }
        // 取图可能比发起方活得更久，只用应用上下文
        val appContext = context.applicationContext
        val (pending, owner) = lock.withLock {
            inflight[key]?.let { return@withLock it to false }
            scope.async { decodeFitted(appContext, url.toUri(), targetPx)?.also { put(key, it) } }
                .also { inflight[key] = it } to true
        }
        return try {
            pending.await()
        } catch (e: CancellationException) {
            // 发起方取消时撤掉在飞取图，避免条目滞留
            if (owner) pending.cancel()
            throw e
        } finally {
            // 取消路径也要清理，用 NonCancellable 保证执行
            if (owner) withContext(NonCancellable) {
                lock.withLock { if (inflight[key] === pending) inflight.remove(key) }
            }
        }
    }

    private fun put(key: String, bitmap: Bitmap) = synchronized(cacheLock) {
        cache.remove(key)?.let { cacheBytes -= it.byteCount }
        cache[key] = bitmap
        cacheBytes += bitmap.byteCount
        val iterator = cache.entries.iterator()
        while (cacheBytes > MEMORY_CACHE_BYTES && iterator.hasNext()) {
            val entry = iterator.next()
            cacheBytes -= entry.value.byteCount
            iterator.remove()
        }
    }

    // 档位进键，不同尺寸各自驻留避免放大模糊
    private fun cacheKey(url: String, targetPx: Int): String = "$targetPx|$url"

    private suspend fun decodeFitted(context: Context, uri: Uri, targetPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
                val options = BitmapFactory.Options().apply {
                    inSampleSize = localImageSampleSize(bounds.outWidth, bounds.outHeight, targetPx)
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, options)
                } ?: return@withContext null
                fitToTarget(decoded, targetPx)
            } catch (_: Exception) {
                null
            }
        }

    // 采样率按 2 的幂折半，再精确收口一次
    // 缩放失败则退回采样结果，不丢整图
    private fun fitToTarget(bitmap: Bitmap, targetPx: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= targetPx) return bitmap
        val scale = targetPx.toFloat() / longest
        val scaled = runCatching {
            bitmap.scale(
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                filter = true,
            )
        }.getOrNull() ?: return bitmap
        // 缩放产生新位图，旧图立即释放以免滞留
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}

// 解码采样率：2 的幂折半至最长边不超过目标两倍
// 纯函数便于单测边界
fun localImageSampleSize(sourceWidth: Int, sourceHeight: Int, targetPx: Int): Int {
    if (targetPx <= 0) return 1
    var sample = 1
    var longest = max(sourceWidth, sourceHeight)
    while (longest / 2 >= targetPx) {
        longest /= 2
        sample *= 2
    }
    return sample
}