package com.vibecoding.reader.domain.reader

import java.io.File

/**
 * 封面解码 / 组合阶段使用的缓存键。路径相同时也必须纳入文件签名和 revision，
 * 否则覆盖写入同一文件后会继续显示旧图。
 */
object CoverCacheKey {

    fun of(
        path: String,
        lastModified: Long,
        length: Long,
        maxEdge: Int,
        revision: Long = 0L
    ): String = "$path|$lastModified|$length|$maxEdge|$revision"

    fun ofFile(path: String, maxEdge: Int, revision: Long = 0L): String {
        val file = File(path)
        val exists = file.isFile
        return of(
            path = path,
            lastModified = if (exists) file.lastModified() else 0L,
            length = if (exists) file.length() else 0L,
            maxEdge = maxEdge,
            revision = revision
        )
    }
}
