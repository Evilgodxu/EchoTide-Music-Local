package com.yichao.evilgodxu.core.data.library

// 字符串标识转稳定数字 id，供去重与关联
fun stableIdFromString(value: String): Long {
    var hash = -0x340d631b7bdddcdbL
    for (c in value) {
        hash = hash xor c.code.toLong()
        hash *= 0x100000001b3L
    }
    return hash
}