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
import com.aeroheaven.neteasewear.ui.components.NavRow
import com.aeroheaven.neteasewear.ui.components.TrackScrollForImages
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.components.tightListState
import com.aeroheaven.neteasewear.ui.mini.Icon
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.FavoritesFill
import top.yukonga.miuix.kmp.icon.extended.Info
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.VolumeUp

/**
 * 设置页。
 *
 * 原来这些都堆在「我的」里，那一页要滑十几屏才能到退出登录。现在「我的」只留账号与内容入口，
 * 显示、音质、诊断类挪到这里。
 */
@Composable
fun ConfigScreen(
    quality: String,
    /** 实际生效的音质（账号权限不够时会自动降档），与 quality 不同时提示出来 */
    appliedQuality: String,
    uiScale: Float,
    autoFit: Boolean,
    edgeInset: Float,
    listImages: Boolean,
    /** 冷启动是否回到上次界面。默认关，见 Prefs.restoreOnLaunch */
    restoreOnLaunch: Boolean = false,
    onRestoreChange: (Boolean) -> Unit = {},
    /** 最近收到的按键码，用于诊断侧键不发 KEYCODE_BACK 的固件 */
    recentKeys: String,
    likesCount: Int,
    likesLoading: Boolean,
    likesError: String?,
    effectiveScale: Float,
    screenWidthDp: Int,
    screenHeightDp: Int,
    onQualityChange: (String) -> Unit,
    onUiScaleChange: (Float) -> Unit,
    onAutoFitChange: (Boolean) -> Unit,
    onEdgeInsetChange: (Float) -> Unit,
    onListImagesChange: (Boolean) -> Unit,
    onRetryLikes: () -> Unit,
    onClearKeys: () -> Unit,
    /** 清掉封面缓存，图片加载不出来时自救 */
    onClearCache: () -> Unit,
    onBack: () -> Unit,
) {
    val imgScrollState = tightListState()
    TrackScrollForImages(imgScrollState)
    val shape = LocalScreenShape.current

    WatchScreen(title = "设置", onBack = onBack) {
        LazyColumn(
            state = imgScrollState,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            item {
                NavRow(
                    title = "屏幕与比例",
                    subtitle = "${screenWidthDp}×${screenHeightDp}dp · " +
                        (if (shape == ScreenShape.Round) "圆屏" else "方屏") +
                        " · 实际 ${(effectiveScale * 100).toInt()}%",
                    leading = { Icon(MiuixIcons.Settings, null, tint = Muted, modifier = Modifier.size(17.dp)) },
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
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "启动回到上次页面", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = restoreOnLaunch, onCheckedChange = onRestoreChange)
                    }
                    Text(
                        text = "默认关：每次打开都从首页开始。调试某个界面时可以打开，省得每次点进去",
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
                        subtitle = "$recentKeys · 点此清空",
                        leading = { Icon(MiuixIcons.Info, null, tint = Muted, modifier = Modifier.size(17.dp)) },
                        onClick = onClearKeys,
                    )
                }
            }

            item {
                Text(
                    text = "显示相关的项放这里：不同手表差得太远（圆屏 / 方屏、R 角大小、" +
                        "面板密度报得准不准），只能自己拧。",
                    fontSize = 9.sp,
                    color = Muted,
                    lineHeight = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}
