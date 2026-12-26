package com.vibecoding.reader.data.cloud

import android.content.Context
import android.net.Uri
import com.vibecoding.reader.BuildConfig
import com.vibecoding.reader.data.repo.BookRepository
import com.vibecoding.reader.domain.model.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID

/**
 * Small HttpURLConnection JSON/binary client for the DeepRead cloud library.
 */
class CloudApiClient(
    private val baseUrl: String = BuildConfig.LIBRARY_BASE_URL.trimEnd('/')
) {
    fun requestJson(
        method: String,
        path: String,
        body: JSONObject? = null,
        token: String? = null,
        timeoutMs: Int = 20_000
    ): JSONObject {
        val conn = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            token?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                setFixedLengthStreamingMode(bytes.size)
                outputStream.use { it.write(bytes) }
            }
        }
        return readJsonResponse(conn)
    }

    fun putFile(
        path: String,
        file: File,
        contentType: String,
        token: String?,
        onProgress: ((Long, Long) -> Unit)? = null
    ): JSONObject {
        val total = file.length()
        val conn = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 20_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("Accept", "application/json")
            token?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Authorization", "Bearer $it") }
            setFixedLengthStreamingMode(total)
            outputStream.use { out ->
                FileInputStream(file).use { input ->
                    val buf = ByteArray(64 * 1024)
                    var sent = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        sent += n
                        onProgress?.invoke(sent, total)
                    }
                }
            }
        }
        return readJsonResponse(conn)
    }

    fun putBytes(
        path: String,
        bytes: ByteArray,
        contentType: String,
        token: String?
    ): JSONObject {
        val conn = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("Accept", "application/json")
            token?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Authorization", "Bearer $it") }
            setFixedLengthStreamingMode(bytes.size)
            outputStream.use { it.write(bytes) }
        }
        return readJsonResponse(conn)
    }

    fun downloadToFile(
        path: String,
        token: String?,
        dest: File,
        onProgress: ((Long, Long) -> Unit)? = null
    ) {
        val conn = (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 120_000
            setRequestProperty("Accept", "*/*")
            token?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Authorization", "Bearer $it") }
        }
        val status = conn.responseCode
        if (status !in 200..299) {
            val text = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            throw parseError(status, text)
        }
        val total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
        dest.parentFile?.mkdirs()
        conn.inputStream.use { input ->
            dest.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var received = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    received += n
                    onProgress?.invoke(received, total)
                }
            }
        }
    }

    private fun readJsonResponse(conn: HttpURLConnection): JSONObject {
        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        if (status !in 200..299) throw parseError(status, text)
        if (text.isBlank()) return JSONObject()
        return runCatching { JSONObject(text) }.getOrElse {
            throw CloudApiException(status, "BAD_RESPONSE", "服务返回数据格式错误")
        }
    }

    private fun parseError(status: Int, text: String): CloudApiException {
        val json = runCatching { JSONObject(text) }.getOrNull()
        val code = json?.optString("code").orEmpty()
        val message = json?.optString("error").orEmpty().ifBlank { "请求失败（HTTP $status）" }
        return CloudApiException(status, code, message)
    }

    companion object {
        fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}

/**
 * Account session state, backed by a private SharedPreferences file.
 */
class AuthRepository(
    private val context: Context,
    private val api: CloudApiClient
) {
    private val prefs = context.getSharedPreferences("deepread_auth", Context.MODE_PRIVATE)
    private val _state = kotlinx.coroutines.flow.MutableStateFlow(load())
    val state: kotlinx.coroutines.flow.StateFlow<AuthState> = _state

    data class AuthState(
        val token: String? = null,
        val user: CloudUser? = null
    ) {
        val loggedIn: Boolean get() = !token.isNullOrBlank() && user != null
    }

    fun token(): String? = _state.value.token?.takeIf { it.isNotBlank() }

    private fun load(): AuthState {
        val token = prefs.getString("token", null).orEmpty()
        if (token.isBlank()) return AuthState()
        val raw = prefs.getString("user", null) ?: return AuthState()
        val user = runCatching {
            val o = JSONObject(raw)
            CloudUser(
                id = o.optString("id"),
                email = o.optString("email"),
                nickname = o.optString("nickname"),
                createdAt = o.optLong("createdAt")
            )
        }.getOrNull() ?: return AuthState()
        return AuthState(token, user)
    }

    private fun save(session: AuthSession) {
        prefs.edit()
            .putString("token", session.token)
            .putString("user", JSONObject().apply {
                put("id", session.user.id)
                put("email", session.user.email)
                put("nickname", session.user.nickname)
                put("createdAt", session.user.createdAt)
            }.toString())
            .apply()
        _state.value = AuthState(session.token, session.user)
    }

    fun clearSession() {
        prefs.edit().remove("token").remove("user").apply()
        _state.value = AuthState()
    }

    suspend fun login(account: String, password: String): CloudUser = withContext(Dispatchers.IO) {
        val r = api.requestJson(
            "POST", "/api/auth/login",
            JSONObject().put("account", account.trim()).put("password", password)
        )
        val session = parseSession(r)
        save(session)
        session.user
    }

    suspend fun requestRegisterCode(email: String) = withContext(Dispatchers.IO) {
        api.requestJson("POST", "/api/auth/register/code", JSONObject().put("email", email.trim()))
    }

    suspend fun register(email: String, password: String, nickname: String, code: String): CloudUser =
        withContext(Dispatchers.IO) {
            val r = api.requestJson(
                "POST", "/api/auth/register",
                JSONObject()
                    .put("email", email.trim())
                    .put("password", password)
                    .put("nickname", nickname.trim())
                    .put("code", code.trim())
            )
            val session = parseSession(r)
            save(session)
            session.user
        }

    suspend fun requestResetCode(email: String) = withContext(Dispatchers.IO) {
        api.requestJson("POST", "/api/auth/reset/code", JSONObject().put("email", email.trim()))
    }

    suspend fun resetPassword(email: String, code: String, password: String) = withContext(Dispatchers.IO) {
        api.requestJson(
            "POST", "/api/auth/reset",
            JSONObject()
                .put("email", email.trim())
                .put("code", code.trim())
                .put("password", password)
        )
    }

    suspend fun refreshMe() = withContext(Dispatchers.IO) {
        val token = token() ?: return@withContext
        try {
            val r = api.requestJson("GET", "/api/auth/me", token = token)
            val user = parseUser(r.getJSONObject("user"))
            _state.value = AuthState(token, user)
        } catch (e: CloudApiException) {
            if (e.status == 401) clearSession()
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        val token = token()
        if (token != null) runCatching { api.requestJson("POST", "/api/auth/logout", token = token) }
        clearSession()
    }

    private fun parseSession(r: JSONObject): AuthSession {
        val token = r.optString("token")
        val user = parseUser(r.getJSONObject("user"))
        return AuthSession(token, user)
    }

    private fun parseUser(o: JSONObject) = CloudUser(
        id = o.optString("id"),
        email = o.optString("email"),
        nickname = o.optString("nickname"),
        createdAt = o.optLong("createdAt")
    )
}

/**
 * Upload/download/list cloud books. Files are stored in R2; metadata and accounts in the Worker.
 */
class LibraryRepository(
    private val context: Context,
    private val api: CloudApiClient,
    private val authRepository: AuthRepository,
    private val bookRepository: BookRepository,
    private val bookImporter: com.vibecoding.reader.data.import.BookImporter
) {
    suspend fun listBooks(query: String, category: String = ""): List<CloudBook> = withContext(Dispatchers.IO) {
        val q = if (query.isBlank()) "" else "&q=${CloudApiClient.encodeQuery(query.trim())}"
        val cat = if (category.isBlank()) "" else "&category=${CloudApiClient.encodeQuery(category.trim())}"
        val r = api.requestJson("GET", "/api/books?limit=100$q$cat")
        val arr = r.optJSONArray("books") ?: return@withContext emptyList()
        (0 until arr.length()).map { parseBook(arr.getJSONObject(it)) }
    }

    suspend fun listCategories(): List<String> = withContext(Dispatchers.IO) {
        val r = api.requestJson("GET", "/api/categories")
        val arr = r.optJSONArray("categories") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
    }

    suspend fun getBook(id: String): CloudBook = withContext(Dispatchers.IO) {
        val r = api.requestJson("GET", "/api/books/${Uri.encode(id)}")
        parseBook(r.getJSONObject("book"))
    }

    suspend fun uploadBook(book: Book, category: String, onProgress: ((Int) -> Unit)? = null): CloudBook =
        withContext(Dispatchers.IO) {
            val token = authRepository.token()
                ?: throw CloudApiException(401, "UNAUTHORIZED", "请先登录")
            val file = File(book.localPath)
            if (!file.isFile) throw CloudApiException(400, "FILE_MISSING", "本地文件不存在")
            val size = file.length()
            val sha = sha256Hex(file)
            val ext = CloudFileNames.extensionOf(book.format.name)
            val filename = CloudFileNames.safeFileName(book.title, ext)
            val init = api.requestJson(
                "POST", "/api/books/init",
                JSONObject()
                    .put("title", book.title)
                    .put("author", book.author ?: "")
                    .put("category", category.trim())
                    .put("format", book.format.name)
                    .put("size", size)
                    .put("sha256", sha)
                    .put("filename", filename),
                token = token
            )
            val id = init.optString("id")
            if (id.isBlank()) throw CloudApiException(500, "BAD_RESPONSE", "创建上传任务失败")
            try {
                api.putFile(
                    "/api/books/${Uri.encode(id)}/file", file, "application/octet-stream", token
                ) { sent, total ->
                    if (total > 0) onProgress?.invoke(((sent * 100) / total).toInt().coerceIn(0, 100))
                }
                val coverFile = book.coverPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                if (coverFile != null && coverFile.isFile && coverFile.length() in 1..(2 * 1024 * 1024)) {
                    runCatching {
                        api.putBytes(
                            "/api/books/${Uri.encode(id)}/cover",
                            coverFile.readBytes(),
                            coverMimeOf(coverFile),
                            token
                        )
                    }
                }
                val done = api.requestJson(
                    "POST", "/api/books/${Uri.encode(id)}/complete", token = token
                )
                val cloud = parseBook(done.getJSONObject("book"))
                if (book.remoteId != id) {
                    bookRepository.upsert(book.copy(remoteId = id))
                }
                onProgress?.invoke(100)
                cloud
            } catch (e: Throwable) {
                runCatching { api.requestJson("DELETE", "/api/books/${Uri.encode(id)}", token = token) }
                throw e
            }
        }

    suspend fun downloadBook(cloud: CloudBook, onProgress: ((Int) -> Unit)? = null): Book =
        withContext(Dispatchers.IO) {
            val token = authRepository.token()
                ?: throw CloudApiException(401, "UNAUTHORIZED", "请先登录")
            val ext = CloudFileNames.extensionOf(cloud.format)
            val tempDir = File(context.cacheDir, "cloud-download/${cloud.id}").apply {
                deleteRecursively()
                mkdirs()
            }
            val tempFile = File(tempDir, CloudFileNames.safeFileName(cloud.title, ext))
            try {
                api.downloadToFile("/api/books/${Uri.encode(cloud.id)}/download", token, tempFile) { received, total ->
                    if (total > 0) onProgress?.invoke(((received * 100) / total).toInt().coerceIn(0, 100))
                }
                val outcome = bookImporter.importOrReuse(Uri.fromFile(tempFile))
                val local = bookRepository.getBook(outcome.book.id) ?: outcome.book
                val updated = local.copy(
                    remoteId = cloud.id,
                    author = local.author ?: cloud.author,
                    updatedAt = System.currentTimeMillis()
                )
                if (updated != local) bookRepository.upsert(updated)
                updated
            } finally {
                tempDir.deleteRecursively()
            }
        }

    suspend fun deleteBook(id: String) = withContext(Dispatchers.IO) {
        val token = authRepository.token() ?: throw CloudApiException(401, "UNAUTHORIZED", "请先登录")
        api.requestJson("DELETE", "/api/books/${Uri.encode(id)}", token = token)
    }

    suspend fun updateAuthor(id: String, author: String): CloudBook = withContext(Dispatchers.IO) {
        val token = authRepository.token() ?: throw CloudApiException(401, "UNAUTHORIZED", "请先登录")
        val r = api.requestJson(
            "POST", "/api/books/${Uri.encode(id)}/meta",
            JSONObject().put("author", author.trim()),
            token = token
        )
        parseBook(r.getJSONObject("book"))
    }

    suspend fun updateCategory(id: String, category: String): CloudBook = withContext(Dispatchers.IO) {
        val token = authRepository.token() ?: throw CloudApiException(401, "UNAUTHORIZED", "请先登录")
        val r = api.requestJson(
            "POST", "/api/books/${Uri.encode(id)}/meta",
            JSONObject().put("category", category.trim()),
            token = token
        )
        parseBook(r.getJSONObject("book"))
    }

    suspend fun updateCover(id: String, uri: Uri): CloudBook = withContext(Dispatchers.IO) {
        val token = authRepository.token() ?: throw CloudApiException(401, "UNAUTHORIZED", "请先登录")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw CloudApiException(400, "BAD_IMAGE", "无法读取所选图片")
        if (bytes.isEmpty()) throw CloudApiException(400, "BAD_IMAGE", "所选图片为空")
        if (bytes.size > 2 * 1024 * 1024) throw CloudApiException(413, "COVER_TOO_LARGE", "封面图片不能超过 2MB")
        val mime = context.contentResolver.getType(uri)?.substringBefore(';')?.trim()?.lowercase()
            ?.takeIf { it in setOf("image/jpeg", "image/png", "image/webp") } ?: "image/jpeg"
        val r = api.putBytes(
            "/api/books/${Uri.encode(id)}/cover", bytes, mime, token
        )
        parseBook(r.getJSONObject("book"))
    }

    private fun parseBook(o: JSONObject): CloudBook = CloudBook(
        id = o.optString("id"),
        title = o.optString("title"),
        author = o.optString("author").takeIf { it.isNotBlank() && it != "null" },
        category = o.optString("category").takeIf { it.isNotBlank() && it != "null" },
        format = o.optString("format", "TXT"),
        size = o.optLong("size"),
        createdAt = o.optLong("createdAt"),
        updatedAt = o.optLong("updatedAt"),
        ownerId = o.optString("ownerId").takeIf { it.isNotBlank() && it != "null" },
        ownerNickname = o.optString("ownerNickname").takeIf { it.isNotBlank() && it != "null" },
        hasCover = o.optBoolean("hasCover", false),
        coverUrl = o.optString("coverUrl").takeIf { it.isNotBlank() && it != "null" },
        downloadUrl = o.optString("downloadUrl").takeIf { it.isNotBlank() && it != "null" }
    )

    private fun coverMimeOf(file: File): String = when (file.extension.lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        else -> "image/jpeg"
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }
}

object CloudFileNames {
    fun extensionOf(format: String): String = when (format.uppercase()) {
        "TXT" -> "txt"
        "MD" -> "md"
        "EPUB" -> "epub"
        "PDF" -> "pdf"
        "DOCX" -> "docx"
        else -> "txt"
    }

    fun safeFileName(title: String, ext: String): String {
        val base = title.trim().replace(Regex("""[\\/:*?"<>|\r\n]"""), "_").take(80).ifBlank { "book" }
        return if (base.endsWith(".$ext", ignoreCase = true)) base else "$base.$ext"
    }
}
