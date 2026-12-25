package com.vibecoding.reader.data.parser

import com.vibecoding.reader.domain.model.TocKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TxtParserTest {

    @Test
    fun buildTocDetectsChineseChaptersOnly() {
        val text = """
            序言
            这是序言内容，不算章。

            第一章 开始
            正文一段。

            随便一句话
            1. 这不是章

            第二章 继续
            更多正文。

            第一节 不该识别
            第三回 不该识别
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(2, toc.size)
        assertTrue(toc.all { it.kind == TocKind.CHAPTER })
        assertTrue(toc[0].title.startsWith("第一章"))
        assertTrue(toc[1].title.startsWith("第二章"))
    }

    @Test
    fun buildTocDetectsVolumeAndChapter() {
        val text = """
            第一卷 风起
            开卷语

            第一章 少年
            内容A

            第二章 远行
            内容B

            第二卷 云涌
            第三章 对决
            内容C
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(5, toc.size)
        assertEquals(TocKind.VOLUME, toc[0].kind)
        assertEquals(0, toc[0].level)
        assertEquals(TocKind.CHAPTER, toc[1].kind)
        assertEquals(1, toc[1].level)
        assertEquals(TocKind.VOLUME, toc[3].kind)
        assertEquals(0, toc[3].level)
        assertEquals(TocKind.CHAPTER, toc[4].kind)
        assertEquals(1, toc[4].level)
    }

    @Test
    fun buildTocEnglishChapterAndVolume() {
        val text = """
            Volume 1: Beginnings
            intro

            Chapter 1 The Start
            body

            Chapter 2
            more

            Volume II
            Chapter 3
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertTrue(toc.any { it.kind == TocKind.VOLUME && it.title.contains("Volume 1", true) })
        assertTrue(toc.any { it.kind == TocKind.CHAPTER && it.title.contains("Chapter 1", true) })
        assertTrue(toc.count { it.kind == TocKind.CHAPTER } >= 3)
    }

    @Test
    fun rejectsNonChapterHeadings() {
        assertNull(TxtParser.classifyHeading("序章开篇"))
        assertNull(TxtParser.classifyHeading("1. 引言"))
        assertNull(TxtParser.classifyHeading("这是正文里提到第一章的句子很长很长超过限制也会被长度挡下吗"))
        // 正文中夹带不算（无行首结构时整行需完整匹配）
        assertNull(TxtParser.classifyHeading("他说第一章很好看"))
    }

    @Test
    fun acceptsStrictHeadings() {
        assertEquals(TocKind.CHAPTER, TxtParser.classifyHeading("第一章")?.first)
        assertEquals(TocKind.CHAPTER, TxtParser.classifyHeading("第12章 远征")?.first)
        // 回 / 节 也算候选章，最终取舍由 buildToc 多数决决定
        assertEquals(TocKind.CHAPTER, TxtParser.classifyHeading("第三回 风云")?.first)
        assertEquals(TocKind.CHAPTER, TxtParser.classifyHeading("第一节 开始")?.first)
        assertEquals(TocKind.CHAPTER, TxtParser.classifyHeading("Chapter 3: Fire")?.first)
        assertEquals(TocKind.VOLUME, TxtParser.classifyHeading("第一卷 序")?.first)
        assertEquals(TocKind.VOLUME, TxtParser.classifyHeading("卷2")?.first)
        assertEquals(TocKind.VOLUME, TxtParser.classifyHeading("Volume 2")?.first)
    }

    @Test
    fun dominantMarkerWins_chapterOverHui() {
        // 全书主要是「第X章」，偶发的「第X回」不进目录
        val text = """
            第一章 起
            正文
            第二章 承
            正文
            第三回 偶发提及
            第三章 转
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(3, toc.size)
        assertTrue(toc.all { it.title.contains("章") })
    }

    @Test
    fun dominantMarkerWins_huiBook() {
        // 以「第X回」为主体的书，回就是章节
        val text = """
            第一卷 金陵
            第一回 甄士隐
            正文
            第二回 贾夫人
            正文
            第二卷 扬州
            第三回 林黛玉
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(5, toc.size)
        assertEquals(TocKind.VOLUME, toc[0].kind)
        assertEquals(0, toc[0].level)
        assertEquals(TocKind.CHAPTER, toc[1].kind)
        assertEquals(1, toc[1].level)
        assertTrue(toc[1].title.contains("回"))
        assertEquals(TocKind.VOLUME, toc[3].kind)
    }

    @Test
    fun dominantMarkerWins_jieBook() {
        val text = """
            第一节 概论
            正文
            第二节 方法
            正文
            第一章 偶发的章提法
            第三节 结论
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(3, toc.size)
        assertTrue(toc.all { it.title.contains("节") })
    }

    @Test
    fun volumeOnlyBookKeepsVolumesAsTopLevel() {
        // 只有卷的书：卷作上级目录，不算章节
        val text = """
            第一卷 上篇
            正文
            第二卷 下篇
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(2, toc.size)
        assertTrue(toc.all { it.kind == TocKind.VOLUME && it.level == 0 })
    }

    @Test
    fun chaptersOnlyHaveLevelZero() {
        val text = "第一章 A\n文\n第二章 B\n"
        val toc = TxtParser.buildToc(text)
        assertTrue(toc.isNotEmpty())
        assertTrue(toc.all { it.level == 0 && it.kind == TocKind.CHAPTER })
    }

    @Test
    fun titleFromFileName() {
        assertEquals("红楼梦", TxtParser.titleFromFileName("红楼梦.txt"))
        assertEquals("demo", TxtParser.titleFromFileName("demo"))
    }

    @Test
    fun falseNegativesNotFromBodyLines() {
        val text = """
            第一章
            他说「第一章」很精彩，这行不是标题。
            第二章
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(2, toc.size)
        assertFalse(toc.any { it.title.contains("他说") })
    }

    @Test
    fun buildTocDetectsMarkdownWrappedChineseChapters() {
        val text = """
            ## 第一章 穿越成一个视角是什么鬼 ##
            正文 A

            ## 第二章 穿越完从棺材里爬出来又是什么鬼 ##
            正文 B

            ## 第三章 终于……能动了！ ##
            正文 C

            ## 番外-片段-尘埃落定之后 ##
            正文 D
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(4, toc.size)
        assertEquals("第一章 穿越成一个视角是什么鬼", toc[0].title)
        assertEquals("第二章 穿越完从棺材里爬出来又是什么鬼", toc[1].title)
        assertEquals("第三章 终于……能动了！", toc[2].title)
        assertEquals("番外-片段-尘埃落定之后", toc[3].title)
    }

    @Test
    fun markdownWrappedBookIgnoresNonChapterNoiseHeadings() {
        // 抓取失败留下的 ## None ## 不算章节，但不影响主「第X章」格式被选中
        val text = """
            ## 第一章 起 ##
            正文
            HTTP 502
            ## None ##
            HTTP 502
            ## 第二章 承 ##
            正文
            ## None ##
            正文
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(listOf("第一章 起", "第二章 承"), toc.map { it.title })
    }

    @Test
    fun sampleSelectionPicksDominantFormatFromBookStart() {
        // 开头样本已经出现 3 个「第X章」，后面偶发一个 Markdown 标题不会改变主格式
        val text = buildString {
            repeat(3) { i ->
                append("第${i + 1}章 第${i + 1}段\n")
                append("正文\n")
            }
            append("## 随意的小标题 ##\n")
            append("正文\n")
        }
        val toc = TxtParser.buildToc(text)
        assertEquals(3, toc.size)
        assertTrue(toc.all { it.title.startsWith("第") })
    }

    @Test
    fun buildTocFallsBackToGenericMarkdownHeadings() {
        val text = """
            ## 起点 ##
            正文

            ## 转折 ##
            正文

            ## 终局 ##
            正文
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(listOf("起点", "转折", "终局"), toc.map { it.title })
    }

    @Test
    fun markdownClosingHashRequiresWhitespace() {
        // 「C#」这种以 # 结尾的标题不能被当成闭合井号剥掉
        assertEquals(TocKind.CHAPTER, TxtParser.classifyHeading("## 第一章 C# ##")?.first)
        val cleaned = TxtParser.classifyHeadingFull("## 第一章 C#", allowMarkdownFallback = true)
        assertEquals("第一章 C#", cleaned?.title)
    }

    @Test
    fun repeatedVolumeHeaderAboveEveryChapterIsDeduped() {
        val text = """
            第一卷 风起
            第一章 少年
            正文
            第一卷 风起
            第二章 远行
            正文
            第二卷 云涌
            第三章 对决
            正文
            第二卷 云涌
            第四章 终局
            正文
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(
            listOf("第一卷 风起", "第一章 少年", "第二章 远行", "第二卷 云涌", "第三章 对决", "第四章 终局"),
            toc.map { it.title }
        )
        assertEquals(listOf(0, 1, 1, 0, 1, 1), toc.map { it.level })
        assertEquals(TocKind.VOLUME, toc[0].kind)
        assertEquals(TocKind.VOLUME, toc[3].kind)
    }

    @Test
    fun repeatedMarkdownWrappedVolumeHeaderIsAlsoDeduped() {
        val text = """
            ## 第一卷 风起 ##
            ## 第一章 少年 ##
            正文
            ## 第一卷 风起 ##
            ## 第二章 远行 ##
            正文
        """.trimIndent()
        val toc = TxtParser.buildToc(text)
        assertEquals(listOf("第一卷 风起", "第一章 少年", "第二章 远行"), toc.map { it.title })
        assertEquals(listOf(0, 1, 1), toc.map { it.level })
    }
}
