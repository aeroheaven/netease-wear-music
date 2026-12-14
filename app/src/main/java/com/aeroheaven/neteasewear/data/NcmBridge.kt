package com.aeroheaven.neteasewear.data

import android.util.Log
import androidx.annotation.Keep
import org.json.JSONObject

/**
 * Rust 核心库（`libncm_core.so`）的 JNI 桥。
 *
 * 所有接口都走 `nativeCall(method, argsJson)` 这一个入口，
 * 返回 `{"ok":true,"data":...}` 或 `{"ok":false,"error":"..."}`。
 */
@Keep
object NcmBridge {

    private const val TAG = "NcmBridge"

    private val loaded: Boolean = runCatching {
        System.loadLibrary("ncm_core")
        true
    }.getOrElse { throwable ->
        Log.e(TAG, "libncm_core 加载失败", throwable)
        false
    }

    @JvmStatic
    private external fun nativeCall(method: String, args: String): String

    val isAvailable: Boolean get() = loaded

    /** 同步调用（必须在 IO 线程） */
    fun call(method: String, args: JSONObject = JSONObject()): JSONObject {
        if (!loaded) {
            return JSONObject().put("ok", false).put("error", "Rust 核心库未加载")
        }
        return try {
            JSONObject(nativeCall(method, args.toString()))
        } catch (t: Throwable) {
            Log.e(TAG, "native 调用失败: $method", t)
            JSONObject().put("ok", false).put("error", t.message ?: "native 调用失败")
        }
    }

    /**
     * 通过 Rust 下载二进制资源（封面图）。
     *
     * 不用 `URL.openStream()`：那条路走 Android 系统栈，既受 `usesCleartextTraffic`
     * 限制（网易云图片直链是 http），又依赖设备系统信任库（魔改 ROM 上证书不全就失败）。
     */
    fun fetchBytes(url: String): ByteArray? {
        val result = call("fetchBytes", JSONObject().put("url", url))
        if (!result.optBoolean("ok")) {
            Log.w(TAG, "fetchBytes 失败: ${result.optString("error")} $url")
            return null
        }
        val b64 = result.optJSONObject("data")?.optString("b64").orEmpty()
        if (b64.isEmpty()) return null
        return runCatching { android.util.Base64.decode(b64, android.util.Base64.DEFAULT) }.getOrNull()
    }

    /** 播放器需要的 UA / Referer / Cookie */
    fun playerHeaders(): Pair<String, Map<String, String>> {
        val result = call("playerHeaders")
        if (!result.optBoolean("ok")) return DEFAULT_UA to emptyMap()
        val data = result.optJSONObject("data") ?: JSONObject()
        val ua = data.optString("userAgent").ifEmpty { DEFAULT_UA }
        val headers = LinkedHashMap<String, String>()
        data.optJSONObject("headers")?.let { obj ->
            obj.keys().forEach { key -> headers[key] = obj.optString(key) }
        }
        return ua to headers
    }

    private const val DEFAULT_UA =
        "NeteaseMusic/9.0.75(3010750) Android14;Model:Wear;AppType:android"
}
