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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroheaven.neteasewear.ui.components.LoadingBox
import com.aeroheaven.neteasewear.ui.components.Muted
import com.aeroheaven.neteasewear.ui.components.WatchScreen
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField

/**
 * 登录页。
 *
 * 手表上打字很痛苦，所以「粘贴 Cookie」是主推方式：
 * 用户在手机上复制 `MUSIC_U=...`，通过手表输入法粘贴即可。
 */
@Composable
fun LoginScreen(
    loading: Boolean,
    error: String?,
    onPasswordLogin: (phone: String, password: String) -> Unit,
    onCookieLogin: (cookie: String) -> Unit,
) {
    var mode by remember { mutableStateOf(Mode.Cookie) }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var cookie by remember { mutableStateOf("") }

    if (loading) {
        LoadingBox(text = "登录中…")
        return
    }

    WatchScreen {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "网易云音乐",
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )

            when (mode) {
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
                        text = "手机端登录后在抓包工具里复制 Cookie，粘贴到这里",
                        fontSize = 8.sp,
                        color = Muted,
                    )
                    Button(
                        onClick = { onCookieLogin(cookie) },
                        enabled = cookie.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = "登录", fontSize = 12.sp)
                    }
                }

                Mode.Password -> {
                    TextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = "手机号",
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextField(
                        value = password,
                        onValueChange = { password = it },
                        label = "密码",
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onPasswordLogin(phone, password) },
                        enabled = phone.isNotBlank() && password.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = "登录", fontSize = 12.sp)
                    }
                    Text(
                        text = "密码登录可能触发风控（-462），失败请改用 Cookie",
                        fontSize = 8.sp,
                        color = Muted,
                    )
                }
            }

            if (error != null) {
                Text(text = error, fontSize = 9.sp, color = androidx.compose.ui.graphics.Color(0xFFFF6B6B))
            }

            Spacer(Modifier.height(2.dp))
            TextButton(
                text = if (mode == Mode.Cookie) "改用手机号密码登录" else "改用 Cookie 登录",
                onClick = { mode = if (mode == Mode.Cookie) Mode.Password else Mode.Cookie },
            )
        }
    }
}

private enum class Mode { Cookie, Password }
