package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.SongRow
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Search

@Composable
fun SearchScreen(
    keyword: String,
    onKeywordChange: (String) -> Unit,
    loading: Boolean,
    results: List<Song>,
    error: String?,
    currentSongId: Long?,
    onBack: (() -> Unit)? = null,
    onSearch: () -> Unit,
    onPlay: (Song) -> Unit,
) {
    WatchScreen(title = "搜索", onBack = onBack) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = keyword,
                onValueChange = onKeywordChange,
                label = "歌曲名 / 歌手",
                singleLine = true,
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

        when {
            loading -> LoadingBox()
            error != null -> EmptyBox(text = error)
            results.isEmpty() -> EmptyBox(text = "输入关键词后回车搜索")
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                itemsIndexed(results, key = { _, song -> song.id }) { index, song ->
                    SongRow(
                        index = index,
                        song = song,
                        playing = song.id == currentSongId,
                        onClick = { onPlay(song) },
                    )
                }
            }
        }
    }
}
