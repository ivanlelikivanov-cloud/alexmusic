package com.alexmusic.app.network

/**
 * Companion proxy and stream relay running on the PC (same home network).
 * The proxy resolves Yandex / VK / YouTube; the relay forwards googlevideo
 * bytes because those URLs are bound to the IP that generated them.
 */
object ProxyEndpoints {
    const val HOST = "192.168.31.105"
    const val PROXY_PORT = 8485
    const val RELAY_PORT = 8486
    const val BASE = "http://192.168.31.105:8485"
    const val RELAY_BASE = "http://192.168.31.105:8486/relay?url="
}
