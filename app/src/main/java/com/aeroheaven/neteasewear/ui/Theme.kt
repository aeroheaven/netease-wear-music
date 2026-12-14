package com.aeroheaven.neteasewear.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.darkColorScheme

/** 主题色 */
val Accent = Color(0xFF4C9EFF)

/** 卡片 / 容器底色（纯黑底，省电） */
val SurfaceLow = Color(0xFF131316)

/**
 * 设计基准宽度（dp）。
 *
 * Wear OS 官方表盘约 227dp（454px @ 320dpi）。华强北的方屏表经常把
 * 360×360 的面板报成 160dpi，`screenWidthDp` 直接变成 360 —— 如果按固定 dp 排版，
 * 内容只占屏幕中间 63%，观感就是「字太小、界面缩在中间」。
 * 所以这里按实际屏宽做一次等比放大。
 */
const val DESIGN_WIDTH_DP = 227f

/** Configuration.SCREENLAYOUT_ROUND 未包含在公开 SDK 中，这里补上常量值 */
private const val SCREEN_SHAPE_ROUND = 2

/** 边缘留白（dp），给四角 R 角让位 */
val LocalEdgeInset = staticCompositionLocalOf { 10.dp }

/** 屏幕形状：圆屏 / 方屏 */
enum class ScreenShape { Round, Square }

val LocalScreenShape = staticCompositionLocalOf { ScreenShape.Square }

/** 当前生效的整体比例（手动 × 自适应），用于在设置里显示 */
val LocalEffectiveScale = staticCompositionLocalOf { 1f }

/** 按屏幕短边算出的自适应比例 */
fun fitScale(widthDp: Int, heightDp: Int, enabled: Boolean): Float {
    if (!enabled) return 1f
    val minSide = minOf(widthDp, heightDp).toFloat()
    if (minSide <= 0f) return 1f
    return (minSide / DESIGN_WIDTH_DP).coerceIn(0.8f, 2.2f)
}

@Composable
fun NcmTheme(
    scale: Float = 1f,
    edgeInset: Dp = 10.dp,
    content: @Composable () -> Unit,
) {
    val config = LocalConfiguration.current
    // Configuration.SCREENLAYOUT_ROUND 是 @hide 的公开 SDK 里没有，直接写死常量 2
    val round = (config.screenLayout and Configuration.SCREENLAYOUT_ROUND_MASK) == SCREEN_SHAPE_ROUND
    val shape = if (round) ScreenShape.Round else ScreenShape.Square

    // 缩放 Density：dp 与 sp 同步变化，布局不会错位
    val base = LocalDensity.current
    val scaled = remember(base, scale) { Density(base.density * scale, base.fontScale) }

    val colors = remember {
        darkColorScheme(
            primary = Accent,
            primaryVariant = Accent,
            background = Color.Black,
            onBackground = Color(0xFFF2F2F4),
            surface = Color.Black,
            onSurface = Color(0xFFF2F2F4),
            surfaceContainer = SurfaceLow,
            surfaceContainerHigh = Color(0xFF1C1C20),
            surfaceContainerHighest = Color(0xFF26262B),
        )
    }
    val styles = remember { watchTextStyles() }

    CompositionLocalProvider(
        LocalDensity provides scaled,
        LocalEdgeInset provides edgeInset,
        LocalScreenShape provides shape,
        LocalEffectiveScale provides scale,
    ) {
        MiuixTheme(colors = colors, textStyles = styles, smoothRounding = false) {
            content()
        }
    }
}

private fun watchTextStyles(): TextStyles = TextStyles(
    main = TextStyle(fontSize = 14.sp, lineHeight = 18.sp),
    paragraph = TextStyle(fontSize = 13.sp, lineHeight = 17.sp),
    body1 = TextStyle(fontSize = 13.sp, lineHeight = 17.sp),
    body2 = TextStyle(fontSize = 12.sp, lineHeight = 15.sp),
    button = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    footnote1 = TextStyle(fontSize = 11.sp, lineHeight = 14.sp),
    footnote2 = TextStyle(fontSize = 10.sp, lineHeight = 13.sp),
    headline1 = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    headline2 = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium),
    subtitle = TextStyle(fontSize = 12.sp),
    title1 = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    title2 = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    title3 = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    title4 = TextStyle(fontSize = 13.sp),
)
