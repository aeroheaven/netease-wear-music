package com.aeroheaven.neteasewear.data

import android.content.Context
import androidx.core.content.edit

/** 轻量偏好存储：登录态、音质、账号信息 */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("ncm_wear", Context.MODE_PRIVATE)

    var cookie: String
        get() = sp.getString(KEY_COOKIE, "").orEmpty()
        set(value) = sp.edit { putString(KEY_COOKIE, value) }

    /** standard / higher / exhigh / lossless / hires */
    var quality: String
        get() = sp.getString(KEY_QUALITY, "exhigh") ?: "exhigh"
        set(value) = sp.edit { putString(KEY_QUALITY, value) }

    var uid: String
        get() = sp.getString(KEY_UID, "").orEmpty()
        set(value) = sp.edit { putString(KEY_UID, value) }

    var nickname: String
        get() = sp.getString(KEY_NICKNAME, "").orEmpty()
        set(value) = sp.edit { putString(KEY_NICKNAME, value) }

    var avatar: String
        get() = sp.getString(KEY_AVATAR, "").orEmpty()
        set(value) = sp.edit { putString(KEY_AVATAR, value) }

    /** 界面整体比例（0.7 ~ 1.3），用户手动调，用来适配不同表盘尺寸和视力 */
    var uiScale: Float
        get() = sp.getFloat(KEY_UI_SCALE, 1.0f).coerceIn(0.7f, 1.3f)
        set(value) = sp.edit { putFloat(KEY_UI_SCALE, value.coerceIn(0.7f, 1.3f)) }

    fun clear() = sp.edit { clear() }

    companion object {
        private const val KEY_COOKIE = "cookie"
        private const val KEY_QUALITY = "quality"
        private const val KEY_UID = "uid"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_AVATAR = "avatar"
        private const val KEY_UI_SCALE = "ui_scale"

        val QUALITY_LABELS: Map<String, String> = linkedMapOf(
            "standard" to "标准 128k",
            "higher" to "较高 192k",
            "exhigh" to "极高 320k",
            "lossless" to "无损",
            "hires" to "Hi-Res",
        )
    }
}
