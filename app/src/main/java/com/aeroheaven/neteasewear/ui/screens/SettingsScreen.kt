package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.NavRow
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.TrackScrollForImages
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.components.tightListState
import com.aeroheaven.neteasewear.ui.mini.Icon
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.CloudFill
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Playlist
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Timer

/**
 * 「我的」页。
 *
 * 只放**账号与内容**：红心、歌单、云盘、最近播放，外加播放行为（模式、睡眠定时）。
 * 显示相关的（比例、留白、封面开关、音质、诊断）以前也堆在这里，那一页要滑十几屏才够到
 * 退出登录 —— 现在挪到 [ConfigScreen]，协议与版本信息挪到 [AboutScreen]。
 */
@Composable
fun SettingsScreen(
    nickname: String,
    uid: String,
    avatar: String,
    /** 红心数量，来自账号接口；-1 表示还没同步成功 */
    likesCount: Int = -1,
    likesLoading: Boolean = false,
    playMode: String,
    onCyclePlayMode: () -> Unit,
    sleepRemainingMin: Int,
    onCycleSleepTimer: () -> Unit,
    onOpenMyPlaylists: () -> Unit,
    /** 「我喜欢的音乐」：内容完全来自账号接口 */
    onOpenLiked: () -> Unit = {},
    onOpenCloud: () -> Unit,
    onOpenRecent: () -> Unit,
    onOpenAbout: () -> Unit = {},
    onOpenConfig: () -> Unit = {},
    onLogout: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    // 滚动期间暂停图片加载、停下再补图：见 Widgets.TrackScrollForImages
    val imgScrollState = tightListState()
    TrackScrollForImages(imgScrollState)

    WatchScreen(title = "我的", onBack = onBack) {
        LazyColumn(
            state = imgScrollState,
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
                            requestPx = 100,
                        )
                    },
                    onClick = {},
                )
            }

            item {
                NavRow(
                    title = "我喜欢的音乐",
                    subtitle = when {
                        likesLoading -> "正在同步…(来自你的账号)"
                        likesCount >= 0 -> "$likesCount 首 · 来自你的账号"
                        else -> "点击同步账号收藏"
                    },
                    leading = { Icon(MiuixIcons.Favorites, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onOpenLiked,
                )
            }

            item {
                NavRow(
                    title = "我的收藏",
                    subtitle = "我创建和收藏的歌单",
                    leading = { Icon(MiuixIcons.Playlist, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onOpenMyPlaylists,
                )
            }

            item {
                NavRow(
                    title = "我的云盘",
                    subtitle = "自己上传的歌，可直接播放",
                    leading = { Icon(MiuixIcons.CloudFill, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onOpenCloud,
                )
            }

            item {
                NavRow(
                    title = "最近播放",
                    subtitle = "本机记录，最多 40 首",
                    leading = { Icon(MiuixIcons.Recent, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onOpenRecent,
                )
            }

            item {
                NavRow(
                    title = "播放模式",
                    subtitle = playMode,
                    leading = { Icon(MiuixIcons.Play, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onCyclePlayMode,
                )
            }

            item {
                NavRow(
                    title = "睡眠定时",
                    subtitle = if (sleepRemainingMin <= 0) "关闭" else "剩余 $sleepRemainingMin 分钟",
                    leading = { Icon(MiuixIcons.Timer, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onCycleSleepTimer,
                )
            }

            item {
                NavRow(
                    title = "设置",
                    subtitle = "比例 · 留白 · 音质 · 封面 · 诊断",
                    leading = { Icon(MiuixIcons.Settings, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onOpenConfig,
                )
            }

            item {
                NavRow(
                    title = "关于",
                    subtitle = "版本 · 检查更新 · 镜像 · 协议 · 开发者模式",
                    leading = { Icon(MiuixIcons.Info, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onOpenAbout,
                )
            }

            item {
                NavRow(
                    title = "退出登录",
                    leading = { Icon(MiuixIcons.Close, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onLogout,
                )
            }

            item {
                Text(
                    text = "仅供个人学习使用，接口来自网易云音乐官方，音乐版权归网易云音乐及版权方所有。",
                    fontSize = 9.sp,
                    color = Muted,
                    lineHeight = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}
