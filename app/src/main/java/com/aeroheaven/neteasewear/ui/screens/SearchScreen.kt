package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import com.aeroheaven.neteasewear.ui.components.TrackScrollForImages
import com.aeroheaven.neteasewear.ui.components.tightListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Album
import com.aeroheaven.neteasewear.data.Artist
import com.aeroheaven.neteasewear.data.Playlist
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.SongRow
import com.aeroheaven.neteasewear.ui.components.TopTabs
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.mini.Icon
import com.aeroheaven.neteasewear.ui.mini.IconButton
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Search

/** 搜索类型：与网易云 cloudsearch 的 type 对应 */
object SearchType {
    const val SONG = 1
    const val PLAYLIST = 1000
    const val ARTIST = 100
    const val ALBUM = 10

    val tabs = listOf("单曲", "歌单", "歌手", "专辑")
    fun ofTab(index: Int): Int = when (index) {
        1 -> PLAYLIST
        2 -> ARTIST
        3 -> ALBUM
        else -> SONG
    }
}

@Composable
fun SearchScreen(
    keyword: String,
    onKeywordChange: (String) -> Unit,
    loading: Boolean,
    songs: List<Song>,
    playlists: List<Playlist>,
    artists: List<Artist>,
    albums: List<Album>,
    error: String?,
    currentSongId: Long?,
    /** 0 单曲 / 1 歌单 / 2 歌手 / 3 专辑 */
    tab: Int = 0,
    onTabChange: (Int) -> Unit = {},
    /** 搜索热榜关键词 */
    hot: List<String> = emptyList(),
    hotLoading: Boolean = false,
    onHotClick: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
    onSearch: () -> Unit,
    onPlay: (Song) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit = {},
    onOpenArtist: (Artist) -> Unit = {},
    onOpenAlbum: (Album) -> Unit = {},
    /** 长按歌曲弹出操作面板 */
    onLongPressSong: (Song) -> Unit = {},
) {
    // 滚动期间暂停图片加载、停下再补图：见 Widgets.TrackScrollForImages
    val imgScrollState = tightListState()
    TrackScrollForImages(imgScrollState)
    val empty = songs.isEmpty() && playlists.isEmpty() && artists.isEmpty() && albums.isEmpty()

    // 顶部不再重复显示「搜索」两个字：页签本身就在搜索页，表盘纵向空间太金贵
    WatchScreen(onBack = onBack) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = keyword,
                onValueChange = onKeywordChange,
                label = "歌曲名 / 歌手 / 专辑",
                singleLine = true,
                // label 直接当占位符用，否则它会显示在输入行上方，输入框看起来就是两行高
                useLabelAsPlaceholder = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onSearch,
                enabled = keyword.isNotBlank(),
                minWidth = 36.dp,
                minHeight = 36.dp,
            ) {
                Icon(
                    imageVector = MiuixIcons.Search,
                    contentDescription = "搜索",
                    tint = Accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // 有结果时才显示分类页签，空态让位给热搜
        if (!empty || loading) {
            TopTabs(tabs = SearchType.tabs, selected = tab, onSelect = onTabChange)
        }

        when {
            loading -> LoadingBox()
            error != null -> EmptyBox(text = error)

            empty && (hot.isNotEmpty() || hotLoading) -> LazyColumn(
                state = imgScrollState,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                item {
                    Text(
                        text = if (hotLoading) "热搜加载中…" else "搜索热榜",
                        fontSize = 12.sp,
                        color = Muted,
                        modifier = Modifier.padding(start = 2.dp, top = 2.dp, bottom = 4.dp),
                    )
                }
                itemsIndexed(hot, key = { index, _ -> "h-$index" }, contentType = { _, _ -> "hot" }) { index, word ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onHotClick(word) }
                            .padding(horizontal = 4.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${index + 1}",
                            fontSize = 11.sp,
                            color = if (index < 3) Accent else Muted,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(text = word, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            empty -> EmptyBox(text = "输入关键词后回车搜索")

            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                when (tab) {
                    0 -> itemsIndexed(songs, key = { index, song -> "${song.id}-$index" }, contentType = { _, _ -> "song" }) { index, song ->
                        SongRow(
                            index = index,
                            song = song,
                            playing = song.id == currentSongId,
                            onClick = { onPlay(song) },
                            onLongClick = { onLongPressSong(song) },
                            onMoreClick = { onLongPressSong(song)},
                        )
                    }

                    1 -> items(playlists, key = { "pl-${it.id}" }, contentType = { "pl" }) { playlist ->
                        EntryRow(
                            title = playlist.name,
                            subtitle = playlist.byLine,
                        ) { onOpenPlaylist(playlist) }
                    }

                    2 -> items(artists, key = { "ar-${it.id}" }, contentType = { "ar" }) { artist ->
                        EntryRow(title = artist.name, subtitle = "歌手") { onOpenArtist(artist) }
                    }

                    else -> items(albums, key = { "al-${it.id}" }, contentType = { "al" }) { album ->
                        EntryRow(title = album.name, subtitle = album.artist) { onOpenAlbum(album) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = subtitle,
            fontSize = 10.sp,
            color = Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}
