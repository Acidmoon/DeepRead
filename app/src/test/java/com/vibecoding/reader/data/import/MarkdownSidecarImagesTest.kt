package com.vibecoding.reader.data.import

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MarkdownSidecarImagesTest {
    @Test
    fun findsMarkdownAndHtmlImages() {
        val md = """
            hello ![a](pics/one.png)
            ![b](pics/with title.png "封面标题")
            ![c](<pics/angle bracket.jpg> '单引号标题')
            and <img src="pics/two.jpg">
        """.trimIndent()
        val src = MarkdownSidecarImages.findLocalSources(md)
        assertEquals(
            listOf("pics/one.png", "pics/with title.png", "pics/angle bracket.jpg", "pics/two.jpg"),
            src
        )
    }

    @Test
    fun applyRewriteOnlyTouchesImageSyntax() {
        val md = "正文中提到的 pics/one.png 不应被替换。\n![图1](pics/one.png \"说明\")\n![图2](<pics/two.png>)\n<img alt=\"a\" src='pics/one.png'>"
        val rewritten = MarkdownSidecarImages.applyRewrite(
            md,
            mapOf("pics/one.png" to "media/0_one.png", "pics/two.png" to "media/1_two.png")
        )
        assertTrue(rewritten.startsWith("正文中提到的 pics/one.png 不应被替换。"))
        assertTrue(rewritten.contains("![图1](media/0_one.png \"说明\")"))
        assertTrue(rewritten.contains("![图2](media/1_two.png)"))
        assertTrue(rewritten.contains("<img alt=\"a\" src='media/0_one.png'>"))
    }

    @Test
    fun copiesAndRewritesSafeImages() {
        val srcDir = File.createTempFile("mdsrc", "dir").apply { delete(); mkdirs() }
        val pics = File(srcDir, "pics").apply { mkdirs() }
        File(pics, "one.png").writeBytes(byteArrayOf(1, 2, 3, 4))
        val bookDir = File.createTempFile("mdbook", "dir").apply { delete(); mkdirs() }
        val md = "![图](pics/one.png)\n"
        val (rewritten, count) = MarkdownSidecarImages.copyAndRewrite(md, srcDir, bookDir)
        assertEquals(1, count)
        assertTrue(rewritten.contains("media/"))
        assertFalse(rewritten.contains("pics/one.png"))
        assertTrue(File(bookDir, "media").listFiles()?.isNotEmpty() == true)
        srcDir.deleteRecursively()
        bookDir.deleteRecursively()
    }

    @Test
    fun skipsTraversalReferences() {
        val srcDir = File.createTempFile("mdsrc", "dir").apply { delete(); mkdirs() }
        val bookDir = File.createTempFile("mdbook", "dir").apply { delete(); mkdirs() }
        val secret = File.createTempFile("secret", ".png").apply { writeBytes(byteArrayOf(9)) }
        val md = "![x](../${secret.name})\n"
        val (rewritten, count) = MarkdownSidecarImages.copyAndRewrite(md, srcDir, bookDir)
        assertEquals(0, count)
        assertEquals(md, rewritten)
        srcDir.deleteRecursively()
        bookDir.deleteRecursively()
        secret.delete()
    }

    @Test
    fun unsafeRelativeDetectsParentEscape() {
        assertTrue(MarkdownSidecarImages.isUnsafeRelative("../secret.png"))
        assertTrue(MarkdownSidecarImages.isUnsafeRelative("a/../../secret.png"))
        assertFalse(MarkdownSidecarImages.isUnsafeRelative("pics/one.png"))
        assertFalse(MarkdownSidecarImages.isUnsafeRelative("./pics/one.png"))
    }
}
