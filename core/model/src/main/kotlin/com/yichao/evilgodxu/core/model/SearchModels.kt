package com.yichao.evilgodxu.core.model

data class LyricWord(val startMs: Long, val durationMs: Long, val text: String)

// 原文片段与读音的对应，读音为罗马音、拼音等任意注音
data class LyricReading(val text: String, val reading: String)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    // 中文翻译，由 tlyric/trans 按时间合并
    val translation: String? = null,
    // 整行读音：[rd] 不带 = 时使用
    val reading: String? = null,
    // 词块读音：[rd] 带 = 时使用，展示与跟唱优先用它
    val readings: List<LyricReading> = emptyList(),
)

