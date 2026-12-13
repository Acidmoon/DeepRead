package com.vibecoding.reader.domain.update

/**
 * GitHub Release 附属的 update.json 契约（schemaVersion 1.0）。
 * 版本比较以 [versionCode] 为准，不用 tag 或 versionName。
 */
data class UpdateManifest(
    val schemaVersion: String,
    val versionCode: Int,
    val versionName: String,
    val minSupportedVersionCode: Int,
    val apkAssetName: String,
    val sha256: String,
    val bytes: Long,
    val releaseNotes: List<String>,
    val publishedAt: String,
    val mandatory: Boolean,
    val apkUrl: String? = null
)

data class GithubRepo(
    val owner: String,
    val repo: String
) {
    init {
        require(OWNER_REPO.matches(owner)) { "非法仓库 owner" }
        require(OWNER_REPO.matches(repo)) { "非法仓库名" }
    }

    val latestReleaseApiUrl: String
        get() = "https://api.github.com/repos/$owner/$repo/releases/latest"

    companion object {
        private val OWNER_REPO = Regex("^[A-Za-z0-9_.-]+$")
        val DeepRead = GithubRepo("Acidmoon", "DeepRead")
    }
}

data class UpdateCdnSource(
    val baseUrl: String
) {
    val normalizedBaseUrl: String
    val host: String
    val basePath: String

    init {
        val parsed = TrustedUpdateUrls.parseHttps(baseUrl)
            ?: throw IllegalArgumentException("CDN 地址必须为合法 HTTPS URL")
        require(parsed.rawQuery.isNullOrEmpty() && parsed.fragment.isNullOrEmpty()) {
            "CDN 根地址不得包含查询参数或片段"
        }
        host = parsed.host
        basePath = (parsed.path ?: "").trimEnd('/')
        normalizedBaseUrl = "https://$host$basePath"
    }

    val manifestUrl: String
        get() = "$normalizedBaseUrl/${UpdateManifestParser.MANIFEST_FILE_NAME}"

    fun releaseAssetUrl(assetName: String): String =
        "$normalizedBaseUrl/releases/$assetName"

    companion object {
        fun parseOrNull(raw: String?): UpdateCdnSource? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            return runCatching { UpdateCdnSource(trimmed) }.getOrNull()
        }
    }
}

data class GithubReleaseAsset(
    val name: String,
    val state: String,
    val size: Long,
    val digestSha256: String?,
    val browserDownloadUrl: String
)

data class GithubRelease(
    val tagName: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val assets: List<GithubReleaseAsset>,
    val etag: String? = null
)

data class UpdateOffer(
    val manifest: UpdateManifest,
    val apk: GithubReleaseAsset,
    val releaseTag: String,
    val belowMinSupported: Boolean,
    val fallbackDownloadUrl: String? = null
)

enum class UpdateNoticeKind {
    /** 自动检查中的可解释状态，界面应保持安静。 */
    Silent,
    /** 用户主动检查，需要把原因说清楚。 */
    Manual
}

sealed class UpdateCheckOutcome {
    data class Available(val offer: UpdateOffer) : UpdateCheckOutcome()
    data object UpToDate : UpdateCheckOutcome()
    data object NoPublishedRelease : UpdateCheckOutcome()
    data class RateLimited(val resetEpochSeconds: Long?) : UpdateCheckOutcome()
    data class Failed(val error: UpdateError) : UpdateCheckOutcome()
    data object Disabled : UpdateCheckOutcome()
}

sealed class UpdateError(val userMessage: String) : Exception(userMessage) {
    class Parse(detail: String) : UpdateError(detail)
    class Security(detail: String) : UpdateError(detail)
    class Network(detail: String) : UpdateError(detail)
    class Storage(detail: String) : UpdateError(detail)
    class Cancelled : UpdateError("已取消")
    class Timeout : UpdateError("连接或下载超时，请稍后重试")
    class Verification(detail: String) : UpdateError(detail)
    class Install(detail: String) : UpdateError(detail)
}

object UpdateErrorFormatter {
    private const val MSG_TIMEOUT = "连接或下载超时，请检查网络后重试。"
    private const val MSG_DNS = "无法连接到更新服务器，请检查网络连接。"
    private const val MSG_CONNECT = "无法连接到更新服务器，请检查网络或稍后重试。"
    private const val MSG_SSL = "安全连接建立失败，请检查系统时间或网络环境后重试。"
    private const val MSG_PERMISSION = "缺少必要的系统权限，无法完成更新操作。"
    private const val MSG_STORAGE = "设备存储空间不足，清理空间后请重试。"
    private const val MSG_INTERRUPTED = "网络连接意外中断，请重试。"
    private const val MSG_SERVER_BUSY = "更新服务器暂时繁忙，请稍后重试。"
    private const val MSG_ACCESS_DENIED = "暂时无法访问更新服务，请稍后重试。"
    private const val MSG_NOT_FOUND = "未找到对应的更新文件，请稍后重试。"
    private const val MSG_NETWORK_GENERIC = "网络连接异常，请检查网络后重试。"

    private val KNOWN_FRIENDLY_MESSAGES = setOf(
        MSG_TIMEOUT,
        MSG_DNS,
        MSG_CONNECT,
        MSG_SSL,
        MSG_PERMISSION,
        MSG_STORAGE,
        MSG_INTERRUPTED,
        MSG_SERVER_BUSY,
        MSG_ACCESS_DENIED,
        MSG_NOT_FOUND,
        MSG_NETWORK_GENERIC
    )

    fun formatVersion(versionName: String): String {
        val trimmed = versionName.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("v", ignoreCase = true)) trimmed else "v$trimmed"
    }

    fun formatRateLimit(resetEpochSeconds: Long?, nowMs: Long): String {
        if (resetEpochSeconds == null) return "检查过于频繁，请稍后再试。"
        val remainingSeconds = resetEpochSeconds - (nowMs / 1000L)
        if (remainingSeconds <= 0L) return "检查过于频繁，请稍后再试。"
        val minutes = ((remainingSeconds + 59L) / 60L).coerceAtLeast(1L)
        return "检查过于频繁，请约 $minutes 分钟后再试。"
    }

    fun formatError(error: UpdateError): String = when (error) {
        is UpdateError.Timeout -> MSG_TIMEOUT
        is UpdateError.Cancelled -> "已取消更新。"
        is UpdateError.Storage -> formatStorageDetail(error.userMessage)
        is UpdateError.Network -> formatNetworkDetail(error.userMessage)
        is UpdateError.Parse -> "获取到的更新信息格式异常，请稍后再试。"
        is UpdateError.Security -> "更新来源校验未通过，为保障安全已中止操作。"
        is UpdateError.Verification -> formatVerificationDetail(error.userMessage)
        is UpdateError.Install -> formatInstallStatus(error.userMessage)
    }

    fun formatException(throwable: Throwable, fallback: String): String {
        if (throwable is UpdateError) return formatError(throwable)
        return when (throwable) {
            is java.net.SocketTimeoutException -> MSG_TIMEOUT
            is java.net.UnknownHostException -> MSG_DNS
            is java.net.ConnectException,
            is java.net.NoRouteToHostException -> MSG_CONNECT
            is javax.net.ssl.SSLException -> MSG_SSL
            is SecurityException -> MSG_PERMISSION
            is java.io.IOException -> formatNetworkDetail(throwable.message, fallback)
            else -> formatNetworkDetail(throwable.message, fallback)
        }
    }

    fun formatInstallStatus(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return "安装未能完成，请稍后重试。"
        val upper = text.uppercase()
        return when {
            "INSUFFICIENT_STORAGE" in upper || "ENOSPC" in upper || "NO SPACE" in upper ->
                MSG_STORAGE
            "UPDATE_INCOMPATIBLE" in upper || "INCONSISTENT_CERTIFICATES" in upper || "SIGNATURE" in upper ->
                "安装包签名与当前应用不一致，无法直接覆盖安装。"
            "VERSION_DOWNGRADE" in upper ->
                "安装包版本低于当前已安装版本，无法覆盖安装。"
            "USER_RESTRICTED" in upper || "SECURITYEXCEPTION" in upper || "PERMISSION" in upper ->
                "系统限制了应用安装，请检查安装权限设置后重试。"
            "PARSE_FAILED" in upper || "INVALID_APK" in upper || "CORRUPT" in upper ->
                "安装包解析失败，文件可能已损坏，请重新下载。"
            "OLDER_SDK" in upper || "NEWER_SDK" in upper ->
                "当前系统版本暂不支持安装此更新。"
            "CONFLICTING_PROVIDER" in upper || "DUPLICATE_PACKAGE" in upper ->
                "与设备上已有应用存在冲突，无法完成安装。"
            "ABORTED" in upper || "已取消" in text ->
                "已取消安装。"
            "找不到" in text ->
                "未找到已下载的安装包，请重新下载。"
            else -> "安装未能完成，请稍后重试。"
        }
    }

    private fun formatStorageDetail(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("存储空间不足") ->
                if (trimmed.endsWith("。")) trimmed else "$trimmed。"
            trimmed.startsWith("无法确认存储空间") ->
                "无法确认可用存储空间，请检查设备存储后重试。"
            else -> MSG_STORAGE
        }
    }

    private fun formatNetworkDetail(raw: String?, fallback: String = MSG_NETWORK_GENERIC): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return fallback
        if (text in KNOWN_FRIENDLY_MESSAGES) return text
        val lower = text.lowercase()
        val statusCode = HTTP_STATUS_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (statusCode != null) {
            return when (statusCode) {
                401, 403 -> MSG_ACCESS_DENIED
                404 -> MSG_NOT_FOUND
                in 500..599 -> MSG_SERVER_BUSY
                else -> "网络请求失败，请稍后重试。"
            }
        }
        return when {
            "unable to resolve host" in lower || "unknownhost" in lower || "no address associated" in lower ->
                MSG_DNS
            "timed out" in lower || "timeout" in lower ->
                MSG_TIMEOUT
            "ssl" in lower || "handshake" in lower || "cert" in lower || "trust anchor" in lower ->
                MSG_SSL
            "enospc" in lower || "no space" in lower ->
                MSG_STORAGE
            "connection reset" in lower || "broken pipe" in lower || "unexpected end" in lower ||
                "eof" in lower || "connection abort" in lower ->
                MSG_INTERRUPTED
            "network is unreachable" in lower || "enetunreach" in lower ||
                "no route" in lower || "failed to connect" in lower || "econnrefused" in lower ->
                MSG_CONNECT
            else -> fallback
        }
    }

    private fun formatVerificationDetail(raw: String): String = when {
        "签名" in raw -> "安装包签名与当前应用不一致，无法覆盖升级。"
        "包名" in raw -> "安装包与当前应用不匹配，已中止安装。"
        "不完整" in raw || "体积" in raw -> "下载的安装包不完整，请重新下载。"
        "解析" in raw -> "无法识别下载的安装包，请重新下载。"
        else -> "安装包完整性检查未通过，请重新下载。"
    }

    private val HTTP_STATUS_REGEX = Regex("（(\\d{3})）")
}
