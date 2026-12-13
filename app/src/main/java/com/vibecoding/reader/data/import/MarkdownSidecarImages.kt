package com.vibecoding.reader.data.import

import com.vibecoding.reader.data.parser.SafeLocalPath
import java.io.File
import java.io.InputStream

/**
 * 把 Markdown 引用的本地图片安全复制到书籍目录，并改写为相对路径 media/...
 */
object MarkdownSidecarImages {
    private val mdImage = Regex(
        """(!\[[^\]]*]\(\s*)(?:<([^>\r\n]+)>|([^)\r\n]+?))((?:\s+(?:"[^"\r\n]*"|'[^'\r\n]*'))?\s*\))"""
    )
    private val htmlImg = Regex(
        """(?i)(<img\b[^>]*?\bsrc\s*=\s*)(["'])([^"']+)(\2[^>]*>)"""
    )

    fun findLocalSources(markdown: String): List<String> {
        val out = ArrayList<String>()
        mdImage.findAll(markdown).forEach { m ->
            val raw = m.groupValues[2].ifEmpty { m.groupValues[3] }.trim()
            if (raw.isNotEmpty()) out += raw
        }
        htmlImg.findAll(markdown).forEach { m ->
            val raw = m.groupValues[3].trim()
            if (raw.isNotEmpty()) out += raw
        }
        return out.distinct()
    }

    fun copyAndRewrite(
        markdown: String,
        sourceBase: File,
        bookDir: File,
        openSource: ((File) -> InputStream)? = null
    ): Pair<String, Int> {
        val media = File(bookDir, "media").apply { mkdirs() }
        val mapped = LinkedHashMap<String, String>()
        var copied = 0
        for (src in findLocalSources(markdown)) {
            val file = SafeLocalPath.resolveUnder(sourceBase, src) ?: continue
            val destName = SafeLocalPath.safeFileName(file.name, mapped.size)
            val dest = File(media, destName)
            val ok = runCatching {
                val input = openSource?.invoke(file) ?: file.inputStream()
                input.use { ins -> dest.outputStream().use { outs -> ins.copyTo(outs) } }
                dest.exists() && dest.length() > 0L
            }.getOrDefault(false)
            if (ok) {
                mapped[src] = "media/$destName"
                copied++
            } else {
                runCatching { dest.delete() }
            }
        }
        if (mapped.isEmpty()) return markdown to 0
        return applyRewrite(markdown, mapped) to copied
    }

    fun applyRewrite(markdown: String, mapped: Map<String, String>): String {
        if (mapped.isEmpty()) return markdown
        var rewritten = mdImage.replace(markdown) { m ->
            val src = m.groupValues[2].ifEmpty { m.groupValues[3] }.trim()
            val replacement = mapped[src] ?: return@replace m.value
            "${m.groupValues[1]}$replacement${m.groupValues[4]}"
        }
        rewritten = htmlImg.replace(rewritten) { m ->
            val src = m.groupValues[3].trim()
            val replacement = mapped[src] ?: return@replace m.value
            "${m.groupValues[1]}${m.groupValues[2]}$replacement${m.groupValues[4]}"
        }
        return rewritten
    }

    fun isUnsafeRelative(src: String): Boolean {
        val decoded = src.trim().replace('\\', '/')
        if (decoded.isBlank()) return true
        val parts = decoded.split('/')
        var depth = 0
        for (part in parts) {
            when (part) {
                "", "." -> continue
                ".." -> {
                    depth--
                    if (depth < 0) return true
                }
                else -> depth++
            }
        }
        return false
    }
}
