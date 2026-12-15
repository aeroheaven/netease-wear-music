package com.aeroheaven.neteasewear.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.aeroheaven.neteasewear.ui.screens.RankEntry

/**
 * 应用内的界面枚举与返回栈。
 *
 * 手表上没有系统级导航组件（`WearNavigator` 依赖 Data Layer，方壳表用不上），
 * 所以自己维护一个栈：`push` / `pop` / `reset`，返回键由 `BackHandler` 调 [Nav.pop]。
 *
 * 另外返回栈要能存档恢复：华强北这类表熄屏后进程常被回收，再亮屏时如果一律
 * `reset(Home)`，用户看到的就是「我只是按了个返回，怎么回到首页了」。
 */
sealed interface Screen {
    data object Login : Screen
    data object Home : Screen
    data object Search : Screen
    data object Mine : Screen
    data object Player : Screen
    data object Songs : Screen
    data object Playlists : Screen
    data object MyPlaylists : Screen
    data object Queue : Screen
}

/** 网易云官方的三个榜单 id */
val RANKS = listOf(
    RankEntry(3778678L, "热歌榜", "云音乐官方 TOP 排行"),
    RankEntry(19723756L, "飙升榜", "每天更新，升得最快"),
    RankEntry(3779629L, "新歌榜", "最新上架的单曲"),
)

/** 存档用的稳定标识：用类名去掉 "$"，与 Kotlin 版本无关 */
internal val Screen.tag: String get() = this::class.simpleName?.trimStart('$') ?: "Home"

internal fun screenFromTag(tag: String): Screen? = when (tag) {
    "Login" -> Screen.Login
    "Home" -> Screen.Home
    "Search" -> Screen.Search
    "Mine" -> Screen.Mine
    "Player" -> Screen.Player
    "Songs" -> Screen.Songs
    "Playlists" -> Screen.Playlists
    "MyPlaylists" -> Screen.MyPlaylists
    "Queue" -> Screen.Queue
    else -> null
}

class Nav {
    private val stack = mutableStateListOf<Screen>()
    var current by mutableStateOf<Screen>(Screen.Home)
        private set

    /** 参与重组的栈深度，界面用它做 LaunchedEffect 的 key 来持久化 */
    val depth: Int get() = stack.size

    val canGoBack: Boolean get() = stack.isNotEmpty()

    fun push(screen: Screen) {
        // 同一屏不重复入栈：连点几首歌会堆出一串 Player，返回时看起来像「按了没反应」
        if (current == screen) return
        stack.add(current)
        current = screen
    }

    fun pop(): Boolean {
        if (stack.isEmpty()) return false
        current = stack.removeAt(stack.lastIndex)
        return true
    }

    fun reset(screen: Screen) {
        stack.clear()
        current = screen
    }

    /** 形如 "Home,Songs,Player" */
    fun encode(): String = (stack + current).joinToString(",") { it.tag }

    /**
     * 恢复存档的返回栈。
     *
     * @return 是否恢复成功（空串或包含已废弃的界面名时返回 false）
     */
    fun restore(encoded: String): Boolean {
        if (encoded.isBlank()) return false
        val frames = encoded.split(',').mapNotNull { screenFromTag(it.trim()) }
        if (frames.isEmpty()) return false
        // 登录页不该被恢复出来
        if (frames.size == 1 && frames.first() == Screen.Home) return false
        stack.clear()
        stack.addAll(frames.dropLast(1))
        current = frames.last()
        return true
    }

    @Suppress("unused")
    private fun debugStack(): SnapshotStateList<Screen> = stack
}
