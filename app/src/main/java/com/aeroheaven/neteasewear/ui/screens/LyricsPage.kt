package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Comment
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.AccentSoft
import com.aeroheaven.neteasewear.ui.LocalEdgeInset
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.compactCount
import com.aeroheaven.neteasewear.ui.components.formatDuration
import com.aeroheaven.neteasewear.ui.components.relativeTime
import com.aeroheaven.neteasewear.ui.mini.Card
import com.aeroheaven.neteasewear.ui.mini.Icon
import com.aeroheaven.neteasewear.ui.mini.IconButton
import top.yukonga.miuix.kmp.basic.Slider
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play

// 播放页第 2 屏：歌词（点击跳进度、译文就近对齐）
//
// 入口函数是 internal（NowPlayingScreen 在别的文件里调用它），页内私有组件保持 private

/* ------------------------------------------------------------------ 第 2 页：歌词 */

@Composable
internal fun LyricsPage(
    lyric: String?,
    lyricTrans: String?,
    /** 接口是否返回了译文（没译文时给一句说明，而不是让人以为加载失败） */
    hasTranslation: Boolean,
    loading: Boolean,
    state: PlayerHolder.State,
    edge: Dp,
    onSeek: (Long) -> Unit,
) {
    if (loading) {
        EmptyBox(text = "歌词加载中…")
        return
    }
    val lines = remember(lyric) { parseLrc(lyric.orEmpty()) }
    // 翻译按时间戳对齐原文
    val translations = remember(lyricTrans) {
        parseLrc(lyricTrans.orEmpty()).associate { it.timeMs to it.text }
    }
    // 网易云的 tlyric 时间戳常和 lrc 差几十毫秒，精确匹配会整页没有译文，这里放宽到 1.2s
    fun translationFor(timeMs: Long): String? {
        translations[timeMs]?.let { return it }
        if (translations.isEmpty()) return null
        val nearest = translations.keys.minByOrNull { kotlin.math.abs(it - timeMs) } ?: return null
        return if (kotlin.math.abs(nearest - timeMs) <= 1_200L) translations[nearest] else null
    }
    if (lines.isEmpty()) {
        EmptyBox(text = "暂无歌词")
        return
    }

    val listState = rememberLazyListState()
    // 歌词只需要知道「现在第几句」，不需要 200ms 的进度精度。
    // 所以量化到 500ms 再写状态（整页重组从每秒 5 次降到 2 次），
    // 并且手指正在翻歌词时干脆不刷新——否则刷新会和手势抢帧，还把列表拽回当前句。
    var positionMs by remember { mutableLongStateOf(PlayerHolder.state.value.positionMs) }
    LaunchedEffect(listState) {
        PlayerHolder.positionMs.collectLatest { p ->
            if (listState.isScrollInProgress) return@collectLatest
            val quantized = p / 500L * 500L
            if (quantized != positionMs) positionMs = quantized
        }
    }
    val currentIndex = remember(positionMs, lines) {
        lines.indexOfLast { it.timeMs <= positionMs }
    }
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0 && !listState.isScrollInProgress) {
            listState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0))
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        contentPadding = PaddingValues(horizontal = edge, vertical = 34.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val active = index == currentIndex
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 点歌词直接跳到该句
                    .clickable { onSeek(line.timeMs) }
                    .padding(vertical = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = line.text,
                    fontSize = if (active) 13.sp else 11.sp,
                    color = if (active) Accent else Muted,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                translationFor(line.timeMs)?.let { trans ->
                    Text(
                        text = trans,
                        fontSize = if (active) 10.sp else 9.sp,
                        color = if (active) Color(0xFFB7D3F5) else Color(0xFF6E6E78),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (!hasTranslation) {
            item {
                Text(
                    text = "这首歌没有官方译文",
                    fontSize = 9.sp,
                    color = Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
    }
}
