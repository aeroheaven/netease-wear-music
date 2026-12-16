package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.R
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.LocalEdgeInset
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.tightListState
import com.aeroheaven.neteasewear.ui.mini.Text

/**
 * 使用协议同意页。
 *
 * 首次启动（或协议版本升级后）必须先同意才能用；
 * 从「我的 → 使用协议」进来时是只读模式，只有返回键。
 */
@Composable
fun TermsScreen(
    readOnly: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onClose: () -> Unit = {},
) {
    val context = LocalContext.current
    val body = remember {
        runCatching {
            context.resources.openRawResource(R.raw.terms).bufferedReader().use { it.readText() }
        }.getOrDefault("协议文本读取失败，请查看仓库中的 TERMS.md")
    }
    val edge = LocalEdgeInset.current

    Column(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        Text(
            text = if (readOnly) "使用协议" else "使用协议与免责声明",
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        )

        LazyColumn(
            // 条款正文有几十段，默认窗口会在视口外再多备一整屏；这里只留一行
            state = tightListState(ahead = 16.dp, behind = 16.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = edge, vertical = 2.dp),
        ) {
            item {
                Text(
                    text = body,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    color = Muted,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = edge, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (readOnly) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(Color(0xFF2A2A2E), RoundedCornerShape(14.dp))
                        .clickable(onClick = onClose)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "返回", fontSize = 12.sp, color = Color.White)
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(Color(0xFF2A2A2E), RoundedCornerShape(14.dp))
                        .clickable(onClick = onDecline)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "不同意并退出", fontSize = 11.sp, color = Muted)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(Accent, RoundedCornerShape(14.dp))
                        .clickable(onClick = onAccept)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "同意并继续", fontSize = 12.sp, color = Color.Black)
                }
            }
        }
    }
}
