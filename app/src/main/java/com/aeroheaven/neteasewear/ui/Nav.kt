package com.aeroheaven.neteasewear.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import com.aeroheaven.neteasewear.ui.screens.RankEntry

/**
 * 应用内的界面枚举与返回栈。
 *
 * 手表上没有系统级导航组件（`WearNavigator` 依赖 Data Layer，方壳表用不上），
 * 所以自己维护一个栈：`push` / `pop` / `reset`，返回键由 `BackHandler` 调 [Nav.pop]。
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

class Nav {
    private val stack = mutableStateListOf<Screen>()
    var current by mutableStateOf<Screen>(Screen.Home)
        private set

    val canGoBack: Boolean get() = stack.isNotEmpty()

    fun push(screen: Screen) {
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
}

