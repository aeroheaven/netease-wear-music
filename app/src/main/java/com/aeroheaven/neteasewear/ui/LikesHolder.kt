package com.aeroheaven.neteasewear.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 「我喜欢的音乐」的本地镜像，数据来源是账号接口（`song/like/get`）。
 *
 * 单独放一个 object 而不是留在 [com.aeroheaven.neteasewear.ui.RecommendController] 里，
 * 是因为列表行也要显示红心标记：SongListScreen / SearchScreen / HomeScreen 彼此没有
 * 父子关系，一个个传 `(Long) -> Boolean` 会把五六个界面的签名都改一遍。
 * 这里跟 `PlayerHolder` 一样做成全局可观察对象，界面直接读。
 *
 * 只有 [ids] 是 Compose 状态；同步中 / 失败原因这类诊断信息放控制器里，
 * 免得列表行去订阅无关状态白白重组。
 */
object LikesHolder {

    /** 当前账号的红心 songId 集合；空集合也可能是「还没同步」，别当成「一首都没收藏」 */
    var ids by mutableStateOf<Set<Long>>(emptySet())
        private set

    /** 是否成功同步过一次。未同步时界面不显示红心，避免把「没数据」显示成「没收藏」 */
    var synced by mutableStateOf(false)
        private set

    fun replace(next: Set<Long>) {
        ids = next
        synced = true
    }

    fun set(id: Long, liked: Boolean) {
        ids = if (liked) ids + id else ids - id
    }

    fun clear() {
        ids = emptySet()
        synced = false
    }

    operator fun contains(id: Long): Boolean = id in ids
}
