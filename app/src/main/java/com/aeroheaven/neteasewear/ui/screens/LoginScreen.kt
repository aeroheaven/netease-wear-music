package com.aeroheaven.neteasewear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.data.NcmRepository
import com.aeroheaven.neteasewear.ui.Accent
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.QrCode
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import com.aeroheaven.neteasewear.ui.mini.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField

private enum class Mode { Qr, Sms, Email, Cookie }

/**
 * 登录页，三种方式：
 *
 * 1. **扫码**（默认）—— 手表出码，手机网易云 App 扫，全程不用在表盘上打字
 * 2. **验证码** —— 走穿戴端 eapi 发短信，不触发 PC 端风控 `-462`
 * 3. **邮箱** —— 邮箱 + 密码（weapi），没有手机号时用它
 * 4. **Cookie** —— 兜底方案，粘贴 `MUSIC_U=...`
 */
@Composable
fun LoginScreen(repo: NcmRepository, onLoggedIn: () -> Unit) {
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(Mode.Qr) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // ---- 扫码 ----
    var qrKey by remember { mutableStateOf<String?>(null) }
    var qrStatus by remember { mutableStateOf("正在获取二维码…") }
    var qrDead by remember { mutableStateOf(false) }
    var qrBusy by remember { mutableStateOf(false) }

    // ---- 验证码 / 密码 ----
    var phone by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var emailPass by remember { mutableStateOf("") }
    var cookie by remember { mutableStateOf("") }

    fun loadQr() {
        if (qrBusy) return
        qrBusy = true
        qrKey = null
        qrDead = false
        qrStatus = "正在获取二维码…"
        scope.launch {
            runCatching { repo.qrCreate() }
                .onSuccess {
                    qrKey = it
                    qrStatus = "手机网易云 App → 扫一扫"
                }
                .onFailure {
                    qrStatus = it.message ?: "获取二维码失败"
                    qrDead = true
                }
            qrBusy = false
        }
    }

    fun submit(action: suspend () -> Unit) {
        loading = true
        error = null
        scope.launch {
            try {
                action()
                onLoggedIn()
            } catch (t: Throwable) {
                error = t.message ?: "登录失败"
            } finally {
                loading = false
            }
        }
    }

    // 进入扫码模式时自动要一张码
    LaunchedEffect(mode) {
        if (mode == Mode.Qr && qrKey == null && !qrDead) loadQr()
    }

    // 轮询扫码状态：800 过期 / 801 等待 / 802 已扫待确认 / 803 成功
    LaunchedEffect(qrKey, mode) {
        val key = qrKey ?: return@LaunchedEffect
        if (mode != Mode.Qr) return@LaunchedEffect
        while (isActive) {
            delay(2000)
            val code = runCatching { repo.qrCheck(key) }.getOrNull() ?: continue
            when (code) {
                800 -> {
                    qrStatus = "二维码已过期，点「刷新」重试"
                    qrDead = true
                    break
                }
                801 -> qrStatus = "等待手机扫码…"
                802 -> qrStatus = "已扫码，请在手机上确认"
                803 -> {
                    qrStatus = "登录成功"
                    onLoggedIn()
                    break
                }
            }
        }
    }

    WatchScreen {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            when (mode) {
                Mode.Qr -> {
                    Text(
                        text = "扫码登录",
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    )
                    qrKey?.let { key ->
                        QrCode(content = "https://music.163.com/login?codekey=$key")
                    }
                    Text(
                        text = qrStatus,
                        fontSize = 11.sp,
                        color = if (qrDead) Color(0xFFFF6B6B) else Muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        text = if (qrDead) "刷新二维码" else "换一张",
                        onClick = { loadQr() },
                        minHeight = 32.dp,
                    )
                }

                Mode.Sms -> {
                    TextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = "手机号",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextField(
                        value = captcha,
                        onValueChange = { captcha = it },
                        label = "验证码",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                runCatching { repo.sendCaptcha(phone) }
                                    .onSuccess { error = "验证码已发送" }
                                    .onFailure { error = it.message ?: "发送失败" }
                            }
                        },
                        enabled = phone.length >= 6,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = "获取验证码", fontSize = 13.sp)
                    }
                    Button(
                        onClick = { submit { repo.loginWithCaptcha(phone, captcha) } },
                        enabled = phone.length >= 6 && captcha.isNotBlank() && !loading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = if (loading) "登录中…" else "登录", fontSize = 13.sp)
                    }
                    TextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "或使用密码登录",
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        text = "密码登录",
                        onClick = { submit { repo.login(phone, password) } },
                        enabled = phone.isNotBlank() && password.isNotBlank() && !loading,
                    )
                }

                Mode.Email -> {
                    TextField(
                        value = email,
                        onValueChange = { email = it },
                        label = "邮箱 / 账号",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextField(
                        value = emailPass,
                        onValueChange = { emailPass = it },
                        label = "密码",
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { submit { repo.loginEmail(email, emailPass) } },
                        enabled = email.contains("@") && emailPass.isNotBlank() && !loading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = if (loading) "登录中…" else "邮箱登录", fontSize = 13.sp)
                    }
                }

                Mode.Cookie -> {
                    TextField(
                        value = cookie,
                        onValueChange = { cookie = it },
                        label = "MUSIC_U Cookie",
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "手机端抓包复制 Cookie，粘贴到这里",
                        fontSize = 10.sp,
                        color = Muted,
                    )
                    Button(
                        onClick = { submit { repo.loginWithCookie(cookie) } },
                        enabled = cookie.isNotBlank() && !loading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = if (loading) "登录中…" else "登录", fontSize = 13.sp)
                    }
                }
            }

            error?.let {
                Text(
                    text = it,
                    fontSize = 11.sp,
                    color = if (it.contains("已发送")) Accent else Color(0xFFFF6B6B),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(2.dp))
            TextButton(
                text = when (mode) {
                    Mode.Qr -> "改用验证码登录"
                    Mode.Sms -> "改用邮箱登录"
                    Mode.Email -> "改用 Cookie 登录"
                    Mode.Cookie -> "改用扫码登录"
                },
                onClick = {
                    error = null
                    mode = when (mode) {
                        Mode.Qr -> Mode.Sms
                        Mode.Sms -> Mode.Email
                        Mode.Email -> Mode.Cookie
                        Mode.Cookie -> Mode.Qr
                    }
                },
                minHeight = 30.dp,
            )
        }
    }
}
