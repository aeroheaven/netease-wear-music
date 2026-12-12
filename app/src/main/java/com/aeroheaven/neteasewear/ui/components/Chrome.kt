package com.aeroheaven.neteasewear.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.Accent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Search

/** 底部主导航（仿手机版「首页 / 搜索 / 我的」） */
enum class MainTab(val label: String) {
    Home("首页"),
    Search("搜索"),
    Mine("我的"),
}

private val MainTab.icon: ImageVector
    get() = when (this) {
        MainTab.Home -> MiuixIcons.Music
        MainTab.Search -> MiuixIcons.Search
        MainTab.Mine -> MiuixIcons.Favorites
    }

@Composable
fun BottomBar(current: MainTab, onSelect: (MainTab) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(38.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MainTab.entries.forEach { tab ->
            val selected = tab == current
            Column(
                modifier = Modifier
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (selected) Accent else Muted,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = tab.label,
                    fontSize = 8.sp,
                    color = if (selected) Accent else Muted,
                )
            }
        }
    }
}

/**
 * 底部迷你播放条（仿手机版）。
 * 顶部一条 1.5dp 的进度线，点整条进播放页，右侧按钮直接暂停。
 */
@Composable
fun MiniPlayer(
    state: PlayerHolder.State,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
) {
    val song = state.current ?: return
    val progress = if (state.durationMs > 0) {
        (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(1.5.dp).background(Color(0xFF2A2A2E))) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(1.5.dp)
                    .background(Accent),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RemoteImage(url = song.cover, modifier = Modifier.size(24.dp), circle = true)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(
                    text = song.name,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist,
                    fontSize = 8.sp,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onToggle, minWidth = 28.dp, minHeight = 28.dp) {
                Icon(
                    imageVector = if (state.playing) MiuixIcons.Pause else MiuixIcons.Play,
                    contentDescription = "播放/暂停",
                    tint = Accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** 顶部频道 tab（仿手机版「心动 / 推荐 / 音乐 …」，选中项加粗 + 下划线） */
@Composable
fun TopTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, title ->
            val active = index == selected
            Column(
                modifier = Modifier.clickable { onSelect(index) }.padding(horizontal = 7.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    fontSize = if (active) 12.sp else 10.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) Color.Unspecified else Muted,
                )
                Spacer(Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .height(2.dp)
                        .width(if (active) 14.dp else 0.dp)
                        .background(Accent, RoundedCornerShape(1.dp)),
                )
            }
        }
    }
}

/** 分区标题，「推荐歌单 >」这一行 */
@Composable
fun SectionHeader(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (action != null) {
            Text(
                text = "$action ›",
                fontSize = 9.sp,
                color = Muted,
                modifier = Modifier.clickable { onAction?.invoke() },
            )
        }
    }
}

/** 顶部横滑大卡（每日推荐 / 热歌榜 / 飙升榜） */
@Composable
fun FeatureCard(
    title: String,
    subtitle: String,
    cover: String?,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.width(112.dp),
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(0.dp),
        onClick = onClick,
    ) {
        Box {
            RemoteImage(
                url = cover,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                corner = 0.dp,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(18.dp)
                    .background(Accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.Play,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(9.dp),
                )
            }
        }
        Column(Modifier.padding(horizontal = 6.dp, vertical = 5.dp)) {
            Text(text = title, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = subtitle,
                fontSize = 8.sp,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 横滑歌单卡 */
@Composable
fun PlaylistCard(playlist: com.aeroheaven.neteasewear.data.Playlist, onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(78.dp).clickable(onClick = onClick),
    ) {
        RemoteImage(
            url = playlist.cover,
            modifier = Modifier.size(78.dp),
            corner = 10.dp,
        )
        Text(
            text = playlist.name,
            fontSize = 9.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}
