package com.vibecoding.reader.ui.reader.text

import android.content.Context
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** 一款阅读字体的下载/安装状态，供设置面板展示。 */
data class ReaderFontState(
    /** 已安装档位：0 未下载，[ReaderFontTier.COMMON] / [ReaderFontTier.STANDARD] 已下载。 */
    val installedTier: Int = 0,
    /** 正在下载的档位，0 表示空闲。 */
    val downloadingTier: Int = 0,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null
) {
    val downloading: Boolean get() = downloadingTier > 0

    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

/**
 * 阅读字体的按需下载与本地缓存。
 *
 * 字体不打进 APK：选到内置字体时下载 tier 1（3500 常用字），阅读中遇到 tier 1 不含的字
 * 再自动补到 tier 2（8105 通用规范汉字表）。文件缓存在 filesDir/reader-fonts，
 * 可以在阅读设置里清除；清除后联网会重新下载，离线时回退系统字体。
 */
object ReaderFontManager {
    private const val DIR_NAME = "reader-fonts"
    private const val TIER1_CHARS_ASSET = "fonts/tier1_chars.txt"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val PROGRESS_STEP_BYTES = 64 * 1024L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<ReaderFont, Job>()
    private val autoBlocked: MutableSet<ReaderFont> = ConcurrentHashMap.newKeySet()
    private val typefaceCache = ConcurrentHashMap<String, Typeface>()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var tier1Chars: Set<Char>? = null

    private val _states = MutableStateFlow(ReaderFont.all.associateWith { ReaderFontState() })
    val states: StateFlow<Map<ReaderFont, ReaderFontState>> = _states.asStateFlow()

    /** 只含已安装档位，阅读页订阅它，避免下载进度刷新时反复重组。 */
    private val _installedTiers = MutableStateFlow(ReaderFont.all.associateWith { 0 })
    val installedTiers: StateFlow<Map<ReaderFont, Int>> = _installedTiers.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        val installed = ReaderFont.all.associateWith { installedTier(it) }
        _installedTiers.value = installed
        _states.value = installed.mapValues { (_, tier) -> ReaderFontState(installedTier = tier) }
    }

    /** 已安装档位，0 表示还没下载。 */
    fun installedTier(font: ReaderFont): Int {
        if (!font.downloadable) return 0
        val dir = cacheDir() ?: return 0
        for (tier in listOf(ReaderFontTier.STANDARD, ReaderFontTier.COMMON)) {
            val assets = ReaderFontCatalog.assetsFor(font, tier)
            if (assets.isNotEmpty() && assets.all { validFile(File(dir, it.fileName), it) }) return tier
        }
        return 0
    }

    /** 该字体在本地占用的字节数。 */
    fun cacheSizeBytes(font: ReaderFont): Long {
        if (!font.downloadable) return 0L
        val dir = cacheDir() ?: return 0L
        return ReaderFontCatalog.assets.filter { it.font == font }.sumOf { asset ->
            val file = File(dir, asset.fileName)
            if (file.isFile) file.length() else 0L
        }
    }

    /**
     * 确保指定档位可用；未下载时启动后台下载（幂等，可重复调用）。
     * [auto] 为 true 表示由阅读页自动触发：用户刚清过缓存的字体不自动重下，等用户再次主动选择。
     */
    fun ensure(font: ReaderFont, tier: Int = ReaderFontTier.COMMON, auto: Boolean = false) {
        if (!font.downloadable) return
        if (auto && font in autoBlocked) return
        if (!auto) autoBlocked.remove(font)
        if (installedTier(font) >= tier) {
            refreshInstalled(font)
            return
        }
        if (jobs[font]?.isActive == true) return
        synchronized(this) {
            if (jobs[font]?.isActive == true) return
            val job = scope.launch { download(font, tier) }
            jobs[font] = job
            job.invokeOnCompletion { jobs.remove(font, job) }
        }
    }

    /** 当前章节/正文里出现 tier 1 不含的字时，自动补下 tier 2。 */
    fun checkCoverage(font: ReaderFont, sample: CharSequence) {
        if (!font.downloadable) return
        if (installedTier(font) != ReaderFontTier.COMMON) return
        if (jobs[font]?.isActive == true) return
        scope.launch {
            if (!coversTier1(sample)) ensure(font, ReaderFontTier.STANDARD, auto = true)
        }
    }

    /** 删除已下载的字体文件；[font] 为 null 时清空全部。 */
    fun clear(font: ReaderFont? = null) {
        val targets = if (font == null) ReaderFont.all.filter { it.downloadable } else listOf(font)
        targets.forEach { target ->
            jobs.remove(target)?.cancel()
            autoBlocked.add(target)
        }
        val dir = cacheDir()
        if (dir != null) {
            if (font == null) {
                dir.listFiles()?.forEach { it.delete() }
            } else {
                ReaderFontCatalog.assets.filter { it.font == font }.forEach { File(dir, it.fileName).delete() }
            }
        }
        typefaceCache.clear()
        val installed = ReaderFont.all.associateWith { installedTier(it) }
        _installedTiers.value = installed
        _states.update { current ->
            current.mapValues { (f, state) ->
                if (f in targets && (installed[f] ?: 0) == 0) ReaderFontState(installedTier = 0)
                else state
            }
        }
    }

    /**
     * 取已安装字体的 Typeface，未下载时返回 null；[ReaderFont.SYSTEM] 返回系统衬线字体。
     */
    fun typeface(font: ReaderFont, weight: Int = ReaderFontWeight.REGULAR): Typeface? {
        if (font == ReaderFont.SYSTEM) return Typeface.SERIF
        val tier = installedTier(font)
        if (tier <= 0) return null
        val key = "${font.id}-$weight-t$tier"
        typefaceCache[key]?.let { return it }
        val asset = ReaderFontCatalog.asset(font, weight, tier) ?: return null
        val file = cacheDir()?.let { File(it, asset.fileName) } ?: return null
        if (!file.isFile) return null
        val typeface = runCatching { Typeface.createFromFile(file) }.getOrNull() ?: return null
        typefaceCache[key] = typeface
        return typeface
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / 1024f / 1024f
        return if (mb >= 10f) "${mb.toInt()} MB" else String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    private fun cacheDir(): File? = appContext?.let { File(it.filesDir, DIR_NAME) }

    private fun validFile(file: File, asset: ReaderFontAsset): Boolean =
        file.isFile && file.length() == asset.bytes

    private fun refreshInstalled(font: ReaderFont) {
        val tier = installedTier(font)
        if (_installedTiers.value[font] != tier) {
            _installedTiers.update { it + (font to tier) }
        }
        _states.update { current ->
            val prev = current[font]
            if (prev?.installedTier == tier && !prev.downloading && prev.error == null) current
            else current + (font to ReaderFontState(installedTier = tier))
        }
    }

    private suspend fun download(font: ReaderFont, tier: Int) {
        val dir = cacheDir() ?: return
        dir.mkdirs()
        val assets = ReaderFontCatalog.assetsFor(font, tier)
        if (assets.isEmpty()) return
        val total = assets.sumOf { it.bytes }
        _states.update { current ->
            current + (font to ReaderFontState(
                installedTier = installedTier(font),
                downloadingTier = tier,
                downloadedBytes = 0L,
                totalBytes = total
            ))
        }
        var done = 0L
        try {
            for (asset in assets) {
                val target = File(dir, asset.fileName)
                if (validFile(target, asset)) {
                    done += asset.bytes
                    publishProgress(font, tier, done, total)
                    continue
                }
                val base = done
                downloadFile(asset, target) { bytes ->
                    publishProgress(font, tier, base + bytes, total)
                }
                done += asset.bytes
                publishProgress(font, tier, done, total)
            }
            val installed = installedTier(font)
            _installedTiers.update { it + (font to installed) }
            _states.update { current ->
                current + (font to ReaderFontState(
                    installedTier = installed,
                    downloadingTier = 0,
                    downloadedBytes = total,
                    totalBytes = total
                ))
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            _states.update { current ->
                current + (font to ReaderFontState(
                    installedTier = installedTier(font),
                    downloadingTier = 0,
                    error = error.message ?: "下载失败"
                ))
            }
        }
    }

    private fun publishProgress(font: ReaderFont, tier: Int, done: Long, total: Long) {
        _states.update { current ->
            current + (font to ReaderFontState(
                installedTier = current[font]?.installedTier ?: 0,
                downloadingTier = tier,
                downloadedBytes = done,
                totalBytes = total
            ))
        }
    }

    private fun downloadFile(asset: ReaderFontAsset, target: File, onProgress: (Long) -> Unit) {
        val temp = File(target.parentFile, target.name + ".part")
        if (temp.exists()) temp.delete()
        val conn = (URL(asset.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept-Encoding", "identity")
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IllegalStateException("下载失败（HTTP $code）")
            val digest = MessageDigest.getInstance("SHA-256")
            var read = 0L
            var notified = 0L
            conn.inputStream.use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        read += n
                        if (read - notified >= PROGRESS_STEP_BYTES) {
                            notified = read
                            onProgress(read)
                        }
                    }
                    output.flush()
                }
            }
            if (read != asset.bytes) {
                throw IllegalStateException("字体文件大小不符（${read} ≠ ${asset.bytes}）")
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(asset.sha256, ignoreCase = true)) {
                throw IllegalStateException("字体文件校验失败")
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } finally {
            conn.disconnect()
            if (temp.exists()) temp.delete()
        }
    }

    private fun coversTier1(sample: CharSequence): Boolean {
        val chars = tier1CharSet()
        if (chars.isEmpty()) return true
        for (ch in sample) {
            if (ch.code < 0x20) continue
            if (ch.isSurrogate()) continue
            if (ch !in chars) return false
        }
        return true
    }

    private fun tier1CharSet(): Set<Char> {
        tier1Chars?.let { return it }
        val context = appContext ?: return emptySet()
        val chars = runCatching {
            context.assets.open(TIER1_CHARS_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }.toSet()
        }.getOrDefault(emptySet())
        tier1Chars = chars
        return chars
    }
}

/**
 * 阅读页取正文 Typeface：系统字体直接返回，内置字体在下载完成后自动切换；
 * 传入当前正文 [sample] 时顺带检查字库覆盖，必要时补下 tier 2。
 */
@Composable
fun rememberReaderTypeface(
    fontId: String,
    weight: Int = ReaderFontWeight.REGULAR,
    sample: CharSequence? = null
): Typeface {
    val font = ReaderFont.fromId(fontId)
    val installedTiers by ReaderFontManager.installedTiers.collectAsState()
    val installedTier = installedTiers[font] ?: 0
    LaunchedEffect(font, installedTier) {
        if (font.downloadable) ReaderFontManager.ensure(font, ReaderFontTier.COMMON, auto = true)
    }
    LaunchedEffect(font, installedTier, sample) {
        if (font.downloadable && installedTier == ReaderFontTier.COMMON && sample != null) {
            ReaderFontManager.checkCoverage(font, sample)
        }
    }
    return remember(font, weight, installedTier) {
        ReaderFontManager.typeface(font, weight) ?: Typeface.SERIF
    }
}

/**
 * 阅读页取正文 FontFamily：系统字体走 Compose 的 Serif（随系统语言选字形），
 * 内置字体用已下载的 Typeface。
 */
@Composable
fun rememberReaderFontFamily(
    fontId: String,
    weight: Int = ReaderFontWeight.REGULAR,
    sample: CharSequence? = null
): FontFamily {
    val font = ReaderFont.fromId(fontId)
    val typeface = rememberReaderTypeface(fontId, weight, sample)
    return remember(font, typeface) {
        if (font == ReaderFont.SYSTEM) FontFamily.Serif else FontFamily(typeface)
    }
}
