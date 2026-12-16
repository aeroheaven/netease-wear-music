package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import com.aeroheaven.neteasewear.ui.components.TrackScrollForImages
import com.aeroheaven.neteasewear.ui.components.tightListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.SongRow
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.mini.Text

@Composable
fun SongListScreen(
    title: String,
    songs: List<Song>,
    loading: Boolean,
    currentSongId: Long?,
    error: String? = null,
    onBack: () -> Unit,
    onPlay: (Song) -> Unit,
    onLongPress: (Song) -> Unit = {},
    /** 「播放全部」：从第一首开始放整个列表 */
    onPlayAll: () -> Unit = {},
    /** 正在播放的那首在本列表里的位置，用来显示「继续播放」还是「播放全部」 */
    playingHere: Boolean = false,
    /** 「最近播放」页给的清空入口；其它列表传 null 就不显示 */
    onClearList: (() -> Unit)? = null,
) {
    // 滚动期间暂停图片加载、停下再补图：见 Widgets.TrackScrollForImages
    val imgScrollState = tightListState()
    TrackScrollForImages(imgScrollState)
    WatchScreen(title = title, onBack = onBack) {
        when {
            loading -> LoadingBox()
            error != null -> EmptyBox(text = error)
            songs.isEmpty() -> EmptyBox(text = "这里还没有歌")
            else -> Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (playingHere) "继续播放本列表" else "播放全部",
                        fontSize = 11.sp,
                        color = Accent,
                        modifier = Modifier
                            .clickable(onClick = onPlayAll)
                            .background(Color(0xFF1C1C21), RoundedCornerShape(8.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                    Text(
                        text = "共 ${songs.size} 首 · 长按或点 ⋯ 看更多",
                        fontSize = 9.sp,
                        color = Muted,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                    if (onClearList != null) {
                        Text(
                            text = "清空",
                            fontSize = 11.sp,
                            color = Color(0xFFFF6B6B),
                            maxLines = 1,
                            modifier = Modifier
                                .clickable(onClick = onClearList)
                                .background(Color(0xFF1C1C21), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }
                }
                LazyColumn(
                    state = imgScrollState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
                ) {
                    itemsIndexed(songs, key = { index, song -> "${song.id}-$index" }, contentType = { _, _ -> "song" }) { index, song ->
                        SongRow(
                            index = index,
                            song = song,
                            playing = song.id == currentSongId,
                            onClick = { onPlay(song) },
                            onLongClick = { onLongPress(song) },
                            onMoreClick = { onLongPress(song) },
                        )
                    }
                }
            }
        }
    }
}
