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
import androidx.compose.runtime.collectAsState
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

/** 播放页三段的名字，顺序与 HorizontalPager 的页序一致 */
private val PAGER_TABS = listOf("播放", "歌词", "评论")

/** 评论区的交互回调，集中传递避免参数爆炸 */
class CommentActions(
    val onLike: (Comment, Boolean) -> Unit,
    val onSend: (String) -> Unit,
    val onReply: (Comment, String) -> Unit,
    val onLoadFloor: (Comment) -> Unit,
    val onCloseFloor: () -> Unit,
    /** 删除自己的评论 */
    val onDelete: (Comment) -> Unit = {},
    /** 下一页评论 */
    val onLoadMore: () -> Unit = {},
    /** 是否还有更多可翻 */
    val canLoadMore: Boolean = false,
    /** 正在翻下一页（只用于底部条目，不影响首屏） */
    val loadingMore: Boolean = false,
)

/**
 * 正在播放：一屏三段，**左右滑动**切换。
 *
 * | 页 | 内容 |
 * | --- | --- |
 * | 0 | 播放控制：大封面 + 大按钮 |
 * | 1 | 歌词：点击任意一行跳到该进度 |
 * | 2 | 评论：点赞 / 回复 / 查看回复 |
 *
 * 手表可用区只有 227dp，所以这里不用 WatchScreen 的标题栏，
 * 返回键做成左上角浮层；页码用顶部三个小圆点表示。
 */
@Composable
fun NowPlayingScreen(
    state: PlayerHolder.State,
    lyric: String?,
    lyricTrans: String?,
    lyricLoading: Boolean,
    comments: List<Comment>,
    commentsLoading: Boolean,
    commentsError: String?,
    floor: List<Comment>,
    floorParent: Comment?,
    floorLoading: Boolean,
    /** 当前登录 uid，用来判断哪些评论是自己的 */
    myUid: Long,
    actions: CommentActions,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onLikeSong: () -> Unit,
    /** 当前这首歌是否已在「我喜欢的音乐」里 */
    liked: Boolean,
    onCyclePlayMode: () -> Unit,
    onReloadComments: () -> Unit,
    /** 接口是否返回了译文 */
    lyricHasTranslation: Boolean,
    /** 长按封面 / 面板：打开歌曲操作面板 */
    onOpenActions: () -> Unit,
    /** 心动模式 */
    onHeartMode: () -> Unit,
    /** 查看播放队列 */
    onOpenQueue: () -> Unit,
    /** 播放失败时重试当前歌曲 */
    onRetry: () -> Unit,
) {
    val pager = rememberPagerState(pageCount = { PAGER_TABS.size })
    val scope = rememberCoroutineScope()
    // 进度单独订阅：只有播放页这一支随进度跳动重组，
    // NcmApp 顶层（首页那些长列表）不再每 200ms 重算一次
    val positionMs by PlayerHolder.positionMs.collectAsState()
    val edge = LocalEdgeInset.current

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            when (page) {
                0 -> PlayerPage(
                    state = state,
                    positionMs = positionMs,
                    edge = edge,
                    onToggle = onToggle,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeek = onSeek,
                    onLikeSong = onLikeSong,
                    liked = liked,
                    onCyclePlayMode = onCyclePlayMode,
                    onOpenActions = onOpenActions,
                    onHeartMode = onHeartMode,
                    onOpenQueue = onOpenQueue,
                    onRetry = onRetry,
                )
                1 -> LyricsPage(
                    lyric = lyric,
                    lyricTrans = lyricTrans,
                    positionMs = positionMs,
                    hasTranslation = lyricHasTranslation,
                    loading = lyricLoading,
                    state = state,
                    edge = edge,
                    onSeek = onSeek,
                )
                else -> CommentsPage(
                    comments = comments,
                    loading = commentsLoading,
                    error = commentsError,
                    floor = floor,
                    floorParent = floorParent,
                    floorLoading = floorLoading,
                    myUid = myUid,
                    actions = actions,
                    edge = edge,
                    onReload = onReloadComments,
                )
            }
        }

        // 页签：原本只是三个点，用户看不出「这里能左右滑」，改成可点击的文字分段
        Row(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PAGER_TABS.forEachIndexed { index, label ->
                val selected = pager.currentPage == index
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = if (selected) Accent else Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .background(
                            if (selected) Color(0xFF1C1C21) else Color.Transparent,
                            RoundedCornerShape(9.dp),
                        )
                        .clickable { scope.launch { pager.animateScrollToPage(index) } }
                        // 手表上原来的 8x3 太难点，横向留白加大到 12dp
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }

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
