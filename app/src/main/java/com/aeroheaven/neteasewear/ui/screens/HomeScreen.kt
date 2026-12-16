package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import com.aeroheaven.neteasewear.ui.components.TrackScrollForImages
import com.aeroheaven.neteasewear.ui.components.tightListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Playlist
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.FeatureCard
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.PlaylistCard
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.SectionHeader
import com.aeroheaven.neteasewear.ui.components.SongRow
import com.aeroheaven.neteasewear.ui.components.TopTabs
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Album
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Promotions
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** 首页大卡的固定配色：不再依赖网络图片，靠颜色区分入口 */
private val FeatureDaily = Color(0xFF8E6CFF)
private val FeatureHeart = Color(0xFFFF5C7A)
private val RankHot = Color(0xFFFF8A3D)
private val RankRising = Color(0xFF33C08A)
private val RankNew = Color(0xFF43A4FF)

/** 榜单图标：热歌榜/飙升榜/新歌榜各给一个，认得出就行 */
private fun rankIcon(id: Long): ImageVector = when (id) {
    19723756L -> MiuixIcons.ExpandLess
    3779629L -> MiuixIcons.Album
    else -> MiuixIcons.Music
}

private fun rankTint(id: Long): Color = when (id) {
    19723756L -> RankRising
    3779629L -> RankNew
    else -> RankHot
}

data class RankEntry(val id: Long, val name: String, val subtitle: String)

private val TABS = listOf("推荐", "我的歌单", "榜单")

/**
 * 首页，按手机版的信息层级重排：
 *
 * ```
 * 推荐 | 歌单 | 榜单          ← 频道 tab
 * [每日推荐][热歌榜][飙升榜]   ← 横滑大卡
 * 推荐歌单 ›  [歌单][歌单][歌单]
 * 近期云村热播
 *   歌曲行…
 * ```
 *
 * 手表尺寸不够时，用户可以在「我的 → 界面比例」里整体缩小。
 */
@Composable
fun HomeScreen(
    nickname: String,
    loading: Boolean,
    error: String?,
    dailySongs: List<Song>,
    hotSongs: List<Song>,
    playlists: List<Playlist>,
    myPlaylists: List<Playlist>,
    mineLoading: Boolean,
    mineError: String?,
    ranks: List<RankEntry>,
    nowPlaying: PlayerHolder.State,
    onOpenDaily: () -> Unit,
    onOpenRank: (RankEntry) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    onMorePlaylists: () -> Unit,
    onReloadMine: () -> Unit,
    /** 页签状态由外部持有，避免进子页返回后被重置 */
    tab: Int,
    onTabChange: (Int) -> Unit,
    onPlaySong: (Song) -> Unit,
    /** 长按歌曲弹出操作面板（喜欢 / 心动 / 歌手 / 专辑） */
    onLongPressSong: (Song) -> Unit = {},
    /** 首页的「心动模式」卡片：以当前播放（或推荐第一首）为种子 */
    onHeartMode: () -> Unit = {},
    onRetry: () -> Unit,
) {
    // 滚动期间暂停图片加载、停下再补图：见 Widgets.TrackScrollForImages
    // tightListState 把视口外的预渲染窗口从「一整屏」收到约一行：
    // 手表上一屏 6~8 行，默认窗口等于白备十几行节点 + 十几份图片请求
    val imgScrollState = tightListState()
    val featureRowState = tightListState(ahead = 110.dp, behind = 70.dp)
    val playlistRowState = tightListState(ahead = 110.dp, behind = 70.dp)
    TrackScrollForImages(imgScrollState, featureRowState, playlistRowState)
    WatchScreen {
        TopTabs(tabs = TABS, selected = tab, onSelect = onTabChange)

        when {
            loading && dailySongs.isEmpty() && hotSongs.isEmpty() -> LoadingBox()

            error != null && dailySongs.isEmpty() && hotSongs.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = error, fontSize = 11.sp, color = Muted)
                Text(
                    text = "点击重试",
                    fontSize = 11.sp,
                    color = Accent,
                    modifier = Modifier.clickable(onClick = onRetry).padding(top = 6.dp),
                )
            }

            tab == 0 -> LazyColumn(
                state = imgScrollState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 4.dp),
            ) {
                item {
                    LazyRow(
                        state = featureRowState,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                    ) {
                        item {
                            FeatureCard(
                                title = "每日推荐",
                                subtitle = "今日限定好歌推荐",
                                icon = MiuixIcons.Promotions,
                                tint = FeatureDaily,
                                onClick = onOpenDaily,
                            )
                        }
                        item(key = "heart") {
                            FeatureCard(
                                title = "心动模式",
                                // 以前这里放的是「当前歌曲封面」，改成歌名文字：既保住信息又不取图
                                subtitle = nowPlaying.current?.let { "正在听 ${it.name}" }
                                    ?: "边听边换，不用挑歌",
                                icon = MiuixIcons.FavoritesFill,
                                tint = FeatureHeart,
                                onClick = onHeartMode,
                            )
                        }
                        ranks.forEach { rank ->
                            item(key = rank.id) {
                                FeatureCard(
                                    title = rank.name,
                                    subtitle = rank.subtitle,
                                    icon = rankIcon(rank.id),
                                    tint = rankTint(rank.id),
                                    onClick = { onOpenRank(rank) },
                                )
                            }
                        }
                    }
                }

                item { SectionHeader(title = "推荐歌单", action = "更多", onAction = onMorePlaylists) }

                item {
                    LazyRow(
                        state = playlistRowState,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                    ) {
                        items(playlists.take(10), key = { it.id }, contentType = { "pl" }) { playlist ->
                            PlaylistCard(playlist) { onOpenPlaylist(playlist) }
                        }
                    }
                }

                item { SectionHeader(title = "近期云村热播") }

                itemsIndexed(hotSongs.take(8), key = { index, song -> "${song.id}-$index" }) { index, song ->
                    SongRow(
                        index = index,
                        song = song,
                        playing = song.id == nowPlaying.current?.id,
                        onClick = { onPlaySong(song) },
                        onLongClick = { onLongPressSong(song) },
                        onMoreClick = { onLongPressSong(song)},
                    )
                }
            }

            tab == 1 -> if (myPlaylists.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (mineLoading) "加载中…" else (mineError ?: "还没有收藏的歌单"),
                        fontSize = 11.sp,
                        color = Muted,
                    )
                    if (!mineLoading) {
                        Text(
                            text = "点击重新加载",
                            fontSize = 11.sp,
                            color = Accent,
                            modifier = Modifier.clickable { onReloadMine() }.padding(top = 6.dp),
                        )
                    }
                }
            } else LazyColumn(
                state = imgScrollState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(myPlaylists, key = { it.id }, contentType = { "pl" }) { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlaylist(playlist) }
                            .padding(horizontal = 2.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RemoteImage(
                            url = playlist.cover,
                        decorative = true,
                            modifier = Modifier.size(34.dp),
                            corner = 8.dp,
                            requestPx = 100,
                        )
                        Column(modifier = Modifier.weight(1f).padding(start = 7.dp)) {
                            Text(
                                text = playlist.name,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(text = playlist.sizeLabel, fontSize = 10.sp, color = Muted)
                        }
                    }
                }
            }

            else -> LazyColumn(
                state = imgScrollState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(ranks, key = { it.id }, contentType = { "rank" }) { rank ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenRank(rank) }
                            .padding(horizontal = 2.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = rank.name, fontSize = 13.sp)
                            Text(text = rank.subtitle, fontSize = 10.sp, color = Muted)
                        }
                        Text(text = "›", fontSize = 16.sp, color = Muted)
                    }
                }
            }
        }
    }
}
