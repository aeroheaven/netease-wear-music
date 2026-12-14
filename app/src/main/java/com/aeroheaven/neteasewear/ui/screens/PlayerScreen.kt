package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.formatDuration
import com.aeroheaven.neteasewear.ui.LocalEdgeInset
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
 * 手表可用区域 227×227dp，**不用** [com.aeroheaven.neteasewear.ui.components.WatchScreen]
 * 的 38dp 标题栏（否则只剩 189dp），返回键改成左上角浮层。
 *
 * 纵向预算：封面 64 + 标题 19 + 歌手 14 + 进度 26 + 时间 12 + 控制 42 + 次级 26 ≈ 203dp。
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

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (song == null) {
            EmptyBox(text = "还没有播放中的歌曲")
        } else {
            var dragging by remember { mutableStateOf(false) }
            var dragValue by remember { mutableStateOf(0f) }
            val duration = state.durationMs.coerceAtLeast(1L)
            val progress = if (dragging) dragValue else (state.positionMs.toFloat() / duration)
            val position = if (dragging) (dragValue * duration).toLong() else state.positionMs

            val edge = LocalEdgeInset.current
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = edge + 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(6.dp))
                RemoteImage(
                    url = song.cover,
                    modifier = Modifier.size(64.dp),
                    circle = true,
                    requestPx = 320,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = song.name,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = song.artist,
                    fontSize = 10.sp,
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
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(text = formatDuration(position), fontSize = 9.sp, color = Muted)
                    Text(text = formatDuration(state.durationMs), fontSize = 9.sp, color = Muted)
                }

                Spacer(Modifier.weight(1f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = onPrevious, minWidth = 40.dp, minHeight = 40.dp) {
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
                    IconButton(onClick = onNext, minWidth = 40.dp, minHeight = 40.dp) {
                        Icon(
                            imageVector = MiuixIcons.ChevronForward,
                            contentDescription = "下一首",
                            tint = Accent,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(text = "歌词", onClick = onLyrics, minHeight = 26.dp, minWidth = 44.dp)
                    TextButton(text = "评论", onClick = onComments, minHeight = 26.dp, minWidth = 44.dp)
                    TextButton(text = "喜欢", onClick = onLike, minHeight = 26.dp, minWidth = 44.dp)
                }
            }
        }

        // 浮层返回键：圆屏左上角，不占纵向空间
        IconButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart),
            minWidth = 34.dp,
            minHeight = 34.dp,
        ) {
            Icon(
                imageVector = MiuixIcons.ChevronBackward,
                contentDescription = "返回",
                tint = Accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
