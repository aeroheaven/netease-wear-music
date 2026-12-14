package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.SongRow
import com.aeroheaven.neteasewear.ui.components.WatchScreen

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
) {
    WatchScreen(title = title, onBack = onBack) {
        when {
            loading -> LoadingBox()
            error != null -> EmptyBox(text = error)
            songs.isEmpty() -> EmptyBox(text = "这里还没有歌")
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                    SongRow(
                        index = index,
                        song = song,
                        playing = song.id == currentSongId,
                        onClick = { onPlay(song) },
                        onLongClick = { onLongPress(song) },
                        onMoreClick = { onLongPress(song)},
                    )
                }
            }
        }
    }
}
