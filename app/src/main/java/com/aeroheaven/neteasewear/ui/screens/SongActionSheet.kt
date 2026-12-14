package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.LocalEdgeInset
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import androidx.compose.foundation.layout.Row
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text

/**
 * 歌曲操作面板：长按歌曲（或长按播放页封面）弹出。
 *
 * 这里集中挂上原本「只有接口没有入口」的功能：喜欢、心动模式、播放队列、歌手、专辑。
 * id 为 0（云盘老数据等）时对应按钮直接隐藏，避免点了没反应。
 */
private fun Modifier.actionRow() = this
    .fillMaxWidth()
    .background(Color(0xFF1C1C21), RoundedCornerShape(9.dp))
    .padding(horizontal = 10.dp, vertical = 7.dp)

@Composable
fun SongActionSheet(
    song: Song,
    /** 当前队列长度；0 表示没有队列可看 */
    queueSize: Int,
    liked: Boolean,
    onLike: () -> Unit,
    onHeartMode: () -> Unit,
    onOpenQueue: (() -> Unit)?,
    onOpenArtist: (() -> Unit)?,
    onOpenAlbum: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val edge = LocalEdgeInset.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9000000))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                // 底部按边缘留白抬高，方屏表的 R 角不会切掉「关闭」这一行
                .padding(horizontal = edge)
                .padding(bottom = edge),
            cornerRadius = 14.dp,
            insideMargin = PaddingValues(horizontal = 10.dp, vertical = 9.dp),
            // 吞掉面板内的点击，不让它穿透到背景的「关闭」
            onClick = {},
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RemoteImage(
                        url = song.cover.takeIf { it.isNotBlank() },
                        modifier = Modifier.size(34.dp),
                        corner = 8.dp,
                        requestPx = 160,
                        placeholder = 14.dp,
                    )
                    Column(modifier = Modifier.weight(1f).padding(start = 7.dp)) {
                        Text(
                            text = song.name,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${song.artist} · ${song.album}",
                            fontSize = 10.sp,
                            color = Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (liked) "取消喜欢" else "喜欢",
                        fontSize = 13.sp,
                        color = if (liked) Color(0xFFFF6B7A) else Accent,
                        modifier = Modifier.actionRow().clickable(onClick = onLike),
                    )
                    Text(
                        text = "心动模式",
                        fontSize = 13.sp,
                        color = Accent,
                        modifier = Modifier.actionRow().clickable(onClick = onHeartMode),
                    )
                    if (onOpenQueue != null && queueSize > 0) {
                        Text(
                            text = "播放队列（$queueSize）",
                            fontSize = 13.sp,
                            color = Accent,
                            modifier = Modifier.actionRow().clickable(onClick = onOpenQueue),
                        )
                    }
                    if (onOpenArtist != null) {
                        Text(
                            text = "歌手：${song.artist}",
                            fontSize = 12.sp,
                            color = Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.actionRow().clickable(onClick = onOpenArtist),
                        )
                    }
                    if (onOpenAlbum != null) {
                        Text(
                            text = "专辑：${song.album}",
                            fontSize = 12.sp,
                            color = Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.actionRow().clickable(onClick = onOpenAlbum),
                        )
                    }
                }
                Text(
                    text = "长按歌曲可调出此面板",
                    fontSize = 9.sp,
                    color = Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 5.dp),
                )
            }
        }
    }
}
