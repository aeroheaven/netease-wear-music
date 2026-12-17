package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import com.aeroheaven.neteasewear.ui.components.TrackScrollForImages
import com.aeroheaven.neteasewear.ui.components.tightListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.ui.LocalScreenShape
import com.aeroheaven.neteasewear.ui.PerfProbe
import com.aeroheaven.neteasewear.ui.PerfProbeRow
import com.aeroheaven.neteasewear.ui.ScreenShape
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.NavRow
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.mini.Icon
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Playlist
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.CloudFill
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.icon.extended.VolumeUp

/**
 * 「我的」页。
 *
 * 显示相关的三项都放这里，因为不同手表差得太远：
 * 圆屏 / 方屏、R 角大小、面板密度报得准不准，只能让用户自己拧。
 */
@Composable
fun SettingsScreen(
    nickname: String,
    uid: String,
    avatar: String,
    quality: String,
    /** 实际生效的音质（账号权限不够时会自动降档），与 quality 不同时提示出来 */
    appliedQuality: String = "",
    uiScale: Float,
    autoFit: Boolean,
    edgeInset: Float,
    /** 列表 / 歌单是否加载封面 */
    listImages: Boolean = true,
    /** 最近收到的按键码，用于诊断侧键不发 KEYCODE_BACK 的固件 */
    recentKeys: String = "",
    /** 红心列表（账号数据）同步结果：-1 表示还没成功拿到过 */
    likesCount: Int = -1,
    likesLoading: Boolean = false,
    likesError: String? = null,
    onRetryLikes: () -> Unit = {},
    onClearKeys: () -> Unit = {},
    onListImagesChange: (Boolean) -> Unit = {},
    effectiveScale: Float,
    screenWidthDp: Int,
    screenHeightDp: Int,
    onQualityChange: (String) -> Unit,
    onUiScaleChange: (Float) -> Unit,
    onAutoFitChange: (Boolean) -> Unit,
    onEdgeInsetChange: (Float) -> Unit,
    onOpenMyPlaylists: () -> Unit,
    /** 「我喜欢的音乐」：内容完全来自账号接口 */
    onOpenLiked: () -> Unit = {},
    onOpenTerms: () -> Unit,
    /** 关于页（版本号 / 检查更新 / 开发者模式入口）。原来这行是 onClick = {} 的死入口 */
    onOpenAbout: () -> Unit = {},
    onOpenCloud: () -> Unit,
    onOpenRecent: () -> Unit,
    /** 清掉封面缓存，图片加载不出来时自救 */
    onClearCache: () -> Unit = {},
    playMode: String,
    onCyclePlayMode: () -> Unit,
    sleepRemainingMin: Int,
    onCycleSleepTimer: () -> Unit,
    onLogout: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    // 滚动期间暂停图片加载、停下再补图：见 Widgets.TrackScrollForImages
    val imgScrollState = tightListState()
    TrackScrollForImages(imgScrollState)
    val shape = LocalScreenShape.current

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
                        likesLoading -> "正在同步…"
                        likesCount >= 0 -> "$likesCount 首 · 来自你的账号"
                        else -> "点击同步账号收藏"
                    },
                    leading = { Icon(MiuixIcons.Favorites, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onOpenLiked,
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
                    title = "我的收藏",
                    subtitle = "我创建和收藏的歌单",
                    leading = { Icon(MiuixIcons.Playlist, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onOpenMyPlaylists,
                )
            }

            item {
                val label = Prefs.QUALITY_LABELS[quality] ?: quality
                NavRow(
                    title = "音质",
                    subtitle = if (appliedQuality.isNotBlank() && appliedQuality != quality) {
                        "$label · 实际 ${Prefs.QUALITY_LABELS[appliedQuality] ?: appliedQuality}"
                    } else {
                        label
                    },
                    leading = { Icon(MiuixIcons.VolumeUp, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = {
                        val keys = Prefs.QUALITY_LABELS.keys.toList()
                        val next = keys[(keys.indexOf(quality).takeIf { it >= 0 }?.plus(1) ?: 0) % keys.size]
                        onQualityChange(next)
                    },
                )
            }

            // ---------------- 显示 ----------------
            item {
                NavRow(
                    title = "显示",
                    subtitle = "屏幕 ${screenWidthDp}×${screenHeightDp}dp · " +
                        (if (shape == ScreenShape.Round) "圆屏" else "方屏") +
                        " · 比例 ${(effectiveScale * 100).toInt()}%",
                    leading = { Icon(MiuixIcons.Theme, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = {},
                )
            }

            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "按屏宽自适应", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = autoFit, onCheckedChange = onAutoFitChange)
                    }
                    Text(
                        text = "方屏表常把面板密度报错，开着会自动等比放大",
                        fontSize = 9.sp,
                        color = Muted,
                    )
                }
            }

            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "界面比例", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(
                            text = "${(uiScale * 100).toInt()}%",
                            fontSize = 11.sp,
                            color = Muted,
                            textAlign = TextAlign.End,
                        )
                    }
                    Slider(
                        value = uiScale,
                        onValueChange = onUiScaleChange,
                        valueRange = 0.8f..1.8f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "边缘留白", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(
                            text = "${edgeInset.toInt()}dp",
                            fontSize = 11.sp,
                            color = Muted,
                            textAlign = TextAlign.End,
                        )
                    }
                    Slider(
                        value = edgeInset,
                        onValueChange = onEdgeInsetChange,
                        valueRange = 0f..24f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "四角 R 角切掉内容就调大",
                        fontSize = 9.sp,
                        color = Muted,
                    )
                }
            }

            item {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "歌单显示封面", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = listImages, onCheckedChange = onListImagesChange)
                    }
                    Text(
                        text = "默认开。滑动时本来就不会解图，所以开着也不卡；流量紧张或仍觉得卡可以关掉",
                        fontSize = 9.sp,
                        color = Muted,
                    )
                }
            }

            item {
                NavRow(
                    title = "重载封面",
                    subtitle = "清掉图片内存缓存，封面显示异常时点一下",
                    leading = { Icon(MiuixIcons.Refresh, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onClearCache,
                )
            }

            item {
                NavRow(
                    title = "喜欢（红心）",
                    subtitle = when {
                        likesLoading -> "同步中…"
                        likesError != null -> "$likesError · 点击重试"
                        likesCount >= 0 -> "已同步 $likesCount 首 · 点击更新"
                        else -> "未同步 · 点击重试"
                    },
                    leading = { Icon(MiuixIcons.FavoritesFill, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onRetryLikes,
                )
            }

            item {
                // 诊断用：把「有点卡」变成数字。开 12 秒自动停，省得常开费电
                PerfProbeRow(onToggle = { PerfProbe.enabled = !PerfProbe.enabled })
            }

            if (recentKeys.isNotBlank()) {
                item {
                    NavRow(
                        title = "最近按键",
                        subtitle = recentKeys + " · 点此清空",
                        leading = { Icon(MiuixIcons.Info, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                        onClick = onClearKeys,
                    )
                }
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
                    leading = { Icon(MiuixIcons.Theme, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onCycleSleepTimer,
                )
            }

            item {
                NavRow(
                    title = "使用协议",
                    subtitle = "AI 生成 · 个人自用 · 无任何担保",
                    leading = { Icon(MiuixIcons.Notes, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                    onClick = onOpenTerms,
                )
            }

            item {
                NavRow(
                    title = "关于",
                    subtitle = "版本号 · 检查更新 · 协议 · 开发者模式",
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
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}
