package com.aeroheaven.neteasewear.data

import android.content.Context
import android.view.KeyEvent
import androidx.core.content.edit
import org.json.JSONArray

/** 轻量偏好存储：登录态、音质、账号信息 */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("ncm_wear", Context.MODE_PRIVATE)

    var cookie: String
        get() = sp.getString(KEY_COOKIE, "").orEmpty()
        set(value) = sp.edit { putString(KEY_COOKIE, value) }

    /** standard / higher / exhigh / lossless / hires */
    var quality: String
        get() = sp.getString(KEY_QUALITY, "exhigh") ?: "exhigh"
        set(value) = sp.edit { putString(KEY_QUALITY, value) }

    /**
     * 上一次真正取到播放地址的音质。
     *
     * 选了无损但不是会员时接口会整批返回空，仓储层会自动降档，
     * 这里把「实际播的是哪一档」记下来给设置页显示。
     */
    var qualityApplied: String
        get() = sp.getString(KEY_QUALITY_APPLIED, "").orEmpty()
        set(value) = sp.edit { putString(KEY_QUALITY_APPLIED, value) }

    var uid: String
        get() = sp.getString(KEY_UID, "").orEmpty()
        set(value) = sp.edit { putString(KEY_UID, value) }

    var nickname: String
        get() = sp.getString(KEY_NICKNAME, "").orEmpty()
        set(value) = sp.edit { putString(KEY_NICKNAME, value) }

    var avatar: String
        get() = sp.getString(KEY_AVATAR, "").orEmpty()
        set(value) = sp.edit { putString(KEY_AVATAR, value) }

    /** 界面整体比例（0.8 ~ 1.8），用户手动调，用来适配不同表盘尺寸和视力 */
    var uiScale: Float
        get() = sp.getFloat(KEY_UI_SCALE, 1.0f).coerceIn(0.8f, 1.8f)
        set(value) = sp.edit { putFloat(KEY_UI_SCALE, value.coerceIn(0.8f, 1.8f)) }

    /**
     * 是否按屏幕宽度自动等比放大。
     *
     * 华强北方屏表常把 360px 面板报成 160dpi，关掉这个会缩在屏幕中间。
     */
    var autoFit: Boolean
        get() = sp.getBoolean(KEY_AUTO_FIT, true)
        set(value) = sp.edit { putBoolean(KEY_AUTO_FIT, value) }

    /**
     * 列表 / 歌单卡片是否加载封面，默认开 —— 歌单封面是识别歌单的主要依据，不该省。
     *
     * 真正的性能保障是「滚动期间暂停加载」（见 Widgets.TrackScrollForImages），
     * 滑动帧里一张图都不解，停下来才补。这个开关留给想进一步省流量 / 提流畅度的场景。
     */
    var listImages: Boolean
        get() = sp.getBoolean(KEY_LIST_IMAGES, true)
        set(value) = sp.edit { putBoolean(KEY_LIST_IMAGES, value) }

    /** 边缘留白（dp），给四角 R 角让位，0 ~ 24 */
    var edgeInset: Float
        get() = sp.getFloat(KEY_EDGE, 8f).coerceIn(0f, 24f)
        set(value) = sp.edit { putFloat(KEY_EDGE, value.coerceIn(0f, 24f)) }

    /** 播放模式，存的是 [com.aeroheaven.neteasewear.player.PlayMode] 的 name */
    var playMode: String
        get() = sp.getString(KEY_PLAY_MODE, "Sequence") ?: "Sequence"
        set(value) = sp.edit { putString(KEY_PLAY_MODE, value) }

    /** 已同意的使用协议版本；低于 [TERMS_VERSION] 时启动会先要求同意 */
    var termsVersion: Int
        get() = sp.getInt(KEY_TERMS, 0)
        set(value) = sp.edit { putInt(KEY_TERMS, value) }

    val termsAccepted: Boolean get() = termsVersion >= TERMS_VERSION

    /**
     * 返回栈存档（"Home,Songs,Player"）。
     *
     * 手表熄屏后进程常被回收，亮屏重建 Activity 时靠它回到用户离开时的那一页，
     * 而不是每次都从首页重新开始。
     */
    var navHistory: String
        get() = sp.getString(KEY_NAV, "").orEmpty()
        set(value) = sp.edit { putString(KEY_NAV, value) }

    /**
     * 最近收到的按键码（诊断用）。
     *
     * 杂牌手表固件的侧键不一定发 KEYCODE_BACK，光靠远程猜没用；
     * 把它记下来显示在设置页，你在表上按几下就能直接告诉我键值。
     */
    var recentKeys: String
        get() = sp.getString(KEY_RECENT_KEYS, "").orEmpty()
        set(value) = sp.edit { putString(KEY_RECENT_KEYS, value) }

    fun noteKey(keyCode: Int) {
        val head = KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")
        val list = (listOf(head) + recentKeys.split(' ').filter { it.isNotBlank() })
            .distinct()
            .take(6)
        recentKeys = list.joinToString(" ")
    }

    /**
     * 最近播放（本地记录，最多 40 首）。
     *
     * 存储刻意做成「一行一首」的紧凑文本而不是 JSON：一条 JSON 光键名和引号
     * 就要多写 `{"id":123,"name":"...","artist":"..."}` 这些固定开销，
     * 40 条能差出好几 KB，而手表的 SharedPreferences 是整个文件重写的。
     * 只保留播放列表真正用得上的字段：id / 曲名 / 歌手 / 时长 / 封面。
     */
    private var recentRaw: String
        get() = sp.getString(KEY_RECENT, "").orEmpty()
        set(value) = sp.edit { putString(KEY_RECENT, value) }

    fun addRecent(song: Song) {
        val out = ArrayList<String>(RECENT_MAX + 1)
        out += encodeRecent(song)
        for (line in legacyRecentLines()) {
            if (out.size >= RECENT_MAX) break
            // 同 id 直接跳过：上面已经放了最新的一条
            if (line.startsWith("${song.id}|")) continue
            out += line
        }
        recentRaw = out.joinToString("\n")
    }

    fun recentList(): List<Song> = legacyRecentLines().mapNotNull { decodeRecent(it) }

    fun clearRecent() {
        recentRaw = ""
    }

    /** 读原始行；遇到旧版 JSON 存储就现场转成行格式 */
    private fun legacyRecentLines(): List<String> {
        val raw = recentRaw
        if (raw.isBlank()) return emptyList()
        if (raw.trimStart().startsWith("[")) {
            val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
            val lines = ArrayList<String>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optLong("id")
                if (id == 0L) continue
                lines += buildString {
                    append(id)
                    append('|').append(clean(item.optString("name", "未知歌曲")))
                    append('|').append(clean(item.optString("artist")))
                    append('|').append(item.optLong("durationMs"))
                    append('|').append(clean(item.optString("cover")))
                }
            }
            // 迁移一次，之后不再走 JSON 分支
            recentRaw = lines.take(RECENT_MAX).joinToString("\n")
            return lines
        }
        return raw.split('\n').filter { it.isNotBlank() }
    }

    private fun encodeRecent(song: Song): String = buildString {
        append(song.id)
        append('|').append(clean(song.name))
        append('|').append(clean(song.artist))
        append('|').append(song.durationMs)
        append('|').append(clean(song.cover))
    }

    private fun decodeRecent(line: String): Song? {
        val parts = line.split('|')
        val id = parts.getOrNull(0)?.toLongOrNull() ?: return null
        if (id == 0L) return null
        return Song(
            id = id,
            name = parts.getOrElse(1) { "" }.ifEmpty { "未知歌曲" },
            artist = parts.getOrElse(2) { "" }.ifEmpty { "未知歌手" },
            album = "",
            cover = parts.getOrElse(4) { "" },
            durationMs = parts.getOrElse(3) { "" }.toLongOrNull() ?: 0L,
        )
    }

    /** 分隔符就是竖线，字段里出现竖线或换行会破坏格式，统一换成空格 */
    private fun clean(value: String): String =
        value.replace('|', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    /**
     * 更新源：`auto`（先直连，失败走镜像）/ `direct` / `mirror`。
     *
     * 国内直连 GitHub 的 Releases 经常断，所以检查更新和下载直链都按这一项拼 URL。
     */
    var updateSource: String
        get() = sp.getString(KEY_SOURCE, "auto") ?: "auto"
        set(value) = sp.edit { putString(KEY_SOURCE, value) }

    /**
     * 冷启动是否回到上次退出时的界面。
     *
     * 默认**关**：手表每次抬腕进 App 都想从首页开始，而不是被丢回上次没听完的歌词页。
     * 留着开关是因为调试时它有用（复现某个界面的问题可以直接落回那一页）。
     */
    var restoreOnLaunch: Boolean
        get() = sp.getBoolean(KEY_RESTORE, false)
        set(value) = sp.edit { putBoolean(KEY_RESTORE, value) }

    /**
     * 开发者模式是否已解锁（关于页连点版本号 5 次）。
     *
     * 存下来是为了「不用每次重装都再点一遍」，而不是为了安全 —— 这个 App 没有
     * 需要防的用户，解锁后也只是多两个入口。
     */
    var devUnlocked: Boolean
        get() = sp.getBoolean(KEY_DEV, false)
        set(value) = sp.edit { putBoolean(KEY_DEV, value) }

    fun clear() = sp.edit { clear() }

    companion object {
        private const val KEY_COOKIE = "cookie"
        private const val KEY_QUALITY = "quality"
        private const val KEY_QUALITY_APPLIED = "quality_applied"
        private const val KEY_UID = "uid"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_AVATAR = "avatar"
        private const val KEY_UI_SCALE = "ui_scale"
        private const val KEY_AUTO_FIT = "auto_fit"
        private const val KEY_EDGE = "edge_inset"
        private const val KEY_LIST_IMAGES = "list_images"
        private const val KEY_TERMS = "terms_version"
        private const val KEY_PLAY_MODE = "play_mode"
        private const val KEY_RECENT = "recent_played"
        /** 最近播放条数上限；一行一首，40 条也就 2KB 上下 */
        private const val RECENT_MAX = 40
        private const val KEY_NAV = "nav_history"
        private const val KEY_RECENT_KEYS = "recent_keys"
        private const val KEY_DEV = "dev_unlocked"
        private const val KEY_RESTORE = "restore_on_launch"
        private const val KEY_SOURCE = "update_source"

        /** 协议版本：改这里就会让所有用户重新确认一次 */
        const val TERMS_VERSION = 1

        val QUALITY_LABELS: Map<String, String> = linkedMapOf(
            "standard" to "标准 128k",
            "higher" to "较高 192k",
            "exhigh" to "极高 320k",
            "lossless" to "无损",
            "hires" to "Hi-Res",
        )
    }
}
