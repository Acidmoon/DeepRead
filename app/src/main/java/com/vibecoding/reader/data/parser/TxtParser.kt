package com.vibecoding.reader.data.parser

import com.vibecoding.reader.domain.model.ReaderPosition
import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.model.TocKind
import java.io.File
import java.nio.charset.Charset

/**
 * TXT 目录解析规则：
 * - 先取全书开头样本，统计「章 / 回 / 节 / Chapter / 卷首卷尾 / Markdown 标题」各类格式的命中数，
 *   整本书选命中最多的一种格式作为主章节格式（类似 Legado 的 TXT 目录规则样本统计）。
 *   一本书的章节标题通常是统一格式，这样偶发出现的「第一节」或正文里的「Chapter」不会进目录。
 * - **卷**：识别「第X卷…」「卷X…」「Volume X…」，始终作为上级目录（level 0），不算章节。
 * - **章**：候选为「第X章…」「第X回…」「第X节…」「Chapter X…」，以及 Markdown 包裹的
 *   `## 第一章 xxx ##`（先剥掉 ATX 标题的 `#` 装饰再匹配，目录标题也去掉装饰）。
 * - **卷首/卷尾**：序章、楔子、引子、前言、终章、后记、尾声、番外、完本感言、附录。
 * - **兜底**：如果没有任何章节类标题，但全书有统一的 Markdown `#` 标题行，则按 Markdown 标题
 *   建目录（没有语义标题的普通 TXT 也会识别 `## 标题` 这种格式）。
 * - 不识别：纯数字序号行、无标识短标题等。
 */
object TxtParser {

    private const val CHARSET_PROBE_BYTES = 256L * 1024

    /** 选目录规则时最多扫描的开头样本字符数（与 Legado 的 512KB 开头样本同量级）。 */
    internal const val TOC_SAMPLE_CHARS = 512_000

    private val cnNum = "[零〇一二三四五六七八九十百千万两0-9０-９]+"

    /** 中文章节类标题：第X<单位> [可选标题] */
    private fun cnHeading(unit: String) = Regex(
        """^第$cnNum$unit([ \t\u3000:：\-—–].{0,80})?$"""
    )

    private val chapterCn = cnHeading("章")
    private val huiCn = cnHeading("回")
    private val jieCn = cnHeading("节")

    /**
     * 卷：第X卷 [可选标题] 或 卷X [可选标题]
     */
    private val volumeCn = Regex(
        """^第${cnNum}卷([ \t\u3000:：\-—–].{0,80})?$"""
    )
    private val volumeCnAlt = Regex(
        """^卷${cnNum}([ \t\u3000:：\-—–].{0,80})?$"""
    )

    /** Chapter 1 / Chapter I / CHAPTER 12: Title / Chapter 1 The Start */
    private val chapterEn = Regex(
        """^Chapter\s+(\d+|[IVXLCDM]+)\b.*$""",
        RegexOption.IGNORE_CASE
    )

    /** Volume 1 / Vol. 2 / VOLUME III */
    private val volumeEn = Regex(
        """^(Volume|Vol\.?)\s+(\d+|[IVXLCDM]+)\b.*$""",
        RegexOption.IGNORE_CASE
    )

    /** 卷首 / 卷尾类标题，允许带分隔符和副标题 */
    private val specialCn = Regex(
        """^(?:序章|楔子|引子|前言|终章|后记|尾声|番外|完本感言|附录)(?:[ \t\u3000:：\-—–].{0,80})?$"""
    )

    /** Markdown ATX 标题：行首最多 3 个空格，1-6 个 #，后跟空白 */
    private val atxHeadingLine = Regex(
        """^ {0,3}(#{1,6})[ \t\u3000]+(.*)$"""
    )

    /** CommonMark 闭合 # 序列：前面必须有空白，避免把「C#」当闭合标记剥掉 */
    private val atxClosingHashes = Regex(
        """[ \t\u3000]+#+[ \t\u3000]*$"""
    )

    /** 章级候选的标记类型，用于样本统计选主章节格式与多数决筛选 */
    internal enum class ChapterMarker { ZHANG, HUI, JIE, EN, SPECIAL, MARKDOWN }

    /** 样本统计时的优先级：命中数相同时靠前的规则优先 */
    private val markerOrder = listOf(
        ChapterMarker.ZHANG,
        ChapterMarker.HUI,
        ChapterMarker.JIE,
        ChapterMarker.EN,
        ChapterMarker.SPECIAL,
        ChapterMarker.MARKDOWN
    )

    internal data class HeadingCandidate(
        val kind: TocKind,
        val title: String,
        val charOffset: Int,
        val byteOffset: Long = 0L,
        /** null 表示卷级标题 */
        val marker: ChapterMarker?
    )

    /** 单行识别结果：保留去掉 Markdown 装饰后的标题，供目录显示 */
    internal data class ClassifiedHeading(
        val kind: TocKind,
        val title: String,
        val marker: ChapterMarker?
    )

    private data class LineAnalysis(
        val cleaned: String,
        val isAtxHeading: Boolean,
        val heading: ClassifiedHeading?
    )

    /**
     * 目录候选过滤器：除了按样本选出的主章节格式，还会丢掉“每章前重复出现的同一卷名”。
     * 有些 TXT 会在每一章上面都重复一行「第一卷 xxx」，只保留切换卷时第一次出现的卷。
     */
    internal class HeadingFilter(private val selectedMarker: ChapterMarker?) {
        private var activeVolumeTitle: String? = null

        fun accept(heading: ClassifiedHeading): Boolean {
            if (heading.kind == TocKind.VOLUME) {
                if (heading.title == activeVolumeTitle) return false
                activeVolumeTitle = heading.title
                return true
            }
            return heading.marker == selectedMarker || heading.marker == ChapterMarker.SPECIAL
        }
    }

    fun readText(file: File): String {
        // 只用文件头部探测编码，避免整本 byte[] 与 String 同时驻留
        val prefixLen = minOf(file.length(), CHARSET_PROBE_BYTES).toInt().coerceAtLeast(0)
        val prefix = file.inputStream().use { input ->
            val buf = ByteArray(prefixLen)
            val n = input.read(buf)
            if (n <= 0) ByteArray(0) else if (n == buf.size) buf else buf.copyOf(n)
        }
        val charset = detectCharset(prefix)
        return file.inputStream().buffered().reader(charset).use { it.readText() }
            .replace("\r\n", "\n")
            .replace('\r', '\n')
    }

    fun detectCharset(bytes: ByteArray): Charset {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return Charsets.UTF_8
        }
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return Charsets.UTF_16LE
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return Charsets.UTF_16BE
            }
        }
        val utf8 = Charsets.UTF_8
        val asUtf8 = String(bytes, utf8)
        val replacementCount = asUtf8.count { it == '\uFFFD' }
        if (replacementCount > bytes.size / 50 && bytes.isNotEmpty()) {
            return runCatching { Charset.forName("GBK") }.getOrDefault(utf8)
        }
        return utf8
    }

    /**
     * 取开头样本判断整本书的章节格式。样本按行扫描，不驻留整本字符串之外的内容。
     */
    internal fun selectTocMarker(sample: String): ChapterMarker? {
        if (sample.isBlank()) return null
        // 样本可能从一行中间截断：丢掉最后半行，避免把前半个标题算进去
        val usable = if (sample.length >= TOC_SAMPLE_CHARS) {
            sample.substringBeforeLast('\n', sample)
        } else {
            sample
        }
        val counts = IntArray(ChapterMarker.values().size)
        var i = 0
        val n = usable.length
        while (i <= n) {
            val nl = usable.indexOf('\n', i).let { if (it < 0) n else it }
            val line = usable.substring(i, nl)
            val heading = classifyHeadingFull(line, allowMarkdownFallback = true)
            if (heading?.marker != null) {
                counts[heading.marker.ordinal]++
            }
            if (nl >= n) break
            i = nl + 1
        }
        var best: ChapterMarker? = null
        var bestCount = 0
        for (marker in markerOrder) {
            val count = counts[marker.ordinal]
            // Markdown 兜底至少命中 2 行才认定，避免正文里的偶发 # 行变成目录
            if (marker == ChapterMarker.MARKDOWN && count < 2) continue
            if (count > bestCount) {
                bestCount = count
                best = marker
            }
        }
        return best
    }

    /**
     * @param maxEntries 千章长篇预留足够上限
     */
    fun buildToc(text: String, maxEntries: Int = 20_000): List<TocEntry> {
        if (text.isEmpty()) return emptyList()
        val sample = if (text.length > TOC_SAMPLE_CHARS) text.substring(0, TOC_SAMPLE_CHARS) else text
        val selected = selectTocMarker(sample)
        val allowMarkdownFallback = selected == ChapterMarker.MARKDOWN
        val headingFilter = HeadingFilter(selected)

        val headings = ArrayList<HeadingCandidate>(256)
        var offset = 0
        // 避免 split 整本产生巨量中间列表：按行扫描
        var i = 0
        val n = text.length
        while (i <= n && headings.size < maxEntries) {
            val nl = text.indexOf('\n', i).let { if (it < 0) n else it }
            val line = text.substring(i, nl)
            val trimmed = line.trim()
                .trim('\uFEFF', '\u200B')

            if (trimmed.isNotEmpty()) {
                classifyHeadingFull(trimmed, allowMarkdownFallback = allowMarkdownFallback)?.let { h ->
                    if (headingFilter.accept(h)) {
                        headings += HeadingCandidate(
                            kind = h.kind,
                            title = h.title.take(80),
                            charOffset = offset,
                            marker = h.marker
                        )
                    }
                }
            }

            offset = if (nl < n) nl + 1 else n
            if (nl >= n) break
            i = nl + 1
        }

        return finalizeHeadings(headings, maxEntries, selected).map { it.toTocEntry() }
    }

    /**
     * 把样本选出的规则应用到候选标题，并写成与 [buildToc] 相同的目录项中间结果。
     * 供全文扫描和流式索引共用，避免为了目录再把全书读成 String。
     */
    internal fun finalizeHeadings(
        headings: List<HeadingCandidate>,
        maxEntries: Int = 20_000,
        selectedMarker: ChapterMarker? = null
    ): List<TxtHeading> {
        if (headings.isEmpty()) return emptyList()
        val limited = if (headings.size <= maxEntries) headings else headings.take(maxEntries)

        val matched = if (selectedMarker != null) {
            limited.filter { h ->
                h.kind == TocKind.VOLUME ||
                    h.marker == selectedMarker ||
                    h.marker == ChapterMarker.SPECIAL
            }
        } else {
            // 没有选出主规则时（例如只有卷，或调用方未指定）沿用多数决兜底
            val dominant = limited.mapNotNull { it.marker }
                .filter { it != ChapterMarker.EN && it != ChapterMarker.MARKDOWN && it != ChapterMarker.SPECIAL }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.takeIf { it.value >= 2 }
                ?.key

            limited.filter { h ->
                h.kind == TocKind.VOLUME ||
                    h.marker == ChapterMarker.EN ||
                    h.marker == ChapterMarker.MARKDOWN ||
                    h.marker == ChapterMarker.SPECIAL ||
                    dominant == null ||
                    h.marker == dominant
            }
        }
        if (matched.isEmpty()) return emptyList()

        // 去掉章节之间重复出现的同一卷名，只保留切换卷时的第一次
        val raw = ArrayList<HeadingCandidate>(matched.size)
        var activeVolumeTitle: String? = null
        for (h in matched) {
            if (h.kind == TocKind.VOLUME) {
                if (h.title == activeVolumeTitle) continue
                activeVolumeTitle = h.title
            }
            raw += h
        }
        if (raw.isEmpty()) return emptyList()

        // 若全书无卷，章统一 level=0；有卷则卷=0、章=1（卷仅作上级目录，不算章）
        val hasVolume = raw.any { it.kind == TocKind.VOLUME }
        return raw.map { h ->
            val level = when {
                !hasVolume -> 0
                h.kind == TocKind.VOLUME -> 0
                else -> 1
            }
            TxtHeading(
                title = h.title,
                charOffset = h.charOffset,
                byteOffset = h.byteOffset,
                level = level,
                kind = h.kind
            )
        }
    }

    /**
     * 单行标题分类（含候选章标记）：供样本统计与扫描使用。
     * 会先剥离 Markdown 标题的 `#` 装饰，因此 `## 第一章 xxx ##` 也按中文「章」处理。
     */
    internal fun classifyHeadingFull(
        line: String,
        allowMarkdownFallback: Boolean = false
    ): ClassifiedHeading? {
        val analysis = analyzeLine(line) ?: return null
        analysis.heading?.let { return it }
        if (allowMarkdownFallback && analysis.isAtxHeading) {
            return ClassifiedHeading(
                kind = TocKind.CHAPTER,
                title = analysis.cleaned,
                marker = ChapterMarker.MARKDOWN
            )
        }
        return null
    }

    private fun analyzeLine(rawLine: String): LineAnalysis? {
        val trimmed = rawLine.trim()
            .trim('\uFEFF', '\u200B')
        if (trimmed.isEmpty()) return null
        // 过长几乎不可能是目录标题；Markdown 装饰最多多几个字符
        if (trimmed.length > 120) return null

        val atx = atxHeadingLine.matchEntire(trimmed)
        val isAtx = atx != null
        var cleaned = if (atx != null) atx.groupValues[2] else trimmed
        if (isAtx) {
            cleaned = atxClosingHashes.replace(cleaned.trimEnd(), "").trim()
        }
        if (cleaned.isEmpty() || cleaned.length > 100) return null

        val heading = when {
            volumeCn.matches(cleaned) ||
                volumeCnAlt.matches(cleaned) ||
                volumeEn.matches(cleaned) ->
                ClassifiedHeading(TocKind.VOLUME, cleaned, null)

            chapterCn.matches(cleaned) ->
                ClassifiedHeading(TocKind.CHAPTER, cleaned, ChapterMarker.ZHANG)

            huiCn.matches(cleaned) ->
                ClassifiedHeading(TocKind.CHAPTER, cleaned, ChapterMarker.HUI)

            jieCn.matches(cleaned) ->
                ClassifiedHeading(TocKind.CHAPTER, cleaned, ChapterMarker.JIE)

            chapterEn.matches(cleaned) ->
                ClassifiedHeading(TocKind.CHAPTER, cleaned, ChapterMarker.EN)

            specialCn.matches(cleaned) ->
                ClassifiedHeading(TocKind.CHAPTER, cleaned, ChapterMarker.SPECIAL)

            else -> null
        }
        return LineAnalysis(cleaned, isAtx, heading)
    }

    /**
     * 判定单行是否为合法卷/章候选标题。严格匹配，避免误伤正文。
     * 注意：章/回/节在此都算候选章，最终取舍由样本统计与 [buildToc] 的多数决决定。
     */
    fun classifyHeading(line: String): Pair<TocKind, Int>? {
        val h = classifyHeadingFull(line, allowMarkdownFallback = true) ?: return null
        return h.kind to if (h.kind == TocKind.VOLUME) 0 else 1
    }

    fun titleFromFileName(name: String): String =
        name.substringBeforeLast('.').ifBlank { name }
}
