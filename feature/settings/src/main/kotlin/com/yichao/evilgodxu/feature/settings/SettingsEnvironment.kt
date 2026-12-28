package com.yichao.evilgodxu.feature.settings

import android.content.Context
import android.provider.Settings
import com.yichao.evilgodxu.core.common.selfPackageInfo
import com.yichao.evilgodxu.core.data.analysis.ReplayGainBatchController
import com.yichao.evilgodxu.core.data.cache.CacheInventory
import com.yichao.evilgodxu.core.model.GainBatchState
import com.yichao.evilgodxu.core.permission.OverlayGrantMonitor
import com.yichao.evilgodxu.core.permission.bringAppToFront
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** 平台能力出口，ViewModel 不持 Context */
internal interface SettingsEnvironment {

    val appVersion: String

    suspend fun sampleCacheBytes(): Long

    // 批量增益计算：状态流与触发口，任务本身在应用作用域
    val gainBatch: StateFlow<GainBatchState>

    fun openGainBatch()

    fun startGainBatch()

    fun toggleGainBatchSkipComputed()

    fun dismissGainBatch()

    fun canDrawOverlays(): Boolean

    fun startOverlayGrantMonitor()

    fun stopOverlayGrantMonitor()

    // 扫描范围变化后重建曲库，任务放应用作用域不随页面销毁取消
    fun refreshLibrary()
}

// Android 实现，逐项委托
internal class AndroidSettingsEnvironment(
    private val context: Context,
    private val gainBatchController: ReplayGainBatchController,
    // 重建曲库属应用级容器能力，由宿主传入
    private val onRefreshLibrary: () -> Unit,
) : SettingsEnvironment {

    override val appVersion: String
        get() = selfPackageInfo(context).versionName.orEmpty()

    override suspend fun sampleCacheBytes(): Long = withContext(Dispatchers.IO) {
        CacheInventory.sample(context).sumOf { it.sizeBytes }
    }

    override val gainBatch: StateFlow<GainBatchState>
        get() = gainBatchController.state

    override fun openGainBatch() = gainBatchController.open()

    override fun startGainBatch() = gainBatchController.start()

    override fun toggleGainBatchSkipComputed() = gainBatchController.toggleSkipComputed()

    override fun dismissGainBatch() = gainBatchController.dismiss()

    override fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    // 授权后自动带回前台，手动返回也会对账
    override fun startOverlayGrantMonitor() {
        OverlayGrantMonitor.start(context) { appContext -> bringAppToFront(appContext) }
    }

    override fun stopOverlayGrantMonitor() = OverlayGrantMonitor.stop()

    override fun refreshLibrary() = onRefreshLibrary()
}