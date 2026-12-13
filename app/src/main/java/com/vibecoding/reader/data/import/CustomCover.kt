package com.vibecoding.reader.data.import

import java.io.File

/**
 * 自定义封面只写入书籍目录中的独立文件，并返回该路径供书架元数据使用。
 * 不会重命名、删除或改写源电子书文件。
 */
object CustomCover {
    const val FILE_NAME = "custom_cover.jpg"

    fun destFile(bookDir: File): File = File(bookDir, FILE_NAME)

    fun fileIn(bookDir: File): File = destFile(bookDir)

    fun deleteIn(bookDir: File): Boolean {
        val file = fileIn(bookDir)
        return !file.exists() || file.delete()
    }

    fun writeToBookDir(
        bookDir: File,
        imageBytes: ByteArray,
        protectedFile: File? = null
    ): File {
        require(imageBytes.isNotEmpty()) { "封面图片是空的" }
        bookDir.mkdirs()
        val dest = destFile(bookDir)
        if (protectedFile != null && dest.canonicalFile == protectedFile.canonicalFile) {
            error("不能覆盖源文件")
        }
        dest.writeBytes(imageBytes)
        return dest
    }
}
