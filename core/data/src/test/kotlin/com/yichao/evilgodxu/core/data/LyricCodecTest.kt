package com.yichao.evilgodxu.core.data

import com.yichao.evilgodxu.core.data.lyrics.parseWordTimedLrcText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 增强 LRC 解析：行内逐字标签、译文块与读音块 */
class LyricCodecTest {

    @Test
    fun `逐字 LRC 得到绝对字起点`() {
        val line = parseWordTimedLrcText("[00:01.00]<00:01.00>你<00:01.20>好").single()
        assertEquals(1_000L, line.timeMs)
        assertEquals(listOf(1_000L, 1_200L), line.words.map { it.startMs })
        assertEquals(listOf("你", "好"), line.words.map { it.text })
        assertEquals("你好", line.text)
    }

    @Test
    fun `逐字 LRC 支持小时形式`() {
        // 行时间戳可带小时段
        val line = parseWordTimedLrcText("[01:00:01.500]整点后").single()
        assertEquals(3_601_500L, line.timeMs)
    }

    @Test
    fun `逐字 LRC 提取翻译块`() {
        val line = parseWordTimedLrcText("[00:01.00]<00:01.00>你<00:01.20>好[tr]Hello[/tr]").single()
        assertEquals("Hello", line.translation)
        // 先剥离译文块再切字
        assertEquals("你好", line.text)
    }

    @Test
    fun `无逐字标记的 LRC 退化为整行`() {
        val line = parseWordTimedLrcText("[00:01.00]整行一个时间点").single()
        assertEquals("整行一个时间点", line.text)
        assertTrue(line.words.isEmpty())
    }

    @Test
    fun `方括号逐字 LRC 按字切分`() {
        val line = parseWordTimedLrcText("[00:32.40]也[00:32.54]许[00:32.78]是").single()
        assertEquals(32_400L, line.timeMs)
        assertEquals(listOf(32_400L, 32_540L, 32_780L), line.words.map { it.startMs })
        assertEquals(listOf("也", "许", "是"), line.words.map { it.text })
        assertEquals("也许是", line.text)
    }

    @Test
    fun `方括号逐字 LRC 忽略行尾空标签`() {
        // 末字之后的时间戳没有对应文本，不产出空词
        val line = parseWordTimedLrcText("[00:33.59]错[00:33.75]觉[00:34.07]").single()
        assertEquals(listOf("错", "觉"), line.words.map { it.text })
        assertEquals("错觉", line.text)
    }
}