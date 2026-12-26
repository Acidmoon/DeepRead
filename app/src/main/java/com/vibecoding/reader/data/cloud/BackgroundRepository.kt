package com.vibecoding.reader.data.cloud

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Locally stored custom backgrounds. Images are copied into app-private files
 * and never uploaded to the cloud library.
 */
class BackgroundRepository(private val context: Context) {
    enum class Kind(val prefKey: String, val fileName: String) {
        HOME("home_path", "home"),
        READER("reader_path", "reader")
    }

    private val prefs = context.getSharedPreferences("deepread_backgrounds", Context.MODE_PRIVATE)
    private val _homePath = MutableStateFlow(validPath(Kind.HOME))
    val homePath: StateFlow<String?> = _homePath
    private val _readerPath = MutableStateFlow(validPath(Kind.READER))
    val readerPath: StateFlow<String?> = _readerPath
    private val _transparency = MutableStateFlow(
        prefs.getFloat("frost_transparency", 0.65f).coerceIn(0.05f, 0.95f)
    )

    /** 磨砂透明度：0 更接近实色遮罩，1 更接近清晰背景。 */
    val transparency: StateFlow<Float> = _transparency

    fun setTransparency(value: Float) {
        val v = value.coerceIn(0.05f, 0.95f)
        prefs.edit().putFloat("frost_transparency", v).apply()
        _transparency.value = v
    }

    private fun validPath(kind: Kind): String? {
        val p = prefs.getString(kind.prefKey, null) ?: return null
        return p.takeIf { File(it).isFile }
    }

    private fun setState(kind: Kind, path: String?) {
        when (kind) {
            Kind.HOME -> _homePath.value = path
            Kind.READER -> _readerPath.value = path
        }
    }

    private fun fileFor(kind: Kind) = File(context.filesDir, "backgrounds/${kind.fileName}.img")

    suspend fun setImage(kind: Kind, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.contentResolver.openInputStream(uri)
                ?: error("无法读取图片")
            val dir = File(context.filesDir, "backgrounds").apply { mkdirs() }
            val dest = fileFor(kind)
            val temp = File(dir, "${kind.fileName}.tmp")
            input.use { src ->
                temp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = src.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > 25L * 1024 * 1024) error("图片过大，请选择 25MB 以内的图片")
                        out.write(buf, 0, n)
                    }
                }
            }
            if (!temp.isFile || temp.length() <= 0L) error("图片为空")
            if (dest.exists()) dest.delete()
            if (!temp.renameTo(dest)) error("保存背景失败")
            prefs.edit().putString(kind.prefKey, dest.absolutePath).apply()
            setState(kind, dest.absolutePath)
        }
    }

    suspend fun clear(kind: Kind) = withContext(Dispatchers.IO) {
        runCatching { fileFor(kind).delete() }
        prefs.edit().remove(kind.prefKey).apply()
        setState(kind, null)
    }
}
