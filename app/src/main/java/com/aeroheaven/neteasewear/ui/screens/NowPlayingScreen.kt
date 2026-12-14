package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
) {
    val pager = rememberPagerState(pageCount = { PAGER_TABS.size })
    val scope = rememberCoroutineScope()
    val edge = LocalEdgeInset.current

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            when (page) {
                0 -> PlayerPage(
                    state = state,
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
                )
                1 -> LyricsPage(
                    lyric = lyric,
                    lyricTrans = lyricTrans,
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
                    fontSize = 9.sp,
                    color = if (selected) Accent else Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .background(
                            if (selected) Color(0xFF1C1C21) else Color.Transparent,
                            RoundedCornerShape(8.dp),
                        )
                        .clickable { scope.launch { pager.animateScrollToPage(index) } }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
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

/* ------------------------------------------------------------------ 第 1 页：播放 */

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlayerPage(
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
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "模式 ${state.playMode.label}",
                fontSize = 9.sp,
                color = Accent,
                modifier = Modifier
                    .clickable(onClick = onCyclePlayMode)
                    .background(Color(0xFF1C1C21), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
            Spacer(Modifier.width(5.dp))
            Row(
                modifier = Modifier
                    .clickable(onClick = onLikeSong)
                    .background(Color(0xFF1C1C21), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (liked) MiuixIcons.FavoritesFill else MiuixIcons.Favorites,
                    contentDescription = null,
                    tint = if (liked) Color(0xFFFF6B7A) else Accent,
                    modifier = Modifier.size(11.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(text = if (liked) "已喜欢" else "喜欢", fontSize = 9.sp, color = if (liked) Color(0xFFFF6B7A) else Accent)
            }
            Spacer(Modifier.width(5.dp))
            Text(
                text = "心动",
                fontSize = 9.sp,
                color = Accent,
                modifier = Modifier
                    .clickable(onClick = onHeartMode)
                    .background(Color(0xFF1C1C21), RoundedCornerShape(8.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
            if (state.queue.size > 1) {
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "队列 ${state.index + 1}/${state.queue.size}",
                    fontSize = 9.sp,
                    color = Accent,
                    modifier = Modifier
                        .clickable(onClick = onOpenQueue)
                        .background(Color(0xFF1C1C21), RoundedCornerShape(8.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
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

/* ------------------------------------------------------------------ 第 2 页：歌词 */

@Composable
private fun LyricsPage(
    lyric: String?,
    lyricTrans: String?,
    /** 接口是否返回了译文（没译文时给一句说明，而不是让人以为加载失败） */
    hasTranslation: Boolean,
    loading: Boolean,
    state: PlayerHolder.State,
    edge: Dp,
    onSeek: (Long) -> Unit,
) {
    if (loading) {
        EmptyBox(text = "歌词加载中…")
        return
    }
    val lines = remember(lyric) { parseLrc(lyric.orEmpty()) }
    // 翻译按时间戳对齐原文
    val translations = remember(lyricTrans) {
        parseLrc(lyricTrans.orEmpty()).associate { it.timeMs to it.text }
    }
    // 网易云的 tlyric 时间戳常和 lrc 差几十毫秒，精确匹配会整页没有译文，这里放宽到 1.2s
    fun translationFor(timeMs: Long): String? {
        translations[timeMs]?.let { return it }
        if (translations.isEmpty()) return null
        val nearest = translations.keys.minByOrNull { kotlin.math.abs(it - timeMs) } ?: return null
        return if (kotlin.math.abs(nearest - timeMs) <= 1_200L) translations[nearest] else null
    }
    if (lines.isEmpty()) {
        EmptyBox(text = "暂无歌词")
        return
    }

    val listState = rememberLazyListState()
    val currentIndex = remember(state.positionMs, lines) {
        lines.indexOfLast { it.timeMs <= state.positionMs }
    }
    LaunchedEffect(currentIndex) {
        if (currentIndex >= 0) {
            listState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0))
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        contentPadding = PaddingValues(horizontal = edge, vertical = 34.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val active = index == currentIndex
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 点歌词直接跳到该句
                    .clickable { onSeek(line.timeMs) }
                    .padding(vertical = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = line.text,
                    fontSize = if (active) 13.sp else 11.sp,
                    color = if (active) Accent else Muted,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                translationFor(line.timeMs)?.let { trans ->
                    Text(
                        text = trans,
                        fontSize = if (active) 10.sp else 9.sp,
                        color = if (active) Color(0xFFB7D3F5) else Color(0xFF6E6E78),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (!hasTranslation) {
            item {
                Text(
                    text = "这首歌没有官方译文",
                    fontSize = 9.sp,
                    color = Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ 第 3 页：评论 */

@Composable
private fun CommentsPage(
    comments: List<Comment>,
    loading: Boolean,
    error: String?,
    floor: List<Comment>,
    floorParent: Comment?,
    floorLoading: Boolean,
    myUid: Long,
    actions: CommentActions,
    edge: Dp,
    onReload: () -> Unit,
) {
    var selected by remember { mutableStateOf<Comment?>(null) }
    var replying by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        // 楼层视图优先
        if (floorParent != null) {
            Column(modifier = Modifier.fillMaxSize().padding(top = 16.dp, bottom = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = edge),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "回复（${floor.size}）",
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "返回",
                        fontSize = 11.sp,
                        color = Accent,
                        modifier = Modifier.clickable { actions.onCloseFloor() }.padding(4.dp),
                    )
                }
                when {
                    floorLoading -> EmptyBox(text = "加载回复…")
                    floor.isEmpty() -> EmptyBox(text = "还没有回复")
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = edge),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        itemsIndexed(floor, key = { index, c -> "f-$index-${c.id}" }) { _, item ->
                            CommentRow(item, small = true) { }
                        }
                    }
                }
            }
            return@Box
        }

        when {
            loading -> EmptyBox(text = "加载评论…")
            error != null -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(text = error, fontSize = 11.sp, color = Muted)
                Text(
                    text = "点击重试",
                    fontSize = 11.sp,
                    color = Accent,
                    modifier = Modifier.clickable { onReload() }.padding(top = 6.dp),
                )
            }
            comments.isEmpty() -> EmptyBox(text = "还没有评论，说两句？")
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(horizontal = edge, vertical = 34.dp),
            ) {
                itemsIndexed(comments, key = { index, c -> "c-$index-${c.id}" }) { _, comment ->
                    CommentRow(comment) { selected = comment }
                }
                if (actions.canLoadMore) {
                    item(key = "load-more") {
                        Text(
                            text = if (loading) "加载中…" else "加载更多评论",
                            fontSize = 11.sp,
                            color = Accent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !loading, onClick = actions.onLoadMore)
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }

        // 底部操作面板
        val target = selected
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
        ) {
            if (target == null) {
                Text(
                    text = "＋ 写评论",
                    fontSize = 11.sp,
                    color = Accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            selected = NEW_COMMENT
                            replying = false
                            draft = ""
                        }
                        .padding(vertical = 4.dp),
                )
            } else if (replying) {
                Card(cornerRadius = 12.dp, insideMargin = PaddingValues(6.dp)) {
                    Text(
                        text = "回复 @${target.nickname}",
                        fontSize = 10.sp,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = "写回复…",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        ActionText("取消") {
                            replying = false
                            draft = ""
                        }
                        ActionText("发送") {
                            if (draft.isNotBlank()) actions.onReply(target, draft.trim())
                            replying = false
                            draft = ""
                            selected = null
                        }
                    }
                }
            } else if (target.id == 0L) {
                Card(cornerRadius = 12.dp, insideMargin = PaddingValues(6.dp)) {
                    Text(text = "写新评论", fontSize = 10.sp, color = Muted)
                    TextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = "说点什么…",
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        ActionText("取消") {
                            selected = null
                            draft = ""
                        }
                        ActionText("发送") {
                            if (draft.isNotBlank()) actions.onSend(draft.trim())
                            selected = null
                            draft = ""
                        }
                    }
                }
            } else {
                Card(cornerRadius = 12.dp, insideMargin = PaddingValues(6.dp)) {
                    Text(
                        text = target.nickname.ifBlank { "评论" },
                        fontSize = 10.sp,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        ActionText(
                            when {
                                target.liked -> "取消赞"
                                target.likedCount > 0 -> "赞 ${target.likedCount}"
                                else -> "赞"
                            },
                        ) {
                            // 已赞则取消，未赞则点赞——同一个按钮来回切
                            actions.onLike(target, !target.liked)
                            selected = null
                        }
                        ActionText("回复") { replying = true }
                        ActionText("看回复") {
                            actions.onLoadFloor(target)
                            selected = null
                        }
                        if (myUid != 0L && target.userId == myUid) {
                            ActionText("删除") {
                                actions.onDelete(target)
                                selected = null
                            }
                        }
                        ActionText("关闭") { selected = null }
                    }
                }
            }
        }
    }
}

/** 用 id=0 表示「新评论」这条虚拟评论 */
private val NEW_COMMENT = Comment(0L, "", "", "", 0, 0L)

@Composable
private fun ActionText(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = Accent,
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 5.dp),
    )
}

@Composable
private fun CommentRow(comment: Comment, small: Boolean = false, onClick: (Comment) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(comment) }
            .padding(vertical = 1.dp),
    ) {
        RemoteImage(
            url = comment.avatar.takeIf { it.isNotBlank() },
            modifier = Modifier.size(if (small) 16.dp else 22.dp),
            circle = true,
            requestPx = 120,
        )
        Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.nickname,
                    fontSize = 10.sp,
                    // 用户名用淡蓝，和正文的白字区分开
                    color = AccentSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (comment.hot) {
                    Text(
                        text = "热",
                        fontSize = 7.sp,
                        color = Color.White,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .background(Accent, RoundedCornerShape(3.dp))
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                    )
                }
                if (comment.likedCount > 0) {
                    Text(
                        text = if (comment.liked) {
                            "· 已赞 ${compactCount(comment.likedCount)}"
                        } else {
                            "· ${compactCount(comment.likedCount)}"
                        },
                        fontSize = 10.sp,
                        color = if (comment.liked) Accent else Muted,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
            if (comment.replyTo != null) {
                Text(
                    text = "回复 @${comment.replyTo}",
                    fontSize = 10.sp,
                    color = Accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = comment.content,
                fontSize = if (small) 11.sp else 12.sp,
                color = Color.White,
                maxLines = if (small) 3 else 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
            val time = relativeTime(comment.time)
            if (time.isNotBlank()) {
                Text(
                    text = time,
                    fontSize = 8.sp,
                    color = Muted,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
    }
}
