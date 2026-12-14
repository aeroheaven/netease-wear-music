package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Comment
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import top.yukonga.miuix.kmp.basic.Text

/**
 * 评论区。
 *
 * 手表上一条评论最多 3 行，热门评论带一个「热」角标，
 * 顶部展示歌曲名和评论总数。
 */
@Composable
fun CommentsScreen(
    title: String,
    total: Int,
    comments: List<Comment>,
    loading: Boolean,
    error: String?,
    onBack: () -> Unit,
) {
    WatchScreen(title = if (total > 0) "评论 $total" else "评论", onBack = onBack) {
        when {
            loading -> LoadingBox(text = "加载评论…")
            error != null -> EmptyBox(text = error)
            comments.isEmpty() -> EmptyBox(text = "还没有评论")
            else -> LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(comments, key = { "${it.id}-${it.hot}" }) { comment ->
                    CommentRow(comment)
                }
            }
        }
    }
}

@Composable
private fun CommentRow(comment: Comment) {
    Row(modifier = Modifier.fillMaxWidth()) {
        RemoteImage(
            url = comment.avatar.takeIf { it.isNotBlank() },
            modifier = Modifier.size(20.dp),
            circle = true,
        )
        Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.nickname,
                    fontSize = 10.sp,
                    color = Muted,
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
                        text = "· ${comment.likedCount}",
                        fontSize = 10.sp,
                        color = Muted,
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
                fontSize = 12.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}
