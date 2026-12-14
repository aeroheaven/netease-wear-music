package com.aeroheaven.neteasewear.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aeroheaven.neteasewear.data.Album
import com.aeroheaven.neteasewear.data.Artist
import com.aeroheaven.neteasewear.data.NcmRepository
import com.aeroheaven.neteasewear.data.Playlist
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.ui.screens.SearchType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 搜索页的状态机：关键词、四个分类页签、结果、热榜。
 *
 * 抽出来的原因和 [CommentController] 一样 —— 这些状态原本散在 `NcmApp` 里，
 * 切页签要顺手触发搜索、结果又要按类型分四份，读起来很费劲。
 */
@Stable
class SearchController(
    private val repo: NcmRepository,
    private val scope: CoroutineScope,
) {
    var keyword by mutableStateOf("")
    var tab by mutableStateOf(0)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    var songs by mutableStateOf<List<Song>>(emptyList())
    var playlists by mutableStateOf<List<Playlist>>(emptyList())
    var artists by mutableStateOf<List<Artist>>(emptyList())
    var albums by mutableStateOf<List<Album>>(emptyList())

    /** 搜索热榜（进入搜索页时的一次性数据） */
    var hotKeywords by mutableStateOf<List<String>>(emptyList())
    var hotLoading by mutableStateOf(false)

    /** 已经搜过一轮才显示结果区，否则界面停留在热榜 */
    var searched by mutableStateOf(false)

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

    /** 切换分类页签并立即重搜 */
    fun selectTab(index: Int) {
        if (index == tab) return
        tab = index
        search()
    }

    /** 点热榜词：填词 + 回到单曲页签 + 搜索 */
    fun useHotWord(word: String) {
        keyword = word
        tab = 0
        search()
    }

    fun search() {
        val text = keyword.trim()
        if (text.isEmpty()) return
        loading = true
        error = null
        searched = true
        val type = SearchType.ofTab(tab)
        scope.launch {
            runCatching { repo.searchType(text, type, PAGE_SIZE) }
                .onSuccess { result ->
                    songs = result.songs
                    playlists = result.playlists
                    artists = result.artists
                    albums = result.albums
                    // 分类接口偶尔对单曲返回空，退回旧搜索接口再试一次
                    if (type == SearchType.SONG && songs.isEmpty()) {
                        songs = runCatching { repo.search(text) }.getOrDefault(emptyList())
                    }
                }
                .onFailure { failure ->
                    if (type == SearchType.SONG) {
                        val fallback = runCatching { repo.search(text) }.getOrDefault(emptyList())
                        if (fallback.isNotEmpty()) {
                            songs = fallback
                        } else {
                            error = failure.message ?: "搜索失败"
                        }
                    } else {
                        error = failure.message ?: "搜索失败"
                    }
                }
            loading = false
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
