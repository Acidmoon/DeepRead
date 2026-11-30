package com.vibecoding.reader.ui.bookshelf

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.vibecoding.reader.domain.bookshelf.ShelfMovePick
import com.vibecoding.reader.domain.bookshelf.ShelfMovePickState
import com.vibecoding.reader.domain.model.Book

@Composable
fun FolderNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("名称") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank()
            ) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun MoveConfirmDialog(
    state: ShelfMovePickState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val message = ShelfMovePick.confirmMessage(state) ?: return
    val targetName = state.pendingTarget?.label ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (state.pendingTarget?.folderId == null) "确定要移到根书架"
                else "确定要移入「$targetName」"
            )
        },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun DeleteBooksConfirmDialog(
    books: List<Book>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    if (books.isEmpty()) return
    val collections = books.filter { it.format == com.vibecoding.reader.domain.model.BookFormat.COLLECTION }
    val others = books.filter { it.format != com.vibecoding.reader.domain.model.BookFormat.COLLECTION }
    val title = when {
        books.size == 1 && collections.isNotEmpty() -> "拆分「${books.first().title}」"
        books.size == 1 -> books.first().title
        collections.isNotEmpty() && others.isEmpty() -> "拆分 ${collections.size} 个合集"
        else -> "删除 ${books.size} 本书"
    }
    val body = when {
        collections.isNotEmpty() && others.isEmpty() ->
            "拆分后源书会重新出现在书架上，源文件、进度和书签都不会删除。"
        collections.isNotEmpty() ->
            "合集会被拆分（源文件保留）；其余书籍将清除书签与本地副本。"
        books.size == 1 -> "删除将清除书签与本地副本。"
        else -> "将删除这 ${books.size} 本书的书签与本地副本。"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(if (collections.isNotEmpty() && others.isEmpty()) "拆分" else "删除") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
