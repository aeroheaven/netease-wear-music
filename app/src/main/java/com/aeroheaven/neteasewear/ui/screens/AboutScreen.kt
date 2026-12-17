package com.aeroheaven.neteasewear.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.NcmBridge
import com.aeroheaven.neteasewear.data.UpdateInfo
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.UpdateDownloader
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.mini.Icon
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Lock
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Settings

/** 仓库地址：界面上显示去掉协议头的短形式，复制时给完整链接 */
const val REPO_URL = "https://github.com/aeroheaven/netease-wear-music"

private val CardBg = Color(0xFF131316)

@Composable
fun AboutScreen(
    versionName: String,
    versionCode: Int,
    /** null 表示还没检查过 */
    update: UpdateInfo?,
    checkingUpdate: Boolean,
    updateError: String?,
    onCheckUpdate: () -> Unit,
    /** 下载新版（走 Rust 的多线程分段下载） */
    onDownload: () -> Unit,
    /** 下载完成后拉起系统安装器 */
    onInstall: () -> Unit,
    /** 取消进行中的下载 */
    onCancel: () -> Unit,
    /** auto / direct / mirror，点一下循环切换 */
    updateSource: String,
    onCycleSource: () -> Unit,
    onOpenTerms: () -> Unit,
    devUnlocked: Boolean,
    onVersionTap: () -> Unit,
    onOpenDev: () -> Unit,
    onCopy: (String) -> Unit,
    onBack: () -> Unit,
) {
    WatchScreen(title = "关于", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(46.dp)
                    .background(Color(0xFF1B2430), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(MiuixIcons.Music, null, tint = Accent, modifier = Modifier.size(24.dp))
            }
            Text(text = "网易云音乐 · 手表版", fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))

            // 版本号连点 5 次解锁开发者模式，解锁与否都有 toast 反馈，不靠用户猜
            Row(
                modifier = Modifier
                    .padding(top = 2.dp, bottom = 8.dp)
                    .background(CardBg, RoundedCornerShape(12.dp))
                    .clickable(onClick = onVersionTap)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(MiuixIcons.Lock, null, tint = Muted, modifier = Modifier.size(11.dp))
                Text(
                    text = "v$versionName · build $versionCode",
                    fontSize = 11.sp,
                    color = Muted,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            InfoCard(
                title = "检查更新",
                subtitle = when {
                    checkingUpdate -> "正在读取 Releases…"
                    update == null -> "点一下看有没有新版（走 GitHub 公开接口）"
                    update.hasUpdate -> "发现新版 ${update.latest} · 点右侧复制下载直链"
                    else -> "当前已是最新（$versionName）"
                },
                action = if (update != null && update.hasUpdate) "复制直链" else "检查",
                onClick = onCheckUpdate,
            )

            InfoCard(
                title = "更新源",
                subtitle = when (updateSource) {
                    "direct" -> "仅直连 GitHub，不走镜像"
                    "mirror" -> "仅镜像 gh-proxy.org（国内更稳）"
                    else -> "自动：先直连，不通再走镜像" + (update?.via?.let { " · 上次走「$it」" } ?: "")
                },
                action = "切换",
                onClick = onCycleSource,
            )

            if (updateError != null) {
                Text(
                    text = updateError,
                    fontSize = 10.sp,
                    color = Color(0xFFFF6B6B),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                )
            }

            update?.takeIf { it.hasUpdate }?.let { info ->
                val phase = UpdateDownloader.phase
                InfoCard(
                    title = "新版 ${info.latest} · ${megaBytes(info.apkBytes)}",
                    subtitle = when (phase) {
                        UpdateDownloader.Phase.Running ->
                            "下载中 ${UpdateDownloader.sizeLabel()} · ${UpdateDownloader.parts} 线程并发"

                        UpdateDownloader.Phase.Ready ->
                            "已下好，点右侧安装（首次会要求允许安装未知应用）"

                        UpdateDownloader.Phase.Failed ->
                            UpdateDownloader.message ?: "下载失败，可复制直链到手机上装"

                        else -> info.notes.ifBlank { "（这一版没写说明）" }
                    },
                    action = when (phase) {
                        UpdateDownloader.Phase.Running -> "取消"
                        UpdateDownloader.Phase.Ready -> "安装"
                        UpdateDownloader.Phase.Failed -> "重试"
                        else -> "下载"
                    },
                    onClick = when (phase) {
                        UpdateDownloader.Phase.Running -> {
                            { onCancel() }
                        }

                        UpdateDownloader.Phase.Ready -> {
                            { onInstall() }
                        }

                        else -> {
                            { onDownload() }
                        }
                    },
                )
                if (phase == UpdateDownloader.Phase.Running) {
                    DownloadBar(UpdateDownloader.progress)
                }
                if (phase == UpdateDownloader.Phase.Failed || phase == UpdateDownloader.Phase.Ready) {
                    // 装不上（固件不给授权、没有安装器）时的兜底，不能把用户堵死在这儿
                    Text(
                        text = "复制直链到手机下载",
                        fontSize = 10.sp,
                        color = Accent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCopy(info.apkUrl) }
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    )
                }
                if (phase == UpdateDownloader.Phase.Ready) {
                    Text(
                        text = "安装后会保留登录态与设置（签名一致，覆盖安装）",
                        fontSize = 9.sp,
                        color = Muted,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }

            InfoCard(
                title = "使用条款与隐私",
                subtitle = "账号数据怎么用、接口从哪来、免责声明",
                action = "查看",
                onClick = onOpenTerms,
            )

            InfoCard(
                title = "项目地址",
                subtitle = REPO_URL.removePrefix("https://"),
                action = "复制",
                onClick = { onCopy(REPO_URL) },
            )

            InfoCard(
                title = "运行环境",
                subtitle = "最低 Android 8.0 · 仅 arm64 / armv7 · 无广告无统计",
                action = "复制",
                onClick = {
                    onCopy(
                        "android=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT} " +
                            "brand=${Build.BRAND} model=${Build.MODEL} " +
                            "app=$versionName($versionCode) bridge=" +
                            if (NcmBridge.isAvailable) "ok" else "missing",
                    )
                },
            )

            if (devUnlocked) {
                InfoCard(
                    title = "开发者模式",
                    subtitle = "实时日志、帧率采样、HTTP 调试接口",
                    action = "进入",
                    accent = true,
                    onClick = onOpenDev,
                )
            }

            Text(
                text = "本项目全部代码由 AI 编写，不适合当作学习参考。\n音乐数据与版权内容归属网易云音乐。",
                fontSize = 9.sp,
                color = Muted,
                textAlign = TextAlign.Center,
                lineHeight = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun DownloadBar(progress: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 9.dp)
            .height(6.dp)
            .background(Color(0xFF232327), RoundedCornerShape(3.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                .height(6.dp)
                .background(Accent, RoundedCornerShape(3.dp)),
        )
    }
}

private fun megaBytes(bytes: Long): String = if (bytes <= 0L) "未知大小" else "%.1fMB".format(bytes / 1024.0 / 1024.0)

@Composable
private fun InfoCard(
    title: String,
    subtitle: String,
    action: String,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .background(CardBg, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (accent) MiuixIcons.Settings else MiuixIcons.Info,
            contentDescription = null,
            tint = if (accent) Accent else Muted,
            modifier = Modifier.size(16.dp),
        )
        Column(
            modifier = Modifier.weight(1f).padding(start = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(text = title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = Muted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 12.sp,
            )
        }
        Text(
            text = action,
            fontSize = 11.sp,
            color = Accent,
            maxLines = 1,
            modifier = Modifier.padding(start = 4.dp),
        )
        Icon(MiuixIcons.ChevronForward, null, tint = Muted, modifier = Modifier.size(12.dp))
    }
}
