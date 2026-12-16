package com.aeroheaven.neteasewear.ui.mini

// 自己手搓的极简 Miuix。
//
// 为什么不用 top.yukonga.miuix.kmp.basic：Miuix 写得挺规矩，但它是为手机设计的，
// 在手表这种芯片上，它给**每一个节点**都附赠了不需要的东西——
//
//   * `Text`：每次重组都现场 `style.merge(...)` 新建一个 TextStyle，而且要先读
//     `LocalTextStyles`、`LocalContentColor` 两个 CompositionLocal。一屏 30 行 × 2 段文字，
//     滚动时帧帧都在造短命对象，GC 抖一下就是掉一帧。
//   * `Card`：`remember { MutableInteractionSource() }` + 2 × `rememberUpdatedState` +
//     `semantics { isTraversalGroup = true }` + `combinedClickable`（按压 / 悬停 / 焦点三个手势检测器），
//     而我们九成的 Card 只要「圆角 + 底色 + 单击」。
//   * `IconButton`：同样自带 interactionSource 并订阅按压状态流。
//
// 这里只留列表热路径真正需要的东西：同名、同默认值、纯 foundation 原语、样式对象按参数缓存。
// 交互件（TextField / Slider / Switch / Button）不在滚动路径上，继续用 Miuix——
// 手写它们只会添焦点、键盘、拖拽阈值这类新 bug，换不来一帧。

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 与主题里 `onBackground = Color.White` 对齐：不依赖任何 CompositionLocal */
private val OnText = Color.White

/** 与主题里 `surfaceContainer = SurfaceLow` 对齐 */
private val Container = Color(0xFF131316)

private val EmptyTextLayout: (TextLayoutResult) -> Unit = {}

/**
 * 文本。等价于 Miuix 的 `Text`，但 TextStyle 按参数组合缓存，滚动时不再每帧新建。
 *
 * 默认值对齐现有主题：`fontSize = 14sp`（Miuix 的 main）、`overflow = Clip`。
 */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    // 默认行高对齐原 Miuix 的 main 样式（14sp/18sp）：列表行的高度是按它算出来的，
    // 改成 Unspecified 会让每一行都变矮半格，整屏布局跟着错位
    lineHeight: TextUnit = 18.sp,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    val resolved = color.takeOrElse { OnText }
    val style = remember(resolved, fontSize, fontWeight, textAlign, lineHeight) {
        TextStyle(
            color = resolved,
            fontSize = fontSize,
            fontWeight = fontWeight,
            textAlign = textAlign ?: TextAlign.Unspecified,
            lineHeight = lineHeight,
        )
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = style,
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        onTextLayout = onTextLayout ?: EmptyTextLayout,
    )
}

/** 图标。等价于 Miuix 的 `Icon`：`Image` + tint，没有别的状态。 */
@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
) {
    Image(
        imageVector = imageVector,
        contentDescription = contentDescription,
        modifier = modifier,
        colorFilter = ColorFilter.tint(tint.takeOrElse { OnText }),
    )
}

/**
 * 圆角容器。等价于 Miuix 的 `Card`，去掉 interactionSource、semantics 分组与悬停/焦点检测。
 *
 * 按压反馈也一并省掉：杂牌表的 ripple 只会让抬手那帧多画一层，手表上真正的反馈是点击本身。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Card(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    backgroundColor: Color = Container,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val clickableModifier = when {
        onClick != null && onLongPress != null ->
            Modifier.combinedClickable(onClick = onClick, onLongClick = onLongPress)

        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor)
            .then(clickableModifier),
    ) {
        Column(modifier = Modifier.padding(insideMargin), content = content)
    }
}

/** 图标按钮。等价于 Miuix 的 `IconButton`：只保证一块够大的点击区，内容居中。 */
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backgroundColor: Color = Color.Unspecified,
    minWidth: Dp = 44.dp,
    minHeight: Dp = 44.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = minWidth, minHeight = minHeight)
            .then(
                if (backgroundColor == Color.Unspecified) {
                    Modifier
                } else {
                    Modifier.clip(CircleShape).background(backgroundColor)
                },
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
        propagateMinConstraints = true,
    ) {
        content()
    }
}

/**
 * 加载指示。等价于 Miuix 的 `InfiniteProgressIndicator`：一段旋转圆弧。
 *
 * 角度只作用于绘制阶段，不触发测量与布局；列表里最多只有正在播放那一行用它。
 */
@Composable
fun InfiniteProgressIndicator(
    modifier: Modifier = Modifier,
    color: Color = OnText,
    size: Dp = 20.dp,
    strokeWidth: Dp = 2.dp,
) {
    val transition = rememberInfiniteTransition(label = "spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "angle",
    )
    Canvas(modifier = modifier.size(size)) {
        // 必须写 this.size：lambda 外面那个 size 是 Dp 参数，Kotlin 会优先解析到它
        val box = this.size
        val stroke = strokeWidth.toPx()
        val w = box.width - stroke
        val h = box.height - stroke
        if (w <= 0f || h <= 0f) return@Canvas
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(w, h),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}
