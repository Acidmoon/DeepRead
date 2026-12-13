package com.vibecoding.reader.data.import

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.vibecoding.reader.data.parser.EbookLoader
import com.vibecoding.reader.data.parser.EpubParser
import com.vibecoding.reader.data.parser.ImagePathResolver
import com.vibecoding.reader.data.parser.SafeLocalPath
import com.vibecoding.reader.data.secure.PdfPasswordAccess
import com.vibecoding.reader.data.parser.PdfOutlineParser
import com.vibecoding.reader.data.parser.TxtDocuments
import com.vibecoding.reader.data.parser.TxtParser
import com.vibecoding.reader.data.repo.BookRepository
import com.vibecoding.reader.data.repo.FolderRepository
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFormat
import com.vibecoding.reader.domain.model.BookFolder
import com.vibecoding.reader.domain.model.TocEntry
import com.vibecoding.reader.domain.model.TocKind
import com.vibecoding.reader.domain.reader.BookOrganize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext

class BookImporter(
    private val context: Context,
    private val bookRepository: BookRepository,
    private val folderRepository: FolderRepository? = null
) {
    suspend fun importUris(
        uris: List<Uri>,
        folderId: String? = null,
        onProgress: (ImportProgress) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ): ImportResult = withContext(Dispatchers.IO) {
        val imported = mutableListOf<Book>()
        val reusedBooks = mutableListOf<Book>()
        val errors = mutableListOf<String>()
        val missingLocalImageBooks = mutableListOf<Pair<String, Int>>()
        val failedUris = mutableListOf<Uri>()
        var cancelled = false

        for ((idx, uri) in uris.withIndex()) {
            coroutineContext.ensureActive()
            if (isCancelled()) {
                cancelled = true
                break
            }
            val displayName = runCatching { queryDisplayName(uri) }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment
                ?: "文档 ${idx + 1}"
            onProgress(ImportProgress(ImportPhase.IMPORTING, idx + 1, uris.size, displayName))

            try {
                val outcome = importOne(uri, folderId)
                if (outcome.reused) {
                    reusedBooks += outcome.book
                } else {
                    imported += outcome.book
                }
                if (outcome.missingLocalImages > 0) {
                    missingLocalImageBooks += outcome.book.title to outcome.missingLocalImages
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val detail = e.message ?: "导入失败"
                errors += if (detail.contains(displayName)) detail else "$displayName: $detail"
                failedUris += uri
            }
        }

        ImportResult(
            imported = imported,
            errors = errors,
            reusedCount = reusedBooks.size,
            reusedBooks = reusedBooks,
            missingLocalImageBooks = missingLocalImageBooks,
            cancelled = cancelled,
            failedUris = failedUris
        )
    }

    suspend fun importOrReuse(uri: Uri): ImportOutcome = withContext(Dispatchers.IO) {
        importOne(uri, folderId = null)
    }

    suspend fun importFromTree(
        treeUri: Uri,
        existingFolderId: String? = null,
        onProgress: (ImportProgress) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ): TreeImportResult = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: error("无法打开所选文件夹")
        if (!root.isDirectory) error("所选不是文件夹")

        val rawFolderName = root.name?.takeIf { it.isNotBlank() } ?: "导入文件夹"
        onProgress(ImportProgress(ImportPhase.SCANNING, 0, 0, rawFolderName))

        val files = listSupportedDocuments(root, isCancelled)
        if (isCancelled()) {
            return@withContext TreeImportResult(
                folder = null,
                result = ImportResult(emptyList(), emptyList(), cancelled = true)
            )
        }
        if (files.isEmpty()) {
            return@withContext TreeImportResult(
                folder = null,
                result = ImportResult(
                    emptyList(),
                    listOf("该文件夹下未找到可导入的文件（支持 TXT / MD / EPUB / PDF / DOCX）")
                )
            )
        }

        val targetFolderId: String
        val createdFolder: BookFolder?
        if (existingFolderId != null) {
            targetFolderId = existingFolderId
            createdFolder = null
        } else {
            val repo = folderRepository ?: error("无法创建文件夹")
            val existingNames = repo.observeFolders().first().map { it.name }.toSet()
            val folderName = uniqueFolderName(rawFolderName, existingNames)
            createdFolder = repo.createFolder(folderName)
            targetFolderId = createdFolder.id
        }

        val imported = mutableListOf<Book>()
        val reusedBooks = mutableListOf<Book>()
        val errors = mutableListOf<String>()
        val missingLocalImageBooks = mutableListOf<Pair<String, Int>>()
        val failedUris = mutableListOf<Uri>()
        var cancelled = false

        for ((idx, doc) in files.withIndex()) {
            coroutineContext.ensureActive()
            if (isCancelled()) {
                cancelled = true
                break
            }
            val uri = doc.uri
            val name = doc.name ?: "未命名"
            onProgress(ImportProgress(ImportPhase.IMPORTING, idx + 1, files.size, name))

            try {
                val outcome = importOne(
                    uri = uri,
                    folderId = targetFolderId,
                    displayNameOverride = name,
                    sourceDocument = doc
                )
                if (outcome.reused) {
                    reusedBooks += outcome.book
                } else {
                    imported += outcome.book
                }
                if (outcome.missingLocalImages > 0) {
                    missingLocalImageBooks += outcome.book.title to outcome.missingLocalImages
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                val detail = e.message ?: "失败"
                errors += if (detail.contains(name)) detail else "$name: $detail"
                failedUris += uri
            }
        }

        val finalFolder = if (createdFolder != null && imported.isEmpty()) {
            folderRepository?.deleteFolder(createdFolder, deleteBooks = false)
            null
        } else {
            folderRepository?.touchFolder(targetFolderId)
            createdFolder
        }

        TreeImportResult(
            folder = finalFolder,
            result = ImportResult(
                imported = imported,
                errors = errors,
                reusedCount = reusedBooks.size,
                reusedBooks = reusedBooks,
                missingLocalImageBooks = missingLocalImageBooks,
                cancelled = cancelled,
                failedUris = failedUris
            )
        )
    }

    private fun uniqueFolderName(baseName: String, existingNames: Set<String>): String {
        if (baseName !in existingNames) return baseName
        var index = 2
        while (true) {
            val candidate = "$baseName ($index)"
            if (candidate !in existingNames) return candidate
            index++
        }
    }

    private suspend fun listSupportedDocuments(
        root: DocumentFile,
        isCancelled: () -> Boolean = { false }
    ): List<DocumentFile> {
        val out = ArrayList<DocumentFile>()
        suspend fun walk(dir: DocumentFile) {
            coroutineContext.ensureActive()
            if (isCancelled()) return
            val children = dir.listFiles()
            for (child in children) {
                coroutineContext.ensureActive()
                if (isCancelled()) return
                when {
                    child.isDirectory -> walk(child)
                    child.isFile -> {
                        val name = child.name ?: continue
                        if (BookFormat.fromFileName(name) != null) {
                            out += child
                        }
                    }
                }
            }
        }
        walk(root)
        return out
    }

    private suspend fun importOne(
        uri: Uri,
        folderId: String? = null,
        displayNameOverride: String? = null,
        sourceDocument: DocumentFile? = null
    ): ImportOutcome {
        val mime = try {
            context.contentResolver.getType(uri)
        } catch (e: SecurityException) {
            error(ImportPrecheck.noReadPermissionMessage(uri.toString()))
        }
        val rawName = displayNameOverride ?: try {
            queryDisplayName(uri)
        } catch (e: SecurityException) {
            error(ImportPrecheck.noReadPermissionMessage(uri.toString()))
        }
        val name = ImportPrecheck.effectiveFileName(rawName, mime)
        if (ImportPrecheck.isLegacyMsWord(name, mime)) {
            error(ImportPrecheck.legacyMsWordMessage(name))
        }
        val format = ImportPrecheck.resolveFormat(name, mime)
            ?: error(ImportPrecheck.unsupportedFormatMessage(name))

        val sourceUri = uri.toString()
        val existing = bookRepository.getBySourceUri(sourceUri)
        if (existing != null) {
            val local = File(existing.localPath)
            if (local.exists() && local.isFile && local.length() > 0L) {
                return ImportOutcome(existing, reused = true)
            }
        }

        val sourceSize = querySize(uri)
        ImportPrecheck.sizeError(sourceSize, format)?.let { error(it) }
        val usable = context.filesDir.usableSpace
        ImportPrecheck.spaceError(
            neededBytes = if (sourceSize > 0L) sourceSize else 0L,
            usableSpace = usable
        )?.let { error(it) }

        val bookId = UUID.randomUUID().toString()
        val dir = File(context.filesDir, "books/$bookId").apply { mkdirs() }
        val ext = when (format) {
            BookFormat.TXT -> "txt"
            BookFormat.MD -> "md"
            BookFormat.EPUB -> "epub"
            BookFormat.PDF -> "pdf"
            BookFormat.DOCX -> "docx"
            BookFormat.COLLECTION -> error("合集不是可导入的源文件格式")
        }
        val dest = File(dir, "original.$ext")

        try {
            val maxBytes = ImportPrecheck.limitFor(format)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        ImportPrecheck.copyCapped(input, output, maxBytes)
                    }
                } ?: error("无法读取文件：$name")
            } catch (e: SecurityException) {
                error(ImportPrecheck.noReadPermissionMessage(name))
            }

            if (dest.length() <= 0L) error("文件为空或无法读取")

            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            val missingLocalImages = if (format == BookFormat.MD) {
                copyMarkdownSidecarImages(uri, dest, dir, sourceDocument)
            } else {
                0
            }

            // 书名优先用导入时的显示文件名，勿被本地副本 original.* 覆盖
            var title = TxtParser.titleFromFileName(name).let { t ->
                if (t.equals("original", ignoreCase = true)) "未命名文档" else t
            }
            var author: String? = null
            var preParsedEpub: EpubParser.EpubParseResult? = null
            val toc = when {
                format == BookFormat.EPUB -> {
                    val parsed = EpubParser.parse(dest, mediaDir = File(dir, "media"))
                    preParsedEpub = parsed
                    val meta = parsed.document.title?.trim().orEmpty()
                    if (meta.isNotBlank() && !meta.equals("original", ignoreCase = true)) {
                        title = meta
                    }
                    author = parsed.document.author
                    parsed.document.toc
                }
                format == BookFormat.TXT -> {
                    // 大 TXT 在此流式建索引并写入书籍目录 sidecar，不把全书读进内存
                    TxtDocuments.open(dest, dir).toc
                }
                format.isEbook -> {
                    val doc = EbookLoader.load(format, dest, dir)
                    // 仅当解析出「有意义」的元数据标题时才覆盖（排除 original）
                    val meta = doc.title?.trim().orEmpty()
                    if (meta.isNotBlank() && !meta.equals("original", ignoreCase = true)) {
                        title = meta
                    }
                    author = doc.author
                    doc.toc
                }
                format == BookFormat.PDF -> extractPdfToc(dest)
                else -> emptyList()
            }
            saveToc(dir, toc)

            val cover = CoverGenerator.ensureCover(
                format = format,
                localFile = dest,
                bookDir = dir,
                title = title,
                preParsedEpub = preParsedEpub
            )

            val now = System.currentTimeMillis()
            val book = Book(
                id = bookId,
                title = title,
                author = author,
                format = format,
                sourceUri = sourceUri,
                localPath = dest.absolutePath,
                coverPath = cover.coverPath,
                addedAt = now,
                lastOpenedAt = 0L,
                lastPosition = "",
                progressPercent = 0f,
                updatedAt = now,
                folderId = folderId
            )
            bookRepository.upsert(book)
            return ImportOutcome(book, reused = false, missingLocalImages = missingLocalImages)
        } catch (e: Throwable) {
            runCatching { dir.deleteRecursively() }
            throw e
        }
    }

    suspend fun ensureBookCover(book: Book): Book = withContext(Dispatchers.IO) {
        if (book.format == BookFormat.COLLECTION) return@withContext book
        val coverPath = book.coverPath
        if (!coverPath.isNullOrBlank() && File(coverPath).exists()) {
            return@withContext book
        }
        val dir = CoverGenerator.bookDirOf(book.localPath) ?: return@withContext book
        val local = File(book.localPath)
        if (!local.exists()) return@withContext book
        val result = CoverGenerator.ensureCover(
            format = book.format,
            localFile = local,
            bookDir = dir,
            title = book.title,
            password = PdfPasswordAccess.resolve(context, book, bookRepository)
        )
        if (result.coverPath.isNullOrBlank()) return@withContext book
        val updated = book.copy(
            coverPath = result.coverPath,
            updatedAt = System.currentTimeMillis()
        )
        bookRepository.upsert(updated)
        updated
    }

    suspend fun setCustomCover(book: Book, imageUri: Uri): Book = withContext(Dispatchers.IO) {
        val dir = if (book.format == BookFormat.COLLECTION) {
            File(context.filesDir, "books/${book.id}").apply { mkdirs() }
        } else {
            CoverGenerator.bookDirOf(book.localPath) ?: error("找不到书籍目录")
        }
        val sourceBook = book.localPath.takeIf { it.isNotBlank() }?.let { File(it) }
        val jpegBytes = decodeAndCompressJpeg(imageUri)
        val dest = CustomCover.writeToBookDir(dir, jpegBytes, protectedFile = sourceBook)
        val updated = BookOrganize.withCover(book, dest.absolutePath)
        bookRepository.upsert(updated)
        updated
    }

    suspend fun resetCustomCover(book: Book): Book = withContext(Dispatchers.IO) {
        val dir = if (book.format == BookFormat.COLLECTION) {
            File(context.filesDir, "books/${book.id}")
        } else {
            CoverGenerator.bookDirOf(book.localPath)
        }
        if (dir != null) {
            runCatching { CustomCover.fileIn(dir).delete() }
        }
        val nextCoverPath = if (book.format == BookFormat.COLLECTION) {
            bookRepository.getMembers(book.id)
                .firstOrNull { !it.coverPath.isNullOrBlank() }
                ?.coverPath
        } else {
            val local = File(book.localPath)
            if (dir != null && local.exists()) {
                CoverGenerator.ensureCover(
                    format = book.format,
                    localFile = local,
                    bookDir = dir,
                    title = book.title,
                    password = PdfPasswordAccess.resolve(context, book, bookRepository)
                ).coverPath
            } else {
                null
            }
        }
        val updated = book.copy(
            coverPath = nextCoverPath,
            updatedAt = System.currentTimeMillis()
        )
        bookRepository.upsert(updated)
        updated
    }

    private fun decodeAndCompressJpeg(imageUri: Uri): ByteArray {
        val imageSize = try {
            context.contentResolver.openAssetFileDescriptor(imageUri, "r")?.use { it.length } ?: -1L
        } catch (e: SecurityException) {
            error("没有读取该图片的权限")
        }
        val effectiveSize = if (imageSize > 0L) imageSize else querySize(imageUri)
        if (effectiveSize > MAX_COVER_IMAGE_BYTES) {
            error("图片超过 20 MB，请选择更小的图片")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            context.contentResolver.openInputStream(imageUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            } ?: error("无法读取该图片")
        } catch (e: SecurityException) {
            error("没有读取该图片的权限")
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            error("无法读取该图片")
        }

        val maxEdge = 1600
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
        }
        val decoded = try {
            context.contentResolver.openInputStream(imageUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, opts)
            }
        } catch (e: SecurityException) {
            error("没有读取该图片的权限")
        } ?: error("无法读取该图片")

        val cropped = centerCropCover(decoded)
        if (cropped !== decoded) {
            decoded.recycle()
        }
        return try {
            ByteArrayOutputStream().use { out ->
                if (!cropped.compress(Bitmap.CompressFormat.JPEG, 90, out)) {
                    error("无法保存封面")
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) error("无法保存封面")
                bytes
            }
        } finally {
            cropped.recycle()
        }
    }

    private fun centerCropCover(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 1 || h <= 1) return bitmap
        val ratio = w.toFloat() / h.toFloat()
        val cropW: Int
        val cropH: Int
        val x: Int
        val y: Int
        if (ratio > COVER_TARGET_ASPECT) {
            cropH = h
            cropW = (h * COVER_TARGET_ASPECT).toInt().coerceIn(1, w)
            x = (w - cropW) / 2
            y = 0
        } else {
            cropW = w
            cropH = (w / COVER_TARGET_ASPECT).toInt().coerceIn(1, h)
            x = 0
            y = (h - cropH) / 2
        }
        if (cropW == w && cropH == h) return bitmap
        return Bitmap.createBitmap(bitmap, x, y, cropW, cropH)
    }

    private fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w > maxEdge || h > maxEdge) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample.coerceAtLeast(1)
    }

    private fun copyMarkdownSidecarImages(
        uri: Uri,
        destMd: File,
        bookDir: File,
        sourceDocument: DocumentFile?
    ): Int {
        val raw = TxtParser.readText(destMd)
        val localSources = MarkdownSidecarImages.findLocalSources(raw).filter { src ->
            !ImagePathResolver.isRemote(src) && !MarkdownSidecarImages.isUnsafeRelative(src)
        }
        if (localSources.isEmpty()) return 0

        val sourceBase = sourceFileBase(uri)
        val (rewritten, copied) = if (sourceBase != null && sourceBase.isDirectory) {
            MarkdownSidecarImages.copyAndRewrite(raw, sourceBase, bookDir)
        } else {
            copyMarkdownImagesFromDocument(uri, raw, localSources, bookDir, sourceDocument)
        }
        if (copied > 0 && rewritten != raw) {
            destMd.writeText(rewritten)
        }
        return (localSources.size - copied).coerceAtLeast(0)
    }

    private fun sourceFileBase(uri: Uri): File? {
        if (!uri.scheme.equals("file", ignoreCase = true)) return null
        val path = uri.path ?: return null
        return File(path).parentFile
    }

    private fun copyMarkdownImagesFromDocument(
        uri: Uri,
        raw: String,
        localSources: List<String>,
        bookDir: File,
        sourceDocument: DocumentFile?
    ): Pair<String, Int> {
        val parent = sourceDocument?.parentFile
            ?: DocumentFile.fromSingleUri(context, uri)?.parentFile
            ?: return raw to 0
        val media = File(bookDir, "media").apply { mkdirs() }
        val mapped = LinkedHashMap<String, String>()
        var copied = 0
        for (src in localSources) {
            val child = resolveDocumentChild(parent, src) ?: continue
            val destName = SafeLocalPath.safeFileName(child.name ?: "image", mapped.size)
            val dest = File(media, destName)
            val ok = runCatching {
                context.contentResolver.openInputStream(child.uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: false
                dest.exists() && dest.length() > 0L
            }.getOrDefault(false)
            if (ok) {
                mapped[src] = "media/$destName"
                copied++
            } else {
                runCatching { dest.delete() }
            }
        }
        return MarkdownSidecarImages.applyRewrite(raw, mapped) to copied
    }

    private fun resolveDocumentChild(start: DocumentFile, rel: String): DocumentFile? {
        val parts = ImagePathResolver.decode(rel).replace('\\', '/').split('/')
            .filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        var cur = start
        for (part in parts) {
            cur = cur.listFiles().firstOrNull { it.name == part } ?: return null
        }
        return cur.takeIf { it.isFile }
    }

    private fun extractPdfToc(file: File): List<TocEntry> {
        PdfOutlineParser.ensureInitialized(context)
        val pageCount = runCatching {
            android.graphics.pdf.PdfRenderer(
                android.os.ParcelFileDescriptor.open(
                    file,
                    android.os.ParcelFileDescriptor.MODE_READ_ONLY
                )
            ).use { it.pageCount }
        }.getOrDefault(0)
        return PdfOutlineParser.parseOutline(file, pageCount)
    }

    private fun queryDisplayName(uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) {
                return cursor.getString(index)
            }
        }
        return uri.lastPathSegment
    }

    private fun querySize(uri: Uri): Long {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) {
                return cursor.getLong(index)
            }
        }
        return -1L
    }

    companion object {
        const val TOC_CACHE_VERSION = 5
        private const val MAX_COVER_IMAGE_BYTES = 20L * 1024 * 1024
        private const val COVER_TARGET_ASPECT = 0.72f

        fun loadToc(context: Context, bookId: String): List<TocEntry> {
            val file = File(context.filesDir, "books/$bookId/toc.json")
            if (!file.exists()) return emptyList()
            return runCatching {
                val root = JSONObject(file.readText())
                if (root.has("entries")) {
                    val ver = root.optInt("version", 0)
                    if (ver < TOC_CACHE_VERSION) return emptyList()
                    parseEntries(root.getJSONArray("entries"))
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
        }

        fun saveToc(dir: File, toc: List<TocEntry>) {
            val arr = JSONArray()
            toc.forEach { entry ->
                arr.put(
                    JSONObject()
                        .put("title", entry.title)
                        .put("position", entry.position)
                        .put("level", entry.level)
                        .put("kind", entry.kind.name)
                )
            }
            val root = JSONObject()
                .put("version", TOC_CACHE_VERSION)
                .put("entries", arr)
            File(dir, "toc.json").writeText(root.toString())
        }

        fun saveTocForBook(context: Context, bookId: String, toc: List<TocEntry>) {
            val dir = File(context.filesDir, "books/$bookId").apply { mkdirs() }
            saveToc(dir, toc)
        }

        private fun parseEntries(arr: JSONArray): List<TocEntry> {
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val kind = runCatching {
                        TocKind.valueOf(obj.optString("kind", TocKind.CHAPTER.name))
                    }.getOrDefault(TocKind.CHAPTER)
                    add(
                        TocEntry(
                            title = obj.getString("title"),
                            position = obj.getString("position"),
                            level = obj.optInt("level", 0),
                            kind = kind
                        )
                    )
                }
            }
        }
    }
}

enum class ImportPhase {
    SCANNING,
    IMPORTING
}

data class ImportProgress(
    val phase: ImportPhase,
    val current: Int,
    val total: Int,
    val currentName: String
)

data class ImportOutcome(
    val book: Book,
    val reused: Boolean,
    val missingLocalImages: Int = 0
)

data class ImportResult(
    val imported: List<Book>,
    val errors: List<String>,
    val reusedCount: Int = 0,
    val reusedBooks: List<Book> = emptyList(),
    val missingLocalImageBooks: List<Pair<String, Int>> = emptyList(),
    val cancelled: Boolean = false,
    val failedUris: List<Uri> = emptyList()
) {
    val books: List<Book> get() = imported + reusedBooks
}

data class TreeImportResult(
    val folder: BookFolder?,
    val result: ImportResult
)
