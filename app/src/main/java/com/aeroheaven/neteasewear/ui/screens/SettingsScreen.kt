package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.NavRow
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.VolumeUp

@Composable
fun SettingsScreen(
    nickname: String,
    uid: String,
    avatar: String,
    quality: String,
    uiScale: Float,
    onQualityChange: (String) -> Unit,
    onUiScaleChange: (Float) -> Unit,
    onLogout: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    WatchScreen(title = "我的", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            item {
                NavRow(
                    title = nickname.ifBlank { "未登录" },
                    subtitle = if (uid.isBlank()) "点击登录" else "UID $uid",
                    leading = {
                        RemoteImage(
                            url = avatar.takeIf { it.isNotBlank() },
                            modifier = Modifier.size(26.dp),
                            circle = true,
                        )
                    },
                    onClick = {},
                )
            }

            item {
                val label = Prefs.QUALITY_LABELS[quality] ?: quality
                NavRow(
                    title = "音质",
                    subtitle = label,
                    leading = { Icon(MiuixIcons.VolumeUp, null, tint = Muted, modifier = Modifier.size(15.dp)) },
                    onClick = {
                        val keys = Prefs.QUALITY_LABELS.keys.toList()
                        val next = keys[(keys.indexOf(quality).takeIf { it >= 0 }?.plus(1) ?: 0) % keys.size]
                        onQualityChange(next)
                    },
                )
            }

            // 界面比例：整体缩放 dp + sp，适配不同表盘尺寸和视力
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(MiuixIcons.Theme, null, tint = Muted, modifier = Modifier.size(15.dp))
                    Text(
                        text = "界面比例",
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 7.dp).weight(1f),
                    )
                    Text(
                        text = "${(uiScale * 100).toInt()}%",
                        fontSize = 12.sp,
                        color = Muted,
                        textAlign = TextAlign.End,
                    )
                }
                Slider(
                    value = uiScale,
                    onValueChange = onUiScaleChange,
                    valueRange = 0.8f..1.8f,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                )
                Text(
                    text = "字太小就调大，界面溢出就调小",
                    fontSize = 10.sp,
                    color = Muted,
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                )
            }

            item {
                NavRow(
                    title = "关于",
                    subtitle = "手表版 · Miuix UI + Rust 核心",
                    leading = { Icon(MiuixIcons.Info, null, tint = Muted, modifier = Modifier.size(15.dp)) },
                    onClick = {},
                )
            }

            item {
                NavRow(
                    title = "退出登录",
                    leading = { Icon(MiuixIcons.Delete, null, tint = Muted, modifier = Modifier.size(15.dp)) },
                    onClick = onLogout,
                )
            }

            item {
                Text(
                    text = "仅供个人学习使用，接口来自网易云音乐官方，音乐版权归网易云音乐及版权方所有。",
                    fontSize = 10.sp,
                    color = Muted,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}
