package com.yichao.evilgodxu.core.data.lyrics

import com.yichao.evilgodxu.core.model.LyricLine
import com.yichao.evilgodxu.core.model.LyricWord

// 增强 LRC：兼容纯文本、逐字标签与 [tr] 翻译
// 无标签按 LRC 处理；支持 mm:ss、hh:mm:ss
fun parseWordTimedLrcText(lrc: String): List<LyricLine> {
    if (lrc.isBlank()) return emptyList()
    return lrc.lineSequence().mapNotNull { rawLine ->
        val match = WORD_LINE_PATTERN.find(rawLine) ?: return@mapNotNull null
        val lineTimeMs = colonTimestamp(match.groupValues[1], match.groupValues[2], match.groupValues[3], match.groupValues[4])
        val content = match.groupValues[5]
        val translation = TRANSLATION_PATTERN.find(content)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotBlank() }
        val readingPayload = READING_PATTERN.find(content)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotBlank() }
        val cleanContent = TRANSLATION_PATTERN.replace(READING_PATTERN.replace(content, ""), "").trim()
        val words = parseInlineTimedWords(cleanContent, lineTimeMs).ifEmpty {
            WORD_TAG_PATTERN.findAll(cleanContent).map { tag ->
                LyricWord(
                    startMs = colonTimestamp(tag.groupValues[1], tag.groupValues[2], tag.groupValues[3], tag.groupValues[4]),
                    durationMs = 0L,
                    text = tag.groupValues[5]
                )
            }.filter { it.text.isNotEmpty() }.toList()
        }
        val text = (if (words.isNotEmpty()) words.joinToString("") { it.text } else cleanContent).trim()
        val reading = parseReadingBlock(text, readingPayload)
        LyricLine(
            timeMs = lineTimeMs,
            text = text,
            words = words,
            translation = translation,
            reading = reading.reading,
            readings = reading.readings,
        ).takeIf { it.text.isNotBlank() }
    }.sortedBy { it.timeMs }.toList()
}

// 每个字前各带一个方括号时间戳的 LRC（[00:32.40]也[00:32.54]许）
// 首个标签之前的文本归行起点；末字用其后的空标签收尾，缺省则留待渲染估算
private fun parseInlineTimedWords(payload: String, lineTimeMs: Long): List<LyricWord> {
    val tags = INLINE_TAG_PATTERN.findAll(payload).toList()
    if (tags.isEmpty()) return emptyList()
    val spans = mutableListOf(lineTimeMs to payload.substring(0, tags.first().range.first))
    tags.forEachIndexed { index, tag ->
        val textEnd = tags.getOrNull(index + 1)?.range?.first ?: payload.length
        val tagTimeMs = colonTimestamp(tag.groupValues[1], tag.groupValues[2], tag.groupValues[3], tag.groupValues[4])
        spans += tagTimeMs to payload.substring(tag.range.last + 1, textEnd)
    }
    val words = spans.mapIndexedNotNull { index, (start, text) ->
        if (text.isEmpty()) return@mapIndexedNotNull null
        val end = spans.getOrNull(index + 1)?.first
        LyricWord(
            startMs = start,
            durationMs = if (end == null) 0L else (end - start).coerceAtLeast(0L),
            text = text,
        )
    }
    return words
}

// 时间戳转毫秒，小时段可省略
private fun colonTimestamp(hours: String, minutes: String, seconds: String, fraction: String): Long =
    (hours.toLongOrNull() ?: 0L) * 3_600_000 +
        minutes.toLong() * 60_000 +
        seconds.toLong() * 1000 +
        fraction.padEnd(3, '0').take(3).toLong()

private val WORD_LINE_PATTERN = Regex("""\[(?:(\d+):)?(\d+):(\d+)(?:\.(\d+))?](.*)""")
private val WORD_TAG_PATTERN = Regex("""<(?:(\d+):)?(\d+):(\d+)(?:\.(\d+))?>([^<]*)""")
// 行内逐字标签，与行首时间戳同形
private val INLINE_TAG_PATTERN = Regex("""\[(?:(\d+):)?(\d+):(\d+)(?:\.(\d+))?]""")
private val TRANSLATION_PATTERN = Regex("""\[tr](.*?)\[/tr]""")
// 读音块：整行读音或「原文=读音|...」词块读音
private val READING_PATTERN = Regex("""\[rd](.*?)\[/rd]""")