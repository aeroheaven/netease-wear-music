package com.aeroheaven.neteasewear.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.aeroheaven.neteasewear.data.Song
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 全局播放控制器。
 *
 * 通过 [MediaController] 连接到 [PlaybackService]，界面只依赖 [StateFlow]，
 * 因此退到后台、重新进前台时播放状态不会丢。
 */
/** 播放模式：顺序 / 单曲循环 / 列表循环 / 随机 */
enum class PlayMode(val label: String) {
    Sequence("顺序"),
    RepeatOne("单曲"),
    RepeatAll("列表"),
    Shuffle("随机");

    fun next(): PlayMode = entries[(ordinal + 1) % entries.size]
}

object PlayerHolder {

    data class State(
        val connected: Boolean = false,
        val playing: Boolean = false,
        val index: Int = -1,
        /**
         * 播放进度**不在**这里。
         *
         * 这个 State 被 NcmApp 顶层 collectAsState() 订阅着，等于整棵界面树都在看它；
         * 一旦把每 200ms / 每 2s 都在变的 positionMs 放进来，「数据类逐字段比较」就会
         * 认为内容变了并发布，于是每次粗同步都制造一次全树重组 —— 真机上表现为
         * 所有列表每两秒顿一下。进度单独走 [PlayerHolder.positionMs]，谁要谁订阅。
         */
        val durationMs: Long = 0L,
        val queue: List<Song> = emptyList(),
        val playMode: PlayMode = PlayMode.Sequence,
        val error: String? = null,
    ) {
        val current: Song? get() = queue.getOrNull(index)
    }

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    /** 连不上服务时要用它重新发起连接，所以留着 */
    private var appContext: Context? = null
    private var connecting = false

    /** 控制器还没连上时先记住期望的模式，连上后立即应用 */
    private var desiredMode: PlayMode = PlayMode.Sequence

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /**
     * 播放进度单独一条流。
     *
     * 进度每 200~300ms 变一次。如果把它塞进 [state]，那么在播放页里
     * 每次跳动都会让 `NcmApp` 顶层重组一次 —— 首页/搜索页那些长列表
     * 也跟着重算，华强北那种四核 A 级表上就是肉眼可见的掉帧。
     * 拆出来之后只有播放页和迷你播放条订阅它，重组范围从「整棵树」缩到「一根进度条」。
     */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    /** 在 Activity 启动时调用一次 */
    fun connect(context: Context) {
        appContext = context.applicationContext
        if (future != null || connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val pending = MediaController.Builder(context, token).buildAsync()
        future = pending
        pending.addListener(
            {
                connecting = false
                controller = runCatching { pending.get() }.getOrNull()
                _state.value = _state.value.copy(
                    connected = controller != null,
                    error = if (controller == null) _state.value.error else null,
                )
                if (controller != null) {
                    setPlayMode(desiredMode)
                    refresh()
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    /**
     * 服务进程被系统回收、或首次 connect 失败时把控制器捞回来。
     *
     * @return 是否已经连上（true 时调用方可以直接继续播放）
     */
    fun ensureConnected(): Boolean {
        controller?.let {
            _state.value = _state.value.copy(connected = true)
            return true
        }
        val context = appContext ?: return false
        connect(context)
        return false
    }

    fun release() {
        controller?.release()
        controller = null
        future = null
        _state.value = State()
    }

    private fun itemOf(song: Song, url: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(song.id.toString())
            .setUri(url)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.name)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .apply {
                        if (song.cover.isNotBlank()) setArtworkUri(song.cover.toUri())
                    }
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build(),
            )
            .build()

    /**
     * 播放一个队列。
     *
     * @param songs 队列（顺序即播放顺序）
     * @param urls songId -> 播放地址，取不到地址的歌曲会被跳过
     * @param startId 从哪首开始
     */
    /**
     * 提交播放队列。
     *
     * @return 是否真正下发给播放器；`false` 时 [State.error] 会带上原因，界面需要提示用户
     */
    fun play(songs: List<Song>, urls: Map<Long, String>, startId: Long): Boolean {
        val mediaController = controller ?: run {
            _state.value = _state.value.copy(error = "播放器未就绪，正在重连，请再点一次")
            ensureConnected()
            return false
        }
        // cookie 可能刚变（登录 / 扫码 / 退出），下发前先同步一份
        PlayerNetwork.refresh()
        val playable = songs.filter { urls[it.id] != null }
        if (playable.isEmpty()) {
            _state.value = _state.value.copy(error = "没有可播放的歌曲（可能都是 VIP 专享）")
            return false
        }
        var index = playable.indexOfFirst { it.id == startId }
        if (index < 0) index = 0
        val skipped = songs.size - playable.size

        val items = playable.map { itemOf(it, urls.getValue(it.id)) }
        _state.value = _state.value.copy(
            queue = playable,
            index = index,
            durationMs = playable[index].durationMs,
            error = null,
        )
        _positionMs.value = 0L
        mediaController.setMediaItems(items, index, 0L)
        mediaController.prepare()
        mediaController.play()
        if (skipped > 0) {
            _state.value = _state.value.copy(
                error = "有 $skipped 首无法播放（VIP 或已下架）已自动跳过",
            )
        }
        return true
    }

    fun toggle() {
        val mediaController = controller ?: return
        if (mediaController.isPlaying) mediaController.pause() else mediaController.play()
        refresh()
    }

    fun next() {
        val mediaController = controller ?: return
        if (mediaController.hasNextMediaItem()) {
            mediaController.seekToNextMediaItem()
        } else {
            mediaController.seekTo(0, 0L)
        }
        refresh()
    }

    /** 直接跳到队列里的某一首（播放队列页用） */
    fun playAt(index: Int) {
        val mediaController = controller ?: return
        if (index < 0 || index >= mediaController.mediaItemCount) return
        mediaController.seekTo(index, 0L)
        mediaController.play()
        _positionMs.value = 0L
        refresh()
    }

    fun previous() {
        val mediaController = controller ?: return
        // 播放超过 3 秒先回到开头，符合常见音乐 App 习惯
        if (mediaController.currentPosition > 3_000L) {
            mediaController.seekTo(0L)
        } else if (mediaController.hasPreviousMediaItem()) {
            mediaController.seekToPreviousMediaItem()
        } else {
            mediaController.seekTo(0L)
        }
        refresh()
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0L)
        controller?.seekTo(target)
        _positionMs.value = target
        refresh()
    }

    /** 设置播放模式（会同步到 MediaSession，通知栏/表盘卡片也一致） */
    fun setPlayMode(mode: PlayMode) {
        desiredMode = mode
        val mediaController = controller
        if (mediaController != null) {
            mediaController.shuffleModeEnabled = mode == PlayMode.Shuffle
            mediaController.repeatMode = when (mode) {
                PlayMode.RepeatOne -> Player.REPEAT_MODE_ONE
                PlayMode.Sequence -> Player.REPEAT_MODE_OFF
                PlayMode.RepeatAll, PlayMode.Shuffle -> Player.REPEAT_MODE_ALL
            }
        }
        _state.value = _state.value.copy(playMode = mode)
        refresh()
    }

    fun cyclePlayMode(): PlayMode {
        val mode = _state.value.playMode.next()
        setPlayMode(mode)
        return mode
    }

    /**
     * 只刷进度（高频调用）。
     *
     * 顺手检查「换歌 / 播放状态变了没」，变了才走完整 refresh，避免高频路径
     * 产生新的 State 对象引发大范围重组。
     */
    fun refreshPosition() {
        val mediaController = controller ?: return
        _positionMs.value = mediaController.currentPosition.coerceAtLeast(0L)
        val snapshot = _state.value
        if (mediaController.currentMediaItemIndex != snapshot.index ||
            mediaController.isPlaying != snapshot.playing ||
            (mediaController.duration > 0 && mediaController.duration != snapshot.durationMs)
        ) {
            refresh()
        }
    }

    /** 播放进度轮询（界面里按需调用） */
    fun refresh() {
        val mediaController = controller
        if (mediaController == null) {
            _state.value = _state.value.copy(connected = false)
            return
        }
        val current = _state.value
        val index = mediaController.currentMediaItemIndex
        val duration = mediaController.duration
        val fallbackDuration = current.queue.getOrNull(index)?.durationMs ?: 0L
        val position = mediaController.currentPosition.coerceAtLeast(0L)
        _positionMs.value = position
        val next = current.copy(
            connected = true,
            playing = mediaController.isPlaying,
            index = index,
            durationMs = if (duration != C.TIME_UNSET && duration > 0) duration else fallbackDuration,
        )
        // 数据类逐字段比较：内容没变就不发布，避免轮询本身制造全树重组
        if (next != current) {
            _state.value = next
        }
    }

    fun durationOfCurrent(): Long {
        val duration = controller?.duration ?: C.TIME_UNSET
        return if (duration != C.TIME_UNSET && duration > 0) {
            duration
        } else {
            _state.value.current?.durationMs ?: 0L
        }
    }

    /**
     * 清空队列并停下（退出登录时用）。
     *
     * 不清的话通知栏还能继续播上一账号的歌，而且地址是旧 cookie 签发的，
     * 表现为「退出登录后还能听一会儿，然后莫名卡住」。
     */
    fun stopAll() {
        _positionMs.value = 0L
        controller?.let {
            it.pause()
            it.clearMediaItems()
        }
        _state.value = _state.value.copy(
            queue = emptyList(),
            index = -1,
            playing = false,
            durationMs = 0L,
            error = null,
        )
    }

    /**
     * 由 [PlaybackService] 的播放器回调调用，把解码 / 网络类错误带到界面上。
     *
     * 没有这一步的话「播着播着突然没声」在手表上是完全静默的，用户只会认为 App 坏了。
     */
    fun notifyError(message: String) {
        _state.value = _state.value.copy(error = message, playing = false)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }
}
