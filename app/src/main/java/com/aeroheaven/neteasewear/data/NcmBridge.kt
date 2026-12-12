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
}
