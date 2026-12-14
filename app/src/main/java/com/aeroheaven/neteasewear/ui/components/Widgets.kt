package com.aeroheaven.neteasewear.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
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
    val options = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inScaled = false
    }
    // 优先走 Rust：内置根证书、可访问 http 直链、自带 UA/Referer
    val bitmap = NcmBridge.fetchBytes(url)
        ?.let { BitmapFactory.decodeByteArray(it, 0, it.size, options) }
        ?.asImageBitmap()
        ?: runCatching {
            // 兜底：系统栈（需要 manifest 放行明文，且设备信任库可用）
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 12000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty(
                "User-Agent",
                "NeteaseMusic/9.0.75(3010750) Android14;Model:Wear;AppType:android",
            )
            conn.setRequestProperty("Referer", "https://music.163.com/")
            conn.inputStream.use { BitmapFactory.decodeStream(it, null, options) }?.asImageBitmap()
        }.getOrNull()
    bitmap
}

/** 极简网络图片（手表上封面只有几十像素，不值得引入完整图片库） */
@Composable
fun RemoteImage(
    url: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 8.dp,
    circle: Boolean = false,
    /** 请求的边长（px）；按展示尺寸 × 密度给，别小于实际像素 */
    requestPx: Int = 480,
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        onClick = onClick,
        onLongPress = onLongClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.width(16.dp), contentAlignment = Alignment.Center) {
                if (playing) {
                    InfiniteProgressIndicator(size = 12.dp, color = Accent)
                } else {
                    Text(text = "${index + 1}", fontSize = 11.sp, color = Muted)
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
                // 用 padding 把可点区域撑到接近 32dp，小屏上不至于点不准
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
