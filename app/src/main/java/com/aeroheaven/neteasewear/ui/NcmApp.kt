package com.aeroheaven.neteasewear.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import com.aeroheaven.neteasewear.data.Album
import com.aeroheaven.neteasewear.data.Artist
import com.aeroheaven.neteasewear.ui.screens.SearchType
import com.aeroheaven.neteasewear.data.Comment
import com.aeroheaven.neteasewear.data.NcmBridge
import com.aeroheaven.neteasewear.data.NcmRepository
import com.aeroheaven.neteasewear.data.Playlist
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.player.PlayMode
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.components.BottomBar
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.MainTab
import com.aeroheaven.neteasewear.ui.components.MiniPlayer
import com.aeroheaven.neteasewear.ui.screens.HomeScreen
import com.aeroheaven.neteasewear.ui.screens.LoginScreen
import com.aeroheaven.neteasewear.ui.screens.CommentActions
import com.aeroheaven.neteasewear.ui.screens.TermsScreen
import com.aeroheaven.neteasewear.ui.screens.NowPlayingScreen
import com.aeroheaven.neteasewear.ui.screens.PlaylistListScreen
import com.aeroheaven.neteasewear.ui.screens.RankEntry
import com.aeroheaven.neteasewear.ui.screens.SearchScreen
import com.aeroheaven.neteasewear.ui.screens.SettingsScreen
import com.aeroheaven.neteasewear.ui.screens.SongActionSheet
import com.aeroheaven.neteasewear.ui.screens.SongListScreen
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text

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
private val RANKS = listOf(
    RankEntry(3778678L, "热歌榜", "云音乐官方 TOP 排行"),
    RankEntry(19723756L, "飙升榜", "每天更新，升得最快"),
    RankEntry(3779629L, "新歌榜", "最新上架的单曲"),
)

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
fun NcmApp(
    repo: NcmRepository,
    prefs: Prefs,
    uiScale: Float = 1f,
    onUiScaleChange: (Float) -> Unit = {},
    autoFit: Boolean = true,
    onAutoFitChange: (Boolean) -> Unit = {},
    edgeInset: Float = 8f,
    onEdgeInsetChange: (Float) -> Unit = {},
    effectiveScale: Float = 1f,
    screenWidthDp: Int = 0,
    screenHeightDp: Int = 0,
    onExit: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val nav = remember { Nav() }

    var booting by remember { mutableStateOf(true) }
    var termsAccepted by remember { mutableStateOf(prefs.termsAccepted) }
    var showingTerms by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // 首页
    var homeLoading by remember { mutableStateOf(false) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var dailySongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var hotSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var homePlaylists by remember { mutableStateOf<List<Playlist>>(emptyList()) }

    // 首页页签（推荐/我的歌单/榜单），提到这里以免进子页返回后重置
    var homeTab by remember { mutableStateOf(0) }

    // 搜索热榜
    var hotKeywords by remember { mutableStateOf<List<String>>(emptyList()) }
    var hotLoading by remember { mutableStateOf(false) }

    // 我的收藏（用户自己的歌单）
    var myPlaylists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var mineLoading by remember { mutableStateOf(false) }
    var mineError by remember { mutableStateOf<String?>(null) }

    // 歌单 / 榜单详情
    var songsTitle by remember { mutableStateOf("") }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var songsLoading by remember { mutableStateOf(false) }
    var songsError by remember { mutableStateOf<String?>(null) }

    var playlistsTitle by remember { mutableStateOf("推荐歌单") }

    // 评论区
    var comments by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var commentsLoading by remember { mutableStateOf(false) }
    var commentsError by remember { mutableStateOf<String?>(null) }

    // 歌词
    var lyric by remember { mutableStateOf<String?>(null) }
    var lyricTrans by remember { mutableStateOf<String?>(null) }
    var lyricLoading by remember { mutableStateOf(false) }
    var lyricHasTranslation by remember { mutableStateOf(false) }

    // 睡眠定时：0 表示关闭
    var sleepUntil by remember { mutableStateOf(0L) }

    // 评论楼层（某条评论的回复）
    var floor by remember { mutableStateOf<List<Comment>>(emptyList()) }
    var floorParent by remember { mutableStateOf<Comment?>(null) }
    var floorLoading by remember { mutableStateOf(false) }

    // 搜索
    var keyword by remember { mutableStateOf("") }
    var searchSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var searchPlaylists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var searchArtists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var searchAlbums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var searchTab by remember { mutableStateOf(0) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    var quality by remember { mutableStateOf(prefs.quality) }

    // ---- 歌曲操作面板 / 心动模式 ----
    /** 非空时显示长按弹出的操作面板 */
    var actionSong by remember { mutableStateOf<Song?>(null) }
    /** 当前歌曲列表来自哪个歌单，心动模式需要它 */
    var currentPlaylistId by remember { mutableStateOf(0L) }

    val playerState by PlayerHolder.state.collectAsState()

    // 播放进度轮询：播放中 400ms（进度条要顺），暂停 2s，没连上服务 5s 再试，
    // 避免手表上一直空转耗电
    LaunchedEffect(playerState.playing, playerState.connected) {
        val interval = when {
            playerState.playing -> 400L
            playerState.connected -> 2_000L
            else -> 5_000L
        }
        while (true) {
            if (!playerState.connected) PlayerHolder.ensureConnected()
            PlayerHolder.refresh()
            delay(interval)
        }
    }

    // 睡眠定时：到点暂停
    LaunchedEffect(sleepUntil) {
        if (sleepUntil <= 0L) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(1_000)
            if (System.currentTimeMillis() >= sleepUntil) {
                if (PlayerHolder.state.value.playing) PlayerHolder.toggle()
                sleepUntil = 0L
                // 这里还不能调用 toast()（局部函数在下方才声明），直接写状态
                message = "睡眠定时结束，已暂停"
                break
            }
        }
    }

    LaunchedEffect(message) {
        if (message != null) {
            delay(2600)
            message = null
        }
    }

    fun toast(text: String) {
        message = text
    }

    fun loadHome() {
        homeLoading = true
        homeError = null
        scope.launch {
            coroutineScope {
                val daily = async { runCatching { repo.recommendSongs() }.getOrDefault(emptyList()) }
                val hot = async {
                    runCatching { repo.playlistDetail(RANKS.first().id).second }.getOrDefault(emptyList())
                }
                val rec = async { runCatching { repo.recommendPlaylists() }.getOrDefault(emptyList()) }
                dailySongs = daily.await()
                hotSongs = hot.await()
                homePlaylists = rec.await()
            }
            if (dailySongs.isEmpty() && hotSongs.isEmpty() && homePlaylists.isEmpty()) {
                homeError = "首页数据加载失败"
            }
            homeLoading = false
        }
    }

    /** 加载「我的收藏」。uid 为空时先补一次 profile。 */
    fun loadHot(force: Boolean = false) {
        if (hotLoading) return
        if (hotKeywords.isNotEmpty() && !force) return
        hotLoading = true
        scope.launch {
            runCatching { repo.searchHot() }
                .onSuccess { hotKeywords = it }
                .onFailure { hotKeywords = emptyList() }
            hotLoading = false
        }
    }

    fun doSearch() {
        if (keyword.isBlank()) return
        searchLoading = true
        searchError = null
        val type = SearchType.ofTab(searchTab)
        scope.launch {
            runCatching { repo.searchType(keyword, type, 30) }
                .onSuccess { result ->
                    searchSongs = result.songs
                    searchPlaylists = result.playlists
                    searchArtists = result.artists
                    searchAlbums = result.albums
                    // 分类接口偶尔对单曲返回空，退回旧搜索接口再试一次
                    if (type == SearchType.SONG && searchSongs.isEmpty()) {
                        searchSongs = runCatching { repo.search(keyword) }.getOrDefault(emptyList())
                    }
                }
                .onFailure { error ->
                    if (type == SearchType.SONG) {
                        val fallback = runCatching { repo.search(keyword) }.getOrDefault(emptyList())
                        if (fallback.isNotEmpty()) {
                            searchSongs = fallback
                        } else {
                            searchError = error.message ?: "搜索失败"
                        }
                    } else {
                        searchError = error.message ?: "搜索失败"
                    }
                }
            searchLoading = false
        }
    }

    /** 打开最近播放（本机记录） */
    fun openRecent() {
        val list = prefs.recentList().mapNotNull { item ->
            val id = item.optLong("id")
            if (id == 0L) {
                null
            } else {
                Song(
                    id = id,
                    name = item.optString("name", "未知歌曲"),
                    artist = item.optString("artist").ifEmpty { "未知歌手" },
                    album = item.optString("album"),
                    cover = item.optString("cover"),
                    durationMs = item.optLong("durationMs"),
                )
            }
        }
        songsTitle = "最近播放"
        currentPlaylistId = 0L
        songs = list
        songsLoading = false
        songsError = if (list.isEmpty()) "还没有播放记录" else null
        nav.push(Screen.Songs)
    }

    fun loadMine(force: Boolean = false) {
        if (mineLoading) return
        if (myPlaylists.isNotEmpty() && !force) return
        mineLoading = true
        mineError = null
        scope.launch {
            if (prefs.uid.isBlank()) {
                runCatching { repo.refreshProfile() }
            }
            runCatching { repo.userPlaylists() }
                .onSuccess { myPlaylists = it }
                .onFailure {
                    mineError = it.message ?: "歌单加载失败"
                    if (myPlaylists.isEmpty()) myPlaylists = emptyList()
                }
            mineLoading = false
        }
    }

    // 未同意协议前不发任何网络请求；同意后这个 effect 会重跑
    LaunchedEffect(termsAccepted) {
        if (!termsAccepted) {
            booting = false
            return@LaunchedEffect
        }
        booting = true
        if (!NcmBridge.isAvailable) {
            booting = false
            toast("Rust 核心没加载成功，这个 APK 可能缺本机 so")
            return@LaunchedEffect
        }
        PlayerHolder.setPlayMode(
            runCatching { PlayMode.valueOf(prefs.playMode) }.getOrDefault(PlayMode.Sequence),
        )
        loggedIn = runCatching { repo.init() }.getOrDefault(false)
        if (!loggedIn && prefs.cookie.isNotBlank()) {
            // init 解析失败时再用会话状态兜一次，避免明明登录却跳到登录页
            loggedIn = runCatching { repo.isLoggedIn() }.getOrDefault(false)
        }
        if (loggedIn) {
            runCatching { repo.refreshProfile() }
            loadHome()
            loadMine()
        }
        nav.reset(if (loggedIn) Screen.Home else Screen.Login)
        booting = false
    }

    BackHandler(enabled = actionSong != null || nav.canGoBack) {
        if (actionSong != null) actionSong = null else nav.pop()
    }

    fun loadSongs(
        title: String,
        /** 列表来源歌单；心动模式要按这个歌单推荐，0 表示非歌单 */
        playlistId: Long = 0L,
        loader: suspend () -> List<Song>,
    ) {
        songsTitle = title
        currentPlaylistId = playlistId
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
                    if (urls.isEmpty()) {
                        toast("这些歌都拿不到播放地址（VIP / 下架 / 版权限制）")
                        return@onSuccess
                    }
                    val started = PlayerHolder.play(queue, urls, song.id)
                    if (!started) {
                        toast(PlayerHolder.state.value.error ?: "播放器没连上")
                        return@onSuccess
                    }
                    // 自动降档成功时提示一下，别让用户以为音质没切
                    val applied = prefs.qualityApplied
                    if (applied.isNotBlank() && applied != prefs.quality) {
                        toast("当前账号播不了「${Prefs.QUALITY_LABELS[prefs.quality] ?: prefs.quality}」，已用「${Prefs.QUALITY_LABELS[applied] ?: applied}」播放")
                    }
                    prefs.addRecent(
                        org.json.JSONObject().apply {
                            put("id", song.id)
                            put("name", song.name)
                            put("artist", song.artist)
                            put("album", song.album)
                            put("cover", song.cover)
                            put("durationMs", song.durationMs)
                        },
                    )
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

    /**
     * 心动模式：以某首歌为种子，让网易云返回一串「听完这首想听的歌」，
     * 直接替换当前队列播放。playlistId 为 0 时接口会退化用推荐池，可能返回空。
     */
    fun startHeartMode(song: Song) {
        actionSong = null
        scope.launch {
            toast("心动模式加载中…")
            runCatching { repo.heartMode(song.id, currentPlaylistId, 20) }
                .onSuccess { list ->
                    // 非歌单场景（榜单 / 云盘 / 搜索）接口常返回空，退回每日推荐兜底
                    val fallback = list.isEmpty()
                    val resolved = if (fallback) {
                        runCatching { repo.recommendSongs() }.getOrDefault(emptyList())
                    } else {
                        list
                    }
                    if (resolved.isEmpty()) {
                        toast("心动模式没返回歌曲，从歌单页进入试试")
                        return@onSuccess
                    }
                    if (fallback) toast("这里没有歌单上下文，用每日推荐代替心动模式")
                    // 直接替换播放队列，播放页留在原地
                    songsTitle = if (fallback) "心动模式（推荐兜底）" else "心动模式"
                    songs = resolved
                    songsError = null
                    songsLoading = false
                    playSong(resolved.first(), resolved)
                }
                .onFailure { toast(it.message ?: "心动模式失败") }
        }
    }

    /** 面板里的「喜欢」：加入「我喜欢的音乐」红心歌单 */
    fun likeFromSheet(song: Song) {
        actionSong = null
        scope.launch {
            runCatching { repo.like(song.id, true) }
                .onSuccess { toast("已添加到我喜欢的音乐") }
                .onFailure { toast(it.message ?: "操作失败") }
        }
    }

    fun openArtist(song: Song) {
        if (song.artistId <= 0L) return
        actionSong = null
        loadSongs(song.artist, 0L) { repo.artistSongs(song.artistId) }
    }

    fun openAlbum(song: Song) {
        if (song.albumId <= 0L) return
        actionSong = null
        loadSongs(song.album, 0L) { repo.albumSongs(song.albumId) }
    }

    // 播放满 30 秒且还是同一首时上报听歌记录，否则云村「听歌排行」不会增长
    LaunchedEffect(playerState.current?.id) {
        val songId = playerState.current?.id ?: return@LaunchedEffect
        delay(30_000)
        val latest = PlayerHolder.state.value
        if (latest.current?.id == songId && latest.playing) {
            repo.scrobble(
                id = songId,
                sourceId = currentPlaylistId.toString(),
                playedSeconds = latest.positionMs / 1000,
            )
        }
    }

    /** 打开播放页时一次拉齐歌词与评论（左右滑动即可看到） */
    fun loadNowPlaying(songId: Long) {
        lyric = null
        lyricTrans = null
        lyricHasTranslation = false
        lyricLoading = true
        comments = emptyList()
        commentsError = null
        commentsLoading = true
        floorParent = null
        floor = emptyList()
        scope.launch {
            runCatching { repo.lyric(songId) }
                .onSuccess { result ->
                    lyric = result.lrc
                    lyricTrans = result.translation.takeIf { text -> text.isNotBlank() }
                    lyricHasTranslation = result.hasTranslation
                }
                .onFailure {
                    lyric = null
                    lyricTrans = null
                }
            lyricLoading = false
        }
        scope.launch {
            runCatching { repo.comments(songId, 0, 40) }
                .onSuccess { comments = it }
                .onFailure { commentsError = it.message ?: "评论加载失败" }
            commentsLoading = false
        }
    }

    val commentActions = CommentActions(
        onLike = { target, like ->
            val song = playerState.current
            if (song == null) {
                toast("还没有播放中的歌曲")
            } else {
                scope.launch {
                    runCatching { repo.commentLike(song.id, target.id, like) }
                        .onSuccess {
                            comments = comments.map { c ->
                                if (c.id == target.id) {
                                    c.copy(
                                        liked = like,
                                        likedCount = (c.likedCount + if (like) 1 else -1).coerceAtLeast(0),
                                    )
                                } else {
                                    c
                                }
                            }
                            toast(if (like) "已点赞" else "已取消赞")
                        }
                        .onFailure { toast(it.message ?: "操作失败") }
                }
            }
        },
        onSend = { text ->
            val song = playerState.current
            if (song == null) {
                toast("还没有播放中的歌曲")
            } else {
                scope.launch {
                    runCatching { repo.commentAdd(song.id, text) }
                        .onSuccess {
                            toast("评论已发送")
                            runCatching { repo.comments(song.id, 0, 40) }.onSuccess { comments = it }
                        }
                        .onFailure { toast(it.message ?: "发送失败") }
                }
            }
        },
        onReply = { target, text ->
            val song = playerState.current
            if (song == null) {
                toast("还没有播放中的歌曲")
            } else {
                scope.launch {
                    runCatching { repo.commentReply(song.id, target.id, text) }
                        .onSuccess { toast("回复已发送") }
                        .onFailure { toast(it.message ?: "回复失败") }
                }
            }
        },
        onLoadFloor = { target ->
            val song = playerState.current
            if (song != null) {
                floorParent = target
                floor = emptyList()
                floorLoading = true
                scope.launch {
                    runCatching { repo.commentFloor(song.id, target.id) }
                        .onSuccess { floor = it }
                        .onFailure { toast(it.message ?: "回复加载失败") }
                    floorLoading = false
                }
            }
        },
        onCloseFloor = {
            floorParent = null
            floor = emptyList()
        },
        onDelete = { target ->
            val song = playerState.current
            if (song == null) {
                toast("还没有播放中的歌曲")
            } else {
                scope.launch {
                    runCatching { repo.commentDelete(song.id, target.id) }
                        .onSuccess {
                            comments = comments.filterNot { it.id == target.id }
                            toast("已删除")
                        }
                        .onFailure { toast(it.message ?: "删除失败") }
                }
            }
        },
    )

    @Composable
    fun renderScreen() {
        when (nav.current) {
            Screen.Login -> LoginScreen(repo = repo) {
                loggedIn = true
                nav.reset(Screen.Home)
                loadHome()
            }

            Screen.Home -> HomeScreen(
                nickname = prefs.nickname,
                loading = homeLoading,
                error = homeError,
                dailySongs = dailySongs,
                hotSongs = hotSongs,
                playlists = homePlaylists,
                myPlaylists = myPlaylists,
                mineLoading = mineLoading,
                mineError = mineError,
                ranks = RANKS,
                nowPlaying = playerState,
                onOpenDaily = { loadSongs("每日推荐") { repo.recommendSongs() } },
                onOpenRank = { rank ->
                    loadSongs(rank.name, rank.id) { repo.playlistDetail(rank.id).second }
                },
                onOpenPlaylist = { playlist ->
                    loadSongs(playlist.name, playlist.id) { repo.playlistDetail(playlist.id).second }
                },
                onMorePlaylists = {
                    playlistsTitle = "推荐歌单"
                    nav.push(Screen.Playlists)
                },
                onReloadMine = { loadMine(force = true) },
                tab = homeTab,
                onTabChange = { homeTab = it },
                onPlaySong = { song -> playSong(song, hotSongs.ifEmpty { dailySongs }) },
                onLongPressSong = { song -> actionSong = song },
                onRetry = { loadHome() },
            )

            Screen.Search -> {
                LaunchedEffect(Unit) { loadHot() }
                SearchScreen(
                    keyword = keyword,
                    onKeywordChange = { keyword = it },
                    loading = searchLoading,
                    songs = searchSongs,
                    playlists = searchPlaylists,
                    artists = searchArtists,
                    albums = searchAlbums,
                    error = searchError,
                    currentSongId = playerState.current?.id,
                    tab = searchTab,
                    onTabChange = { tab ->
                        if (tab != searchTab) {
                            searchTab = tab
                            doSearch()
                        }
                    },
                    hot = hotKeywords,
                    hotLoading = hotLoading,
                    onHotClick = { word ->
                        keyword = word
                        doSearch()
                    },
                    onSearch = { doSearch() },
                    onPlay = { song -> playSong(song, searchSongs) },
                    onOpenPlaylist = { playlist ->
                        loadSongs(playlist.name, playlist.id) { repo.playlistDetail(playlist.id).second }
                    },
                    onOpenArtist = { artist ->
                        loadSongs(artist.name, 0L) { repo.artistSongs(artist.id) }
                    },
                    onOpenAlbum = { album ->
                        loadSongs(album.name, 0L) { repo.albumSongs(album.id) }
                    },
                    onLongPressSong = { song -> actionSong = song },
                )
            }

            Screen.Mine -> SettingsScreen(
                nickname = prefs.nickname,
                uid = prefs.uid,
                avatar = prefs.avatar,
                quality = quality,
                appliedQuality = prefs.qualityApplied,
                uiScale = uiScale,
                autoFit = autoFit,
                edgeInset = edgeInset,
                effectiveScale = effectiveScale,
                screenWidthDp = screenWidthDp,
                screenHeightDp = screenHeightDp,
                onOpenMyPlaylists = {
                    loadMine()
                    nav.push(Screen.MyPlaylists)
                },
                onOpenTerms = { showingTerms = true },
                onOpenCloud = { loadSongs("我的云盘") { repo.cloudSongs() } },
                onOpenRecent = { openRecent() },
                playMode = playerState.playMode.label,
                onCyclePlayMode = {
                    val mode = PlayerHolder.cyclePlayMode()
                    prefs.playMode = mode.name
                    toast("播放模式：${mode.label}")
                },
                sleepRemainingMin = if (sleepUntil <= 0L) {
                    0
                } else {
                    ((sleepUntil - System.currentTimeMillis()) / 60_000L).toInt().coerceAtLeast(1)
                },
                onCycleSleepTimer = {
                    val options = listOf(0, 15, 30, 60, 90)
                    val current = if (sleepUntil <= 0L) {
                        0
                    } else {
                        ((sleepUntil - System.currentTimeMillis()) / 60_000L).toInt()
                            .let { left -> options.minByOrNull { kotlin.math.abs(it - left) } ?: 0 }
                    }
                    val next = options[(options.indexOf(current).takeIf { it >= 0 }?.plus(1) ?: 0) % options.size]
                    sleepUntil = if (next == 0) 0L else System.currentTimeMillis() + next * 60_000L
                    toast(if (next == 0) "睡眠定时已关闭" else "睡眠定时 ${next} 分钟")
                },
                onQualityChange = {
                    quality = it
                    prefs.quality = it
                    // 清掉上次的实际档位，避免提示串台
                    prefs.qualityApplied = ""
                    toast("音质已切换为 ${Prefs.QUALITY_LABELS[it] ?: it}")
                },
                onUiScaleChange = onUiScaleChange,
                onAutoFitChange = onAutoFitChange,
                onEdgeInsetChange = onEdgeInsetChange,
                onLogout = {
                    scope.launch {
                        repo.logout()
                        loggedIn = false
                        nav.reset(Screen.Login)
                    }
                },
            )

            Screen.Playlists -> PlaylistListScreen(
                title = playlistsTitle,
                playlists = homePlaylists,
                loading = false,
                error = null,
                onBack = { nav.pop() },
                onOpen = { playlist ->
                    loadSongs(playlist.name, playlist.id) { repo.playlistDetail(playlist.id).second }
                },
            )

            Screen.MyPlaylists -> PlaylistListScreen(
                title = "我的收藏",
                playlists = myPlaylists,
                loading = mineLoading,
                error = mineError,
                emptyText = if (prefs.uid.isBlank()) "未取得 uid，下拉「我的」页重试登录同步" else "还没有收藏的歌单",
                onRetry = { loadMine(force = true) },
                onBack = { nav.pop() },
                onOpen = { playlist ->
                    loadSongs(playlist.name, playlist.id) { repo.playlistDetail(playlist.id).second }
                },
            )

            Screen.Songs -> SongListScreen(
                title = songsTitle,
                songs = songs,
                loading = songsLoading,
                error = songsError,
                currentSongId = playerState.current?.id,
                onBack = { nav.pop() },
                onPlay = { song -> playSong(song, songs) },
                onLongPress = { song -> actionSong = song },
            )

            // 播放队列：点击直接跳到队列内对应位置，不重新解析地址
            Screen.Queue -> SongListScreen(
                title = "播放队列",
                songs = playerState.queue,
                loading = false,
                error = null,
                currentSongId = playerState.current?.id,
                onBack = { nav.pop() },
                onPlay = { song ->
                    val index = playerState.queue.indexOfFirst { it.id == song.id }
                    if (index >= 0) {
                        PlayerHolder.playAt(index)
                        nav.push(Screen.Player)
                    }
                },
                onLongPress = { song -> actionSong = song },
            )

            Screen.Player -> {
                val song = playerState.current
                // 进入播放页就预加载歌词和评论；换歌时重新拉
                LaunchedEffect(song?.id, nav.current) {
                    if (nav.current == Screen.Player && song != null) {
                        loadNowPlaying(song.id)
                    }
                }
                NowPlayingScreen(
                    state = playerState,
                    lyric = lyric,
                    lyricTrans = lyricTrans,
                    lyricHasTranslation = lyricHasTranslation,
                    lyricLoading = lyricLoading,
                    comments = comments,
                    commentsLoading = commentsLoading,
                    commentsError = commentsError,
                    floor = floor,
                    floorParent = floorParent,
                    floorLoading = floorLoading,
                    myUid = prefs.uid.toLongOrNull() ?: 0L,
                    actions = commentActions,
                    onBack = { nav.pop() },
                    onToggle = { PlayerHolder.toggle() },
                    onNext = { PlayerHolder.next() },
                    onPrevious = { PlayerHolder.previous() },
                    onSeek = { PlayerHolder.seekTo(it) },
                    onLikeSong = {
                        val current = playerState.current
                        if (current == null) {
                            toast("还没有播放中的歌曲")
                        } else {
                            scope.launch {
                                runCatching { repo.like(current.id, true) }
                                    .onSuccess { toast("已添加到我喜欢的音乐") }
                                    .onFailure { toast(it.message ?: "操作失败") }
                            }
                        }
                    },
                    onCyclePlayMode = {
                        val mode = PlayerHolder.cyclePlayMode()
                        prefs.playMode = mode.name
                        toast("播放模式：${mode.label}")
                    },
                    onReloadComments = {
                        playerState.current?.let { loadNowPlaying(it.id) }
                    },
                    onOpenActions = { actionSong = playerState.current },
                    onHeartMode = { playerState.current?.let { startHeartMode(it) } },
                    onOpenQueue = { nav.push(Screen.Queue) },
                )
            }
        }
    }

    val isMain = nav.current == Screen.Home || nav.current == Screen.Search || nav.current == Screen.Mine
    val mainTab = when (nav.current) {
        Screen.Search -> MainTab.Search
        Screen.Mine -> MainTab.Mine
        else -> MainTab.Home
    }

    // 未同意协议：只显示协议页，不进入应用
    if (!termsAccepted) {
        TermsScreen(
            readOnly = false,
            onAccept = {
                prefs.termsVersion = Prefs.TERMS_VERSION
                termsAccepted = true
            },
            onDecline = { onExit() },
        )
        return
    }

    // 从设置里回看协议
    if (showingTerms) {
        TermsScreen(
            readOnly = true,
            onAccept = {},
            onDecline = {},
            onClose = { showingTerms = false },
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (isMain) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) { renderScreen() }
                MiniPlayer(
                    state = playerState,
                    onOpen = { nav.push(Screen.Player) },
                    onToggle = { PlayerHolder.toggle() },
                )
                BottomBar(
                    current = mainTab,
                    onSelect = { tab ->
                        nav.reset(
                            when (tab) {
                                MainTab.Home -> Screen.Home
                                MainTab.Search -> Screen.Search
                                MainTab.Mine -> Screen.Mine
                            },
                        )
                    },
                )
            }
        } else {
            renderScreen()
        }

        if (booting) LoadingBox(text = "正在加载…")

        actionSong?.let { song ->
            SongActionSheet(
                song = song,
                queueSize = playerState.queue.size,
                onLike = { likeFromSheet(song) },
                onHeartMode = { startHeartMode(song) },
                onOpenQueue = {
                    actionSong = null
                    nav.push(Screen.Queue)
                },
                onOpenArtist = song.artistId.takeIf { it > 0L }?.let { { openArtist(song) } },
                onOpenAlbum = song.albumId.takeIf { it > 0L }?.let { { openAlbum(song) } },
                onDismiss = { actionSong = null },
            )
        }

        message?.let { text ->
            Box(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    cornerRadius = 12.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(text = text, fontSize = 11.sp, color = Color(0xFFF2F2F4))
                }
            }
        }
    }
}
