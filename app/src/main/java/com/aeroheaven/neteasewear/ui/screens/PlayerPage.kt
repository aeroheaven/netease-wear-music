package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.aeroheaven.neteasewear.ui.components.MarqueeText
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

// 播放页第 1 屏：大封面 + 控制按钮 + 底部胶囊入口
//
// 入口函数是 internal（NowPlayingScreen 在别的文件里调用它），页内私有组件保持 private

/* ------------------------------------------------------------------ 第 1 页：播放 */

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerPage(
    state: PlayerHolder.State,
    edge: Dp,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onLikeSong: () -> Unit,
    liked: Boolean,
    onCyclePlayMode: () -> Unit,
    onOpenActions: () -> Unit,
    onHeartMode: () -> Unit,
    onOpenQueue: () -> Unit,
    /** 播放失败时重新取一次地址 */
    onRetry: () -> Unit,
) {
    // 进度只在这一页内部订阅：放在三段式容器那一层，会让 pager、页签、
    // 歌词页、评论页跟着每 200ms 重算一次
    val positionMs by PlayerHolder.positionMs.collectAsState()
    val song = state.current
    if (song == null) {
        EmptyBox(text = "还没有播放中的歌曲")
        return
    }
    val failed = state.error != null

    // 封面加载失败时的重试计数
    var coverRetry by remember { mutableStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    // ExoPlayer 刚 prepare 完时 durationMs 可能还是 0，用控制器的实测时长兜底
    val duration = (PlayerHolder.durationOfCurrent().takeIf { it > 0L } ?: state.durationMs)
        .coerceAtLeast(1L)
    val progress = if (dragging) dragValue else (positionMs.toFloat() / duration)
    val position = if (dragging) (dragValue * duration).toLong() else positionMs

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = edge + 2.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 上半区按 weight 分。以前这里是「封面固定 112dp + 一串固定间距」，
        // 自动缩放把 density 放大后总高直接超过屏幕，控制按钮和胶囊被顶到屏幕外
        // （真机截图里底部三个胶囊只剩半截）。现在改成弹性分区：空间不够就先缩封面。
        Column(
            modifier = Modifier.weight(1.25f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                // 封面边长取「本区高度 / 本区宽度 / 112dp」三者最小，小屏或大字体时自动缩
                val side = minOf(maxHeight, maxWidth, 112.dp)
                // 单击=喜欢/取消喜欢，长按=操作面板
                Box(
                    modifier = Modifier
                        .size(side)
                        .combinedClickable(onClick = onLikeSong, onLongClick = onOpenActions),
                ) {
                    RemoteImage(
                        url = song.cover,
                        modifier = Modifier.fillMaxSize(),
                        circle = true,
                        requestPx = 250,
                        placeholder = 34.dp,
                        // 封面取不到时显示红色重试标记，点它只重载图片，不会误触收藏
                        reloadTick = coverRetry,
                        retryOnError = true,
                        onRetryClick = { coverRetry++ },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            MarqueeText(
                text = song.name,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            MarqueeText(
                text = song.artist,
                fontSize = 11.sp,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Slider(
            value = progress.coerceIn(0f, 1f),
            onValueChange = {
                dragging = true
                dragValue = it
            },
            onValueChangeFinished = {
                onSeek((dragValue * duration).toLong())
                dragging = false
            },
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = formatDuration(position), fontSize = 9.sp, color = Muted)
            Text(text = formatDuration(state.durationMs), fontSize = 9.sp, color = Muted)
        }

        // 控制区自己再按剩余高度缩一次：118dp 是这套按钮的舒适高度，剩余不足时
        // 整体等比缩小（而不是像以前那样固定 66dp，把下面的胶囊挤出屏幕）
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val fit = minOf(1f, maxHeight / 118.dp)
            val mainSize = (66.dp * fit).coerceAtLeast(46.dp)
            val sideSize = (46.dp * fit).coerceAtLeast(34.dp)
            val likeSize = (44.dp * fit).coerceAtLeast(32.dp)
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                // 控制区：收藏做成和上一首同尺寸的圆钮，手表上一点就中；
                // 之前它只是底部 9sp 的小胶囊，戴手上很难点准
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((7.dp * fit).coerceAtLeast(3.dp)),
                ) {
                    RoundAction(
                        size = likeSize,
                        iconSize = (24.dp * fit).coerceAtLeast(17.dp),
                        background = if (liked) Color(0xFF3A1620) else Color(0xFF1C1C21),
                        tint = if (liked) Color(0xFFFF6B7A) else Accent,
                        icon = if (liked) MiuixIcons.FavoritesFill else MiuixIcons.Favorites,
                        description = if (liked) "取消喜欢" else "喜欢",
                        onClick = onLikeSong,
                    )
                    RoundAction(
                        size = sideSize,
                        iconSize = (28.dp * fit).coerceAtLeast(19.dp),
                        background = Color(0xFF1C1C21),
                        tint = Accent,
                        icon = MiuixIcons.ChevronBackward,
                        description = "上一首",
                        onClick = onPrevious,
                    )
                    Box(
                        modifier = Modifier
                            .size(mainSize)
                            .background(Accent, CircleShape)
                            .clickable(onClick = onToggle),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (state.playing) MiuixIcons.Pause else MiuixIcons.Play,
                            contentDescription = if (state.playing) "暂停" else "播放",
                            tint = Color.Black,
                            modifier = Modifier.size((34.dp * fit).coerceAtLeast(24.dp)),
                        )
                    }
                    RoundAction(
                        size = sideSize,
                        iconSize = (28.dp * fit).coerceAtLeast(19.dp),
                        background = Color(0xFF1C1C21),
                        tint = Accent,
                        icon = MiuixIcons.ChevronForward,
                        description = "下一首",
                        onClick = onNext,
                    )
                }

                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerChip("模式 ${state.playMode.label}", onClick = onCyclePlayMode)
                    Spacer(Modifier.width(6.dp))
                    PlayerChip("心动", onClick = onHeartMode)
                    if (state.queue.size > 1) {
                        Spacer(Modifier.width(6.dp))
                        PlayerChip("队列 ${state.index + 1}/${state.queue.size}", onClick = onOpenQueue)
                    }
                }
                Spacer(Modifier.height(3.dp))
                if (failed) {
                    // 播放失败时封面照常显示，这里把原因和一个够大的重试按钮摆清楚
                    Text(
                        text = state.error.orEmpty(),
                        fontSize = 10.sp,
                        color = Color(0xFFFF6B6B),
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        PlayerChip("重试这首歌", onClick = onRetry)
                        Spacer(Modifier.width(2.dp))
                        PlayerChip("换一首", onClick = onNext)
                    }
                } else {
                    Text(
                        text = "点红心收藏 · 长按封面更多 · 左右滑动",
                        fontSize = 9.sp,
                        color = Muted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenActions)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerChip(
    text: String,
    onClick: () -> Unit,
    tint: Color = Accent,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .background(Color(0xFF1C1C21), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(11.dp),
            )
            Spacer(Modifier.width(3.dp))
        }
        Text(text = text, fontSize = 10.sp, color = tint)
    }
}

/**
 * 圆形动作按钮。
 *
 * 手表上 44dp 以下很难点准，播放页的控制按钮统一走这个组件，
 * 触摸区由 size 决定，图标本身按 iconSize 画。
 */
@Composable
internal fun RoundAction(
    size: Dp,
    iconSize: Dp,
    background: Color,
    tint: Color,
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(size)
            .background(background, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}
