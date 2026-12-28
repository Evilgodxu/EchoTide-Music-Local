package com.yichao.evilgodxu.update

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** 更新检查专用网络栈：本地播放版唯一保留的网络请求出口 */
internal object UpdateHttpClient {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
}