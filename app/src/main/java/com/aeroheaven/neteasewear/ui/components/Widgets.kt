package com.aeroheaven.neteasewear.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clipToBounds
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.aeroheaven.neteasewear.ui.mini.Card
import com.aeroheaven.neteasewear.ui.mini.InfiniteProgressIndicator
import com.aeroheaven.neteasewear.ui.mini.Icon
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Music
import com.aeroheaven.neteasewear.data.NcmBridge
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.DebugLog
import com.aeroheaven.neteasewear.ui.LikesHolder
import com.aeroheaven.neteasewear.ui.PerfProbe
import com.aeroheaven.neteasewear.ui.LocalEdgeInset
import com.aeroheaven.neteasewear.ui.LocalLoadListImages
import com.aeroheaven.neteasewear.ui.SurfaceLow
import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentHashMap
import java.net.URL

/**
 * 全局「列表正在滚动」标记。
 *
 * 列表滚动的每一帧预算极紧（弱表上 16ms 都嫌多），而图片加载要走
 * 「JNI 取字节 → Base64 解码 → BitmapFactory 解码 → 上传纹理」，
 * 落在滚动帧里就是直接掉帧。所以滚动期间让 [RemoteImage] 完全不发请求，
 * 停下来再补图；观感上只是图片晚半拍出现。
 */
private val scrollingNow = mutableStateOf(false)

/** 「已喜欢」标记的粉红，与播放页、长按面板同色 */
internal val LikedPink = Color(0xFFFF6B7A)

/** 当前是否有列表正在滑动（协程里读，别在 composition 里读，见 RemoteImage） */
fun isScrollingLists(): Boolean = scrollingNow.value

/**
 * 只多渲染「视口外一点点」的列表状态。
 *
 * Compose 默认会给 LazyColumn 准备视口前后各一整屏的缓存窗口：手表上一屏 6~8 行，
 * 意味着列表里白白组合、测量、绘制了十几行看不见的东西，还有各行自己的图片节点。
 * 这里把窗口收到 [ahead]/[behind] dp（约 1 行），滑到边界时那一行已经准备好了，
 * 肉眼看不出差别，但每帧要处理的节点数少一大截。
 *
 * 需要和 `TrackScrollForImages` 用同一个 state，图片暂停逻辑才不会失效。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun tightListState(
    ahead: Dp = 32.dp,
    behind: Dp = 32.dp,
    initialFirstVisibleItemIndex: Int = 0,
): LazyListState = rememberLazyListState(
    cacheWindow = LazyLayoutCacheWindow(ahead = ahead, behind = behind),
    initialFirstVisibleItemIndex = initialFirstVisibleItemIndex,
)

/**
 * 监视某个列表的滚动状态，把「正在滚动」写进全局标记，[RemoteImage] 据此暂停加载。
 *
 * 用法是在列表前加一行，并把同一个 [LazyListState] 交给 LazyColumn：
 * ```
 * val listState = rememberLazyListState()
 * TrackScrollForImages(listState)
 * LazyColumn(state = listState, ...) { ... }
 * ```
 * 用全局标记而不是 CompositionLocal，是因为要覆盖的列表分散在六个界面，
 * 包一层 Provider 得改动每处的嵌套括号，容易改坏；这样只加两行。
 * 列表停下来时 `isScrollInProgress` 变 false，图片随即补加载。
 */
@Composable
fun TrackScrollForImages(vararg states: LazyListState) {
    // vararg 每次重组都会新建一个数组，直接当 LaunchedEffect 的 key 会让协程反复重启
    val tracked = remember(*states) { states.toList() }
    LaunchedEffect(tracked) {
        if (tracked.isEmpty()) return@LaunchedEffect
        // 任意一个列表在滚（含首页里嵌的横滑卡）都算「正在滑」，图片加载整体让路
        snapshotFlow { tracked.any { it.isScrollInProgress } }.collect { scrollingNow.value = it }
    }
}

/** 次要文字色：黑底上仍能看清的灰（#9A9AA2 对纯黑约 6.7:1） */
val Muted = Color(0xFF9A9AA2)

/**
 * 封面内存缓存。
 *
 * 手表进程常被压到 60~100MB 的堆上限，`LruCache(16)` 这种「按张数」限制是没意义的：
 * 一张 460px 的 ARGB_8888 封面就是 0.85MB，16 张已经 13MB。这里改成**按字节**限制 12MB。
 */
private const val IMAGE_CACHE_BYTES = 12 * 1024 * 1024

/**
 * 取一张封面的三种结局。
 *
 * **必须区分「没排到队」和「真取不到」**：同时最多 4 张在解码，一屏十几张图时后面几张
 * 排队超时是常态。原来把它当成失败写进冷却，结果明明能下的图被标成红色「取图失败」，
 * 60 秒内还不再试——真机日志里三张图在 5ms 内连续报失败，就是这个。
 */
private sealed class CoverResult {
    class Ready(val bitmap: ImageBitmap) : CoverResult()

    /** 网络或解码确实失败，可以进冷却、可以显示重试标记 */
    object Broken : CoverResult()

    /** 没排到解码许可，稍后再试就行，不算失败 */
    object Busy : CoverResult()
}

private val imageCache = object : LruCache<String, ImageBitmap>(IMAGE_CACHE_BYTES) {
    // ImageBitmap 没有跨平台可用的 byteCount，按 ARGB_8888 估算即可
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}

/**
 * 手表是 320~450dpi，78dp 的封面要 350px 以上才不糊。
 * 网易云的 `param` 参数可以直接让服务端给合适尺寸，比本地放大清楚得多。
 */
/** 清空封面内存缓存（设置页的「重载封面」入口，图裂时用得上） */
fun clearImageCache() {
    imageCache.evictAll()
    failedAt.clear()
    inFlight.clear()
}

/**
 * 正在下载中的地址 -> Deferred。
 *
 * 列表里同一张封面常被多行同时引用（同一歌手的多首歌），快速滚动时 Composable
 * 还会反复重建；没有这一步就会对同一个 CDN 发好几份请求。
 */
private val inFlight = ConcurrentHashMap<String, CompletableDeferred<CoverResult>>()

/** 明确失败过的地址，冷却期内不再重试（失败一次可能要耗掉 8 秒超时） */
private val failedAt = ConcurrentHashMap<String, Long>()

private const val FAIL_COOLDOWN_MS = 60_000L

/**
 * 下载协程挂在独立的 scope 上：某一行的 Composable 被回收时不该取消掉
 * 别人也在等的同一份下载。
 */
private val imageScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * 同时最多 4 张图在解码。
 *
 * 手表 CPU 弱、堆小，快速滚动时如果 15 张图一起走「JNI 取字节 → Base64 解码 →
 * BitmapFactory 解码」，会瞬间把 CPU 和 GC 打满，表现就是滑动掉帧。
 */
private val decodePermits = java.util.concurrent.Semaphore(4)

/** 贴图串行闸：一帧只允许一个 RemoteImage 把位图写进组合，见 RemoteImage */
private val imagePublishMutex = Mutex()

/**
 * 请求尺寸归到固定档位，并且**整体偏低**。
 *
 * 缓存 key 里带着像素尺寸，各处随手写的 requestPx（130 / 250 / 300 / 340…）会让**同一张封面**
 * 生成好几个 key、各下一遍，所以先归档；档位本身也按手表的实际显示尺寸压低了：
 * 歌单行只有 32~34dp、横滑卡 86dp，取 100 / 170 像素已经够清晰，而 380 像素意味着
 * 4~14 倍的下载量与解码量——解码正好落在滑动停手那一刻，是最贵的。
 * 只有播放页那张 104dp 的大封面值得 250。
 */
private fun coverSizePx(requestPx: Int): Int = when {
    requestPx <= 100 -> 100
    requestPx <= 170 -> 170
    requestPx <= 250 -> 250
    else -> 360
}

private suspend fun loadImage(rawUrl: String, requestPx: Int): CoverResult {
    val sized = coverSizePx(requestPx)
    val url = if (rawUrl.contains("?")) rawUrl else "$rawUrl?param=${sized}y$sized"
    imageCache.get(url)?.let { return CoverResult.Ready(it) }
    val cooldownUntil = failedAt[url]
    if (cooldownUntil != null && System.currentTimeMillis() - cooldownUntil < FAIL_COOLDOWN_MS) {
        return CoverResult.Broken
    }

    val deferred = inFlight.getOrPut(url) {
        CompletableDeferred<CoverResult>().also { promise ->
            imageScope.launch {
                val result = runCatching { downloadCover(url) }.getOrDefault(CoverResult.Broken)
                when (result) {
                    is CoverResult.Ready -> imageCache.put(url, result.bitmap)
                    is CoverResult.Broken -> failedAt[url] = System.currentTimeMillis()
                    // 排队超时不写冷却：那是本机忙，不是这张图取不到
                    is CoverResult.Busy -> Unit
                }
                promise.complete(result)
                inFlight.remove(url)
            }
        }
    }
    return try {
        deferred.await()
    } catch (_: CancellationException) {
        CoverResult.Broken
    }
}

private suspend fun downloadCover(url: String): CoverResult = withContext(Dispatchers.IO) {
    if (!decodePermits.tryAcquire(12, java.util.concurrent.TimeUnit.SECONDS)) {
        return@withContext CoverResult.Busy
    }
    try {
        val raw = NcmBridge.fetchBytes(url)?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions()) }.getOrNull()
        } ?: runCatching {
            // 兜底：系统栈（需要 manifest 放行明文，且设备信任库可用）
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 12000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", ASSET_UA)
            conn.setRequestProperty("Referer", "https://music.163.com/")
            conn.inputStream.use { BitmapFactory.decodeStream(it, null, decodeOptions()) }
        }.getOrNull()
        val bitmap = shrink(raw)
        if (bitmap == null) CoverResult.Broken else CoverResult.Ready(bitmap)
    } finally {
        decodePermits.release()
    }
}

private fun decodeOptions(): BitmapFactory.Options = BitmapFactory.Options().apply {
    inPreferredConfig = Bitmap.Config.ARGB_8888
    inScaled = false
}

private const val ASSET_UA = "NeteaseMusic/9.0.75(3010750) Android14;Model:Wear;AppType:android"

/**
 * CDN 有时会忽略 `?param=` 直接给原图（1000px+），那样一张就是 4MB 内存。
 * 这里按需求尺寸做整数倍降采样，比在界面里缩放省得多。
 */
private fun shrink(source: Bitmap?): ImageBitmap? {
    if (source == null) return null
    val target = 480
    if (source.width <= target && source.height <= target) return uploadReady(source)
    var sample = 1
    while (source.width / (sample * 2) >= target && source.height / (sample * 2) >= target) {
        sample *= 2
    }
    if (sample <= 1) return uploadReady(source)
    val scaled = Bitmap.createScaledBitmap(
        source,
        (source.width / sample).coerceAtLeast(1),
        (source.height / sample).coerceAtLeast(1),
        true,
    )
    if (scaled !== source) source.recycle()
    return uploadReady(scaled)
}

/**
 * 在 IO 线程就把 GPU 纹理准备好再交给组合。
 *
 * 不做这步的话，位图要等到**渲染那一帧**才上传纹理：滑动停手时几张封面同时上屏，
 * 上传全部挤进同一帧，就是探到的那种一次性 150ms+ 顿挫（而不是整体画不动）。
 */
private fun uploadReady(bitmap: Bitmap): ImageBitmap {
    runCatching { bitmap.prepareToDraw() }
    return bitmap.asImageBitmap()
}

/** 极简网络图片（手表上封面只有几十像素，不值得引入完整图片库） */
@Composable
fun RemoteImage(
    url: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp,
    circle: Boolean = false,
    /** 请求的边长（px）。默认按列表位的小图给；播放页那种大封面要显式调高 */
    requestPx: Int = 170,
    /** 占位图标边长；图片没回来时不至于是一块死黑 */
    placeholder: Dp = 16.dp,
    /** 自增即可强制重新加载（配合 [retryOnError] 做「点我重试」） */
    reloadTick: Int = 0,
    /** 取图失败时在图上叠一个可点的重试标记（播放页这种关键封面用） */
    retryOnError: Boolean = false,
    onRetryClick: () -> Unit = {},
    /**
     * 这张图是不是列表位的装饰（歌单行、榜单行、横滑歌单卡里的封面）。
     *
     * 为 true 时受设置项「歌单显示封面」控制（默认开）。
     * 注意：**歌曲封面不会出现在装饰位上**——歌曲图只在播放页与操作弹窗加载，
     * 列表行（SongRow）根本不画封面，首页大卡改用图标 + 渐变。
     */
    decorative: Boolean = false,
) {
    val loadEnabled = !decorative || LocalLoadListImages.current
    val key = listOf(url, requestPx, loadEnabled, reloadTick)
    var bitmap by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    // 只有「确实失败」才显示重试标记，否则刚进页面会闪一下红色
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(url, requestPx, loadEnabled, reloadTick) {
        if (!loadEnabled || url.isNullOrBlank()) return@LaunchedEffect
        // 在协程里等列表停下，而不是在 composition 里读 scrollingNow.value：
        // 后者会让每一个图片节点都订阅全局滚动状态，于是「开始滑」和「停下来」
        // 各触发一次整屏重组——恰好在最不该分配的两个瞬间。
        // 1.6s 兜底：万一停 scroll 回调没来（滑动中切了页），也不至永远只有占位图。
        withTimeoutOrNull(1_600) { snapshotFlow { scrollingNow.value }.first { !it } }

        /** 贴位图 = 状态写入 + 首帧纹理上传，串行放行避免十几张挤在同一帧 */
        suspend fun publish(next: ImageBitmap?, markFailed: Boolean) {
            PerfProbe.event(if (next == null) "贴图失败" else "贴图${next.width}x${next.height}")
            imagePublishMutex.withLock {
                bitmap = next
                failed = markFailed
                // 一帧一张太密：停手时几张封面会叠在相邻几帧里，纹理上传加起来就是
                // 探到的那种 150ms+ 顿挫。拉开到 ~72ms，观感只是图片依次浮现。
                delay(72)
            }
        }

        // 排不到解码许可就退避重试；只有确实取不到才标失败
        var attempt = 0
        while (true) {
            when (val result = loadImage(url, requestPx)) {
                is CoverResult.Ready -> {
                    publish(result.bitmap, markFailed = false)
                    break
                }

                is CoverResult.Broken -> {
                    DebugLog.w("img", "取图失败 ${url.substringBefore('?')}")
                    publish(null, markFailed = true)
                    break
                }

                is CoverResult.Busy -> {
                    attempt++
                    if (attempt >= 4) {
                        // 一直排不到就安静留占位：不标红、不写冷却，下次滚动还会试
                        DebugLog.w("img", "解码排队超时 ${url.substringBefore('?')}")
                        break
                    }
                    delay(600L * attempt)
                }
            }
        }
    }
    val shape = if (circle) CircleShape else RoundedCornerShape(corner)
    Box(
        modifier = modifier.clip(shape).background(Color(0xFF232327)),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image == null) {
            if (failed && retryOnError) {
                // 封面拉不到时给一个明确的「点我重试」，而不是无声地显示一个音符占位
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF2A1A1E))
                        .clickable(onClick = onRetryClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Refresh,
                        contentDescription = "重新加载封面",
                        tint = Color(0xFFFF8A8A),
                        modifier = Modifier.size(placeholder * 0.8f),
                    )
                }
            } else {
                Icon(
                    imageVector = MiuixIcons.Music,
                    contentDescription = null,
                    tint = Color(0xFF3C3C44),
                    modifier = Modifier.size(placeholder),
                )
            }
        } else {
            androidx.compose.foundation.Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
            )
        }
    }
}

/**
 * 手表屏幕骨架：可选返回键 + 标题，内容区铺满。
 *
 * 不用 Miuix 的 `TopAppBar`（56dp 在 227dp 的表盘上太占地方）。
 */
@Composable
fun WatchScreen(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val edge = LocalEdgeInset.current
    // 每次进页面记一条。切页首帧的冷组合是 100ms+ 顿挫的常见来源，
    // 有这条才能区分「滑动卡」和「进页面卡」
    LaunchedEffect(title) { DebugLog.i("ui", "组合:${title ?: "(无标题)"}") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // 四角 R 角会切掉贴边内容，横向按留白内缩，纵向给一半
            .padding(horizontal = edge, vertical = edge * 0.5f),
    ) {
        if (title != null || onBack != null) {
            Row(
                modifier = Modifier.fillMaxWidth().height(38.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    // 图标 22dp，可点区域撑到 34dp —— 返回是最常用的操作，不能点不准
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.ChevronBackward,
                            contentDescription = "返回",
                            tint = Accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Text(
                    text = title.orEmpty(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                )
                if (trailing != null) {
                    trailing()
                }
            }
        }
        Column(modifier = Modifier.weight(1f).fillMaxWidth(), content = content)
    }
}

/** 一行可点击入口 */
@Composable
fun NavRow(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
            }
            Column(modifier = Modifier.weight(1f).padding(start = if (leading != null) 8.dp else 0.dp)) {
                Text(text = title, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 歌曲行 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    index: Int,
    song: Song,
    playing: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    /** 行尾的「⋯」：长按是隐藏手势，这里给一个看得见的入口 */
    onMoreClick: (() -> Unit)? = null,
) {
    // 这里刻意不用 Miuix 的 Card：Card 每行都要建一个 MutableInteractionSource
    // 并订阅按压状态，几十行的列表在手表上就是几十份快照订阅，滚动时重组成本很高。
    // 视觉上用同一个圆角 + 容器色即可；按压反馈交给系统手势层，不再每行建交互源。
    Row(
        // background(color, shape) 自带圆角裁剪，不用再叠一个 clip 节点：
        // 列表里每行少一个绘制节点，滚动时合成成本明显一些
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceLow, RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 20dp：三位数序号（长歌单）也不会被挤换行
        Box(modifier = Modifier.width(20.dp), contentAlignment = Alignment.Center) {
            if (playing) {
                // 这里原来是一个无限旋转的进度环。无限动画是「每帧都要重绘」的常驻开销，
                // 只要当前播放的歌出现在列表里（首页 / 歌单 / 云盘 / 队列都会），
                // 列表就得每帧陪它重画一次；而搜索结果里通常没有当前这首歌，
                // 于是出现「只有搜索页不卡」这种怪现象。换成静态标记。
                Icon(
                    imageVector = MiuixIcons.Play,
                    contentDescription = "正在播放",
                    tint = Accent,
                    modifier = Modifier.size(12.dp),
                )
            } else {
                // 这里曾经写成 "${'$'}{index + 1}"，屏幕上就是一串字面量「$ {index + 1}」，
                // 还被 16dp 宽的列挤成四行、把整行撑到三分之一屏（真机截图看到的）
                Text(
                    text = (index + 1).toString(),
                    fontSize = 11.sp,
                    color = Muted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
            // 红心来自账号数据（LikesHolder.synced 之后才显示），
            // 没同步成功时留空 —— 把「还没拿到列表」显示成「没收藏」更糟
            val liked = LikesHolder.synced && song.id in LikesHolder
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = song.name,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (playing) Accent else Color.Unspecified,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (liked) {
                    Icon(
                        imageVector = MiuixIcons.FavoritesFill,
                        contentDescription = "已喜欢",
                        tint = LikedPink,
                        modifier = Modifier.padding(start = 3.dp).size(11.dp),
                    )
                }
            }
            Text(
                text = song.artist,
                fontSize = 11.sp,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onMoreClick != null) {
            // 30dp 触摸区里画 18dp 的 ⋯：原来那种行尾小点在表盘上基本点不中
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clickable(onClick = onMoreClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.More,
                    contentDescription = "更多操作",
                    tint = if (playing) Accent else Muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun LoadingBox(text: String = "加载中…", modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        InfiniteProgressIndicator(size = 20.dp, color = Accent)
        Text(
            text = text,
            fontSize = 12.sp,
            color = Muted,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
fun EmptyBox(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text = text, fontSize = 12.sp, color = Muted)
    }
}

/**
 * 单行跑马灯：文字放不下时自动横向滚动，放得下就静止。
 *
 * 只在少数几处用（播放页标题、迷你播放条、长按面板）：滚动本身是改
 * `graphicsLayer.translationX`，属于绘制阶段，不触发重组也不重新排版，代价只是
 * GPU 合成；但列表里几十行一起滚，华强北那种 GPU 照样会被拖垮，所以列表行仍用省略号。
 *
 * 宽度用 Text 自己的 `onTextLayout` 结果来量：`softWrap = false` 时布局结果报告的是
 * 文字真实需求宽度（可以超过父级约束），比自己再测一遍更准，也不用担心
 * TextMeasurer 各版本的参数差异。
 */
@Composable
fun MarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 13.sp,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
) {
    val density = LocalDensity.current
    var viewportPx by remember { mutableStateOf(0) }
    var textWidthPx by remember { mutableStateOf(0) }
    // 换文案时立刻作废上一次的测量，否则会先按旧长度滚一下
    LaunchedEffect(text) { textWidthPx = 0 }
    val overflowing = viewportPx > 0 && textWidthPx > viewportPx + 1
    val offset = remember { Animatable(0f) }

    LaunchedEffect(text, overflowing, viewportPx) {
        if (!overflowing) {
            offset.snapTo(0f)
            return@LaunchedEffect
        }
        // 末尾多滚 12dp，不至于最后一个字贴着边框；速度按 24dp/s
        val extra = with(density) { 12.dp.toPx() }
        val speed = with(density) { 24.dp.toPx() }
        val distance = textWidthPx - viewportPx + extra
        while (isActive) {
            delay(900)
            // 再慢就显得像卡住，再快看不清
            val duration = (distance / speed * 1000).toInt().coerceIn(900, 12_000)
            offset.animateTo(-distance, tween(duration, easing = LinearEasing))
            delay(1_500)
            offset.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = modifier.clipToBounds().onSizeChanged { viewportPx = it.width },
        contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart,
    ) {
        Text(
            text = text,
            fontSize = fontSize,
            color = color,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            onTextLayout = { result -> textWidthPx = result.size.width },
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offset.value },
        )
    }
}

/** 评论、动态用的相对时间：刚刚 / 12分钟前 / 3天前 / 2024-05-01 */
fun relativeTime(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val delta = System.currentTimeMillis() - timestampMs
    if (delta < 0L) return "刚刚"
    val minute = 60_000L
    val hour = 60 * minute
    val day = 24 * hour
    return when {
        delta < minute -> "刚刚"
        delta < hour -> "${delta / minute} 分钟前"
        delta < day -> "${delta / hour} 小时前"
        delta < 30 * day -> "${delta / day} 天前"
        else -> {
            val date = java.util.Date(timestampMs)
            val calendar = java.util.Calendar.getInstance()
            calendar.time = date
            "%04d-%02d-%02d".format(
                calendar.get(java.util.Calendar.YEAR),
                calendar.get(java.util.Calendar.MONTH) + 1,
                calendar.get(java.util.Calendar.DAY_OF_MONTH),
            )
        }
    }
}

/** 点赞数等大范围计数：12.4k / 3.1w */
fun compactCount(count: Int): String = when {
    count >= 10_000 -> "%.1fw".format(count / 10_000.0)
    count >= 1_000 -> "%.1fk".format(count / 1_000.0)
    else -> count.toString()
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
