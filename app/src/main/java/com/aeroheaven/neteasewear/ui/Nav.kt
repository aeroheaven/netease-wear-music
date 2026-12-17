package com.aeroheaven.neteasewear.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.ui.screens.RankEntry

/**
 * 应用内的界面枚举与返回栈。
 *
 * 手表上没有系统级导航组件（`WearNavigator` 依赖 Data Layer，方壳表用不上），
 * 所以自己维护一个栈。**它是进程级单例，不放 remember / CompositionLocal 里**：
 * 华强北那类固件的侧键经常不发标准 `KEYCODE_BACK`（发 ESCAPE、STEM，或者干脆
 * 直接把 Activity 退到后台）。把栈放在 Activity 之外，Activity 层的按键拦截
 * 才接得住返回动作，不会出现「按返回直接回主页」。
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
    data object About : Screen
    data object Config : Screen
    data object Dev : Screen
}

/** 网易云官方的三个榜单 id */
val RANKS = listOf(
    RankEntry(3778678L, "热歌榜", "云音乐官方 TOP 排行"),
    RankEntry(19723756L, "飙升榜", "每天更新，升得最快"),
    RankEntry(3779629L, "新歌榜", "最新上架的单曲"),
)

/** 存档用的稳定标识 */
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
    "About" -> Screen.About
    "Config" -> Screen.Config
    "Dev" -> Screen.Dev
    else -> null
}

object Nav {
    private val stack: SnapshotStateList<Screen> = mutableStateListOf()

    var current by mutableStateOf<Screen>(Screen.Home)
        private set

    /** 参与重组的栈深度，界面用它做 LaunchedEffect 的 key 来持久化 */
    val depth: Int get() = stack.size

    val canGoBack: Boolean get() = stack.isNotEmpty()

    /**
     * 是否有浮层占据屏幕（长按操作面板、协议页等）。
     *
     * 由界面层写入。为 true 时 Activity 不再自己消费返回键，
     * 交给 Compose 的 BackHandler 先关浮层，避免两层抢同一次返回。
     */
    var hasOverlay by mutableStateOf(false)

    fun push(screen: Screen) {
        // 同一屏不重复入栈：连点几首歌会堆出一串 Player，返回时看起来像「按了没反应」
        if (current == screen) return
        DebugLog.i("nav", "${current.tag} → ${screen.tag}")
        stack.add(current)
        current = screen
    }

    /**
     * 出栈一层。
     *
     * @return true 表示这次返回已被界面消化，不要再去结束 Activity
     */
    fun pop(): Boolean {
        if (stack.isEmpty()) return false
        current = stack.removeAt(stack.lastIndex)
        return true
    }

    /**
     * 系统返回的统一入口：有浮层时不抢，否则退一层。
     *
     * Compose 的 BackHandler 与 Activity 的按键拦截都走这里，行为完全一致。
     */
    fun handleSystemBack(): Boolean {
        if (hasOverlay) return false
        return pop()
    }

    fun reset(screen: Screen) {
        stack.clear()
        current = screen
    }

    /** 形如 "Home,Songs,Player" */
    fun encode(): String = (stack + current).joinToString(",") { it.tag }

    /**
     * 恢复存档的返回栈（进程被回收后重建时用）。
     *
     * @return 是否恢复成功
     */
    fun restore(encoded: String): Boolean {
        if (encoded.isBlank()) return false
        val frames = encoded.split(',').mapNotNull { screenFromTag(it.trim()) }
        if (frames.isEmpty()) return false
        // 只有首页没必要恢复
        if (frames.size == 1 && frames.first() == Screen.Home) return false
        stack.clear()
        stack.addAll(frames.dropLast(1))
        current = frames.last()
        return true
    }

    /**
     * 启动时决定落在哪一页。
     *
     * 注意这里**不再无条件 reset(Home)**：有存档栈就回到离开的那一页，
     * 播放页 / 队列页依赖播放状态，队列没了就退到它们的上一层。
     */
    fun restoreOnBoot(prefs: Prefs, loggedIn: Boolean, playable: Boolean) {
        if (!loggedIn) {
            reset(Screen.Login)
            return
        }
        val saved = prefs.navHistory
        val filtered = if (playable) {
            saved
        } else {
            saved.split(',').filterNot { it.trim() == "Player" || it.trim() == "Queue" }.joinToString(",")
        }
        if (!restore(filtered)) reset(Screen.Home)
    }
}
