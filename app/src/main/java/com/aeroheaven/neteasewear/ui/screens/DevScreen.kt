package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.DebugLog
import com.aeroheaven.neteasewear.ui.DevServer
import com.aeroheaven.neteasewear.ui.PerfProbe
import com.aeroheaven.neteasewear.ui.PerfProbeRow
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.mini.Icon
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Ok

/**
 * 开发者模式。
 *
 * 目的只有一个：把手表里正在发生的事变成**能被取走的文本**。日志不在表上滚动展示
 * （小屏翻几十行纯属折磨），直接「导出诊断全文」到剪贴板；或者把 HTTP 调试服务开着，
 * 让能访问到这块表的设备 `curl http://表IP:8777/status` 读实时 JSON —— 后者才是
 * 真正的远程 debug：播放器状态、接口耗时、帧率、登录态摘要一次全给。
 */
@Composable
fun DevScreen(
    onCopy: (String) -> Unit,
    onBack: () -> Unit,
) {
    WatchScreen(title = "开发者模式", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "调试通道，平时不用开。日志只在内存里，重启即清空。",
                fontSize = 10.sp,
                color = Muted,
                lineHeight = 13.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )

            ToggleRow(
                title = "记录日志",
                subtitle = "接口耗时与失败原因、播放事件、图片结果、按键码",
                checked = DebugLog.enabled,
                onChange = { DebugLog.enabled = it },
            )

            // 帧率采样一轮 12 秒，跑完自动关（常开会一直刷屏费电）
            PerfProbeRow(onToggle = { PerfProbe.enabled = !PerfProbe.enabled })

            ToggleRow(
                title = "HTTP 调试服务",
                subtitle = if (DevServer.running) {
                    "${DevServer.baseUrl()} · 已被访问 ${DevServer.hits} 次"
                } else {
                    DevServer.lastError?.let { "启动失败：$it" } ?: "关闭中；开启后可用 curl 直接读状态"
                },
                checked = DevServer.running,
                onChange = { on -> if (on) DevServer.start() else DevServer.stop() },
            )

            if (DevServer.running) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF131316), RoundedCornerShape(12.dp))
                        .clickable { onCopy("${DevServer.baseUrl()}/status") }
                        .padding(horizontal = 9.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "状态接口（JSON）", fontSize = 12.sp)
                        Text(
                            text = "${DevServer.baseUrl()}/status",
                            fontSize = 10.sp,
                            color = Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "/logs 纯文本 · /call?method=recommendSongs 远程调接口 · /ping 探活 · 最近 ${DevServer.lastPath.ifBlank { "无" }}",
                            fontSize = 9.sp,
                            color = Muted,
                            maxLines = 2,
                            lineHeight = 11.sp,
                        )
                    }
                    Text(text = "复制", fontSize = 11.sp, color = Accent)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActionChip(
                    text = "导出诊断全文",
                    primary = true,
                    onClick = { onCopy(DebugLog.dump()) },
                )
                ActionChip(text = "清空", onClick = { DebugLog.clear() })
            }

            Text(
                text = "已记录 ${DebugLog.netCalls} 条 · 错误 ${DebugLog.errorCount} 条 · 运行 ${DebugLog.uptimeSec()}s",
                fontSize = 9.sp,
                color = Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Text(
                text = "导出后把内容发给我即可。手表和这台设备能互通时，我直接读上面的接口，" +
                    "不用你来回复制。日志不含 cookie 原文与密码。",
                fontSize = 9.sp,
                color = Muted,
                lineHeight = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF131316), RoundedCornerShape(12.dp))
            .clickable { onChange(!checked) }
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 12.sp, maxLines = 1)
            Text(
                text = subtitle,
                fontSize = 9.sp,
                color = Muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 11.sp,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ActionChip(text: String, primary: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .background(if (primary) Color(0xFF16324A) else Color(0xFF1C1C21), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (primary) MiuixIcons.Ok else MiuixIcons.Close,
            contentDescription = null,
            tint = if (primary) Accent else Muted,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = text,
            fontSize = 11.sp,
            color = if (primary) Color.White else Muted,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}
