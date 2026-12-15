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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.onSizeChanged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.More
import top.yukonga.miuix.kmp.icon.extended.Music
import com.aeroheaven.neteasewear.data.NcmBridge
import com.aeroheaven.neteasewear.data.Song
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.LocalEdgeInset
import com.aeroheaven.neteasewear.ui.SurfaceLow
import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentHashMap
import java.net.URL

/** 次要文字色：黑底上仍能看清的灰（#9A9AA2 对纯黑约 6.7:1） */
val Muted = Color(0xFF9A9AA2)

/**
 * 封面内存缓存。
 *
 * 手表进程常被压到 60~100MB 的堆上限，`LruCache(16)` 这种「按张数」限制是没意义的：
 * 一张 460px 的 ARGB_8888 封面就是 0.85MB，16 张已经 13MB。这里改成**按字节**限制 12MB。
 */
private const val IMAGE_CACHE_BYTES = 12 * 1024 * 1024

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
private val inFlight = ConcurrentHashMap<String, CompletableDeferred<ImageBitmap?>>()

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

private suspend fun loadImage(rawUrl: String, requestPx: Int): ImageBitmap? {
    val url = if (rawUrl.contains("?")) rawUrl else "$rawUrl?param=${requestPx}y$requestPx"
    imageCache.get(url)?.let { return it }
    val failed = failedAt[url]
    if (failed != null && System.currentTimeMillis() - failed < FAIL_COOLDOWN_MS) return null

    val deferred = inFlight.getOrPut(url) {
        CompletableDeferred<ImageBitmap?>().also { promise ->
            imageScope.launch {
                val bitmap = runCatching { downloadCover(url) }.getOrNull()
                if (bitmap == null) failedAt[url] = System.currentTimeMillis() else imageCache.put(url, bitmap)
                promise.complete(bitmap)
                inFlight.remove(url)
            }
        }
    }
    return try {
        deferred.await()
    } catch (_: CancellationException) {
        null
    }
}

private suspend fun downloadCover(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
    if (!decodePermits.tryAcquire(6, java.util.concurrent.TimeUnit.SECONDS)) return@withContext null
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
        shrink(raw)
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
    if (source.width <= target && source.height <= target) return source.asImageBitmap()
    var sample = 1
    while (source.width / (sample * 2) >= target && source.height / (sample * 2) >= target) {
        sample *= 2
    }
    if (sample <= 1) return source.asImageBitmap()
    val scaled = Bitmap.createScaledBitmap(
        source,
        (source.width / sample).coerceAtLeast(1),
        (source.height / sample).coerceAtLeast(1),
        true,
    )
    if (scaled !== source) source.recycle()
    return scaled.asImageBitmap()
}

/** 极简网络图片（手表上封面只有几十像素，不值得引入完整图片库） */
@Composable
fun RemoteImage(
    url: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp,
    circle: Boolean = false,
    /** 请求的边长（px）；按展示尺寸 × 密度给，别小于实际像素 */
    requestPx: Int = 300,
    /** 占位图标边长；图片没回来时不至于是一块死黑 */
    placeholder: Dp = 16.dp,
) {
    var bitmap by remember(url, requestPx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url, requestPx) {
        if (!url.isNullOrBlank()) bitmap = loadImage(url, requestPx)
    }
    val shape = if (circle) CircleShape else RoundedCornerShape(corner)
    Box(
        modifier = modifier.clip(shape).background(Color(0xFF232327)),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image == null) {
            Icon(
                imageVector = MiuixIcons.Music,
                contentDescription = null,
                tint = Color(0xFF3C3C44),
                modifier = Modifier.size(placeholder),
            )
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
                    Icon(
                        imageVector = MiuixIcons.ChevronBackward,
                        contentDescription = "返回",
                        modifier = Modifier.size(20.dp).clickable(onClick = onBack),
                        tint = Accent,
                    )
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
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceLow)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(16.dp), contentAlignment = Alignment.Center) {
            if (playing) {
                // 只有正在播放的那一行才有动画，列表里最多一个
                InfiniteProgressIndicator(size = 12.dp, color = Accent)
            } else {
                Text(text = "${'$'}{index + 1}", fontSize = 11.sp, color = Muted)
            }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
            Text(
                text = song.name,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (playing) Accent else Color.Unspecified,
            )
            Text(
                text = song.artist,
                fontSize = 11.sp,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onMoreClick != null) {
            Icon(
                imageVector = MiuixIcons.More,
                contentDescription = "更多操作",
                tint = if (playing) Accent else Muted,
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMoreClick)
                    .padding(3.dp),
            )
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

/** 圆形封面占位 */
@Composable
/**
 * 单行跑马灯：文字放不下时自动横向滚动，放得下就静止。
 *
 * 为什么只在少数地方用：滚动靠逐帧改 `graphicsLayer.translationX`，
 * 这是绘制阶段的变化，不触发重组、不重新排版，代价主要是 GPU 合成；
 * 但列表里几十行一起滚照样会把华强北那种 GPU 拖垮，所以列表行仍然用省略号。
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
    val fontScale = density.fontScale
    val measurer = rememberTextMeasurer()
    val style = remember(fontSize, color, fontWeight) {
        TextStyle(fontSize = fontSize, color = color, fontWeight = fontWeight)
    }
    var viewportPx by remember { mutableStateOf(0) }
    // 必须显式传 density / fontScale：measure() 默认按 Density(1f) 算，
    // 那样 13.sp 会被当成 13px，在 320dpi 表上文字实际宽度是它的 2 倍，永远判不出溢出
    val textWidthPx = remember(text, style, density.density, fontScale) {
        runCatching {
            measurer.measure(text, style, maxLines = 1, density = density, fontScale = fontScale)
                .size.width.toFloat()
        }.getOrDefault(0f)
    }
    val overflowing = viewportPx > 0 && textWidthPx > viewportPx + 1f

    Box(
        modifier = modifier.clipToBounds().onSizeChanged { viewportPx = it.width },
        contentAlignment = Alignment.CenterStart,
    ) {
        if (!overflowing) {
            Text(
                text = text,
                style = style,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth(),
            )
            return@Box
        }
        val offset = remember { Animatable(0f) }
        LaunchedEffect(text, overflowing, viewportPx) {
            // 多滚 12dp，末尾不至于贴着边框
            val distance = textWidthPx - viewportPx + with(density) { 12.dp.toPx() }
            // 约 22dp/s，太慢显得卡、太快看不清
            val durationMs = ((distance / with(density) { 22.dp.toPx() }) * 1000).toInt().coerceIn(900, 12_000)
            while (isActive) {
                delay(900)
                offset.animateTo(-distance, tween(durationMs, easing = LinearEasing))
                delay(1_600)
                offset.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
            }
        }
        Text(
            text = text,
            style = style,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.graphicsLayer { translationX = offset.value },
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
