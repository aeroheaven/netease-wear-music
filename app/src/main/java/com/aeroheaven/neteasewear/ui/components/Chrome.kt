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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.LocalEdgeInset
import com.aeroheaven.neteasewear.ui.mini.Card
import com.aeroheaven.neteasewear.ui.mini.Icon
import com.aeroheaven.neteasewear.ui.mini.IconButton
import com.aeroheaven.neteasewear.ui.mini.Text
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
    val edge = LocalEdgeInset.current
    Row(
        modifier = Modifier.fillMaxWidth().height(42.dp).padding(horizontal = edge),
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
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = tab.label,
                    fontSize = 10.sp,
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
    // 进度订阅加一道闸：任何列表正在滑动时就不写状态。迷你条常驻在每个页面底部，
    // 一滑列表就是「每 200ms 一次重组」和手势抢同一批帧；冻结 0.3 秒没人看得出来。
    var positionMs by remember { mutableLongStateOf(PlayerHolder.positionMs.value) }
    LaunchedEffect(Unit) {
        PlayerHolder.positionMs.collectLatest { if (!isScrollingLists()) positionMs = it }
    }
    val progress = if (state.durationMs > 0) {
        (positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f)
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
        val edge = LocalEdgeInset.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(horizontal = edge * 0.5f, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 迷你条是「正在播放」的常驻控件，整屏只有这一张、且只在切歌时换，
            // 不随列表滚动重组，所以它不受「歌单显示封面」开关约束，也不属于列表加载。
            RemoteImage(url = song.cover, modifier = Modifier.size(28.dp), circle = true, requestPx = 100)
            Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                MarqueeText(text = song.name, fontSize = 11.sp)
                Text(
                    text = song.artist,
                    fontSize = 10.sp,
                    color = Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // 44dp 触摸区：手表表面板上手指点 32dp 很容易偏
            IconButton(onClick = onToggle, minWidth = 44.dp, minHeight = 44.dp) {
                Icon(
                    imageVector = if (state.playing) MiuixIcons.Pause else MiuixIcons.Play,
                    contentDescription = "播放/暂停",
                    tint = Accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** 顶部频道 tab（仿手机版「心动 / 推荐 / 音乐 …」，选中项加粗 + 下划线） */
@Composable
fun TopTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val edge = LocalEdgeInset.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = edge * 0.3f),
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
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        if (action != null) {
            Text(
                text = "$action ›",
                fontSize = 11.sp,
                color = Muted,
                modifier = Modifier.clickable { onAction?.invoke() },
            )
        }
    }
}

/**
 * 顶部横滑大卡（每日推荐 / 心动模式 / 榜单）。
 *
 * 这里刻意**不加载任何图片**：这几张卡的封面原本取自「本列表第一首歌」的 cover，
 * 属于歌曲图。歌曲封面只在播放页和操作弹窗里加载，列表位一律用图标 + 渐变换取
 * 同等的视觉分量——少一次 JNI 取图与解码，横向滑动就不掉帧了。
 */
@Composable
fun FeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.width(122.dp),
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(0.dp),
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp)
                .background(
                    // brush 按 tint 缓存：横向滑动时每帧重建渐变对象 + 重新生成 shader，
                    // 五张卡叠起来就是白扔的开销
                    remember(tint) {
                        Brush.linearGradient(
                            listOf(tint.copy(alpha = 0.46f), tint.copy(alpha = 0.10f)),
                        )
                    },
                ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.94f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .size(26.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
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
            Text(text = title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = subtitle,
                fontSize = 10.sp,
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
        modifier = Modifier.width(86.dp).clickable(onClick = onClick),
    ) {
        Box {
            RemoteImage(
                url = playlist.cover,
                modifier = Modifier.size(86.dp),
                requestPx = 170,
                corner = 10.dp,
                decorative = true,
            )
            // 曲目数 / 播放量角标，之前只有推荐位有数据时也显示得出来
            if (playlist.sizeLabel != "歌单") {
                Text(
                    text = playlist.sizeLabel,
                    fontSize = 8.sp,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(3.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
        }
        Text(
            text = playlist.name,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}
