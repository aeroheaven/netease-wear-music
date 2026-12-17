package com.aeroheaven.neteasewear.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.NavRow
import com.aeroheaven.neteasewear.ui.mini.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Timer

/**
 * 帧间隔采样。
 *
 * 「有点卡」这种描述没法拿来优化 —— 每帧都慢、每隔两秒顿一下、停手那一下掉帧，
 * 是三种完全不同的病因。这里直接量：每来一帧记一次时间差，超过 33ms（追不上 30fps）
 * 记一次慢帧，结果贴在「我的」页，你滑几下就能把数字给我。
 *
 * 刻意做成**默认关闭**：只要挂每帧回调，Compose 就会持续产帧、屏幕不得空闲，
 * 常开反而费电，还可能自己制造掉帧。开启后最多采 12 秒自动停。
 */
object PerfProbe {

    /** 本窗口统计到的帧数 */
    var frames by mutableStateOf(0)
        private set

    /** 其中超过 33ms 的慢帧数 */
    var slow by mutableStateOf(0)
        private set

    /** 最坏一次帧间隔（ms）：停手那一下的顿挫会体现在这里 */
    var worstMs by mutableStateOf(0L)
        private set

    /**
     * 最坏那一帧里同时发生了什么。
     *
     * 光有「182ms」还是猜：切页首帧冷组合、贴图纹理上传、数据到达后整表替换、
     * SharedPreferences 磁盘读，四者的修法完全不同。所以关键动作都在这里留一个
     * 瞬时事件（[event]），采到慢帧时把同一时间窗里的事件捞出来一起显示。
     */
    var worstNote by mutableStateOf("")
        private set

    /** 是否正在采样。界面点这一行切换，[PerfProbeHost] 会随之重启 */
    var enabled by mutableStateOf(false)

    /** 采样窗口长度，到点自己停，省得忘了关一直刷屏 */
    internal const val WindowMs = 12_000L

    /** 事件环形缓冲：贴图 / 数据到达 / 切页 / SP 读。IO 线程写、UI 线程读 */
    private val events = java.util.concurrent.ConcurrentLinkedDeque<Event>()

    private class Event(val name: String, val at: Long)

    /** 打一个瞬时事件（不是计时段）：调用点本身就在主线程上，耗时归到之后的帧里 */
    fun event(name: String) {
        if (!enabled) return
        events.addLast(Event(name, android.os.SystemClock.uptimeMillis()))
        while (events.size > 120) events.pollFirst()
    }

    /** 找出 [t0,t1] 之前一小段窗口内的事件，拼成归因文字 */
    internal fun noteFor(t0: Long, t1: Long): String {
        if (events.isEmpty()) return ""
        val counted = LinkedHashMap<String, Int>()
        for (e in events) {
            // 帧区间往前放宽 120ms：状态写入发生在这一帧的开始，重绘可能落在下一帧
            if (e.at < t0 - 120 || e.at > t1) continue
            counted[e.name] = (counted[e.name] ?: 0) + 1
        }
        if (counted.isEmpty()) return "无事件"
        return counted.entries.joinToString(" ") { (name, n) ->
            if (n > 1) "$name×$n" else name
        }
    }

    fun report(frames: Int, slow: Int, worstMs: Long, worstNote: String) {
        this.frames = frames
        this.slow = slow
        this.worstMs = worstMs
        this.worstNote = worstNote
    }

    /** 一句话摘要，给设置页显示 */
    fun summary(): String {
        val base = when {
            enabled && frames == 0 -> "采样中，滑几下试试"
            enabled -> "$frames 帧 / $slow 慢帧 / 最坏 ${worstMs}ms"
            frames == 0 -> "已关闭 · 点击采样 12 秒"
            else -> "上次：$frames 帧 / $slow 慢帧 / 最坏 ${worstMs}ms"
        }
        return if (worstNote.isBlank() || worstMs < 50) base else "$base · 归因 $worstNote"
    }
}

/**
 * 挂每帧回调做统计。在主界面调用一次即可，别放进列表项里。
 *
 * [withFrameMillis] 本身就是「等到下一帧」的挂起点，协程不会空转 CPU。
 */
@Composable
fun PerfProbeHost() {
    LaunchedEffect(PerfProbe.enabled) {
        if (!PerfProbe.enabled) return@LaunchedEffect
        var last = 0L
        var start = 0L
        var count = 0
        var slowCount = 0
        var worst = 0L
        var worstFrom = 0L
        var worstTo = 0L
        while (true) {
            // withFrameMillis 必须给 lambda：参数就是这一帧的时间线（ms，与 uptimeMillis 同基）
            val now = withFrameMillis { it }
            if (start == 0L) start = now
            if (last != 0L) {
                val delta = now - last
                if (delta > 33L) {
                    slowCount++
                    if (delta > worst) {
                        worst = delta
                        worstFrom = last
                        worstTo = now
                    }
                }
                count++
                // 每 45 帧回写一次，界面能看到进度；写状态的开销远小于一帧
                if (count % 45 == 0) {
                    PerfProbe.report(count, slowCount, worst, PerfProbe.noteFor(worstFrom, worstTo))
                }
            }
            last = now
            if (now - start > PerfProbe.WindowMs) {
                PerfProbe.report(count, slowCount, worst, PerfProbe.noteFor(worstFrom, worstTo))
                PerfProbe.enabled = false
                break
            }
        }
    }
}

/** 「我的」页里那一行：点一下开始 / 停止采样 */
@Composable
fun PerfProbeRow(onToggle: () -> Unit) {
    NavRow(
        title = "帧率采样",
        subtitle = PerfProbe.summary(),
        leading = {
            Icon(
                MiuixIcons.Timer,
                null,
                tint = if (PerfProbe.slow == 0) Muted else Color(0xFFFF9F43),
                modifier = Modifier.size(17.dp),
            )
        },
        onClick = onToggle,
    )
}
