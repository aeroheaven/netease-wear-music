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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Album
import com.aeroheaven.neteasewear.data.Artist
import com.aeroheaven.neteasewear.ui.screens.AboutScreen
import com.aeroheaven.neteasewear.ui.screens.ConfigScreen
import com.aeroheaven.neteasewear.ui.screens.DevScreen
import com.aeroheaven.neteasewear.data.UpdateInfo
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
import com.aeroheaven.neteasewear.ui.mini.Card
import com.aeroheaven.neteasewear.ui.mini.Text

@Composable
fun NcmApp(
    repo: NcmRepository,
    prefs: Prefs,
    uiScale: Float = 1f,
    onUiScaleChange: (Float) -> Unit = {},
    autoFit: Boolean = true,
    onAutoFitChange: (Boolean) -> Unit = {},
    edgeInset: Float = 8f,
    /** 列表页是否加载封面，透传给设置页开关 */
    listImages: Boolean = true,
    onListImagesChange: (Boolean) -> Unit = {},
    onEdgeInsetChange: (Float) -> Unit = {},
    effectiveScale: Float = 1f,
    screenWidthDp: Int = 0,
    screenHeightDp: Int = 0,
    onExit: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    // 进程级单例：Activity 重建 / 固件乱发按键时栈都不会丢
    val nav = Nav

    var booting by remember { mutableStateOf(true) }
    var termsAccepted by remember { mutableStateOf(prefs.termsAccepted) }
    var showingTerms by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // 首页
    // 首页数据（每日推荐 / 榜单 / 推荐歌单 / 我的收藏 / 红心）
    val feed = remember { RecommendController(repo, prefs, scope) }

    // 歌单 / 榜单详情
    var songsTitle by remember { mutableStateOf("") }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var songsLoading by remember { mutableStateOf(false) }
    var songsError by remember { mutableStateOf<String?>(null) }

    var playlistsTitle by remember { mutableStateOf("推荐歌单") }

    // 评论区：状态机在 CommentController，这里只留一个实例
    val commentVm = remember { CommentController(repo, scope) { message = it } }

    // 歌词
    var lyric by remember { mutableStateOf<String?>(null) }
    var lyricTrans by remember { mutableStateOf<String?>(null) }
    var lyricLoading by remember { mutableStateOf(false) }
    var lyricHasTranslation by remember { mutableStateOf(false) }

    // 睡眠定时：0 表示关闭
    var sleepUntil by remember { mutableStateOf(0L) }

    // 搜索 + 热榜：状态机在 SearchController
    val searchVm = remember { SearchController(repo, scope) }

    var quality by remember { mutableStateOf(prefs.quality) }

    // ---- 歌曲操作面板 / 心动模式 ----
    /** 非空时显示长按弹出的操作面板 */
    var actionSong by remember { mutableStateOf<Song?>(null) }
    /** 当前歌曲列表来自哪个歌单，心动模式需要它 */
    var currentPlaylistId by remember { mutableStateOf(0L) }

    // ---- 关于页 / 开发者模式 ----
    /** 检查结果：null 表示还没检查过 */
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateError by remember { mutableStateOf<String?>(null) }
    /** 更新源：auto / direct / mirror（国内直连 Releases 经常断） */
    var updateSource by remember { mutableStateOf(prefs.updateSource) }
    /** 关于页版本号连点计数，5 次解锁开发者模式 */
    var versionTaps by remember { mutableIntStateOf(0) }
    var devUnlocked by remember { mutableStateOf(prefs.devUnlocked) }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    // 诊断输出接线。组合期直接赋值（幂等）而不是放 LaunchedEffect：
    // repo.init() 也在 effect 里跑，两者先后不确定，第一条日志可能就丢了。
    // 仓储层因此不用反向依赖 ui 包，只留一个回调口子。
    repo.trace = { level, tag, msg ->
        when (level) {
            "E" -> DebugLog.e(tag, msg)
            "W" -> DebugLog.w(tag, msg)
            else -> DebugLog.i(tag, msg)
        }
    }
    DevServer.attach(prefs, context)

    val playerState by PlayerHolder.state.collectAsState()

    // 轮询：播放中只刷「进度流」（200ms，播放页/迷你条各自订阅，不会带动整棵树重组）；
    // 粗粒度状态（换歌、播放中、时长）2s 同步一次；没连上服务时 5s 重连一次。
    LaunchedEffect(playerState.playing, playerState.connected) {
        var tick = 0
        while (true) {
            if (!playerState.connected) {
                PlayerHolder.ensureConnected()
                PlayerHolder.refresh()
            } else if (playerState.playing) {
                PlayerHolder.refreshPosition()
                // 每 10 拍（约 2s）做一次完整同步，捕捉外部暂停、通知栏切歌等变化
                if (++tick % 10 == 0) PlayerHolder.refresh()
            } else {
                PlayerHolder.refresh()
            }
            delay(when {
                playerState.playing -> 200L
                playerState.connected -> 2_000L
                else -> 5_000L
            })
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

    /** 复制到剪贴板。手表上没键盘，「发给我」基本靠复制 + 手机粘贴 */
    fun copyText(text: String) {
        val ok = runCatching { clipboard.setText(AnnotatedString(text)) }.isSuccess
        if (!ok) {
            // 某些固件的剪贴板服务不可用，至少让用户看见开头
            toast("复制失败，可手抄：${text.take(40)}…")
        }
    }

    /**
     * 检查更新：读 GitHub 的 latest release（与网易接口无关，不带 cookie）。
     *
     * 表盘上没法下载 APK，所以发现新版就直接把直链塞进剪贴板并 toast 说明，
     * 失败原因原样显示 —— 静默失败是最没用的反馈。
     */
    fun checkUpdate() {
        if (updateChecking) return
        updateChecking = true
        updateError = null
        scope.launch {
            runCatching { repo.latestRelease(DebugLog.versionName.ifBlank { "0" }, updateSource) }
                .onSuccess { info ->
                    updateInfo = info
                    DebugLog.i("update", "latest=${info.latest} hasUpdate=${info.hasUpdate} via=${info.via} apk=${info.apkUrl.isNotBlank()}")
                    if (info.hasUpdate) {
                        if (info.apkUrl.isNotBlank()) copyText(info.apkUrl)
                        toast("发现新版 ${info.latest}（${info.via}），直链已复制")
                    } else {
                        toast("当前已是最新版本（${info.via}）")
                    }
                }
                .onFailure {
                    updateError = it.message ?: "检查失败"
                    DebugLog.e("update", "检查失败 ${it.message}")
                }
            updateChecking = false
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
            feed.loadHome()
            feed.loadMine()
        }
        // 默认每次打开都从首页开始（抬腕进 App 不该被丢回上次没听完的歌词页）。
        // 设置页里有个「启动回到上次页面」开关，调试时想直接落回某一页可以打开它。
        if (prefs.restoreOnLaunch) {
            nav.restoreOnBoot(prefs, loggedIn, PlayerHolder.state.value.current != null)
        } else {
            nav.reset(if (loggedIn) Screen.Home else Screen.Login)
        }
        booting = false
    }

    // 栈变化时存档；登录页不参与
    LaunchedEffect(nav.current, nav.depth) {
        val screen = nav.current
        if (screen != Screen.Login && !booting) {
            prefs.navHistory = nav.encode()
        }
    }

    // 浮层（长按面板 / 协议回看）存在时告诉 Activity 层别抢这次返回。
    // 放在 LaunchedEffect 里而不是直接赋值：组合期写快照状态容易触发额外重组
    LaunchedEffect(actionSong != null, showingTerms) {
        Nav.hasOverlay = actionSong != null || showingTerms
    }

    BackHandler(enabled = actionSong != null || nav.canGoBack) {
        if (actionSong != null) {
            actionSong = null
        } else {
            nav.pop()
        }
    }

    /** 打开最近播放（本机记录，最多 40 首，只存 id / 曲名 / 歌手 / 时长 / 封面） */
    fun openRecent() {
        val list = prefs.recentList()
        songsTitle = "最近播放"
        currentPlaylistId = 0L
        songs = list
        songsLoading = false
        songsError = if (list.isEmpty()) "还没有播放记录" else null
        nav.push(Screen.Songs)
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

    /**
     * 打开「我喜欢的音乐」。
     *
     * id 集合来自账号接口（`song/like/get`），曲名再用 `songDetail` 按同一顺序补齐 ——
     * 服务器不保证这个列表有序，所以不要假装它是「最近喜欢的」。
     */
    fun openLiked() {
        if (!LikesHolder.synced) {
            feed.refreshLikes(force = true)
            toast("正在同步收藏，稍后再点一次")
            return
        }
        val ids = LikesHolder.ids.toList()
        if (ids.isEmpty()) {
            songsTitle = "我喜欢的音乐"
            currentPlaylistId = 0L
            songs = emptyList()
            songsLoading = false
            songsError = "这个账号还没有红心歌曲"
            nav.push(Screen.Songs)
            return
        }
        loadSongs("我喜欢的音乐") { repo.detailSongs(ids) }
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
                    prefs.addRecent(song)
                    // 跳过提示不该挡住进播放页：先跳转，再用 toast 说明
                    nav.push(Screen.Player)
                    val skipNotice = PlayerHolder.state.value.error
                    if (skipNotice != null) {
                        toast(skipNotice)
                        PlayerHolder.clearError()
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

    /** 红心开关：播放页封面/芯片、长按面板共用一套逻辑，状态存在 RecommendController */
    fun toggleLikeSong(song: Song?) {
        actionSong = null
        if (song == null) {
            toast("还没有播放中的歌曲")
            return
        }
        feed.toggleLike(song, onDone = ::toast, onFail = ::toast)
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
                playedSeconds = PlayerHolder.positionMs.value / 1000,
            )
        }
    }

    /**
     * 重试当前歌曲：重新取一次播放地址（地址过期 / 网络抖动用）。
     *
     * 只解析当前这一首，不重刷整个队列，失败得更快也更省流量。
     */
    fun retryCurrent() {
        val song = PlayerHolder.state.value.current ?: run {
            toast("还没有播放中的歌曲")
            return
        }
        scope.launch {
            toast("重新获取播放地址…")
            runCatching { repo.songUrls(listOf(song.id)) }
                .onSuccess { urls ->
                    val url = urls[song.id]
                    if (url == null) {
                        toast("这首歌现在播不了（VIP / 下架 / 版权限制）")
                        return@onSuccess
                    }
                    PlayerHolder.play(listOf(song), urls, song.id)
                    PlayerHolder.state.value.error?.let {
                        toast(it)
                        PlayerHolder.clearError()
                    }
                }
                .onFailure { toast(it.message ?: "重试失败") }
        }
    }

    /** 打开播放页时一次拉齐歌词与评论（左右滑动即可看到） */
    fun loadNowPlaying(songId: Long) {
        lyric = null
        lyricTrans = null
        lyricHasTranslation = false
        lyricLoading = true
        commentVm.load(songId)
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
    }

    @Composable
    fun renderScreen() {
        when (nav.current) {
            Screen.Login -> LoginScreen(repo = repo) {
                loggedIn = true
                nav.reset(Screen.Home)
                feed.loadHome()
                // 刚登录完就把收藏歌单和红心列表拉回来，
                // 否则「我的」页要再点一次刷新、播放页红心也一直是灰的
                feed.loadMine(force = true)
            }

            Screen.Home -> HomeScreen(
                nickname = prefs.nickname,
                loading = feed.loading,
                error = feed.error,
                dailySongs = feed.dailySongs,
                hotSongs = feed.hotSongs,
                playlists = feed.playlists,
                myPlaylists = feed.myPlaylists,
                mineLoading = feed.mineLoading,
                mineError = feed.mineError,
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
                onReloadMine = { feed.loadMine(force = true) },
                tab = feed.tab,
                onTabChange = { feed.tab = it },
                onPlaySong = { song -> playSong(song, feed.hotSongs.ifEmpty { feed.dailySongs }) },
                onLongPressSong = { song -> actionSong = song },
                onHeartMode = {
                    val seed = playerState.current ?: feed.dailySongs.firstOrNull()
                    if (seed == null) toast("先点一首歌，再用心动模式") else startHeartMode(seed)
                },
                onRetry = { feed.loadHome() },
            )

            Screen.Search -> {
                LaunchedEffect(Unit) { searchVm.loadHot() }
                SearchScreen(
                    keyword = searchVm.keyword,
                    onKeywordChange = { searchVm.keyword = it },
                    loading = searchVm.loading,
                    songs = searchVm.songs,
                    playlists = searchVm.playlists,
                    artists = searchVm.artists,
                    albums = searchVm.albums,
                    error = searchVm.error,
                    currentSongId = playerState.current?.id,
                    tab = searchVm.tab,
                    onTabChange = { tab -> searchVm.selectTab(tab) },
                    hot = searchVm.hotKeywords,
                    hotLoading = searchVm.hotLoading,
                    onHotClick = { word -> searchVm.useHotWord(word) },
                    onSearch = { searchVm.search() },
                    onPlay = { song -> playSong(song, searchVm.songs) },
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

            Screen.About -> AboutScreen(
                versionName = DebugLog.versionName,
                versionCode = DebugLog.versionCode,
                update = updateInfo,
                checkingUpdate = updateChecking,
                updateError = updateError,
                onCheckUpdate = {
                    val found = updateInfo
                    if (found != null && found.hasUpdate && found.apkUrl.isNotBlank()) {
                        copyText(found.apkUrl)
                        toast("新版直链已复制，去手机上下载")
                    } else {
                        checkUpdate()
                    }
                },
                onDownload = {
                    val info = updateInfo
                    if (info == null) {
                        checkUpdate()
                    } else if (info.apkUrl.isBlank()) {
                        toast("这个版本没有安装包地址，去 Releases 页看看")
                    } else {
                        UpdateDownloader.start(context, info.apkUrl, info.latest, info.apkBytes)
                        toast("开始下载（分段并发）…")
                    }
                },
                onInstall = {
                    val note = UpdateDownloader.install(context)
                    if (note != null) toast(note) else toast("已打开安装器")
                },
                onCancel = {
                    UpdateDownloader.cancel(context)
                    toast("已取消下载")
                },
                updateSource = updateSource,
                onCycleSource = {
                    updateSource = when (updateSource) {
                        "auto" -> "direct"
                        "direct" -> "mirror"
                        else -> "auto"
                    }
                    prefs.updateSource = updateSource
                    // 换源后旧结果不再代表当前配置，清掉让用户重新检查
                    updateInfo = null
                    updateError = null
                    val label = when (updateSource) {
                        "auto" -> "自动（先直连，不通走镜像）"
                        "direct" -> "仅直连 GitHub"
                        else -> "仅镜像 gh-proxy.org"
                    }
                    DebugLog.i("update", "切换更新源 $label")
                    toast("更新源：$label")
                },
                onOpenTerms = { showingTerms = true },
                devUnlocked = devUnlocked,
                onVersionTap = {
                    versionTaps++
                    DebugLog.i("ui", "连点版本号 第 $versionTaps 次")
                    when {
                        devUnlocked -> toast("开发者模式已解锁，在本页最下方")
                        versionTaps >= 5 -> {
                            devUnlocked = true
                            prefs.devUnlocked = true
                            toast("开发者模式已解锁，在本页最下方")
                        }
                        else -> toast("再点 ${5 - versionTaps} 次解锁开发者模式")
                    }
                },
                onOpenDev = { nav.push(Screen.Dev) },
                onCopy = { copyText(it); toast("已复制") },
                onBack = { nav.pop() },
            )

            Screen.Dev -> DevScreen(
                onCopy = { copyText(it); toast("已复制") },
                onBack = { nav.pop() },
            )

            Screen.Mine -> SettingsScreen(
                nickname = prefs.nickname,
                uid = prefs.uid,
                avatar = prefs.avatar,
                likesCount = if (LikesHolder.synced) LikesHolder.ids.size else -1,
                likesLoading = feed.likesLoading,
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
                onOpenLiked = { openLiked() },
                onOpenMyPlaylists = {
                    feed.loadMine()
                    nav.push(Screen.MyPlaylists)
                },
                onOpenCloud = { loadSongs("我的云盘") { repo.cloudSongs() } },
                onOpenRecent = { openRecent() },
                onOpenAbout = { nav.push(Screen.About) },
                onOpenConfig = { nav.push(Screen.Config) },
                onLogout = {
                    scope.launch {
                        repo.logout()
                        PlayerHolder.stopAll()
                        // 红心列表是账号数据，不清空的话下一个账号会看到上一个人的收藏
                        feed.resetLikes()
                        prefs.qualityApplied = ""
                        loggedIn = false
                        nav.reset(Screen.Login)
                    }
                },
            )

            // 显示 / 音质 / 诊断类：从「我的」里挪出来，那一页原来要滑十几屏才够到退出登录
            Screen.Config -> ConfigScreen(
                quality = quality,
                appliedQuality = prefs.qualityApplied,
                uiScale = uiScale,
                autoFit = autoFit,
                edgeInset = edgeInset,
                listImages = listImages,
                restoreOnLaunch = prefs.restoreOnLaunch,
                onRestoreChange = {
                    prefs.restoreOnLaunch = it
                    toast(if (it) "下次打开会回到上次的界面" else "下次打开从首页开始")
                },
                recentKeys = prefs.recentKeys,
                likesCount = if (LikesHolder.synced) LikesHolder.ids.size else -1,
                likesLoading = feed.likesLoading,
                likesError = feed.likesError,
                effectiveScale = effectiveScale,
                screenWidthDp = screenWidthDp,
                screenHeightDp = screenHeightDp,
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
                onListImagesChange = onListImagesChange,
                onRetryLikes = {
                    feed.refreshLikes(force = true)
                    toast("正在重新同步收藏…")
                },
                onClearKeys = {
                    prefs.recentKeys = ""
                    toast("按键记录已清空，再去按几下侧键")
                },
                onClearCache = {
                    com.aeroheaven.neteasewear.ui.components.clearImageCache()
                    toast("封面缓存已清空，列表会重新拉图")
                },
                onBack = { nav.pop() },
            )

            Screen.Playlists -> PlaylistListScreen(
                title = playlistsTitle,
                playlists = feed.playlists,
                loading = false,
                error = null,
                onBack = { nav.pop() },
                onOpen = { playlist ->
                    loadSongs(playlist.name, playlist.id) { repo.playlistDetail(playlist.id).second }
                },
            )

            Screen.MyPlaylists -> PlaylistListScreen(
                title = "我的收藏",
                playlists = feed.myPlaylists,
                loading = feed.mineLoading,
                error = feed.mineError,
                emptyText = if (prefs.uid.isBlank()) "未取得 uid，下拉「我的」页重试登录同步" else "还没有收藏的歌单",
                onRetry = { feed.loadMine(force = true) },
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
                onPlayAll = { songs.firstOrNull()?.let { playSong(it, songs) } },
                playingHere = songs.any { it.id == playerState.current?.id },
                // 只有「最近播放」是本地可清的；其它列表是服务器数据
                onClearList = if (songsTitle != "最近播放") null else {
                    {
                        prefs.clearRecent()
                        songs = emptyList()
                        songsError = "还没有播放记录"
                        toast("播放记录已清空")
                    }
                },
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
                onPlayAll = { PlayerHolder.playAt(0) },
                playingHere = playerState.queue.isNotEmpty(),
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
                    comments = commentVm.list,
                    commentsLoading = commentVm.loading,
                    commentsError = commentVm.error,
                    floor = commentVm.floor,
                    floorParent = commentVm.floorParent,
                    floorLoading = commentVm.floorLoading,
                    myUid = prefs.uid.toLongOrNull() ?: 0L,
                    actions = commentVm.actions(),
                    onBack = { nav.pop() },
                    onToggle = { PlayerHolder.toggle() },
                    onNext = { PlayerHolder.next() },
                    onPrevious = { PlayerHolder.previous() },
                    onSeek = { PlayerHolder.seekTo(it) },
                    liked = playerState.current?.id?.let { feed.isLiked(it) } == true,
                    onLikeSong = { toggleLikeSong(playerState.current) },
                    onCyclePlayMode = {
                        val mode = PlayerHolder.cyclePlayMode()
                        prefs.playMode = mode.name
                        toast("播放模式：${mode.label}")
                    },
                    onReloadComments = {
                        playerState.current?.let { commentVm.load(it.id) }
                    },
                    onOpenActions = { actionSong = playerState.current },
                    onHeartMode = { playerState.current?.let { startHeartMode(it) } },
                    onOpenQueue = { nav.push(Screen.Queue) },
                    onRetry = { retryCurrent() },
                )
            }
        }
    }

    // 帧率采样宿主：默认关闭，开了才挂每帧回调（见 PerfProbe）
    PerfProbeHost()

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
                liked = feed.isLiked(song.id),
                onLike = { toggleLikeSong(song) },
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
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp + edgeInset.dp * 0.6f),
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
