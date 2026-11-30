package com.vibecoding.reader.domain.reader

import com.vibecoding.reader.domain.model.Book

/**
 * 书架整理纯逻辑（重命名 / 移动 / 设置封面），便于单测。
 * 这些操作只改动书架条目字段，不改、不删、不重命名源文件。
 */
object BookOrganize {

    fun renamed(book: Book, newTitle: String, now: Long = System.currentTimeMillis()): Book {
        val t = newTitle.trim()
        require(t.isNotBlank()) { "书名不能为空" }
        return book.copy(title = t, updatedAt = now)
    }

    fun moved(
        book: Book,
        folderId: String?,
        now: Long = System.currentTimeMillis()
    ): Book = book.copy(folderId = folderId, updatedAt = now)

    fun withCover(
        book: Book,
        coverPath: String,
        now: Long = System.currentTimeMillis()
    ): Book {
        val path = coverPath.trim()
        require(path.isNotBlank()) { "封面路径不能为空" }
        return book.copy(coverPath = path, updatedAt = now)
    }
}
