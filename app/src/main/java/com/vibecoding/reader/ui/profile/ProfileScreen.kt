package com.vibecoding.reader.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibecoding.reader.BuildConfig
import com.vibecoding.reader.data.cloud.AuthRepository
import com.vibecoding.reader.data.cloud.BackgroundRepository
import com.vibecoding.reader.di.AppContainer
import com.vibecoding.reader.ui.common.LocalFrostTransparency
import com.vibecoding.reader.ui.common.frostSurfaceAlpha
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ProfileScreen(
    container: AppContainer,
    authState: AuthRepository.AuthState,
    onShowAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val homeBg by container.backgroundRepository.homePath.collectAsStateWithLifecycle()
    val readerBg by container.backgroundRepository.readerPath.collectAsStateWithLifecycle()
    val frostTransparency by container.backgroundRepository.transparency.collectAsStateWithLifecycle()
    var pickingKind by remember { mutableStateOf<BackgroundRepository.Kind?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val kind = pickingKind
        pickingKind = null
        if (uri != null && kind != null) {
            scope.launch {
                container.backgroundRepository.setImage(kind, uri)
                    .onSuccess {
                        message = if (kind == BackgroundRepository.Kind.HOME) "首页背景已更新" else "阅读背景已更新"
                    }
                    .onFailure { message = it.message ?: "设置背景失败" }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FrostCard {
            if (authState.user == null) {
                Text("未登录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "登录后可上传、下载云端图书，并在不同设备间同步阅读进度",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onShowAuth) { Text("登录 / 注册") }
            } else {
                val user = authState.user
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            user.nickname.take(1).uppercase(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            user.nickname,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            user.email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = {
                        scope.launch {
                            container.authRepository.logout()
                            message = "已退出登录"
                        }
                    }) { Text("退出") }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "阅读进度会在登录后自动同步",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        scope.launch {
                            runCatching { container.progressSync.pullAndApply() }
                                .onSuccess { message = "阅读进度已同步" }
                                .onFailure { message = it.message ?: "同步失败" }
                        }
                    }) { Text("立即同步") }
                }
            }
        }

        FrostCard {
            Text("版本与更新", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "DeepRead v${container.updateController.currentVersionName.removePrefix("v")}（versionCode ${BuildConfig.VERSION_CODE}）",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { container.updateController.checkManually() },
                    enabled = container.updateController.enabled
                ) { Text("检查更新") }
                if (!container.updateController.enabled) {
                    Text(
                        "仅正式版支持检查更新",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        FrostCard {
            Text("背景外观", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                "背景图片只保存在本机，不会上传到服务器。首页与阅读页使用磨砂玻璃材质。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("磨砂透明度", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    "${(frostTransparency * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                "数值越大，背景越清晰；数值越小，磨砂遮罩越实。首页、阅读页和底部栏共用。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = frostTransparency,
                onValueChange = { container.backgroundRepository.setTransparency(it) },
                valueRange = 0.05f..0.95f,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            BackgroundRow(
                title = "首页背景",
                currentPath = homeBg,
                onPick = {
                    pickingKind = BackgroundRepository.Kind.HOME
                    picker.launch(arrayOf("image/*"))
                },
                onClear = {
                    scope.launch {
                        container.backgroundRepository.clear(BackgroundRepository.Kind.HOME)
                        message = "已清除首页背景"
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            BackgroundRow(
                title = "阅读背景",
                currentPath = readerBg,
                onPick = {
                    pickingKind = BackgroundRepository.Kind.READER
                    picker.launch(arrayOf("image/*"))
                },
                onClear = {
                    scope.launch {
                        container.backgroundRepository.clear(BackgroundRepository.Kind.READER)
                        message = "已清除阅读背景"
                    }
                }
            )
        }

        message?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BackgroundRow(
    title: String,
    currentPath: String?,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Text(
                if (currentPath.isNullOrBlank()) "未设置" else "已设置",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onPick) { Text(if (currentPath.isNullOrBlank()) "选择图片" else "更换图片") }
        if (!currentPath.isNullOrBlank()) {
            TextButton(onClick = onClear) { Text("清除") }
        }
    }
}

@Composable
private fun FrostCard(content: @Composable () -> Unit) {
    val frostAlpha = frostSurfaceAlpha(LocalFrostTransparency.current)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = frostAlpha),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}
