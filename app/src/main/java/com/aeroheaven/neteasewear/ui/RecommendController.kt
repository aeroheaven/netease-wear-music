package com.aeroheaven.neteasewear.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aeroheaven.neteasewear.data.NcmRepository
import com.aeroheaven.neteasewear.data.Playlist
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/**
 * 首页数据：每日推荐 / 官方榜单 / 推荐歌单 / 我的收藏。
 *
 * 首屏要并发打 5 个接口（每日推荐、三个榜单里取一个、推荐歌单、用户歌单、红心列表），
 * 原本这些状态和并发逻辑都摊在 `NcmApp` 里，跟界面混在一起；抽出来之后
 * `NcmApp` 只负责「哪个界面、点进去干什么」。
 *
 * 注意页签状态（[tab]）也放这儿：进子页再返回时不能重置成「推荐」，
 * 这是上一版真机上被点名的问题。
 */
@Stable
class RecommendController(
    private val repo: NcmRepository,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
) {
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    var dailySongs by mutableStateOf<List<Song>>(emptyList())
    var hotSongs by mutableStateOf<List<Song>>(emptyList())
    var playlists by mutableStateOf<List<Playlist>>(emptyList())

    /** 0 推荐 / 1 我的歌单 / 2 榜单 */
    var tab by mutableStateOf(0)

    var myPlaylists by mutableStateOf<List<Playlist>>(emptyList())
    var mineLoading by mutableStateOf(false)
    var mineError by mutableStateOf<String?>(null)

    /** 我喜欢的音乐 id 集合，播放页与长按面板共用 */
    var likedIds by mutableStateOf<Set<Long>>(emptySet())
        private set

    fun loadHome() {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            val daily = async { runCatching { repo.recommendSongs() }.getOrDefault(emptyList()) }
            val hot = async {
                runCatching { repo.playlistDetail(RANKS.first().id).second }.getOrDefault(emptyList())
            }
            val rec = async { runCatching { repo.recommendPlaylists() }.getOrDefault(emptyList()) }
            dailySongs = daily.await()
            hotSongs = hot.await()
            playlists = rec.await()
            if (dailySongs.isEmpty() && hotSongs.isEmpty() && playlists.isEmpty()) {
                error = "首页数据加载失败"
            }
            loading = false
        }
    }

    /** uid 缺失时先补一次 profile，再拉收藏歌单与红心列表 */
    fun loadMine(force: Boolean = false) {
        if (mineLoading) return
        if (myPlaylists.isNotEmpty() && !force) return
        mineLoading = true
        mineError = null
        scope.launch {
            runCatching { repo.likedIds() }.onSuccess { likedIds = it }
        }
        scope.launch {
            if (prefs.uid.isBlank()) {
                runCatching { repo.refreshProfile() }
            }
            runCatching { repo.userPlaylists() }
                .onSuccess { myPlaylists = it }
                .onFailure { mineError = it.message ?: "歌单加载失败" }
            mineLoading = false
        }
    }

    /** 红心开关。返回给界面用来 toast 的文案。 */
    fun toggleLike(song: Song, onDone: (String) -> Unit, onFail: (String) -> Unit) {
        val nowLiked = song.id in likedIds
        scope.launch {
            runCatching { repo.like(song.id, !nowLiked) }
                .onSuccess {
                    if (nowLiked) {
                        likedIds = likedIds - song.id
                    } else {
                        likedIds = likedIds + song.id
                    }
                    onDone(if (nowLiked) "已取消喜欢" else "已加入我喜欢的音乐")
                }
                .onFailure { onFail(it.message ?: "操作失败") }
        }
    }

    fun isLiked(songId: Long): Boolean = songId in likedIds
}
