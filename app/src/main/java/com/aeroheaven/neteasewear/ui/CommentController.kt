package com.aeroheaven.neteasewear.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aeroheaven.neteasewear.data.Comment
import com.aeroheaven.neteasewear.data.NcmRepository
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.screens.CommentActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 评论区的状态机。
 *
 * 之前这些状态（列表 / 加载态 / 楼层 / 分页游标）和五六个回调全部平铺在
 * [NcmApp] 里，局部函数之间互相引用，改一处要翻两百行；集中到这里后
 * `NcmApp` 只负责「渲染 + 传参」。
 *
 * 当前歌曲直接从 [PlayerHolder] 读，不从界面参数往下传，
 * 这样所有回调都不用再判空播放状态。
 */
@Stable
class CommentController(
    private val repo: NcmRepository,
    private val scope: CoroutineScope,
    private val toast: (String) -> Unit,
) {
    var list by mutableStateOf<List<Comment>>(emptyList())
    /** 首屏加载：列表为空时才用它占位 */
    var loading by mutableStateOf(false)
    /** 翻页加载：只影响底部的「加载更多」条目，绝不能让整页变成加载态 */
    var moreLoading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    /** 某条评论的回复楼层 */
    var floor by mutableStateOf<List<Comment>>(emptyList())
    var floorParent by mutableStateOf<Comment?>(null)
    var floorLoading by mutableStateOf(false)

    /** 还能不能继续往下翻（网易云评论接口一次最多给 limit 条） */
    var canLoadMore by mutableStateOf(false)

    private var songId = 0L
    private var loaded = 0

    private fun current(): Long {
        val id = PlayerHolder.state.value.current?.id ?: 0L
        return id
    }

    /** 换歌 / 进播放页时整体重置 */
    fun load(id: Long) {
        if (id == 0L) return
        songId = id
        loaded = 0
        list = emptyList()
        error = null
        loading = true
        moreLoading = false
        canLoadMore = false
        floor = emptyList()
        floorParent = null
        scope.launch {
            runCatching { repo.comments(id, 0, PAGE_SIZE) }
                .onSuccess {
                    list = it
                    loaded = it.size
                    canLoadMore = it.size >= PAGE_SIZE
                }
                .onFailure { error = it.message ?: "评论加载失败" }
            loading = false
        }
    }

    /** 追加下一页。热门评论永远排在前面，翻页只是续上最新评论 */
    fun loadMore() {
        val id = songId
        if (id == 0L || loading || moreLoading) return
        moreLoading = true
        scope.launch {
            runCatching { repo.comments(id, loaded, PAGE_SIZE) }
                .onSuccess { page ->
                    if (page.isEmpty()) {
                        canLoadMore = false
                    } else {
                        val known = list.mapTo(HashSet()) { it.id }
                        list = list + page.filterNot { it.id in known }
                        loaded += page.size
                        canLoadMore = page.size >= PAGE_SIZE
                    }
                }
                .onFailure { toast(it.message ?: "加载更多失败") }
            moreLoading = false
        }
    }

    /** 点赞 / 取消点赞，成功后就地改本地状态，不重新拉整页 */
    fun toggleLike(target: Comment, like: Boolean) {
        val id = current()
        if (id == 0L) {
            toast("还没有播放中的歌曲")
            return
        }
        scope.launch {
            runCatching { repo.commentLike(id, target.id, like) }
                .onSuccess {
                    list = list.map { item ->
                        if (item.id != target.id) item else item.copy(
                            liked = like,
                            likedCount = (item.likedCount + if (like) 1 else -1).coerceAtLeast(0),
                        )
                    }
                    floor = floor.map { item ->
                        if (item.id != target.id) item else item.copy(
                            liked = like,
                            likedCount = (item.likedCount + if (like) 1 else -1).coerceAtLeast(0),
                        )
                    }
                    toast(if (like) "已点赞" else "已取消赞")
                }
                .onFailure { toast(it.message ?: "操作失败") }
        }
    }

    fun send(text: String) {
        val id = current()
        if (id == 0L) {
            toast("还没有播放中的歌曲")
            return
        }
        scope.launch {
            runCatching { repo.commentAdd(id, text) }
                .onSuccess {
                    toast("评论已发送")
                    runCatching { repo.comments(id, 0, PAGE_SIZE) }.onSuccess { fresh ->
                        list = fresh
                        loaded = fresh.size
                    }
                }
                .onFailure { toast(it.message ?: "发送失败") }
        }
    }

    fun reply(target: Comment, text: String) {
        val id = current()
        if (id == 0L) {
            toast("还没有播放中的歌曲")
            return
        }
        scope.launch {
            runCatching { repo.commentReply(id, target.id, text) }
                .onSuccess {
                    toast("回复已发送")
                    // 楼层是打开的话顺手刷新
                    if (floorParent?.id == target.id) openFloor(target)
                }
                .onFailure { toast(it.message ?: "回复失败") }
        }
    }

    fun openFloor(target: Comment) {
        val id = current()
        if (id == 0L) return
        floorParent = target
        floor = emptyList()
        floorLoading = true
        scope.launch {
            runCatching { repo.commentFloor(id, target.id) }
                .onSuccess { floor = it }
                .onFailure { toast(it.message ?: "回复加载失败") }
            floorLoading = false
        }
    }

    fun closeFloor() {
        floorParent = null
        floor = emptyList()
    }

    fun delete(target: Comment) {
        val id = current()
        if (id == 0L) {
            toast("还没有播放中的歌曲")
            return
        }
        scope.launch {
            runCatching { repo.commentDelete(id, target.id) }
                .onSuccess {
                    list = list.filterNot { it.id == target.id }
                    floor = floor.filterNot { it.id == target.id }
                    toast("已删除")
                }
                .onFailure { toast(it.message ?: "删除失败") }
        }
    }

    /** 交给界面层的回调包 */
    fun actions(): CommentActions = CommentActions(
        onLike = ::toggleLike,
        onSend = ::send,
        onReply = ::reply,
        onLoadFloor = ::openFloor,
        onCloseFloor = ::closeFloor,
        onDelete = ::delete,
        onLoadMore = ::loadMore,
        canLoadMore = canLoadMore,
        loadingMore = moreLoading,
    )

    private companion object {
        const val PAGE_SIZE = 30
    }
}
