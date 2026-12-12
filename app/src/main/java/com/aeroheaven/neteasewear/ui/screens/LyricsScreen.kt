package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import top.yukonga.miuix.kmp.basic.Text

data class LyricLine(val timeMs: Long, val text: String)

private val LRC_REGEX = Regex("""\[(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?]\s*(.*)""")

/** 解析 LRC，返回按时间排序的非空行 */
fun parseLrc(raw: String): List<LyricLine> {
    if (raw.isBlank()) return emptyList()
    val lines = ArrayList<LyricLine>()
    for (line in raw.lineSequence()) {
        val match = LRC_REGEX.find(line) ?: continue
        val minute = match.groupValues[1].toLongOrNull() ?: continue
        val second = match.groupValues[2].toLongOrNull() ?: continue
        val fractionRaw = match.groupValues[3]
        val fraction = when (fractionRaw.length) {
            0 -> 0L
            1 -> fractionRaw.toLongOrNull()?.times(100) ?: 0L
            2 -> fractionRaw.toLongOrNull()?.times(10) ?: 0L
            else -> fractionRaw.take(3).toLongOrNull() ?: 0L
        }
        val text = match.groupValues[4].trim()
        if (text.isNotEmpty()) {
            lines.add(LyricLine(minute * 60_000 + second * 1_000 + fraction, text))
        }
    }
    return lines.sortedBy { it.timeMs }
}

@Composable
fun LyricsScreen(
    title: String,
    lyric: String?,
    loading: Boolean,
    state: PlayerHolder.State,
    onBack: () -> Unit,
) {
    WatchScreen(title = title.ifBlank { "歌词" }, onBack = onBack) {
        when {
            loading -> LoadingBox()
            lyric.isNullOrBlank() -> EmptyBox(text = "暂无歌词")
            else -> {
                val lines = remember(lyric) { parseLrc(lyric) }
                if (lines.isEmpty()) {
                    EmptyBox(text = "暂无歌词")
                    return@WatchScreen
                }
                val listState = rememberLazyListState()
                val currentIndex = remember(state.positionMs, lines) {
                    lines.indexOfLast { it.timeMs <= state.positionMs }
                }
                LaunchedEffect(currentIndex) {
                    if (currentIndex >= 0) {
                        listState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0))
                    }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 40.dp),
                ) {
                    itemsIndexed(lines) { index, line ->
                        Text(
                            text = line.text,
                            fontSize = if (index == currentIndex) 11.sp else 9.sp,
                            color = if (index == currentIndex) Accent else Muted,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
