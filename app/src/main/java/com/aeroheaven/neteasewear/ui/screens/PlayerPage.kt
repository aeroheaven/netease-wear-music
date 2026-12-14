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
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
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
) {
    val song = state.current
    if (song == null) {
        EmptyBox(text = "还没有播放中的歌曲")
        return
    }

    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    // ExoPlayer 刚 prepare 完时 durationMs 可能还是 0，用控制器的实测时长兜底
    val duration = (PlayerHolder.durationOfCurrent().takeIf { it > 0L } ?: state.durationMs)
        .coerceAtLeast(1L)
    val progress = if (dragging) dragValue else (state.positionMs.toFloat() / duration)
    val position = if (dragging) (dragValue * duration).toLong() else state.positionMs

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = edge + 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(10.dp))
        // 单击=喜欢/取消喜欢，长按=操作面板
        Box(
            modifier = Modifier
                .size(112.dp)
                .combinedClickable(onClick = onLikeSong, onLongClick = onOpenActions),
        ) {
            RemoteImage(
                url = song.cover,
                modifier = Modifier.fillMaxSize(),
                circle = true,
                requestPx = 520,
                placeholder = 34.dp,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = song.name,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = song.artist,
            fontSize = 11.sp,
            color = Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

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

        Spacer(Modifier.weight(1f))

        // 控制区：主按钮明显大于两侧
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(onClick = onPrevious, minWidth = 44.dp, minHeight = 44.dp) {
                Icon(
                    imageVector = MiuixIcons.ChevronBackward,
                    contentDescription = "上一首",
                    tint = Accent,
                    modifier = Modifier.size(30.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .background(Accent, CircleShape)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (state.playing) MiuixIcons.Pause else MiuixIcons.Play,
                    contentDescription = if (state.playing) "暂停" else "播放",
                    tint = Color.Black,
                    modifier = Modifier.size(32.dp),
                )
            }
            IconButton(onClick = onNext, minWidth = 44.dp, minHeight = 44.dp) {
                Icon(
                    imageVector = MiuixIcons.ChevronForward,
                    contentDescription = "下一首",
                    tint = Accent,
                    modifier = Modifier.size(30.dp),
                )
            }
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
            Spacer(Modifier.width(5.dp))
            PlayerChip(
                text = if (liked) "已喜欢" else "喜欢",
                tint = if (liked) Color(0xFFFF6B7A) else Accent,
                icon = if (liked) MiuixIcons.FavoritesFill else MiuixIcons.Favorites,
                onClick = onLikeSong,
            )
            Spacer(Modifier.width(5.dp))
            PlayerChip("心动", onClick = onHeartMode)
            if (state.queue.size > 1) {
                Spacer(Modifier.width(5.dp))
                PlayerChip("队列 ${state.index + 1}/${state.queue.size}", onClick = onOpenQueue)
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = state.error ?: "点封面喜欢 · 长按更多 · 左右滑动",
            fontSize = 9.sp,
            color = if (state.error != null) Color(0xFFFF6B6B) else Muted,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenActions)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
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
            .padding(horizontal = 7.dp, vertical = 3.dp),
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
        Text(text = text, fontSize = 9.sp, color = tint)
    }
}
