package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.SongRow
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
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
    /** 搜索热榜关键词 */
    hot: List<String> = emptyList(),
    hotLoading: Boolean = false,
    onHotClick: (String) -> Unit = {},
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
            results.isEmpty() && (hot.isNotEmpty() || hotLoading) -> LazyColumn(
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
                itemsIndexed(hot) { index, word ->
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
