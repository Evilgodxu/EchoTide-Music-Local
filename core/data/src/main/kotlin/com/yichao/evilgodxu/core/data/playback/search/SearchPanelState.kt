package com.yichao.evilgodxu.core.data.playback.search

import com.yichao.evilgodxu.core.data.playback.state.ObservedVar
import com.yichao.evilgodxu.core.model.RecentCover
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** 首页本地搜索与本地封面选择的界面状态 */
class SearchPanelState {

    private val mutableRevision = MutableStateFlow(0L)

    /** 任一会触发界面刷新的字段变化时推进，适配器据此重算快照 */
    val state: StateFlow<Long> = mutableRevision.asStateFlow()

    private fun notifyStateChanged() {
        mutableRevision.update { it + 1 }
    }

    private fun <T> observed(initial: T) = ObservedVar(initial, ::notifyStateChanged)

    private val searchQueryValue = observed("")
    var searchQuery: String by searchQueryValue
    private val showSearchResultsValue = observed(false)
    var showSearchResults: Boolean by showSearchResultsValue
    // 起播成功后回到播放页的一次性请求，首页消费后复位
    private val returnToPlayerRequestedValue = observed(false)
    var returnToPlayerRequested: Boolean by returnToPlayerRequestedValue
    private val localCoverCandidatesValue = observed<List<RecentCover>>(emptyList())
    var localCoverCandidates: List<RecentCover> by localCoverCandidatesValue

    // 搜索上下文复位
    fun clearSearchResults() {
        searchQuery = ""
        showSearchResults = false
    }
}