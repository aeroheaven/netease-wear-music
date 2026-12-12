package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.NavRow
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Playlist
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Settings

@Composable
fun HomeScreen(
    nickname: String,
    nowPlaying: PlayerHolder.State,
    onOpenPlayer: () -> Unit,
    onTogglePlay: () -> Unit,
    onDailyRecommend: () -> Unit,
    onMyPlaylists: () -> Unit,
    onRecommendPlaylists: () -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
) {
    WatchScreen(title = if (nickname.isBlank()) "网易云音乐" else nickname) {
        LazyColumn(
            modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            nowPlaying.current?.let { song ->
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 12.dp,
                        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        onClick = onOpenPlayer,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RemoteImage(
                                url = song.cover,
                                modifier = Modifier.size(28.dp),
                                corner = 8.dp,
                            )
                            androidx.compose.foundation.layout.Column(
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                            ) {
                                Text(
                                    text = song.name,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = Accent,
                                )
                                Text(
                                    text = song.artist,
                                    fontSize = 9.sp,
                                    color = Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = onTogglePlay, minWidth = 32.dp, minHeight = 32.dp) {
                                Icon(
                                    imageVector = if (nowPlaying.playing) MiuixIcons.Pause else MiuixIcons.Play,
                                    contentDescription = "播放/暂停",
                                    tint = Accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                NavRow(
                    title = "每日推荐",
                    subtitle = "根据口味每天更新",
                    leading = { Icon(MiuixIcons.Favorites, null, tint = Accent, modifier = Modifier.size(16.dp)) },
                    onClick = onDailyRecommend,
                )
            }
            item {
                NavRow(
                    title = "我的歌单",
                    leading = { Icon(MiuixIcons.Music, null, tint = Accent, modifier = Modifier.size(16.dp)) },
                    onClick = onMyPlaylists,
                )
            }
            item {
                NavRow(
                    title = "推荐歌单",
                    leading = { Icon(MiuixIcons.Playlist, null, tint = Accent, modifier = Modifier.size(16.dp)) },
                    onClick = onRecommendPlaylists,
                )
            }
            item {
                NavRow(
                    title = "搜索",
                    leading = { Icon(MiuixIcons.Search, null, tint = Accent, modifier = Modifier.size(16.dp)) },
                    onClick = onSearch,
                )
            }
            item {
                NavRow(
                    title = "设置",
                    leading = { Icon(MiuixIcons.Settings, null, tint = Accent, modifier = Modifier.size(16.dp)) },
                    onClick = onSettings,
                )
            }
        }
    }
}
