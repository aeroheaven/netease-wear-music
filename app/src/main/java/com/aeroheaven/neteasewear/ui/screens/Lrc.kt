package com.aeroheaven.neteasewear.ui.screens


/**
 * LRC 解析。
 *
 * 播放器、歌词页（播放页第 2 屏）都依赖它，所以单独成文件，
 * 不要塞进某个具体界面里。
 */
data class LyricLine(val timeMs: Long, val text: String)

private val LRC_REGEX = Regex("""\[(\d{1,2}):(\d{1,2})(?:[.:](\d{1,3}))?]\s*(.*)""")

/** 解析 LRC，返回按时间排序的非空行 */
fun parseLrc(raw: String): List<LyricLine> {
    if (raw.isBlank()) return emptyList()
    val lines = ArrayList<LyricLine>()
    for (line in raw.lineSequence()) {
        val match = LRC_REGEX.find(line) ?: continue
        val minute = match.groupValues[1].toLongOrNull() ?: continue
        val second = match.groupValues[2].toLongOrNull() ?: continue
        val fractionRaw = match.groupValues[3]
        val fraction = when (fractionRaw.length) {
            0 -> 0L
            1 -> fractionRaw.toLongOrNull()?.times(100) ?: 0L
            2 -> fractionRaw.toLongOrNull()?.times(10) ?: 0L
            else -> fractionRaw.take(3).toLongOrNull() ?: 0L
        }
        val text = match.groupValues[4].trim()
        if (text.isNotEmpty()) {
            lines.add(LyricLine(minute * 60_000 + second * 1_000 + fraction, text))
        }
    }
    return lines.sortedBy { it.timeMs }
}
