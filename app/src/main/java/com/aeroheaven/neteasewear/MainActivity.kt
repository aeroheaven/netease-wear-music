package com.aeroheaven.neteasewear

import android.Manifest
import android.content.pm.PackageManager
import android.view.KeyEvent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.OnBackPressedCallback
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
import com.aeroheaven.neteasewear.ui.DebugLog
import com.aeroheaven.neteasewear.ui.NcmApp
import com.aeroheaven.neteasewear.ui.Nav
import com.aeroheaven.neteasewear.ui.NcmTheme
import com.aeroheaven.neteasewear.ui.fitScale

class MainActivity : ComponentActivity() {

    /** 需要在按键回调里写诊断信息，所以是成员而不是 onCreate 的局部变量 */
    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = Prefs(applicationContext)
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

        // 返回键拦截。
        //
        // 只靠 Compose 的 BackHandler 不够：华强北这类 wear 固件的侧键不一定发标准
        // KEYCODE_BACK（常见的是 ESCAPE / STEM_PRESS / HEADSET_HOOK），有的甚至直接
        // 把 Activity 退到后台，用户看到的就是「在子页面按返回，一下回到首页」。
        // 这里在 Activity 层兜住这些键，统一交给 Nav 出栈。
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (!Nav.handleSystemBack()) {
                        // 已经在根页面：交还系统，正常退出
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            },
        )

        // 诊断日志要版本与设备信息，趁 setContent 之前注入（第一条 boot 记录就在这）
        runCatching {
            val info = packageManager.getPackageInfo(packageName, 0)
            @Suppress("DEPRECATION")
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
            DebugLog.init(this, info.versionName ?: "?", code)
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

    /**
     * 兜住非标准的「返回」键。
     *
     * 关键点：
     * - `KEYCODE_BACK` **不在这里处理**。它是标准流程，由 OnBackPressedDispatcher
     *   （上面注册的 callback + Compose 的 BackHandler）负责，手动拦截反而会造成
     *   down / up 各退一层 —— 一次按键跳两级，看起来就是「一下子回到首页」。
     * - 华强北这类固件的侧键常发 ESCAPE / MENU / STEM_* / HEADSETHOOK，
     *   这些不会走 dispatcher，只在 **down** 事件上出栈一次，up 只负责消费掉，
     *   避免同一次按键被算成两次返回。
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        // 诊断：记下按过的键，设置页可查（杂牌固件的侧键键值各家不同）
        // 诊断：记下按过的键，设置页可查（杂牌固件的侧键键值各家不同），日志里也留一条
        if (event.repeatCount == 0) {
            prefs.noteKey(keyCode)
            DebugLog.i("key", KeyEvent.keyCodeToString(keyCode))
        }
        if (isCustomBackKey(keyCode) && event.repeatCount == 0) {
            customBackConsumed = Nav.handleSystemBack()
            if (customBackConsumed) return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (isCustomBackKey(keyCode)) {
            val consumed = customBackConsumed
            customBackConsumed = false
            // 即使 down 阶段没退成功，也要把 up 吃掉，免得系统当作首页键退出应用
            return consumed || super.onKeyUp(keyCode, event)
        }
        return super.onKeyUp(keyCode, event)
    }

    /** 这些键在这类表上被当成「返回」用，但不会进 OnBackPressedDispatcher */
    private fun isCustomBackKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_ESCAPE,
        KeyEvent.KEYCODE_MENU,
        KeyEvent.KEYCODE_STEM_1,
        KeyEvent.KEYCODE_STEM_2,
        KeyEvent.KEYCODE_STEM_3,
        KeyEvent.KEYCODE_HEADSETHOOK,
        -> true

        else -> false
    }

    /** 一次按键只允许出栈一次 */
    private var customBackConsumed = false

    companion object {
        private const val REQ_NOTIFICATION = 1001
    }
}
