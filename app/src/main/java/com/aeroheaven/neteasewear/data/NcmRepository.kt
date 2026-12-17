package com.aeroheaven.neteasewear.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 网易云接口仓储层。
 *
 * 所有方法都会切到 [Dispatchers.IO]，因为 Rust 侧是同步阻塞实现。
 */
class NcmRepository(private val prefs: Prefs) {

    companion object {
        /**
         * Releases 接口与镜像前缀。
         *
         * 镜像实测过几个：`ghproxy.net` 对 API 返回 403、`ghfast.top` / `mirror.ghproxy.com`
         * 直接超时，只有 gh-proxy.org 的 API 与下载都能通，所以内置它一个，
         * 并保留「仅直连 / 仅镜像 / 自动」三档让用户按网络情况切。
         */
        private const val UPDATE_API =
            "https://api.github.com/repos/aeroheaven/netease-wear-music/releases/latest"
        const val MIRROR_PREFIX = "https://gh-proxy.org/"

        /** 取不到地址时的降档顺序 */
        private val QUALITY_FALLBACK = mapOf(
            "hires" to listOf("lossless", "exhigh", "standard"),
            "lossless" to listOf("exhigh", "standard"),
            "exhigh" to listOf("higher", "standard"),
            "higher" to listOf("standard"),
        )
    }

    /**
     * 诊断输出。由界面层注入（见 NcmApp），这样 data 包不会反向依赖 ui 包。
     *
     * 接口耗时是排查卡顿的第一现场：哪个 action 跑了 800ms、哪个在批量报 -462，
     * 有了这行就有答案。
     */
    var trace: (level: String, tag: String, msg: String) -> Unit = { _, _, _ -> }

    // ------------------------------------------------------------------ 基础

    private fun unwrap(result: JSONObject): JSONObject {
        if (!result.optBoolean("ok")) {
            throw NcmException(result.optString("error", "请求失败"))
        }
        return result.optJSONObject("data") ?: JSONObject()
    }

    private suspend fun call(method: String, block: JSONObject.() -> Unit = {}): JSONObject =
        withContext(Dispatchers.IO) {
            val started = android.os.SystemClock.elapsedRealtime()
            val result = runCatching { unwrap(NcmBridge.call(method, JSONObject().apply(block))) }
            val cost = android.os.SystemClock.elapsedRealtime() - started
            result.onSuccess {
                trace("I", "net", "$method ${cost}ms")
                if (cost >= 1200) trace("W", "net", "$method 偏慢 ${cost}ms")
            }.onFailure {
                trace("E", "net", "$method 失败 ${cost}ms ${it.message}")
            }
            result.getOrThrow()
        }

    private fun code(data: JSONObject): Int = data.optInt("code", 200)

    private fun requireOk(data: JSONObject) {
        val code = code(data)
        if (code == 200) return
        throw NcmException(
            when (code) {
                301 -> "账号未登录"
                400 -> "请求参数错误"
                502 -> "账号或密码错误"
                -460 -> "触发风控，请稍后再试"
                -462 -> "需要完成安全验证（可改用验证码登录）"
                8810 -> "需要完成验证码校验"
                else -> data.optString("message").ifBlank { "接口返回 $code" }
            },
        )
    }

    // ------------------------------------------------------------------ 登录态

    /** 启动时恢复登录态，返回是否已登录 */
    suspend fun init(): Boolean = withContext(Dispatchers.IO) {
        val data = unwrap(
            NcmBridge.call("init", JSONObject().put("cookie", prefs.cookie)),
        )
        data.optBoolean("loggedIn")
    }

    suspend fun isLoggedIn(): Boolean = withContext(Dispatchers.IO) {
        unwrap(NcmBridge.call("isLoggedIn")).optBoolean("loggedIn")
    }

    private suspend fun syncCookie() {
        val data = unwrap(NcmBridge.call("getCookie"))
        prefs.cookie = data.optString("cookie")
    }

    /** 手机号 + 密码登录 */
    suspend fun login(phone: String, password: String, countryCode: String = "86") {
        val data = call("login") {
            put("phone", phone)
            put("password", password)
            put("countryCode", countryCode)
        }
        requireOk(data)
        syncCookie()
        refreshProfile()
    }

    /**
     * 邮箱 + 密码登录。
     *
     * 复用 Rust 的 `login` 方法：它看到 `phone` 为空就会走 `login_email`。
     */
    suspend fun loginEmail(email: String, password: String) {
        val data = call("login") {
            put("email", email.trim())
            put("password", password)
        }
        requireOk(data)
        syncCookie()
        refreshProfile()
    }

    /** 直接粘贴 cookie 登录 */
    suspend fun loginWithCookie(raw: String) {
        val cookie = raw.trim()
        require(cookie.contains("MUSIC_U")) { "Cookie 必须包含 MUSIC_U 字段" }
        call("setCookie") { put("cookie", cookie) }
        prefs.cookie = cookie
        refreshProfile()
    }

    suspend fun sendCaptcha(phone: String, countryCode: String = "86") {
        val data = call("sendCaptcha") {
            put("phone", phone)
            put("countryCode", countryCode)
        }
        requireOk(data)
    }

    suspend fun loginWithCaptcha(phone: String, captcha: String, countryCode: String = "86") {
        val data = call("loginCaptcha") {
            put("phone", phone)
            put("captcha", captcha)
            put("countryCode", countryCode)
        }
        requireOk(data)
        syncCookie()
        refreshProfile()
    }

    /** 申请一个扫码登录用的 unikey */
    suspend fun qrCreate(): String {
        val data = call("qrCreate")
        requireOk(data)
        return data.optString("unikey").ifBlank { throw NcmException("没能拿到二维码 key") }
    }

    /**
     * 轮询扫码状态。
     *
     * 返回 800 过期 / 801 等待扫码 / 802 已扫码待确认 / 803 登录成功。
     * 803 时会自动同步 cookie 与账号信息。
     */
    suspend fun qrCheck(key: String): Int {
        val data = call("qrCheck") { put("key", key) }
        val code = data.optInt("code", 801)
        if (code == 803) {
            syncCookie()
            refreshProfile()
        }
        return code
    }

    suspend fun logout() {
        runCatching { call("logout") }
        prefs.clear()
    }

    suspend fun refreshProfile(): Profile? {
        val data = runCatching { call("account") }.getOrNull() ?: return null
        val profile = data.optJSONObject("profile") ?: return null
        val result = Profile(
            uid = profile.optLong("userId").toString(),
            nickname = profile.optString("nickname"),
            avatar = profile.optString("avatarUrl"),
        )
        if (result.uid.isNotBlank() && result.uid != "0") {
            prefs.uid = result.uid
        }
        prefs.nickname = result.nickname
        prefs.avatar = result.avatar
        return result
    }

    // ------------------------------------------------------------------ 歌单

    suspend fun userPlaylists(uid: String = prefs.uid): List<Playlist> {
        val data = call("userPlaylists") { put("uid", uid) }
        requireOk(data)
        val array = data.optJSONArray("playlist") ?: return emptyList()
        return array.toPlaylists()
    }

    suspend fun recommendPlaylists(): List<Playlist> {
        val data = call("recommendPlaylists")
        requireOk(data)
        return data.optJSONArray("recommend")?.toPlaylists().orEmpty()
    }

    suspend fun playlistDetail(id: Long): Pair<Playlist, List<Song>> {
        val data = call("playlistDetail") { put("id", id.toString()) }
        requireOk(data)
        val playlist = data.optJSONObject("playlist") ?: throw NcmException("歌单不存在")
        val meta = Playlist(
            id = playlist.optLong("id"),
            name = playlist.optString("name", "歌单"),
            cover = playlist.optString("coverImgUrl").ifBlank { playlist.optString("picUrl") },
            trackCount = playlist.optInt("trackCount"),
            creator = playlist.optJSONObject("creator")?.optString("nickname").orEmpty(),
        )
        return meta to (playlist.optJSONArray("tracks")?.toSongs() ?: emptyList())
    }

    // ------------------------------------------------------------------ 歌曲

    suspend fun recommendSongs(): List<Song> {
        val data = call("recommendSongs")
        requireOk(data)
        val daily = data.optJSONObject("data")?.optJSONArray("dailySongs")
        return daily?.toSongs() ?: emptyList()
    }

    suspend fun search(keyword: String, offset: Int = 0, limit: Int = 50): List<Song> {
        val data = call("search") {
            put("keyword", keyword)
            put("offset", offset)
            put("limit", limit)
        }
        requireOk(data)
        return data.optJSONObject("result")?.optJSONArray("songs")?.toSongs() ?: emptyList()
    }

    /**
     * 批量取播放地址。
     * 返回 `songId -> url`，无法播放（VIP / 下架）的歌曲不会出现在结果里。
     */
    suspend fun songUrls(
        ids: List<Long>,
        quality: String = prefs.quality,
    ): Map<Long, String> {
        if (ids.isEmpty()) return emptyMap()
        // 非会员选了无损 / Hi-Res 时会全部拿不到地址，按档位往下退，
        // 至少让用户能听到声音，而不是直接报「没有可播放的歌曲」
        val ladder = buildList {
            add(quality)
            QUALITY_FALLBACK[quality]?.let { addAll(it) }
        }.distinct()
        var last: Map<Long, String> = emptyMap()
        for (level in ladder) {
            last = requestUrls(ids, level)
            if (last.isNotEmpty()) {
                if (level != quality) prefs.qualityApplied = level
                return last
            }
        }
        prefs.qualityApplied = ladder.last()
        return last
    }

    private suspend fun requestUrls(ids: List<Long>, quality: String): Map<Long, String> {
        val data = call("songUrl") {
            put("ids", JSONArray(ids))
            put("quality", quality)
        }
        requireOk(data)
        val array = data.optJSONArray("data") ?: return emptyMap()
        val result = LinkedHashMap<Long, String>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val url = item.optString("url")
            if (url.isNotBlank() && !url.equals("null", true)) {
                result[item.optLong("id")] = url
            }
        }
        return result
    }

    suspend fun lyric(id: Long): Lyric {
        val data = call("lyric") { put("id", id.toString()) }
        requireOk(data)
        return Lyric(
            lrc = data.optJSONObject("lrc")?.optString("lyric").orEmpty(),
            translation = data.optJSONObject("tlyric")?.optString("lyric").orEmpty(),
        )
    }

    suspend fun like(id: Long, like: Boolean) {
        val data = call("like") {
            put("id", id.toString())
            put("like", like)
        }
        requireOk(data)
    }

    /**
     * 歌曲评论。
     *
     * @return 热门评论在前（[Comment.hot] = true），随后是最新评论
     */
    /**
     * 「我喜欢的音乐」的 songId 集合。
     *
     * 接口在不同版本里返回 `ids:[...]` 或 `songs:[{id:...}]`，两种都认。
     * 失败时抛异常，由调用方决定是否保留旧数据。
     */
    suspend fun likedIds(uid: String = prefs.uid): Set<Long> {
        val data = call("likedSongs") { put("uid", uid) }
        requireOk(data)
        // 三种历史形态都认：ids:[123]、likes:[{id:123}]、songs:[{id:123}]
        val out = HashSet<Long>()
        data.optJSONArray("ids")?.let { array ->
            for (i in 0 until array.length()) {
                val value = array.opt(i)
                val id = (value as? Number)?.toLong() ?: value?.toString()?.toLongOrNull() ?: 0L
                if (id > 0L) out += id
            }
        }
        for (key in arrayOf("likes", "songs")) {
            val array = data.optJSONArray(key) ?: continue
            for (i in 0 until array.length()) {
                // likes 里是 {id: songId}，songs 里是完整歌曲对象
                val item = array.optJSONObject(i) ?: continue
                val id = item.optLong("id")
                if (id > 0L) out += id
            }
        }
        return out
    }

    /**
     * 检查 GitHub Releases 的最新版本。
     *
     * 走 Rust 的 `fetchBytes` 而不是 HttpURLConnection：那条路用的是内置根证书，
     * 不受杂牌固件信任库 / 代理篡改的影响。这个请求与网易无关，不带 cookie。
     *
     * [source] 为 `auto` 时先试直连、失败再试镜像；返回里 [UpdateInfo.via] 说明这次
     * 实际走的是哪条，界面要显示出来（不然用户不知道直链能不能下载）。
     */
    suspend fun latestRelease(currentVersion: String, source: String = "auto"): UpdateInfo {
        val urls = when (source) {
            "direct" -> listOf(UPDATE_API)
            "mirror" -> listOf(MIRROR_PREFIX + UPDATE_API)
            else -> listOf(UPDATE_API, MIRROR_PREFIX + UPDATE_API)
        }
        var lastError = "无可用源"
        for (url in urls) {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { NcmBridge.fetchBytes(url) }.getOrNull()
            }
            if (bytes == null || bytes.isEmpty()) {
                lastError = "无响应"
                continue
            }
            val root = runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull()
            if (root == null || !root.has("tag_name")) {
                // 镜像被劫持 / 返回限流页时会走到这里，把开头记下来才好判断
                lastError = "返回异常 ${String(bytes, Charsets.UTF_8).take(48)}"
                continue
            }
            val mirror = url.startsWith(MIRROR_PREFIX)
            val tag = root.optString("tag_name").removePrefix("v")
            var apk = ""
            var apkBytes = 0L
            root.optJSONArray("assets")?.let { assets ->
                for (i in 0 until assets.length()) {
                    val item = assets.optJSONObject(i) ?: continue
                    if (item.optString("name").endsWith(".apk")) {
                        apk = item.optString("browser_download_url")
                        // API 给的 size 是校验「下完没有」最省事的方式
                        apkBytes = item.optLong("size")
                        break
                    }
                }
            }
            if (apk.isNotBlank() && mirror) apk = MIRROR_PREFIX + apk
            val notes = root.optString("body")
                .lines()
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .joinToString(" ")
                .take(200)
            return UpdateInfo(
                latest = tag,
                hasUpdate = tag.isNotBlank() && versionGreater(tag, currentVersion),
                apkUrl = apk,
                notes = notes,
                via = if (mirror) "镜像" else "直连",
            )
        }
        throw NcmException("检查失败：${urls.size} 个源都没通（$lastError）")
    }

    /** 逐段数字比较：1.9.12 > 1.9.9 */
    private fun versionGreater(a: String, b: String): Boolean {
        val left = a.removePrefix("v").split('.').map { it.trim().toIntOrNull() ?: 0 }
        val right = b.removePrefix("v").split('.').map { it.trim().toIntOrNull() ?: 0 }
        val size = maxOf(left.size, right.size)
        for (i in 0 until size) {
            val l = left.getOrElse(i) { 0 }
            val r = right.getOrElse(i) { 0 }
            if (l != r) return l > r
        }
        return false
    }

    suspend fun comments(songId: Long, offset: Int = 0, limit: Int = 30): List<Comment> {
        val data = call("comments") {
            put("id", songId.toString())
            put("offset", offset)
            put("limit", limit)
        }
        requireOk(data)
        val result = ArrayList<Comment>()
        data.optJSONArray("hotComments")?.toComments(hot = true, into = result)
        // 同一条热评也会出现在「最新评论」里，不去重会让 LazyColumn 撞到重复 key 直接崩
        val known = result.mapTo(HashSet()) { it.id }
        data.optJSONArray("comments")?.toComments(hot = false, into = result, skipIds = known)
        return result
    }

    /**
     * 心动模式：以当前歌曲为种子，返回一批推荐歌曲。
     *
     * 需要所在歌单 id 做上下文，传 0 时接口常返回空数组。
     */
    suspend fun heartMode(songId: Long, playlistId: Long = 0L, count: Int = 20): List<Song> {
        val data = call("heartMode") {
            put("id", songId.toString())
            put("playlistId", playlistId.toString())
            put("count", count)
        }
        requireOk(data)
        val array = data.optJSONArray("data") ?: return emptyList()
        val picked = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                // 这个接口的条目形态不统一：有的直接是歌曲对象，
                // 有的把歌藏在 song / simpleSong 里，有的干脆只给一个 id
                val node = when {
                    item.has("name") -> item
                    item.optJSONObject("song") != null -> item.optJSONObject("song")
                    item.optJSONObject("simpleSong") != null -> item.optJSONObject("simpleSong")
                    else -> null
                }
                val song = node?.toSongOrNull()
                if (song != null) {
                    add(song)
                } else {
                    val id = item.optLong("songId").takeIf { it > 0L } ?: item.optLong("id")
                    if (id > 0L) add(Song(id = id, name = "", artist = "", album = "", cover = "", durationMs = 0))
                }
            }
        }
        if (picked.isEmpty()) return emptyList()
        // 只要有任何一条缺名字 / 缺封面 / 缺时长，就用歌曲详情接口整体补一次
        val incomplete = picked.any { it.name.isBlank() || it.cover.isBlank() || it.durationMs <= 0L }
        return if (incomplete) {
            detailSongs(picked.map { it.id }).ifEmpty { picked }
        } else {
            picked
        }
    }

    /**
     * 用 `/weapi/v3/song/detail` 批量补全歌曲信息。
     *
     * 返回顺序按传入 id 的顺序，接口里缺的 id 直接跳过。
     */
    suspend fun detailSongs(ids: List<Long>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val data = runCatching {
            call("songDetail") { put("ids", JSONArray(ids)) }
        }.getOrNull() ?: return emptyList()
        val songs = data.optJSONArray("songs") ?: return emptyList()
        val byId = HashMap<Long, Song>(songs.length())
        for (i in 0 until songs.length()) {
            val item = songs.optJSONObject(i) ?: continue
            item.toSongOrNull()?.let { byId[it.id] = it }
        }
        return ids.mapNotNull { byId[it] }
    }

    /** 歌手热门歌曲 */
    suspend fun artistSongs(id: Long): List<Song> {
        val data = call("artistSongs") { put("id", id.toString()) }
        requireOk(data)
        // 新端点 `v1/artist/songs` 返回 songs，老的 `v1/artist/{id}` 返回 hotSongs，
        // Rust 侧两条都会试，这里两个都认
        val array = data.optJSONArray("songs") ?: data.optJSONArray("hotSongs")
        return array?.toSongs().orEmpty()
    }

    /** 专辑曲目 */
    suspend fun albumSongs(id: Long): List<Song> {
        val data = call("album") { put("id", id.toString()) }
        requireOk(data)
        return data.optJSONArray("songs")?.toSongs().orEmpty()
    }

    /**
     * 分类搜索。type：1 单曲 / 1000 歌单 / 100 歌手 / 10 专辑
     */
    suspend fun searchType(keyword: String, type: Int = 1, limit: Int = 30): SearchResult {
        val data = call("searchType") {
            put("keyword", keyword)
            put("type", type)
            put("limit", limit)
        }
        requireOk(data)
        val result = data.optJSONObject("result") ?: return SearchResult()
        return SearchResult(
            songs = result.optJSONArray("songs")?.toSongs().orEmpty(),
            playlists = result.optJSONArray("playlists")?.toPlaylists().orEmpty(),
            artists = result.optJSONArray("artists")?.toArtists().orEmpty(),
            albums = result.optJSONArray("albums")?.toAlbums().orEmpty(),
        )
    }

    /**
     * 我的音乐云盘。
     *
     * 接口返回的 `simpleSong` 是完整歌曲对象（含 `ar` / `al` / `dt`），优先用它；
     * 老数据只有 `songId/songName/artist/album` 时退化构造，至少能播。
     */
    suspend fun cloudSongs(limit: Int = 100): List<Song> {
        val data = call("userCloud") { put("limit", limit) }
        requireOk(data)
        val array = data.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val simple = item.optJSONObject("simpleSong")
                if (simple != null) {
                    add(simple.toSong())
                    continue
                }
                val id = item.optLong("songId")
                if (id == 0L) continue
                add(
                    Song(
                        id = id,
                        name = item.optString("songName", "云盘歌曲"),
                        artist = item.optString("artist").ifBlank { "未知歌手" },
                        album = item.optString("album").orEmpty(),
                        cover = "",
                        durationMs = item.optLong("duration") * 1000,
                    ),
                )
            }
        }
    }

    /** 搜索热榜关键词（`/weapi/hotsearchlist/get`，返回 `{data:[{searchWord,...}]}`） */
    suspend fun searchHot(): List<String> {
        val data = call("searchHot")
        requireOk(data)
        val array = data.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val word = array.optJSONObject(i)?.optString("searchWord").orEmpty()
                if (word.isNotBlank()) add(word)
            }
        }
    }

    // ---------------------------------------------------------- 评论写操作

    /** 点赞 / 取消点赞某条评论 */
    suspend fun commentLike(songId: Long, commentId: Long, like: Boolean) {
        val data = call("commentLike") {
            put("id", songId.toString())
            put("commentId", commentId.toString())
            put("like", like)
        }
        requireOk(data)
    }

    /** 发表评论 */
    suspend fun commentAdd(songId: Long, content: String) {
        val data = call("commentAdd") {
            put("id", songId.toString())
            put("content", content)
        }
        requireOk(data)
    }

    /** 回复某条评论 */
    suspend fun commentReply(songId: Long, commentId: Long, content: String) {
        val data = call("commentReply") {
            put("id", songId.toString())
            put("commentId", commentId.toString())
            put("content", content)
        }
        requireOk(data)
    }

    /** 删除自己发的评论 */
    suspend fun commentDelete(songId: Long, commentId: Long) {
        val data = call("commentDelete") {
            put("id", songId.toString())
            put("commentId", commentId.toString())
        }
        requireOk(data)
    }

    /**
     * 某条评论的回复列表。
     *
     * `/weapi/resource/comment/floor/get` 的返回是 `{code, data:{comments:[...]}}`，
     * 与主评论列表的 `{hotComments, comments}` 结构不同，这里兼容两种。
     */
    suspend fun commentFloor(songId: Long, parentId: Long, limit: Int = 30): List<Comment> {
        val data = call("commentFloor") {
            put("id", songId.toString())
            put("parentId", parentId.toString())
            put("limit", limit)
            put("time", -1)
        }
        requireOk(data)
        val inner = data.optJSONObject("data") ?: data
        val array = inner.optJSONArray("comments") ?: return emptyList()
        val result = ArrayList<Comment>(array.length())
        array.toComments(hot = false, into = result)
        return result
    }

    /**
     * 听歌上报（`/weapi/feedback/weblog`）。
     *
     * @param playedSeconds 实际播放秒数，网易云按这个统计听歌排行
     */
    suspend fun scrobble(id: Long, sourceId: String = "", playedSeconds: Long = 0L) {
        runCatching {
            call("scrobble") {
                put("id", id.toString())
                put("sourceId", sourceId)
                put("time", playedSeconds.coerceAtLeast(0L))
            }
        }
    }
}

// ---------------------------------------------------------------------- 解析

private fun JSONArray.toPlaylists(): List<Playlist> = buildList {
    for (i in 0 until length()) {
        val item = optJSONObject(i) ?: continue
        add(
            Playlist(
                id = item.optLong("id"),
                name = item.optString("name", "未命名歌单"),
                // 字段名随接口不同：
                //   推荐歌单 /weapi/v1/discovery/recommend/resource → picUrl
                //   用户歌单 /weapi/user/playlist                   → coverImgUrl
                //   歌单详情 /api/v6/playlist/detail                → coverImgUrl
                cover = item.optString("coverImgUrl")
                    .ifBlank { item.optString("picUrl") }
                    .ifBlank { item.optString("coverUrl") },
                trackCount = item.optInt("trackCount"),
                playCount = item.optLong("playCount"),
                creator = item.optJSONObject("creator")?.optString("nickname").orEmpty(),
            ),
        )
    }
}

private fun JSONArray.toSongs(): List<Song> = buildList {
    for (i in 0 until length()) {
        val item = optJSONObject(i) ?: continue
        add(item.toSong())
    }
}

private fun JSONObject.toSong(): Song = toSongOrNull() ?: Song(
    id = 0L,
    name = "未知歌曲",
    artist = "未知歌手",
    album = "",
    cover = "",
    durationMs = 0L,
)

/**
 * 各种接口里的「歌曲对象」字段名并不统一：
 * 列表类用 `ar` / `al` / `dt`，详情类偶尔用 `artists` / `album` / `duration`，
 * 云盘用 `simpleSong`。这里一次性兼容，界面层就不会出现「只有 id 没有名字」。
 */
private fun JSONObject.toSongOrNull(): Song? {
    val id = optLong("id").takeIf { it > 0L } ?: optLong("songId").takeIf { it > 0L } ?: return null
    val arArray = optJSONArray("ar") ?: optJSONArray("artists")
    val artists = arArray?.let { array ->
        (0 until array.length())
            .mapNotNull { array.optJSONObject(it)?.optString("name") }
            .filter { it.isNotBlank() }
    }.orEmpty()
    val album = optJSONObject("al") ?: optJSONObject("album")
    // 时长：dt 是毫秒；duration 在部分接口里是秒
    val duration = optLong("dt").takeIf { it > 0L }
        ?: optLong("duration").takeIf { it > 0L }?.let { if (it < 100_000L) it * 1000 else it }
        ?: 0L
    val name = optString("name").ifBlank { optString("songName") }
    return Song(
        id = id,
        name = name.ifBlank { "未知歌曲" },
        artist = (if (artists.isEmpty()) optString("artists") else artists.joinToString("/"))
            .ifBlank { optString("artist").ifBlank { "未知歌手" } },
        album = album?.optString("name").orEmpty().ifBlank { optString("albumName") },
        cover = album?.optString("picUrl").orEmpty()
            .ifBlank { optString("cover") }
            .ifBlank { album?.optJSONObject("pic")?.optString("picUrl").orEmpty() },
        artistId = arArray?.optJSONObject(0)?.optLong("id") ?: 0L,
        albumId = album?.optLong("id") ?: 0L,
        durationMs = duration,
        fee = optInt("fee"),
    )
}

private fun JSONArray.toArtists(): List<Artist> = buildList {
    for (i in 0 until length()) {
        val item = optJSONObject(i) ?: continue
        val id = item.optLong("id")
        if (id == 0L) continue
        add(
            Artist(
                id = id,
                name = item.optString("name", "未知歌手"),
                cover = item.optString("picUrl")
                    .ifBlank { item.optString("img1v1Url") },
            ),
        )
    }
}

private fun JSONArray.toAlbums(): List<Album> = buildList {
    for (i in 0 until length()) {
        val item = optJSONObject(i) ?: continue
        val id = item.optLong("id")
        if (id == 0L) continue
        add(
            Album(
                id = id,
                name = item.optString("name", "未知专辑"),
                artist = item.optJSONObject("artist")?.optString("name")
                    ?: item.optJSONArray("artists")?.optJSONObject(0)?.optString("name").orEmpty(),
                cover = item.optString("picUrl"),
            ),
        )
    }
}

private fun JSONArray.toComments(
    hot: Boolean,
    into: MutableList<Comment>,
    skipIds: Set<Long> = emptySet(),
) {
    for (i in 0 until length()) {
        val item = optJSONObject(i) ?: continue
        if (item.optLong("commentId") in skipIds) continue
        val user = item.optJSONObject("user")
        val beReplied = item.optJSONArray("beReplied")?.optJSONObject(0)
            ?.optJSONObject("user")?.optString("nickname")
        into.add(
            Comment(
                id = item.optLong("commentId"),
                nickname = user?.optString("nickname").orEmpty().ifBlank { "匿名用户" },
                avatar = user?.optString("avatarUrl").orEmpty(),
                content = item.optString("content"),
                likedCount = item.optInt("likedCount"),
                liked = item.optBoolean("liked", false),
                userId = user?.optLong("userId") ?: 0L,
                time = item.optLong("time"),
                hot = hot,
                replyTo = beReplied?.takeIf { it.isNotBlank() },
            ),
        )
    }
}
