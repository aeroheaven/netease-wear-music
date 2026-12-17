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
        val path = parts.getOrNull(1).orEmpty()
        hits++
        lastPath = path
        val body = when {
            path.startsWith("/logs") -> DebugLog.dump()
            else -> statusJson()
        }
        val contentType = if (path.startsWith("/logs")) "text/plain; charset=utf-8" else "application/json; charset=utf-8"
        val bytes = body.toByteArray()
        val out = socket.getOutputStream()
        out.write(
            (
                "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: $contentType\r\n" +
                    "Content-Length: ${bytes.size}\r\n" +
                    "Cache-Control: no-store\r\n" +
                    "Connection: close\r\n\r\n"
                ).toByteArray(),
        )
        out.write(bytes)
        out.flush()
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
