package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import com.aeroheaven.neteasewear.ui.SurfaceLow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import com.aeroheaven.neteasewear.ui.components.TrackScrollForImages
import com.aeroheaven.neteasewear.ui.components.tightListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.Playlist
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.EmptyBox
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.RemoteImage
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import com.aeroheaven.neteasewear.ui.mini.Card
import com.aeroheaven.neteasewear.ui.mini.Text

@Composable
fun PlaylistListScreen(
    title: String,
    playlists: List<Playlist>,
    loading: Boolean,
    error: String? = null,
    emptyText: String = "没有歌单",
    onRetry: (() -> Unit)? = null,
    onBack: () -> Unit,
    onOpen: (Playlist) -> Unit,
) {
    // 滚动期间暂停图片加载、停下再补图：见 Widgets.TrackScrollForImages
    val imgScrollState = tightListState()
    TrackScrollForImages(imgScrollState)
    WatchScreen(title = title, onBack = onBack) {
        when {
            loading -> LoadingBox()
            error != null -> Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EmptyBox(text = error)
                if (onRetry != null) {
                    Text(
                        text = "点击重试",
                        fontSize = 12.sp,
                        color = Accent,
                        modifier = Modifier.clickable { onRetry() }.padding(top = 6.dp),
                    )
                }
            }
            playlists.isEmpty() -> EmptyBox(text = emptyText)
            else -> LazyColumn(
                state = imgScrollState,
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(playlists, key = { it.id }, contentType = { "pl" }) { playlist ->
                    // 与歌曲行同理：不用 Miuix Card，避免每行一个交互源
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceLow, RoundedCornerShape(12.dp))
                            .clickable { onOpen(playlist) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RemoteImage(
                            url = playlist.cover,
                            decorative = true,
                            modifier = Modifier.size(32.dp),
                            corner = 8.dp,
                            requestPx = 100,
                        )
                        Column(
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        ) {
                            Text(
                                text = playlist.name,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = playlist.sizeLabel,
                                fontSize = 11.sp,
                                color = Muted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
