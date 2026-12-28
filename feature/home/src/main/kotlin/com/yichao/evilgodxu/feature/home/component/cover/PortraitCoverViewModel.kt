package com.yichao.evilgodxu.feature.home.component.cover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yichao.evilgodxu.core.data.metadata.CoverExporter
import com.yichao.evilgodxu.core.model.RecentCover
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 竖屏封面区的数据出口：本地封面与导出，生产实现桥接播放状态，测试可替换为 fake */
internal interface PortraitCoverSource {
    fun snapshot(): PortraitCoverUiState

    fun observe(): Flow<PortraitCoverUiState>

    suspend fun loadLocalCovers()

    fun clearLocalCovers()

    suspend fun applyLocalCover(cover: RecentCover): Boolean

    // 保存当前曲目封面到相册，结果交 ViewModel 转成提示
    suspend fun exportCover(): CoverExporter.Result
}

/** 竖屏封面区状态持有者：长按菜单、本地封面与导出提示的流转 */
internal class PortraitCoverViewModel(
    private val source: PortraitCoverSource,
) : ViewModel() {

    // 仅属于界面交互的状态，不来自播放状态
    private data class LocalState(
        val menuVisible: Boolean = false,
        val localVisible: Boolean = false,
        val selectedLocalCover: RecentCover? = null,
        val saving: Boolean = false,
        val saveFailed: Boolean = false,
        val toast: CoverSaveToast? = null,
    )

    private val local = MutableStateFlow(LocalState())

    // 本次对话框操作的目标曲目，切歌后旧对话框的确认一律作废
    private var targetTrackId: Long? = null

    val uiState: StateFlow<PortraitCoverUiState> = combine(source.observe(), local) { state, ui ->
        state.copy(
            menuVisible = ui.menuVisible,
            localVisible = ui.localVisible,
            selectedLocalCover = ui.selectedLocalCover,
            saving = ui.saving,
            saveFailed = ui.saveFailed,
            toast = ui.toast,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, source.snapshot())

    private fun isTargetCurrent(current: PortraitCoverUiState): Boolean {
        val trackId = current.currentTrack?.id
        return trackId != null && trackId == targetTrackId
    }

    // 长按封面：权限已由界面先行校验
    fun onOpenMenu() {
        if (source.snapshot().currentTrack != null) local.update { it.copy(menuVisible = true) }
    }

    fun onDismissMenu() {
        local.update { it.copy(menuVisible = false) }
    }

    // 菜单「本地封面」：开框；候选加载由界面按相册权限决定后调 onLoadLocalCovers
    fun onLocalCover() {
        targetTrackId = source.snapshot().currentTrack?.id
        local.update { it.copy(menuVisible = false, localVisible = true, selectedLocalCover = null) }
    }

    fun onLoadLocalCovers() {
        viewModelScope.launch { source.loadLocalCovers() }
    }

    fun onLocalCoverSelected(cover: RecentCover) {
        local.update { it.copy(selectedLocalCover = cover) }
    }

    fun onLocalCoverConfirm() {
        val cover = local.value.selectedLocalCover ?: return
        if (!isTargetCurrent(source.snapshot())) return
        local.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            val success = source.applyLocalCover(cover)
            local.update {
                if (success) it.copy(localVisible = false, selectedLocalCover = null, saving = false)
                else it.copy(saveFailed = true, saving = false)
            }
        }
    }

    fun onLocalCoverCancel() {
        local.update { it.copy(localVisible = false, selectedLocalCover = null) }
        source.clearLocalCovers()
    }

    // 菜单「保存封面」：成功弹轻提示，失败复用错误横幅
    fun onSaveCover() {
        local.update { it.copy(menuVisible = false) }
        if (source.snapshot().currentTrack == null) return
        viewModelScope.launch {
            when (source.exportCover()) {
                CoverExporter.Result.Saved -> local.update { it.copy(toast = CoverSaveToast.Saved) }
                CoverExporter.Result.NoEmbeddedCover -> local.update { it.copy(toast = CoverSaveToast.NoEmbeddedCover) }
                CoverExporter.Result.Failed -> local.update { it.copy(saveFailed = true) }
            }
        }
    }

    fun onToastConsumed() {
        local.update { it.copy(toast = null) }
    }

    fun onDismissSaveFailed() {
        local.update { it.copy(saveFailed = false) }
    }
}