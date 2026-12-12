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
import androidx.core.content.ContextCompat
import com.aeroheaven.neteasewear.data.NcmRepository
import com.aeroheaven.neteasewear.data.Prefs
import com.aeroheaven.neteasewear.player.PlayerHolder
import com.aeroheaven.neteasewear.ui.NcmApp
import com.aeroheaven.neteasewear.ui.NcmTheme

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
            NcmTheme(scale = uiScale) {
                NcmApp(
                    repo = repository,
                    prefs = prefs,
                    uiScale = uiScale,
                    onUiScaleChange = {
                        uiScale = it
                        prefs.uiScale = it
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            // Activity 真正结束时不主动断开：播放由前台服务接管
        }
    }

    companion object {
        private const val REQ_NOTIFICATION = 1001
    }
}
