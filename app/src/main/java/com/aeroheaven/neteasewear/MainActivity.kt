package com.aeroheaven.neteasewear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.aeroheaven.neteasewear.data.NcmRepository
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.NcmApp
import com.aeroheaven.neteasewear.ui.NcmTheme
import com.aeroheaven.neteasewear.ui.fitScale

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = Prefs(applicationContext)
        val repository = NcmRepository(prefs)

        // 连接后台播放服务（MediaSession）
        PlayerHolder.connect(applicationContext)

        // Android 13+ 通知权限：没有通知就看不到媒体控制
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATION)
        }

        setContent {
            var uiScale by remember { mutableStateOf(prefs.uiScale) }
            var autoFit by remember { mutableStateOf(prefs.autoFit) }
            var edgeInset by remember { mutableStateOf(prefs.edgeInset) }
            var listImages by remember { mutableStateOf(prefs.listImages) }

            val config = LocalConfiguration.current
            // 按屏幕短边等比放大：华强北 360×360 报 160dpi 的表，
            // 不做这一步界面会缩在屏幕中间
            val fit = fitScale(config.screenWidthDp, config.screenHeightDp, autoFit)

            NcmTheme(
                scale = uiScale * fit,
                edgeInset = edgeInset.dp,
                loadListImages = listImages,
            ) {
                NcmApp(
                    repo = repository,
                    prefs = prefs,
                    uiScale = uiScale,
                    onUiScaleChange = {
                        uiScale = it
                        prefs.uiScale = it
                    },
                    autoFit = autoFit,
                    onAutoFitChange = {
                        autoFit = it
                        prefs.autoFit = it
                    },
                    edgeInset = edgeInset,
                    onEdgeInsetChange = {
                        edgeInset = it
                        prefs.edgeInset = it
                    },
                    listImages = listImages,
                    onListImagesChange = {
                        listImages = it
                        prefs.listImages = it
                    },
                    effectiveScale = uiScale * fit,
                    screenWidthDp = config.screenWidthDp,
                    screenHeightDp = config.screenHeightDp,
                    // 不同意使用协议时直接退出应用
                    onExit = { this@MainActivity.finish() },
                )
            }
        }
    }

    companion object {
        private const val REQ_NOTIFICATION = 1001
    }
}
