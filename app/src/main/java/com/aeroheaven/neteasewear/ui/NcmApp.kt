package com.aeroheaven.neteasewear.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.NcmRepository
import com.aeroheaven.neteasewear.data.Playlist
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.screens.HomeScreen
import com.aeroheaven.neteasewear.ui.screens.LoginScreen
import com.aeroheaven.neteasewear.ui.screens.LyricsScreen
import com.aeroheaven.neteasewear.ui.screens.PlayerScreen
import com.aeroheaven.neteasewear.ui.screens.PlaylistListScreen
import com.aeroheaven.neteasewear.ui.screens.SearchScreen
import com.aeroheaven.neteasewear.ui.screens.SettingsScreen
import com.aeroheaven.neteasewear.ui.screens.SongListScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text

sealed interface Screen {
    data object Login : Screen
    data object Home : Screen
    data object MyPlaylists : Screen
    data object RecommendPlaylists : Screen
    data object DailyRecommend : Screen
    data object Search : Screen
    data object Settings : Screen
    data object Player : Screen
    data object Lyrics : Screen
    data object Songs : Screen
}

/** 极简返回栈 */
private class Nav {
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

@Composable
fun NcmApp(repo: NcmRepository, prefs: Prefs) {
    val scope = rememberCoroutineScope()
    val nav = remember { Nav() }

    var booting by remember { mutableStateOf(true) }
    var loggedIn by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    var loginLoading by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }

    var playlistsTitle by remember { mutableStateOf("") }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var playlistsLoading by remember { mutableStateOf(false) }
    var playlistsError by remember { mutableStateOf<String?>(null) }

    var songsTitle by remember { mutableStateOf("") }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var songsLoading by remember { mutableStateOf(false) }
    var songsError by remember { mutableStateOf<String?>(null) }

    var lyric by remember { mutableStateOf<String?>(null) }
    var lyricLoading by remember { mutableStateOf(false) }

    var keyword by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<Song>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    var quality by remember { mutableStateOf(prefs.quality) }

    val playerState by PlayerHolder.state.collectAsState()

    // 播放进度轮询
    LaunchedEffect(Unit) {
        while (true) {
            PlayerHolder.refresh()
            delay(600)
        }
    }

    // 启动：恢复登录态
    LaunchedEffect(Unit) {
        loggedIn = runCatching { repo.init() }.getOrDefault(false)
        if (loggedIn) runCatching { repo.refreshProfile() }
        nav.reset(if (loggedIn) Screen.Home else Screen.Login)
        booting = false
    }

    // 提示自动消失
    LaunchedEffect(message) {
        if (message != null) {
            delay(2600)
            message = null
        }
    }

    BackHandler(enabled = nav.canGoBack) { nav.pop() }

    fun toast(text: String) {
        message = text
    }

    fun loadPlaylists(title: String, loader: suspend () -> List<Playlist>) {
        playlistsTitle = title
        playlists = emptyList()
        playlistsError = null
        playlistsLoading = true
        nav.push(Screen.MyPlaylists)
        scope.launch {
            runCatching { loader() }
                .onSuccess { playlists = it }
                .onFailure { playlistsError = it.message ?: "加载失败" }
            playlistsLoading = false
        }
    }

    fun loadSongs(title: String, loader: suspend () -> List<Song>) {
        songsTitle = title
        songs = emptyList()
        songsError = null
        songsLoading = true
        nav.push(Screen.Songs)
        scope.launch {
            runCatching { loader() }
                .onSuccess { songs = it }
                .onFailure { songsError = it.message ?: "加载失败" }
            songsLoading = false
        }
    }

    fun playSong(song: Song, queue: List<Song>) {
        scope.launch {
            runCatching { repo.songUrls(queue.map { it.id }) }
                .onSuccess { urls ->
                    PlayerHolder.play(queue, urls, song.id)
                    val error = PlayerHolder.state.value.error
                    if (error != null) {
                        toast(error)
                        PlayerHolder.clearError()
                    } else {
                        nav.push(Screen.Player)
                    }
                }
                .onFailure { toast(it.message ?: "获取播放地址失败") }
        }
    }

    fun doLogin(action: suspend () -> Unit) {
        loginLoading = true
        loginError = null
        scope.launch {
            try {
                action()
                loggedIn = true
                runCatching { repo.refreshProfile() }
                nav.reset(Screen.Home)
            } catch (t: Throwable) {
                loginError = t.message ?: "登录失败"
            } finally {
                loginLoading = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        when (val screen = nav.current) {
            Screen.Login -> LoginScreen(
                loading = loginLoading,
                error = loginError,
                onPasswordLogin = { phone, password ->
                    doLogin { repo.login(phone, password) }
                },
                onCookieLogin = { cookie ->
                    doLogin { repo.loginWithCookie(cookie) }
                },
            )

            Screen.Home -> HomeScreen(
                nickname = prefs.nickname,
                nowPlaying = playerState,
                onOpenPlayer = { nav.push(Screen.Player) },
                onTogglePlay = { PlayerHolder.toggle() },
                onDailyRecommend = {
                    loadSongs("每日推荐") { repo.recommendSongs() }
                },
                onMyPlaylists = {
                    loadPlaylists("我的歌单") { repo.userPlaylists() }
                },
                onRecommendPlaylists = {
                    loadPlaylists("推荐歌单") { repo.recommendPlaylists() }
                },
                onSearch = { nav.push(Screen.Search) },
                onSettings = { nav.push(Screen.Settings) },
            )

            Screen.MyPlaylists, Screen.RecommendPlaylists -> PlaylistListScreen(
                title = playlistsTitle,
                playlists = playlists,
                loading = playlistsLoading,
                error = playlistsError,
                onBack = { nav.pop() },
                onOpen = { playlist ->
                    loadSongs(playlist.name) { repo.playlistDetail(playlist.id).second }
                },
            )

            Screen.Songs, Screen.DailyRecommend -> SongListScreen(
                title = songsTitle,
                songs = songs,
                loading = songsLoading,
                error = songsError,
                currentSongId = playerState.current?.id,
                onBack = { nav.pop() },
                onPlay = { song -> playSong(song, songs) },
            )

            Screen.Player -> PlayerScreen(
                state = playerState,
                onBack = { nav.pop() },
                onToggle = { PlayerHolder.toggle() },
                onNext = { PlayerHolder.next() },
                onPrevious = { PlayerHolder.previous() },
                onSeek = { PlayerHolder.seekTo(it) },
                onLyrics = {
                    val song = playerState.current ?: return@PlayerScreen
                    lyric = null
                    lyricLoading = true
                    nav.push(Screen.Lyrics)
                    scope.launch {
                        runCatching { repo.lyric(song.id) }
                            .onSuccess { lyric = it }
                            .onFailure { lyric = null }
                        lyricLoading = false
                    }
                },
                onLike = {
                    val song = playerState.current
                    if (song == null) {
                        toast("还没有播放中的歌曲")
                    } else {
                        scope.launch {
                            runCatching { repo.like(song.id, true) }
                                .onSuccess { toast("已添加到我喜欢的音乐") }
                                .onFailure { toast(it.message ?: "操作失败") }
                        }
                    }
                },
            )

            Screen.Lyrics -> LyricsScreen(
                title = playerState.current?.name.orEmpty(),
                lyric = lyric,
                loading = lyricLoading,
                state = playerState,
                onBack = { nav.pop() },
            )

            Screen.Search -> SearchScreen(
                keyword = keyword,
                onKeywordChange = { keyword = it },
                loading = searchLoading,
                results = searchResults,
                error = searchError,
                currentSongId = playerState.current?.id,
                onBack = { nav.pop() },
                onSearch = {
                    if (keyword.isBlank()) return@SearchScreen
                    searchLoading = true
                    searchError = null
                    scope.launch {
                        runCatching { repo.search(keyword) }
                            .onSuccess { searchResults = it }
                            .onFailure { searchError = it.message ?: "搜索失败" }
                        searchLoading = false
                    }
                },
                onPlay = { song -> playSong(song, searchResults) },
            )

            Screen.Settings -> SettingsScreen(
                nickname = prefs.nickname,
                uid = prefs.uid,
                avatar = prefs.avatar,
                quality = quality,
                onQualityChange = {
                    quality = it
                    prefs.quality = it
                    toast("音质已切换为 ${Prefs.QUALITY_LABELS[it] ?: it}")
                },
                onLogout = {
                    scope.launch {
                        repo.logout()
                        loggedIn = false
                        nav.reset(Screen.Login)
                    }
                },
                onBack = { nav.pop() },
            )
        }

        if (booting) {
            LoadingBox(text = "正在加载…")
        }

        message?.let { text ->
            Box(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    cornerRadius = 12.dp,
                    insideMargin = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 12.dp,
                        vertical = 6.dp,
                    ),
                ) {
                    Text(text = text, fontSize = 9.sp, color = Color(0xFFF2F2F4))
                }
            }
        }
    }
}
