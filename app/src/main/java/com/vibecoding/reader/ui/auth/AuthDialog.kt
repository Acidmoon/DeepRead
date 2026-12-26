package com.vibecoding.reader.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.vibecoding.reader.data.cloud.AuthRepository
import com.vibecoding.reader.data.cloud.CloudUser
import kotlinx.coroutines.launch

enum class AuthMode { LOGIN, REGISTER, FORGOT }

@Composable
fun AuthDialog(
    authRepository: AuthRepository,
    initialMode: AuthMode = AuthMode.LOGIN,
    onDismiss: () -> Unit,
    onSuccess: (CloudUser) -> Unit
) {
    var mode by remember { mutableStateOf(initialMode) }
    var account by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sendingCode by remember { mutableStateOf(false) }
    var resetDone by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun switchMode(next: AuthMode) {
        mode = next
        error = null
        notice = null
    }

    fun handleError(e: Throwable) {
        error = e.message?.takeIf { it.isNotBlank() } ?: "操作失败，请稍后再试"
    }

    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    when (mode) {
                        AuthMode.LOGIN -> "登录 DeepRead"
                        AuthMode.REGISTER -> "注册 DeepRead 账号"
                        AuthMode.FORGOT -> "找回密码"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    when (mode) {
                        AuthMode.LOGIN -> "登录后可上传、下载云端图书并同步阅读进度"
                        AuthMode.REGISTER -> "验证码会发送到你的邮箱"
                        AuthMode.FORGOT -> "我们会向注册邮箱发送验证码"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (mode == AuthMode.LOGIN) {
                    OutlinedTextField(
                        value = account,
                        onValueChange = { account = it },
                        label = { Text("邮箱或昵称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("邮箱") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it.filter(Char::isDigit).take(6) },
                            label = { Text("验证码") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            enabled = !sendingCode && !busy && cooldown <= 0 && email.isNotBlank(),
                            onClick = {
                                if (email.isBlank()) return@TextButton
                                sendingCode = true
                                error = null
                                notice = null
                                scope.launch {
                                    runCatching {
                                        if (mode == AuthMode.REGISTER) {
                                            authRepository.requestRegisterCode(email)
                                        } else {
                                            authRepository.requestResetCode(email)
                                        }
                                    }.onSuccess {
                                        notice = "验证码已发送，请查收邮箱（含垃圾箱）"
                                        cooldown = 60
                                        scope.launch {
                                            while (cooldown > 0) {
                                                kotlinx.coroutines.delay(1000)
                                                cooldown -= 1
                                            }
                                        }
                                    }.onFailure { handleError(it) }
                                    sendingCode = false
                                }
                            }
                        ) {
                            Text(if (sendingCode) "发送中…" else if (cooldown > 0) "${cooldown}s" else "发送验证码")
                        }
                    }
                    if (mode == AuthMode.REGISTER) {
                        OutlinedTextField(
                            value = nickname,
                            onValueChange = { nickname = it },
                            label = { Text("昵称（可选）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (mode == AuthMode.REGISTER) "密码（至少 8 位）" else "新密码（至少 8 位）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                notice?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            runCatching {
                                when (mode) {
                                    AuthMode.LOGIN -> onSuccess(authRepository.login(account, password))
                                    AuthMode.REGISTER -> onSuccess(
                                        authRepository.register(email, password, nickname, code)
                                    )
                                    AuthMode.FORGOT -> {
                                        authRepository.resetPassword(email, code, password)
                                        resetDone = true
                                    }
                                }
                            }.onFailure { handleError(it) }
                            busy = false
                            if (resetDone) {
                                resetDone = false
                                password = ""
                                code = ""
                                switchMode(AuthMode.LOGIN)
                                notice = "密码已重置，请使用新密码登录"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            when (mode) {
                                AuthMode.LOGIN -> "登录"
                                AuthMode.REGISTER -> "注册并登录"
                                AuthMode.FORGOT -> "重置密码"
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    when (mode) {
                        AuthMode.LOGIN -> {
                            TextButton(onClick = { switchMode(AuthMode.REGISTER) }) { Text("注册账号") }
                            TextButton(onClick = { switchMode(AuthMode.FORGOT) }) { Text("忘记密码") }
                        }
                        AuthMode.REGISTER -> {
                            TextButton(onClick = { switchMode(AuthMode.LOGIN) }) { Text("已有账号，去登录") }
                        }
                        AuthMode.FORGOT -> {
                            TextButton(onClick = { switchMode(AuthMode.LOGIN) }) { Text("返回登录") }
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}