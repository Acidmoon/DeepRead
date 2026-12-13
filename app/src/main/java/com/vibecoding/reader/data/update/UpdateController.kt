package com.vibecoding.reader.data.update

import android.content.Context
import com.vibecoding.reader.BuildConfig
import com.vibecoding.reader.domain.update.GithubRepo
import com.vibecoding.reader.domain.update.UpdateCheckOutcome
import com.vibecoding.reader.domain.update.UpdateError
import com.vibecoding.reader.domain.update.UpdateErrorFormatter
import com.vibecoding.reader.domain.update.UpdateManifestParser
import com.vibecoding.reader.domain.update.UpdateNoticeKind
import com.vibecoding.reader.domain.update.UpdateOffer
import com.vibecoding.reader.domain.update.UpdateStreamSaver
import com.vibecoding.reader.domain.update.UpdateVersionPolicy
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class UpdateRetryKind {
    data object Check : UpdateRetryKind()
    data class Download(val offer: UpdateOffer) : UpdateRetryKind()
    data class Install(val offer: UpdateOffer, val file: File) : UpdateRetryKind()
}

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data class Prompt(val offer: UpdateOffer, val kind: UpdateNoticeKind) : UpdateUiState()
    data class Downloading(
        val offer: UpdateOffer,
        val downloaded: Long,
        val total: Long
    ) : UpdateUiState()
    data class Verifying(val offer: UpdateOffer) : UpdateUiState()
    data class ReadyToInstall(val offer: UpdateOffer, val file: File) : UpdateUiState()
    data class PermissionRequired(
        val offer: UpdateOffer,
        val file: File,
        val deniedAfterReturn: Boolean = false
    ) : UpdateUiState()
    data class Installing(
        val offer: UpdateOffer,
        val file: File,
        val canReturn: Boolean = false
    ) : UpdateUiState()
    data class Message(
        val title: String,
        val text: String,
        val isError: Boolean,
        val retryKind: UpdateRetryKind? = null
    ) : UpdateUiState()
}

class UpdateController(
    context: Context,
    val enabled: Boolean,
    private val currentVersionCode: Int,
    private val repository: GithubUpdateRepository,
    private val store: UpdateFileStore,
    private val verifier: UpdateApkVerifier,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    private val canRequestInstall: () -> Boolean = {
        UpdateInstallSupport.canRequestInstall(context.applicationContext)
    },
    private val openUnknownSources: () -> Unit = {
        val app = context.applicationContext
        app.startActivity(UpdateInstallSupport.unknownSourcesIntent(app.packageName))
    },
    private val startInstallSession: (File) -> Unit = { file ->
        UpdateInstallSupport.startSession(context.applicationContext, file)
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main
) {
    private val _ui = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val ui: StateFlow<UpdateUiState> = _ui.asStateFlow()

    private var work: Job? = null
    private val cancelled = AtomicBoolean(false)
    private val activeOpId = AtomicLong(0L)
    private var lastOffer: UpdateOffer? = null

    fun onHomeEntered() {
        checkSilentlyIfEnabled()
    }

    fun checkSilentlyIfEnabled() {
        store.cleanupObsolete()
        restorePending()
        if (!enabled) return
        if (_ui.value !is UpdateUiState.Idle || work?.isActive == true) return
        if (!UpdateVersionPolicy.shouldAutoCheck(store.lastAutoCheckAtMs.takeIf { it > 0L }, nowMs())) {
            return
        }
        startCheck(UpdateNoticeKind.Silent)
    }

    fun checkManually() {
        if (!enabled) {
            _ui.value = UpdateUiState.Message(
                title = "检查更新",
                text = "当前版本暂不支持应用内检查更新。",
                isError = false
            )
            return
        }
        startCheck(UpdateNoticeKind.Manual)
    }

    fun cancelCheck() {
        activeOpId.incrementAndGet()
        cancelled.set(true)
        work?.cancel()
        work = null
        _ui.value = UpdateUiState.Idle
    }

    fun dismissPrompt() {
        val state = _ui.value
        if (state is UpdateUiState.Checking) {
            cancelCheck()
            return
        }
        if (state is UpdateUiState.Prompt) {
            store.dismissedVersionCode = state.offer.manifest.versionCode
        }
        _ui.value = UpdateUiState.Idle
    }

    fun confirmDownload(offer: UpdateOffer) {
        if (!enabled) return
        val opId = activeOpId.incrementAndGet()
        work?.cancel()
        cancelled.set(false)
        _ui.value = UpdateUiState.Downloading(offer, 0L, offer.manifest.bytes)
        work = scope.launch(ioDispatcher) {
            downloadAndVerify(offer, opId)
        }
    }

    fun cancelDownload() {
        val state = _ui.value
        activeOpId.incrementAndGet()
        cancelled.set(true)
        work?.cancel()
        work = null
        _ui.value = UpdateUiState.Idle
        if (state is UpdateUiState.Downloading) {
            val versionCode = state.offer.manifest.versionCode
            scope.launch(ioDispatcher) {
                store.deleteIfNotPending(store.newApkFile(versionCode))
            }
        }
    }

    fun requestInstall(offer: UpdateOffer, file: File) {
        if (!file.isFile) {
            _ui.value = UpdateUiState.Message(
                title = "安装失败",
                text = "未找到已下载的安装包，请重新下载。",
                isError = true,
                retryKind = UpdateRetryKind.Download(offer)
            )
            return
        }
        store.pendingInstallFile = file
        lastOffer = offer
        if (!canRequestInstall()) {
            _ui.value = UpdateUiState.PermissionRequired(
                offer = offer,
                file = file,
                deniedAfterReturn = false
            )
            return
        }
        commitInstall(offer, file)
    }

    fun openInstallPermissionSettings() {
        val state = _ui.value as? UpdateUiState.PermissionRequired ?: return
        if (canRequestInstall()) {
            commitInstall(state.offer, state.file)
            return
        }
        try {
            openUnknownSources()
        } catch (e: Exception) {
            _ui.value = UpdateUiState.Message(
                title = "无法打开权限设置",
                text = "未能打开系统权限设置，请手动在系统设置中开启「安装未知应用」权限后重试。",
                isError = true,
                retryKind = UpdateRetryKind.Install(state.offer, state.file)
            )
        }
    }

    fun declineInstallPermission() {
        val state = _ui.value as? UpdateUiState.PermissionRequired ?: return
        _ui.value = UpdateUiState.ReadyToInstall(state.offer, state.file)
    }

    fun cancelPermissionRequired() {
        if (_ui.value is UpdateUiState.PermissionRequired) {
            _ui.value = UpdateUiState.Idle
        }
    }

    fun deferInstall() {
        val state = _ui.value as? UpdateUiState.Installing ?: return
        if (state.canReturn) {
            _ui.value = UpdateUiState.Idle
        }
    }

    fun retry(kind: UpdateRetryKind) {
        when (kind) {
            UpdateRetryKind.Check -> checkManually()
            is UpdateRetryKind.Download -> confirmDownload(kind.offer)
            is UpdateRetryKind.Install -> requestInstall(kind.offer, kind.file)
        }
    }

    fun onHostResumed() {
        when (val state = _ui.value) {
            is UpdateUiState.PermissionRequired -> {
                if (canRequestInstall()) {
                    commitInstall(state.offer, state.file)
                } else if (!state.deniedAfterReturn) {
                    _ui.value = state.copy(deniedAfterReturn = true)
                }
            }
            is UpdateUiState.Installing -> {
                if (!state.canReturn) {
                    _ui.value = state.copy(canReturn = true)
                }
            }
            else -> Unit
        }
    }

    fun onInstallFinished(file: File?, error: String?) {
        scope.launch(ioDispatcher) {
            if (error == null) {
                store.pendingInstallFile = null
                file?.delete()
                store.cleanupObsolete()
                lastOffer = null
                withContext(mainDispatcher) {
                    _ui.value = UpdateUiState.Message(
                        title = "更新已完成",
                        text = "新版本已安装完成。",
                        isError = false
                    )
                }
                return@launch
            }
            val offer = lastOffer
            val fileExists = file != null && file.isFile
            val aborted = error == "已取消安装" || "ABORTED" in error.uppercase()
            withContext(mainDispatcher) {
                if (aborted) {
                    if (offer != null && fileExists) {
                        _ui.value = UpdateUiState.ReadyToInstall(offer, file!!)
                    } else {
                        _ui.value = UpdateUiState.Message(
                            title = "已取消安装",
                            text = "你可以随时重新检查更新并安装。",
                            isError = false
                        )
                    }
                } else {
                    _ui.value = UpdateUiState.Message(
                        title = "安装失败",
                        text = UpdateErrorFormatter.formatInstallStatus(error),
                        isError = true,
                        retryKind = if (offer != null && fileExists) {
                            UpdateRetryKind.Install(offer, file!!)
                        } else {
                            UpdateRetryKind.Check
                        }
                    )
                }
            }
        }
    }

    private fun restorePending() {
        val pending = store.pendingInstallFile ?: return
        val offer = lastOffer ?: return
        _ui.value = UpdateUiState.ReadyToInstall(offer, pending)
    }

    private fun startCheck(kind: UpdateNoticeKind) {
        val opId = activeOpId.incrementAndGet()
        work?.cancel()
        cancelled.set(false)
        if (kind == UpdateNoticeKind.Manual) {
            _ui.value = UpdateUiState.Checking
        }
        work = scope.launch(ioDispatcher) {
            val outcome = try {
                repository.check(currentVersionCode, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateError) {
                UpdateCheckOutcome.Failed(e)
            } catch (e: Exception) {
                UpdateCheckOutcome.Failed(
                    UpdateError.Network(
                        UpdateErrorFormatter.formatException(e, "网络连接异常，请检查网络后重试。")
                    )
                )
            }
            if (cancelled.get() || activeOpId.get() != opId) return@launch
            if (kind == UpdateNoticeKind.Silent) {
                store.lastAutoCheckAtMs = nowMs()
            }
            withContext(mainDispatcher) {
                if (cancelled.get() || activeOpId.get() != opId) return@withContext
                applyOutcome(outcome, kind)
            }
        }
    }

    private fun applyOutcome(outcome: UpdateCheckOutcome, kind: UpdateNoticeKind) {
        when (outcome) {
            UpdateCheckOutcome.Disabled ->
                _ui.value = if (kind == UpdateNoticeKind.Manual) {
                    UpdateUiState.Message(
                        title = "检查更新",
                        text = "当前版本暂不支持应用内检查更新。",
                        isError = false
                    )
                } else UpdateUiState.Idle
            UpdateCheckOutcome.UpToDate ->
                _ui.value = if (kind == UpdateNoticeKind.Manual) {
                    val ver = UpdateErrorFormatter.formatVersion(currentVersionName)
                    val text = if (ver.isNotEmpty()) {
                        "当前版本 $ver 已是最新版本。"
                    } else {
                        "当前已是最新版本。"
                    }
                    UpdateUiState.Message(
                        title = "已是最新版本",
                        text = text,
                        isError = false
                    )
                } else UpdateUiState.Idle
            UpdateCheckOutcome.NoPublishedRelease ->
                _ui.value = if (kind == UpdateNoticeKind.Manual) {
                    UpdateUiState.Message(
                        title = "暂无可用更新",
                        text = "当前还没有可更新的正式版本。",
                        isError = false
                    )
                } else UpdateUiState.Idle
            is UpdateCheckOutcome.RateLimited ->
                _ui.value = if (kind == UpdateNoticeKind.Manual) {
                    UpdateUiState.Message(
                        title = "检查过于频繁",
                        text = UpdateErrorFormatter.formatRateLimit(outcome.resetEpochSeconds, nowMs()),
                        isError = true
                    )
                } else UpdateUiState.Idle
            is UpdateCheckOutcome.Failed ->
                _ui.value = if (kind == UpdateNoticeKind.Manual) {
                    UpdateUiState.Message(
                        title = "检查失败",
                        text = UpdateErrorFormatter.formatError(outcome.error),
                        isError = true,
                        retryKind = UpdateRetryKind.Check
                    )
                } else UpdateUiState.Idle
            is UpdateCheckOutcome.Available -> {
                lastOffer = outcome.offer
                if (kind == UpdateNoticeKind.Silent &&
                    store.dismissedVersionCode == outcome.offer.manifest.versionCode
                ) {
                    _ui.value = UpdateUiState.Idle
                } else {
                    _ui.value = UpdateUiState.Prompt(outcome.offer, kind)
                }
            }
        }
    }

    private fun downloadAndVerify(offer: UpdateOffer, opId: Long) {
        val dest = store.newApkFile(offer.manifest.versionCode)
        try {
            val spaceError = UpdateStreamSaver.spaceError(offer.manifest.bytes, store.usableSpace())
            if (spaceError != null) throw UpdateError.Storage(spaceError)
            store.cleanupObsolete()
            if (dest.exists()) dest.delete()
            if (cancelled.get() || activeOpId.get() != opId) throw UpdateError.Cancelled()
            _ui.value = UpdateUiState.Downloading(offer, 0L, offer.manifest.bytes)
            repository.downloadToFile(
                url = offer.apk.browserDownloadUrl,
                dest = dest,
                expectedBytes = offer.manifest.bytes,
                expectedSha256 = offer.manifest.sha256,
                maxBytes = UpdateManifestParser.MAX_APK_BYTES,
                cancelled = { cancelled.get() || activeOpId.get() != opId },
                onProgress = { d, t ->
                    if (!cancelled.get() && activeOpId.get() == opId) {
                        _ui.value = UpdateUiState.Downloading(offer, d, t)
                    }
                },
                fallbackUrl = offer.fallbackDownloadUrl
            )
            if (cancelled.get() || activeOpId.get() != opId) throw UpdateError.Cancelled()
            _ui.value = UpdateUiState.Verifying(offer)
            verifier.verify(dest, offer.manifest)
            if (cancelled.get() || activeOpId.get() != opId) throw UpdateError.Cancelled()
            store.pendingInstallFile = dest
            lastOffer = offer
            _ui.value = UpdateUiState.ReadyToInstall(offer, dest)
        } catch (e: CancellationException) {
            store.deleteIfNotPending(dest)
            throw e
        } catch (e: UpdateError) {
            store.deleteIfNotPending(dest)
            if (e is UpdateError.Cancelled || cancelled.get() || activeOpId.get() != opId) {
                if (activeOpId.get() == opId) {
                    _ui.value = UpdateUiState.Idle
                }
            } else {
                val title = when (e) {
                    is UpdateError.Verification -> "安装包校验失败"
                    is UpdateError.Storage -> "存储空间不足"
                    else -> "下载失败"
                }
                _ui.value = UpdateUiState.Message(
                    title = title,
                    text = UpdateErrorFormatter.formatError(e),
                    isError = true,
                    retryKind = UpdateRetryKind.Download(offer)
                )
            }
        } catch (e: Exception) {
            store.deleteIfNotPending(dest)
            if (cancelled.get() || activeOpId.get() != opId) return
            _ui.value = UpdateUiState.Message(
                title = "下载失败",
                text = UpdateErrorFormatter.formatException(e, "下载安装包失败，请重试。"),
                isError = true,
                retryKind = UpdateRetryKind.Download(offer)
            )
        }
    }

    private fun commitInstall(offer: UpdateOffer, file: File) {
        val opId = activeOpId.incrementAndGet()
        work?.cancel()
        cancelled.set(false)
        lastOffer = offer
        _ui.value = UpdateUiState.Installing(offer, file, canReturn = false)
        work = scope.launch(ioDispatcher) {
            try {
                startInstallSession(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateError) {
                if (activeOpId.get() != opId) return@launch
                withContext(mainDispatcher) {
                    _ui.value = UpdateUiState.Message(
                        title = "安装失败",
                        text = UpdateErrorFormatter.formatError(e),
                        isError = true,
                        retryKind = if (file.isFile) {
                            UpdateRetryKind.Install(offer, file)
                        } else {
                            UpdateRetryKind.Download(offer)
                        }
                    )
                }
            } catch (e: Exception) {
                if (activeOpId.get() != opId) return@launch
                withContext(mainDispatcher) {
                    _ui.value = UpdateUiState.Message(
                        title = "安装失败",
                        text = UpdateErrorFormatter.formatException(e, "无法启动系统安装程序，请稍后重试。"),
                        isError = true,
                        retryKind = if (file.isFile) {
                            UpdateRetryKind.Install(offer, file)
                        } else {
                            UpdateRetryKind.Download(offer)
                        }
                    )
                }
            }
        }
    }

    companion object {
        fun repoFromBuild(owner: String, name: String): GithubRepo = GithubRepo(owner, name)
    }
}
