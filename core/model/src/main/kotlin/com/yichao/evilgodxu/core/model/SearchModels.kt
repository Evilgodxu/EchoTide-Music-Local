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

/** 前奏三段倒数档位（0..2，对应点亮 1..3 颗圆点），首句开始或无前奏时间轴时返回 null。 */
fun lyricIntroCountInStep(lines: List<LyricLine>, positionMs: Long): Int? {
    val firstMs = lines.firstOrNull()?.timeMs ?: return null
    if (firstMs <= 0L || positionMs >= firstMs) return null
    val fraction = (positionMs.coerceAtLeast(0L).toFloat() / firstMs.toFloat()).coerceIn(0f, 1f)
    return (fraction * 3f).toInt().coerceIn(0, 2)
}