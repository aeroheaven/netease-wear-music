package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.NavRow
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.VolumeUp

@Composable
fun SettingsScreen(
    nickname: String,
    uid: String,
    avatar: String,
    quality: String,
    onQualityChange: (String) -> Unit,
    onLogout: () -> Unit,
    onBack: () -> Unit,
) {
    WatchScreen(title = "设置", onBack = onBack) {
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
                            modifier = Modifier.size(28.dp),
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
                    leading = { Icon(MiuixIcons.VolumeUp, null, tint = Muted, modifier = Modifier.size(16.dp)) },
                    onClick = {
                        val keys = Prefs.QUALITY_LABELS.keys.toList()
                        val next = keys[(keys.indexOf(quality).takeIf { it >= 0 }?.plus(1) ?: 0) % keys.size]
                        onQualityChange(next)
                    },
                )
            }
            item {
                NavRow(
                    title = "关于",
                    subtitle = "网易云音乐手表版 · Rust 核心",
                    leading = { Icon(MiuixIcons.Info, null, tint = Muted, modifier = Modifier.size(16.dp)) },
                    onClick = {},
                )
            }
            item {
                NavRow(
                    title = "退出登录",
                    leading = { Icon(MiuixIcons.Delete, null, tint = Muted, modifier = Modifier.size(16.dp)) },
                    onClick = onLogout,
                )
            }
            item {
                Text(
                    text = "本应用仅用于个人学习，接口来自网易云音乐官方，音乐版权归网易云音乐所有。",
                    fontSize = 8.sp,
                    color = Muted,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}
