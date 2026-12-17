package com.aeroheaven.neteasewear.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.aeroheaven.neteasewear.data.NcmBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * 应用内下载并安装更新。
 *
 * 下载本身在 Rust 侧完成，**默认多线程分段**（`core/src/api.rs` 的 `download_to`，
 * 4 段并发 + Range，服务器不支持 Range 时自动退回单线程）。这里只负责三件事：
 * 把文件放在 cacheDir、轮询进度、用 FileProvider 拉起系统安装器。
 *
 * 为什么不用系统 DownloadManager：它跑在独立进程里，读的是**设备系统信任库**，
 * 而这批杂牌固件的系统 CA 常被删减或过期（我们所有出网请求都走内置根证书就是为此）；
 * 而且镜像前缀、失败原因这些都得自己拼，用不上它的好处。
 */
object UpdateDownloader {

    enum class Phase { Idle, Running, Ready, Failed }

    var phase by mutableStateOf(Phase.Idle)
        private set

    var done by mutableLongStateOf(0L)
        private set

    var total by mutableLongStateOf(0L)
        private set

    /** 实际用的并发段数，由 Rust 回传，界面显示「N 线程」才是真的 */
    var parts by mutableIntStateOf(1)
        private set

    var message by mutableStateOf<String?>(null)
        private set

    private var file: File? = null
    private var job: Job? = null

    val progress: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f

    /** 已下载 / 总大小的短文本，例如 `12.4/19.5MB` */
    fun sizeLabel(): String = "${mb(done)}/${mb(if (total > 0) total else 1L)}MB"

    private fun mb(bytes: Long): String = "%.1f".format(bytes / 1024.0 / 1024.0)

    /**
     * 开始下载。[scope] 用界面层的作用域，退出关于页不会中断（object 持有 Job），
     * 但重进页面还能看到进度。
     */
    fun start(
        context: Context,
        url: String,
        version: String,
        expectedBytes: Long,
    ) {
        if (phase == Phase.Running) return
        if (url.isBlank()) {
            phase = Phase.Failed
            message = "这个版本没有可用的安装包地址"
            return
        }
        val target = File(context.cacheDir, "update-$version.apk")
        cleanupOld(context, target.name)
        file = target
        phase = Phase.Running
        message = null
        done = 0L
        total = expectedBytes
        parts = 1
        DebugLog.i("update", "开始下载 $version → ${target.name} 预期 $expectedBytes")
        job?.cancel()
        job = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            // 进度轮询：Rust 把已写盘字节放在原子变量里，读它比读文件长度准（分段是乱序写的）
            val poll = launch {
                while (isActive && phase == Phase.Running) {
                    val got = runCatching {
                        NcmBridge.call("downloadProgress")
                            .optJSONObject("data")
                            ?.optLong("done")
                            ?: 0L
                    }.getOrDefault(0L)
                    if (got > 0) done = got
                    delay(400)
                }
            }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    NcmBridge.call("downloadTo", JSONObject().put("url", url).put("path", target.absolutePath))
                }.getOrElse {
                    JSONObject().put("ok", false).put("error", it.message ?: "native 调用失败")
                }
            }
            poll.cancel()
            if (result.optBoolean("ok")) {
                val data = result.optJSONObject("data") ?: JSONObject()
                val bytes = data.optLong("bytes").takeIf { it > 0 } ?: target.length()
                parts = data.optInt("parts", 1).coerceAtLeast(1)
                done = bytes
                if (total <= 0L) total = bytes
                phase = Phase.Ready
                DebugLog.i("update", "下载完成 ${bytes}B · ${parts} 段并发")
            } else {
                val error = result.optString("error", "下载失败")
                phase = Phase.Failed
                message = error
                DebugLog.e("update", "下载失败 $error")
            }
        }
    }

    /**
     * 拉起系统安装器。返回 null 表示意图已发出，否则返回该告诉用户的说明。
     *
     * 杂牌固件不一定给「安装未知应用」的设置页，所以每条失败路径都要留下可行的下一步，
     * 不能只报「失败」。
     */
    fun install(context: Context): String? {
        val target = file ?: return "还没有下载好的安装包"
        if (!target.exists() || target.length() < 200_000L) {
            phase = Phase.Failed
            return "安装包不在了（可能被清理），请重新下载"
        }
        val allowed = runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)
        if (!allowed) {
            val opened = runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            return if (opened) {
                "请先允许「安装未知应用」，再回来点一次"
            } else {
                "系统拒绝发起安装，请用直链在手机上装"
            }
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
            context.startActivity(
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
            DebugLog.i("update", "已拉起安装器 ${target.name}")
            null
        }.getOrElse {
            DebugLog.e("update", "拉起安装器失败 ${it.message}")
            "打不开安装器：${it.message?.take(40)}，请用直链手动安装"
        }
    }

    /** 取消下载并删掉半截文件（手表存储小，不能留垃圾） */
    fun cancel(context: Context) {
        job?.cancel()
        file?.delete()
        file = null
        phase = Phase.Idle
        message = null
        done = 0L
        total = 0L
        parts = 1
        DebugLog.i("update", "下载已取消")
    }

    private fun cleanupOld(context: Context, keep: String) {
        runCatching {
            context.cacheDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("update-") && f.name.endsWith(".apk") && f.name != keep) f.delete()
            }
        }
    }
}
