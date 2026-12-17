package com.aeroheaven.neteasewear.ui

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aeroheaven.neteasewear.data.NcmBridge
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.player.PlayerHolder
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 开发者模式的 HTTP 调试服务。
 *
 * 为什么自己做服务端而不是「上传到某个地方」：手表在用户手上，我在这头，
 * 中间没有任何通道；把当前状态做成一个 JSON 接口，用户只要给我一个能访问到的地址
 * （同一局域网直接访问，或 `adb forward tcp:8777 tcp:8777` 之后访问 localhost），
 * 我就能像连真机 logcat 一样反复读实时状态，而不用来回截图。
 *
 * 只在开发者模式里显式开启，默认关闭；不写文件、不落盘、不含 cookie 原文。
 */
object DevServer {

    private const val JSON = "application/json; charset=utf-8"
    private const val TEXT = "text/plain; charset=utf-8"

    /**
     * 禁止远程调用的方法。
     *
     * `fetchBytes` 能抓任意 URL（等于把表变成代理），`getCookie` / `setCookie` / 登录类
     * 方法能读或改凭据，`init` / `logout` 会动登录态 —— 调试用不上，一律挡掉。
     */
    private val BLOCKED = setOf(
        "fetchBytes", "getCookie", "setCookie", "init", "logout",
        "login", "loginCaptcha", "sendCaptcha",
    )

    /** 返回里出现这些字段名就替换成 ***，避免把凭据顺着调试接口送出去 */
    private val SENSITIVE = setOf("token", "tokenExpire", "tokenexpity", "cookie", "password", "pwd", "mobile", "phone")

    var running by mutableStateOf(false)
        private set

    var port by mutableStateOf(8777)
        private set

    var lastError by mutableStateOf<String?>(null)
        private set

    /** 被访问次数，用来确认「对面真的连上了」 */
    var hits by mutableIntStateOf(0)
        private set

    var lastPath by mutableStateOf("")
        private set

    private var prefs: Prefs? = null
    private var app: Context? = null
    private var server: ServerSocket? = null

    /** 在应用启动时注入：状态 JSON 要读登录态与音质，IP 要读 WifiManager */
    fun attach(target: Prefs, context: Context) {
        prefs = target
        app = context.applicationContext
    }

    fun start(onPort: Int = port) {
        if (running) return
        port = onPort
        lastError = null
        running = true
        val thread = Thread {
            try {
                val opened = ServerSocket(onPort, 4, InetAddress.getByName("0.0.0.0"))
                server = opened
                DebugLog.i("dev", "调试服务启动 :$onPort")
                while (running) {
                    val socket = try {
                        opened.accept()
                    } catch (_: Throwable) {
                        break
                    }
                    try {
                        socket.use { handle(it) }
                    } catch (t: Throwable) {
                        DebugLog.w("dev", "连接中断 ${t.message}")
                    }
                }
                runCatching { opened.close() }
            } catch (t: Throwable) {
                lastError = t.message ?: "启动失败"
                DebugLog.e("dev", "调试服务启动失败 ${t.message}")
            } finally {
                running = false
                server = null
            }
        }
        thread.isDaemon = true
        thread.name = "ncm-dev-server"
        thread.start()
    }

    fun stop() {
        if (!running) return
        running = false
        // accept 是阻塞的，自己敲一下自己让它立刻返回
        runCatching { java.net.Socket("127.0.0.1", port).close() }
        runCatching { server?.close() }
        DebugLog.i("dev", "调试服务已停止")
    }

    private fun handle(socket: java.net.Socket) {
        val input = socket.getInputStream().bufferedReader()
        val requestLine = input.readLine() ?: return
        // 把请求头读完，否则客户端可能认为没发完
        while (true) {
            val line = input.readLine() ?: break
            if (line.isEmpty()) break
        }
        val parts = requestLine.split(' ')
        val target = parts.getOrNull(1).orEmpty()
        val path = target.substringBefore('?')
        val query = parseQuery(target.substringAfter('?', ""))
        hits++
        lastPath = target
        val (body, type) = when {
            path == "/ping" -> "pong ${DebugLog.versionName} ${android.os.SystemClock.elapsedRealtime()}" to TEXT
            path == "/logs" -> DebugLog.dump(query["grep"], query["limit"]?.toIntOrNull() ?: 400) to TEXT
            path == "/call" -> callApi(query) to JSON
            // 远程开关帧率采样：调试时我自己开、自己读结果，不用来回让人点屏幕
            path == "/perf" -> {
                val want = query["on"] == "1"
                PerfProbe.enabled = want
                DebugLog.i("dev", "远程设置帧率采样 on=$want")
                "sampling=$want ${PerfProbe.summary()}" to TEXT
            }

            path == "/logclear" -> {
                DebugLog.clear()
                "cleared" to TEXT
            }

            else -> statusJson() to JSON
        }
        val bytes = body.toByteArray()
        val out = socket.getOutputStream()
        out.write(
            (
                "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: $type\r\n" +
                    "Content-Length: ${bytes.size}\r\n" +
                    // 带上 CORS，手机浏览器里开个页面也能直接轮询
                    "Access-Control-Allow-Origin: *\r\n" +
                    "Cache-Control: no-store\r\n" +
                    "Connection: close\r\n\r\n"
                ).toByteArray(),
        )
        out.write(bytes)
        out.flush()
    }

    /**
     * 远程调用核心接口，返回**原始 JSON**（脱敏后）。
     *
     * 这是整个调试服务里最有用的一条：接口到底返回什么、字段叫什么、是不是被风控，
     * 我自己 curl 一下就知道，不用来回让你截图。
     *
     * 因此刻意排除掉能读走凭据、或能被当成通用 HTTP 代理的方法。
     */
    private fun callApi(query: Map<String, String>): String {
        val method = query["method"].orEmpty()
        if (method.isBlank()) return """{"error":"用法 /call?method=recommendSongs&args={...}"}"""
        if (method in BLOCKED) {
            DebugLog.w("dev", "拒绝调用 $method")
            return """{"error":"$method 不允许远程调用（涉及凭据或任意 URL 抓取）"}"""
        }
        val args = runCatching { JSONObject(urlDecode(query["args"].orEmpty())) }.getOrElse { JSONObject() }
        val started = android.os.SystemClock.elapsedRealtime()
        val result = runCatching { NcmBridge.call(method, args) }
        val cost = android.os.SystemClock.elapsedRealtime() - started
        DebugLog.i("dev", "远程调用 $method ${cost}ms args=$args")
        return result.map { sanitize(it) }
            .getOrElse { """{"error":"${it.message?.replace("\"", "'")}","ms":$cost}""" }
            .toString()
    }

    private fun parseQuery(raw: String): Map<String, String> =
        raw.split('&').mapNotNull { pair ->
            if (pair.isBlank()) return@mapNotNull null
            val key = pair.substringBefore('=')
            key to urlDecode(pair.substringAfter('=', ""))
        }.toMap()

    private fun urlDecode(value: String): String = runCatching {
        java.net.URLDecoder.decode(value, "UTF-8")
    }.getOrDefault(value)

    /** 递归抹掉凭据类字段，避免调试接口把 token / cookie 送出去 */
    private fun sanitize(value: Any?): Any? = when (value) {
        is JSONObject -> {
            val out = JSONObject()
            for (key in value.keys()) {
                val child = value.opt(key)
                if (key.lowercase() in SENSITIVE) out.put(key, "***") else out.put(key, sanitize(child))
            }
            out
        }

        is org.json.JSONArray -> {
            val out = JSONArray()
            for (i in 0 until value.length()) out.put(sanitize(value.opt(i)))
            out
        }

        else -> value
    }

    /** 一次性把「我 debug 需要知道的一切」导出成 JSON */
    fun statusJson(): String {
        val state = PlayerHolder.state.value
        val stored = prefs
        return JSONObject().apply {
            put("app", JSONObject().apply {
                put("version", DebugLog.versionName)
                put("versionCode", DebugLog.versionCode)
                put("bridge", if (NcmBridge.isAvailable) "ok" else "missing")
                put("uptimeSec", DebugLog.uptimeSec())
            })
            put("device", JSONObject().apply {
                put("brand", Build.BRAND)
                put("model", Build.MODEL)
                put("android", Build.VERSION.RELEASE)
                put("sdk", Build.VERSION.SDK_INT)
                put("ip", localIp())
                put("port", port)
            })
            put("nav", JSONObject().apply {
                put("current", Nav.current.toString())
                put("depth", Nav.depth)
                put("overlay", Nav.hasOverlay)
            })
            put("account", JSONObject().apply {
                put("logged", stored?.cookie?.isNotBlank() == true)
                put("uid", stored?.uid ?: "")
                put("nickname", stored?.nickname ?: "")
                put("quality", stored?.quality ?: "")
                put("qualityApplied", stored?.qualityApplied ?: "")
                put("terms", stored?.termsAccepted == true)
            })
            put("player", JSONObject().apply {
                put("connected", state.connected)
                put("playing", state.playing)
                put("index", state.index)
                put("queue", state.queue.size)
                put("current", state.current?.name ?: "")
                put("durationMs", state.durationMs)
                put("positionMs", PlayerHolder.positionMs.value)
                put("playMode", state.playMode.name)
                put("error", state.error ?: "")
            })
            put("likes", JSONObject().apply {
                put("synced", LikesHolder.synced)
                put("count", LikesHolder.ids.size)
            })
            put("perf", JSONObject().apply {
                put("enabled", PerfProbe.enabled)
                put("frames", PerfProbe.frames)
                put("slow", PerfProbe.slow)
                put("worstMs", PerfProbe.worstMs)
                put("worstNote", PerfProbe.worstNote)
            })
            put("log", JSONObject().apply {
                put("errors", DebugLog.errorCount)
                put("entries", DebugLog.netCalls)
                val array = JSONArray()
                val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
                for (e in DebugLog.recent(150)) {
                    array.put("${time.format(Date(e.wall))} ${e.level}/${e.tag} ${e.msg}")
                }
                put("recent", array)
            })
            put("hits", hits)
        }.toString(2)
    }

    /** WiFi / 热点下的 IPv4，开发者页要显示成可访问的 URL */
    fun localIp(): String {
        // 优先取网卡（热点、以太网、USB 共享都能覆盖）
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList().flatMap { net ->
                net.inetAddresses.toList()
            }.filterIsInstance<Inet4Address>().firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress
                ?.let { return it }
        }
        val context = app ?: return ""
        runCatching {
            val wifi = context.getSystemService(WifiManager::class.java)
            val address = wifi?.connectionInfo?.ipAddress ?: 0
            if (address != 0) {
                return "%d.%d.%d.%d".format(address and 0xff, address shr 8 and 0xff, address shr 16 and 0xff, address shr 24 and 0xff)
            }
        }
        return ""
    }

    fun baseUrl(): String {
        val ip = localIp().ifBlank { "127.0.0.1" }
        return "http://$ip:$port"
    }
}
