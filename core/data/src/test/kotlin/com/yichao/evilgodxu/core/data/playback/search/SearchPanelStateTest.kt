package com.yichao.evilgodxu.core.data.playback.search

import com.yichao.evilgodxu.core.model.RecentCover
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 本地搜索面板状态：字段变化推进状态流，复位清空查询与结果展示 */
class SearchPanelStateTest {

    @Test
    fun `字段写入变化才推进状态流，相同值不重复通知`() {
        val state = SearchPanelState()
        val initial = state.state.value

        state.searchQuery = "晴天"
        val afterWrite = state.state.value
        assertEquals(initial + 1, afterWrite)

        state.searchQuery = "晴天"
        assertEquals(afterWrite, state.state.value)
    }

    @Test
    fun `搜索上下文复位清空查询与结果展示`() {
        val state = SearchPanelState()
        state.searchQuery = "晴天"
        state.showSearchResults = true
        state.returnToPlayerRequested = true
        state.localCoverCandidates = listOf(RecentCover(uri = "content://cover", id = 1L))

        state.clearSearchResults()

        assertEquals("", state.searchQuery)
        assertFalse(state.showSearchResults)
        assertTrue(state.returnToPlayerRequested)
        assertEquals(1, state.localCoverCandidates.size)
    }
}