package com.vibecoding.reader.data.cloud

import com.vibecoding.reader.data.repo.BookRepository
import com.vibecoding.reader.domain.model.Book
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Syncs reading position/progress with the signed-in cloud account.
 *
 * Cloud library books use a canonical `cloud:<id>` key, so a book downloaded on
 * another device resolves to the same entry. Local-only books use a stable
 * fingerprint of title/author/format, which allows syncing the same book when
 * it was imported locally on multiple devices.
 */
class ProgressSyncManager(
    private val api: CloudApiClient,
    private val authRepository: AuthRepository,
    private val bookRepository: BookRepository,
    private val scope: CoroutineScope
) {
    fun localBookKey(book: Book): String {
        val remote = book.remoteId?.takeIf { it.isNotBlank() }
        if (remote != null) return "cloud:$remote"
        val raw = "${book.title.trim().lowercase()}|${book.author.orEmpty().trim().lowercase()}|${book.format.name}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        return "local:${hex.take(40)}"
    }

    /** Fire-and-forget push; local progress saving must never wait on the network. */
    fun pushProgress(bookId: String, position: String, progress: Float) {
        val token = authRepository.token() ?: return
        if (position.isBlank()) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val book = bookRepository.getBook(bookId) ?: return@launch
                api.requestJson(
                    "PUT", "/api/progress",
                    JSONObject()
                        .put("bookKey", localBookKey(book))
                        .put("position", position)
                        .put("progress", progress.toDouble().coerceIn(0.0, 1.0)),
                    token = token
                )
            }
        }
    }

    suspend fun pullAndApply() = withContext(Dispatchers.IO) {
        val token = authRepository.token() ?: return@withContext
        val response = api.requestJson("GET", "/api/progress", token = token)
        val items = response.optJSONArray("items") ?: return@withContext
        if (items.length() == 0) return@withContext
        val books = bookRepository.getAllBooksOnce()
        val byKey = books.groupBy { localBookKey(it) }
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val key = item.optString("bookKey")
            val position = item.optString("position")
            val progress = item.optDouble("progress", 0.0).toFloat()
            val updatedAt = item.optLong("updatedAt")
            if (position.isBlank()) continue
            for (book in byKey[key].orEmpty()) {
                val untouched = book.lastPosition.isBlank() && book.progressPercent <= 0f
                if (updatedAt > book.updatedAt || untouched) {
                    bookRepository.applyRemoteProgress(book.id, position, progress, updatedAt)
                }
            }
        }
    }
}
