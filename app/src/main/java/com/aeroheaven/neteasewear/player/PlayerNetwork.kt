package com.aeroheaven.neteasewear.player

import androidx.media3.datasource.DefaultHttpDataSource
import com.aeroheaven.neteasewear.data.NcmBridge

/**
 * 播放直链需要的请求头（UA / Referer / MUSIC_U）。
 *
 * 网易云的音频地址是**带鉴权的**：缺 cookie 会 403，表现就是「点了没声音」。
 * 而 cookie 会在登录、扫码、退出之后变化，所以不能只在 `PlaybackService.onCreate`
 * 里取一次 —— 这里由服务持有 DataSource 工厂，UI 在每次播放前调用 [refresh]
 * 把最新的 cookie 写进去。Activity 与 MediaSessionService 同进程，可以直接共享单例。
 */
object PlayerNetwork {

    /** 由 [PlaybackService] 创建播放器时注入；服务销毁时置空 */
    var factory: DefaultHttpDataSource.Factory? = null

    /** 最近一次生效的 UA，便于在「我的」页里排查问题 */
    var lastUserAgent: String = ""
        private set

    /** 最近一次生效的附加头，键值对数量（不记录 cookie 明文） */
    var lastHeaderCount: Int = 0
        private set

    /**
     * 从 Rust 核心取一份最新的 header 并应用到 DataSource 工厂。
     *
     * 纯本地计算（Rust 侧只读会话里的 cookie），可以在主线程调用。
     */
    fun refresh() {
        val (userAgent, headers) = NcmBridge.playerHeaders()
        lastUserAgent = userAgent
        lastHeaderCount = headers.size
        factory
            ?.setUserAgent(userAgent)
            ?.setDefaultRequestProperties(headers)
    }
}
