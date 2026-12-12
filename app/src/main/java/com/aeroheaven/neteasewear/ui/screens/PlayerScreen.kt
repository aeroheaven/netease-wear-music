package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.components.formatDuration
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play

/**
 * 播放页。
 *
 * 手表可用区域只有约 227dp × 227dp，整页按「封面 78 / 文本 34 / 进度 30 /
 * 控制 46 / 次级操作 30」排布，纵向不足时靠 weight 压缩留白。
 */
@Composable
fun PlayerScreen(
    state: PlayerHolder.State,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onLyrics: () -> Unit,
    onComments: () -> Unit,
    onLike: () -> Unit,
) {
    val song = state.current
    WatchScreen(title = "正在播放", onBack = onBack) {
        if (song == null) {
            EmptyBox(text = "还没有播放中的歌曲")
            return@WatchScreen
        }

        var dragging by remember { mutableStateOf(false) }
        var dragValue by remember { mutableStateOf(0f) }
        val duration = state.durationMs.coerceAtLeast(1L)
        val progress = if (dragging) dragValue else (state.positionMs.toFloat() / duration)
        val position = if (dragging) (dragValue * duration).toLong() else state.positionMs

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(2.dp))
            RemoteImage(
                url = song.cover,
                modifier = Modifier.size(78.dp),
                circle = true,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = song.name,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = song.artist,
                fontSize = 9.sp,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(2.dp))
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
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = formatDuration(position), fontSize = 8.sp, color = Muted)
                Text(text = formatDuration(state.durationMs), fontSize = 8.sp, color = Muted)
            }

            Spacer(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(onClick = onPrevious, minWidth = 38.dp, minHeight = 38.dp) {
                    Icon(
                        imageVector = MiuixIcons.ChevronBackward,
                        contentDescription = "上一首",
                        tint = Accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(onClick = onToggle, minWidth = 46.dp, minHeight = 46.dp) {
                    Icon(
                        imageVector = if (state.playing) MiuixIcons.Pause else MiuixIcons.Play,
                        contentDescription = "播放/暂停",
                        tint = Accent,
                        modifier = Modifier.size(30.dp),
                    )
                }
                IconButton(onClick = onNext, minWidth = 38.dp, minHeight = 38.dp) {
                    Icon(
                        imageVector = MiuixIcons.ChevronForward,
                        contentDescription = "下一首",
                        tint = Accent,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(text = "歌词", onClick = onLyrics, minHeight = 28.dp, minWidth = 40.dp)
                TextButton(text = "评论", onClick = onComments, minHeight = 28.dp, minWidth = 40.dp)
                TextButton(text = "喜欢", onClick = onLike, minHeight = 28.dp, minWidth = 40.dp)
            }
        }
    }
}
