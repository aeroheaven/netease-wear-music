package com.aeroheaven.neteasewear.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
 * 手表专用主题。
 *
 * 手表屏幕通常只有 192~227dp 宽，Miuix 默认字号是手机规格（title1 = 22sp），
 * 直接用会溢出，所以整体缩到 0.55~0.75 倍。
 * `smoothRounding = false` 走标准圆角，低端手表 GPU 更省。
 */
@Composable
fun NcmTheme(scale: Float = 1f, content: @Composable () -> Unit) {
    // 用缩放 Density 实现「整体比例」：dp 和 sp 一起变，布局不会错位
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
    CompositionLocalProvider(LocalDensity provides scaled) {
        MiuixTheme(colors = colors, textStyles = styles, smoothRounding = false) {
            content()
        }
    }
}

private fun watchTextStyles(): TextStyles = TextStyles(
    main = TextStyle(fontSize = 14.sp, lineHeight = 16.sp),
    paragraph = TextStyle(fontSize = 13.sp, lineHeight = 15.sp),
    body1 = TextStyle(fontSize = 13.sp, lineHeight = 15.sp),
    body2 = TextStyle(fontSize = 12.sp, lineHeight = 13.sp),
    button = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    footnote1 = TextStyle(fontSize = 11.sp, lineHeight = 12.sp),
    footnote2 = TextStyle(fontSize = 10.sp, lineHeight = 11.sp),
    headline1 = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    headline2 = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    subtitle = TextStyle(fontSize = 12.sp),
    title1 = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    title2 = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
    title3 = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    title4 = TextStyle(fontSize = 13.sp),
)
