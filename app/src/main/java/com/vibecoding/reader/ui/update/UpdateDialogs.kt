package com.vibecoding.reader.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.vibecoding.reader.data.update.UpdateController
import com.vibecoding.reader.data.update.UpdateUiState
import com.vibecoding.reader.domain.update.UpdateErrorFormatter
import com.vibecoding.reader.domain.update.UpdateOffer
import com.vibecoding.reader.domain.update.UpdateStreamSaver

@Composable
fun UpdateHost(
    controller: UpdateController,
    autoCheckOnEnter: Boolean = false
) {
    val state by controller.ui.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(autoCheckOnEnter, controller) {
        if (autoCheckOnEnter) controller.checkSilentlyIfEnabled()
    }
    LaunchedEffect(controller, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            controller.onHostResumed()
        }
    }
    when (val current = state) {
        UpdateUiState.Idle -> Unit
        UpdateUiState.Checking -> CheckingDialog(onCancel = controller::cancelCheck)
        is UpdateUiState.Prompt -> PromptDialog(
            currentVersionName = controller.currentVersionName,
            offer = current.offer,
            onConfirm = { controller.confirmDownload(current.offer) },
            onDismiss = controller::dismissPrompt
        )
        is UpdateUiState.Downloading -> DownloadDialog(
            offer = current.offer,
            downloaded = current.downloaded,
            total = current.total,
            onCancel = controller::cancelDownload
        )
        is UpdateUiState.Verifying -> VerifyingDialog(offer = current.offer)
        is UpdateUiState.ReadyToInstall -> ReadyDialog(
            offer = current.offer,
            onInstall = { controller.requestInstall(current.offer, current.file) },
            onDismiss = controller::dismissPrompt
        )
        is UpdateUiState.PermissionRequired -> PermissionDialog(
            deniedAfterReturn = current.deniedAfterReturn,
            onOpenSettings = controller::openInstallPermissionSettings,
            onDismiss = {
                if (current.deniedAfterReturn) {
                    controller.cancelPermissionRequired()
                } else {
                    controller.declineInstallPermission()
                }
            }
        )
        is UpdateUiState.Installing -> InstallingDialog(
            canReturn = current.canReturn,
            onRetryInstall = { controller.requestInstall(current.offer, current.file) },
            onDefer = controller::deferInstall
        )
        is UpdateUiState.Message -> MessageDialog(
            title = current.title,
            text = current.text,
            onRetry = current.retryKind?.let { kind -> { controller.retry(kind) } },
            onDismiss = controller::dismissPrompt
        )
    }
}

@Composable
private fun CheckingDialog(onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("检查更新") },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp
                )
                Spacer(Modifier.width(16.dp))
                Text("正在检查新版本…")
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text("取消") } }
    )
}

@Composable
private fun PromptDialog(
    currentVersionName: String,
    offer: UpdateOffer,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentLabel = UpdateErrorFormatter.formatVersion(currentVersionName)
    val nextLabel = UpdateErrorFormatter.formatVersion(offer.manifest.versionName)
    val versionLine = if (currentLabel.isNotEmpty()) {
        "当前版本 $currentLabel → 新版本 $nextLabel"
    } else {
        "新版本 $nextLabel"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("发现新版本") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(versionLine, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "安装包大小：${UpdateStreamSaver.formatSize(offer.manifest.bytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (offer.belowMinSupported || offer.manifest.mandatory) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "当前版本过低，建议尽快更新。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (offer.manifest.releaseNotes.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text("更新内容", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        offer.manifest.releaseNotes.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "下载完成后将由系统提示你确认安装。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("下载") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("稍后") } }
    )
}

@Composable
private fun DownloadDialog(
    offer: UpdateOffer,
    downloaded: Long,
    total: Long,
    onCancel: () -> Unit
) {
    val progress = UpdateStreamSaver.coerceProgress(downloaded, total)
    val percent = (progress * 100f).toInt().coerceIn(0, 100)
    val versionLabel = UpdateErrorFormatter.formatVersion(offer.manifest.versionName)
    AlertDialog(
        onDismissRequest = {},
        title = { Text("正在下载 $versionLabel") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "${UpdateStreamSaver.formatSize(downloaded)} / ${UpdateStreamSaver.formatSize(total)}"
                    )
                    Text("$percent%")
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Row(modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onCancel) { Text("取消") }
            }
        }
    )
}

@Composable
private fun VerifyingDialog(offer: UpdateOffer) {
    val versionLabel = UpdateErrorFormatter.formatVersion(offer.manifest.versionName)
    AlertDialog(
        onDismissRequest = {},
        title = { Text("正在准备 $versionLabel") },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp
                )
                Spacer(Modifier.width(16.dp))
                Text("正在检查安装包完整性…")
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun ReadyDialog(offer: UpdateOffer, onInstall: () -> Unit, onDismiss: () -> Unit) {
    val versionLabel = UpdateErrorFormatter.formatVersion(offer.manifest.versionName)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("更新已就绪") },
        text = { Text("新版本 $versionLabel 已下载完成。点击「安装」后，系统会弹出确认界面，不会静默安装。") },
        confirmButton = { TextButton(onClick = onInstall) { Text("安装") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("稍后") } }
    )
}

@Composable
private fun PermissionDialog(
    deniedAfterReturn: Boolean,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (deniedAfterReturn) "尚未开启安装权限" else "需要安装权限") },
        text = {
            Text(
                if (deniedAfterReturn) {
                    "尚未开启安装权限，无法安装更新。请在系统设置中允许本应用安装未知应用后再试。"
                } else {
                    "需要开启「安装未知应用」权限以完成更新。开启后返回应用即可继续安装。"
                }
            )
        },
        confirmButton = {
            TextButton(onClick = onOpenSettings) {
                Text(if (deniedAfterReturn) "重新前往设置" else "去开启权限")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (deniedAfterReturn) "取消" else "暂不安装")
            }
        }
    )
}

@Composable
private fun InstallingDialog(
    canReturn: Boolean,
    onRetryInstall: () -> Unit,
    onDefer: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (canReturn) onDefer() },
        title = { Text(if (canReturn) "等待系统安装" else "正在准备安装") },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    if (canReturn) {
                        "如果系统安装界面未弹出或已关闭，可点击「重新安装」，或选择「稍后安装」。"
                    } else {
                        "正在将更新交给系统安装，请在弹出的系统界面中确认。"
                    }
                )
            }
        },
        confirmButton = {
            if (canReturn) {
                TextButton(onClick = onRetryInstall) { Text("重新安装") }
            }
        },
        dismissButton = if (canReturn) {
            { TextButton(onClick = onDefer) { Text("稍后安装") } }
        } else null
    )
}

@Composable
private fun MessageDialog(
    title: String,
    text: String,
    onRetry: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            if (onRetry != null) {
                TextButton(onClick = onRetry) { Text("重试") }
            } else {
                TextButton(onClick = onDismiss) { Text("确定") }
            }
        },
        dismissButton = if (onRetry != null) {
            { TextButton(onClick = onDismiss) { Text("关闭") } }
        } else null
    )
}
