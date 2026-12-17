package com.aeroheaven.neteasewear.ui

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 进程内日志环形缓冲。
 *
 * 手表上没有 logcat 可看（杂牌固件还不一定开放 adb），而「卡」「打不开」「没反应」
 * 这类反馈光靠描述定位不了。所以把所有关键动作记进这里，再靠开发者模式
 * （[DevServer] 的 HTTP 接口 / 页面上的日志列表）取出来。
 *
 * 刻意做成**同步写、无锁、只增不查**：`ConcurrentLinkedDeque` + 固定上限，
 * 一条日志的成本就是几个对象，比 Log.i 还便宜，可以直接打在接口调用这种热路径上。
 */
object DebugLog {

    data class Entry(val wall: Long, val level: String, val tag: String, val msg: String)

    /** 累计条数。开发者页订阅它来自动刷新，比每秒轮询省 */
    var revision by mutableIntStateOf(0)
        private set

    /** 记录开关：关掉后只保留计数，不再建对象 */
    var enabled by mutableStateOf(true)

    private const val MAX = 400

    private val items = java.util.concurrent.ConcurrentLinkedDeque<Entry>()

    /** 应用侧信息在启动时注入，dump 才完整 */
    var versionName by mutableStateOf("")
        private set

    var versionCode by mutableStateOf(0)
        private set

    private var startedAt = SystemClock.elapsedRealtime()

    /** 关键失败计数，一眼能看出「是不是有接口在批量报错」 */
    var errorCount by mutableIntStateOf(0)
        private set

    var netCalls by mutableIntStateOf(0)
        private set

    fun init(context: Context, versionName: String, versionCode: Int) {
        this.versionName = versionName
        this.versionCode = versionCode
        startedAt = SystemClock.elapsedRealtime()
        val dm = context.resources.displayMetrics
        i(
            "boot",
            "${Build.BRAND} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}(SDK ${Build.VERSION.SDK_INT}) " +
                "· ${dm.widthPixels}x${dm.heightPixels} ${dm.densityDpi}dpi · app $versionName($versionCode)",
        )
    }

    fun i(tag: String, msg: String) = add("I", tag, msg)

    fun w(tag: String, msg: String) = add("W", tag, msg)

    fun e(tag: String, msg: String) {
        errorCount++
        add("E", tag, msg)
    }

    private fun add(level: String, tag: String, msg: String) {
        netCalls++
        if (!enabled) return
        items.addLast(Entry(System.currentTimeMillis(), level, tag, msg))
        while (items.size > MAX) items.pollFirst()
        revision++
    }

    /** 最新在前，给界面直接渲染 */
    fun recent(limit: Int = 120): List<Entry> {
        val out = ArrayList<Entry>(limit)
        val iterator = items.descendingIterator()
        while (iterator.hasNext() && out.size < limit) out += iterator.next()
        return out
    }

    fun clear() {
        items.clear()
        errorCount = 0
        revision++
    }

    private val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    /** 从 init（进程起来）算到现在跑了多久 */
    fun uptimeSec(): Long = (SystemClock.elapsedRealtime() - startedAt) / 1000

    /** 纯文本全文，用于复制 / 截图给开发者；grep 按标签或内容过滤 */
    fun dump(grep: String? = null, limit: Int = 400): String = buildString {
        val uptime = (SystemClock.elapsedRealtime() - startedAt) / 1000
        appendLine("ncm-wear $versionName($versionCode) · 运行 ${uptime}s · 错误 $errorCount / 记录 $netCalls")
        if (grep != null) appendLine("过滤: $grep")
        appendLine("perf: ${PerfProbe.summary()}")
        appendLine("nav: ${Nav.current} depth=${Nav.depth}")
        appendLine("likes: synced=${LikesHolder.synced} count=${LikesHolder.ids.size}")
        appendLine("----")
        for (e in recent(limit.coerceAtLeast(1))) {
            if (grep != null && !e.tag.contains(grep, true) && !e.msg.contains(grep, true)) continue
            append(time.format(Date(e.wall)))
            append(' ').append(e.level).append('/').append(e.tag).append(' ').appendLine(e.msg)
        }
    }
}
