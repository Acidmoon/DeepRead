package com.vibecoding.reader.data.cloud

data class CloudUser(
    val id: String,
    val email: String,
    val nickname: String,
    val createdAt: Long = 0L
)

data class AuthSession(
    val token: String,
    val user: CloudUser
)

data class CloudBook(
    val id: String,
    val title: String,
    val author: String? = null,
    val category: String? = null,
    val format: String = "TXT",
    val size: Long = 0L,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val ownerId: String? = null,
    val ownerNickname: String? = null,
    val hasCover: Boolean = false,
    val coverUrl: String? = null,
    val downloadUrl: String? = null
)

data class CloudProgress(
    val bookKey: String,
    val position: String,
    val progress: Float,
    val updatedAt: Long
)

class CloudApiException(
    val status: Int,
    val code: String,
    override val message: String
) : Exception(message)

object CloudFormat {
    fun extensionOf(format: String): String = when (format.uppercase()) {
        "TXT" -> "txt"
        "MD" -> "md"
        "EPUB" -> "epub"
        "PDF" -> "pdf"
        "DOCX" -> "docx"
        else -> "txt"
    }
}
