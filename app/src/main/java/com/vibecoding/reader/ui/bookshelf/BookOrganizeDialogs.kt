package com.vibecoding.reader.ui.bookshelf

import androidx.compose.foundation.layout.Column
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
import com.vibecoding.reader.domain.bookshelf.ShelfMultiSelect
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFolder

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
fun MoveBooksDialog(
    books: List<Book>,
    folders: List<BookFolder>,
    currentFolderId: String?,
    onDismiss: () -> Unit,
    onMove: (String?) -> Unit
) {
    if (books.isEmpty()) return
    val title = if (books.size == 1) "移动「${books.first().title}」" else "移动 ${books.size} 本"
    val targets = remember(books, folders, currentFolderId) {
        ShelfMultiSelect.moveTargets(folders, books, currentFolderId)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (targets.isEmpty()) {
                    Text("暂无文件夹，请先在根书架新建。")
                } else {
                    targets.forEach { target ->
                        TextButton(onClick = { onMove(target.folderId) }) {
                            Text(target.label)
                        }
                    }
                }
            }
        },
        confirmButton = {},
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
    val title = if (books.size == 1) books.first().title else "删除 ${books.size} 本书"
    val body = if (books.size == 1) {
        "删除将清除书签与本地副本。"
    } else {
        "将删除这 ${books.size} 本书的书签与本地副本。"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("删除") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
