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
import com.aeroheaven.neteasewear.ui.components.TrackScrollForImages
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.aeroheaven.neteasewear.ui.mini.Card
import com.aeroheaven.neteasewear.ui.mini.Icon
import com.aeroheaven.neteasewear.ui.mini.IconButton
import top.yukonga.miuix.kmp.basic.Slider
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Pause
import top.yukonga.miuix.kmp.icon.extended.Play

// 播放页第 3 屏：评论（点赞 / 回复 / 楼层 / 删除 / 分页）
//
// 入口函数是 internal（NowPlayingScreen 在别的文件里调用它），页内私有组件保持 private

/* ------------------------------------------------------------------ 第 3 页：评论 */

@Composable
internal fun CommentsPage(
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
    // 评论头像在滚动期间不加载，停下来再补
    val imgScrollState = rememberLazyListState()
    TrackScrollForImages(imgScrollState)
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
            loading && comments.isEmpty() -> EmptyBox(text = "加载评论…")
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
                state = imgScrollState,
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
                            text = if (actions.loadingMore) "加载中…" else "加载更多评论",
                            fontSize = 11.sp,
                            color = Accent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !actions.loadingMore, onClick = actions.onLoadMore)
                                .padding(vertical = 8.dp),
                        )
                    }
                }
                if (!actions.canLoadMore && comments.isNotEmpty()) {
                    item(key = "no-more") {
                        Text(
                            text = "到这里就没有了",
                            fontSize = 9.sp,
                            color = Muted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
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
        fontSize = 12.sp,
        color = Accent,
        // 横向 10 / 纵向 9：原来 6x5 在表盘上几乎点不中
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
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
            requestPx = 90,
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

/**
 * 播放页底部的胶囊按钮。
 *
 * 模式 / 喜欢 / 心动 / 队列四个入口原本是四份 `clickable + background + padding` 拷贝，
 * 改一次样式要动四处，统一成一个组件。
 */
