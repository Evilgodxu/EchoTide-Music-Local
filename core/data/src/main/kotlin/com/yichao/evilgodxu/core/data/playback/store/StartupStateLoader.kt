package com.yichao.evilgodxu.core.data.playback.store

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import com.yichao.evilgodxu.core.data.settings.settingsDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

/** 冷启动读取侧：并发读出各份存储，产出初始快照 */
class StartupStateLoader(
    private val recentPlayedStore: RecentPlayedStore,
    private val playlistPersistence: PlaylistPersistence,
) {

    data class Result(
        val preferences: Preferences,
        val queue: PlaylistPersistence.StoredQueue,
    )

    suspend fun load(context: Context): Result = coroutineScope {
        val preferencesRead = async(Dispatchers.IO) {
            context.settingsDataStore.data.first()
        }
        val queueRead = async(Dispatchers.IO) {
            playlistPersistence.read()
        }
        // 常听由收集侧回流，只等首次读盘
        recentPlayedStore.awaitLoaded()
        Result(
            preferences = preferencesRead.await(),
            queue = queueRead.await(),
        )
    }
}