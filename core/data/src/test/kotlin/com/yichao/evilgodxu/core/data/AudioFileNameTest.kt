package com.yichao.evilgodxu.core.data

import com.yichao.evilgodxu.core.data.library.audioFileName
import org.junit.Assert.assertEquals
import org.junit.Test

/** 外部打开音频按标题与艺术家命名，除扩展名外不附加其他内容 */
class AudioFileNameTest {

    @Test
    fun `外部打开音频沿用同一命名规则`() {
        assertEquals("晴天 - 周杰伦.flac", audioFileName("晴天", "周杰伦", "flac"))
        assertEquals("晴天 - 周杰伦.mp3", audioFileName("晴天", "周杰伦", "mp3"))
    }
}