package com.aeroheaven.neteasewear.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.aeroheaven.neteasewear.MainActivity
import com.aeroheaven.neteasewear.data.NcmBridge

/**
 * 后台播放服务。
 *
 * * 前台服务 + MediaSession：手表熄屏、退出应用后继续播放，
 *   并出现在系统的媒体控制 / 表盘媒体卡片中。
 * * `setWakeMode(NETWORK)`：熄屏时保持网络与 CPU 唤醒，避免缓冲卡住。
 * * `setHandleAudioBecomingNoisy(true)`：拔出耳机 / 断开蓝牙耳机自动暂停。
 * * `handleAudioFocus = true`：来电、其他应用播放时自动让出音频焦点。
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        // 播放直链由网易 CDN 提供，缺少 UA / Referer / Cookie 时会返回 403，
        // 表现就是「点了没声音」。这些值统一从 Rust 核心取，和 API 用的是同一份 cookie。
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        // header 交给 PlayerNetwork 统一维护，登录 / 换 cookie 后能立即生效
        PlayerNetwork.factory = dataSourceFactory
        PlayerNetwork.refresh()

        val player = ExoPlayer.Builder(this)
            // ExoPlayer.Builder 没有 setDataSourceFactory，
            // 要通过 DefaultMediaSourceFactory 把自定义 DataSource 传进去
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            // 第二个参数 handleAudioFocus = true
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            // 熄屏 / 网络波动时继续缓冲
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .build()

        // 播放中途失败（断网、地址过期、解码失败）必须冒泡到界面，否则就是「莫名静音」
        player.addListener(
            object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    PlayerHolder.notifyError(describe(error))
                }
            },
        )

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    /** 从最近任务划掉时：没在播放就顺手结束服务 */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    /** 把 Media3 的错误码翻译成人能看懂的话 */
    private fun describe(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        -> "网络断了，播放暂停"

        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        -> "播放地址失效（登录态或音质权限问题），切歌重试或降一档音质"

        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        -> "这台设备解不开这个音频格式"

        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
        -> "缓冲跟不上，网络太慢"

        else -> "播放失败：${error.errorCodeName}"
    }

    override fun onDestroy() {
        PlayerNetwork.factory = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
