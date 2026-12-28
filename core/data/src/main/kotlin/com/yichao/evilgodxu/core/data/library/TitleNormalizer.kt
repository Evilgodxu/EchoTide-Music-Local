package com.yichao.evilgodxu.core.data.library

import java.text.Normalizer

// 标题归一化：全半角统一、去大小写、去标点空白
fun normalizeTitle(value: String): String {
    val normalized = Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase()
    return normalized.replace(NON_WORD_PATTERN, "").trim()
}

private val NON_WORD_PATTERN = Regex("[^\\p{L}\\p{N}]+")