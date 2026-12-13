package com.vibecoding.reader.ui.bookshelf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vibecoding.reader.data.import.CustomCover
import com.vibecoding.reader.domain.bookshelf.BookCollection
import com.vibecoding.reader.domain.bookshelf.ShelfMovePick
import com.vibecoding.reader.domain.bookshelf.ShelfMovePickState
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFormat
import java.io.File

internal fun Book.hasCustomCover(): Boolean {
    val path = coverPath ?: return false
    val file = File(path)
    if (file.name != CustomCover.FILE_NAME || !file.exists()) return false
    if (format == BookFormat.COLLECTION && file.parentFile?.name != id) return false
    return true
}

@Composable
fun FolderNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    requireChange: Boolean = initial.isNotBlank()
) {
    var fieldValue by remember(initial) {
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    val trimmed = fieldValue.text.trim()
    val canConfirm = trimmed.isNotEmpty() && (!requireChange || trimmed != initial.trim())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = fieldValue,
                onValueChange = { fieldValue = it },
                singleLine = true,
                label = { Text("名称") },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(trimmed) },
                enabled = canConfirm
            ) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun MergeCollectionDialog(
    books: List<Book>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val orderedBooks = remember(books) { BookCollection.sortMembers(books) }
    val defaultTitle = remember(books) { BookCollection.defaultTitle(books) }
    var fieldValue by remember(defaultTitle) {
        mutableStateOf(TextFieldValue(defaultTitle, TextRange(defaultTitle.length)))
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    val trimmed = fieldValue.text.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("合并为合集") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = { fieldValue = it },
                    singleLine = true,
                    label = { Text("合集名称") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "合并为连续阅读的一册，原书保留，随时可拆分",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "分卷顺序预览（共 ${orderedBooks.size} 卷）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    orderedBooks.forEachIndexed { index, book ->
                        Text(
                            text = "${index + 1}. ${book.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(trimmed) },
                enabled = trimmed.isNotEmpty()
            ) { Text("合并") }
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
    val target = state.pendingTarget ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (target.folderId == null) "确定要移到根书架"
                else "确定要移入「${target.label}」"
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
    val collections = books.filter { it.format == BookFormat.COLLECTION }
    val others = books.filter { it.format != BookFormat.COLLECTION }
    val onlyCollections = collections.isNotEmpty() && others.isEmpty()
    val mixed = collections.isNotEmpty() && others.isNotEmpty()
    val title = when {
        books.size == 1 && onlyCollections -> "拆分「${books.first().title}」"
        onlyCollections -> "拆分 ${collections.size} 个合集"
        books.size == 1 -> "移除「${books.first().title}」"
        mixed -> "处理所选的 ${books.size} 项"
        else -> "移除 ${books.size} 本书"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    onlyCollections -> {
                        Text(
                            text = "拆分后源书会重新出现在书架上，原始文件、阅读进度和书签都会保留。",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    mixed -> {
                        Text(
                            text = "• 将拆分 ${collections.size} 个合集（源书保留）",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "• 将移除 ${others.size} 本书",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "移除书籍会清除阅读进度与书签，不会删除手机存储中的原始文件。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    else -> {
                        Text(
                            text = "将从书架移除所选书籍并清除阅读进度与书签，不会删除手机存储中的原始文件。",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = if (onlyCollections) "拆分" else "删除",
                    color = if (onlyCollections) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookCoverActionSheet(
    book: Book,
    onDismiss: () -> Unit,
    onPickFromGallery: () -> Unit,
    onResetDefault: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasCustom = remember(book.coverPath, book.updatedAt) { book.hasCustomCover() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "设置封面",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            Text(
                text = book.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
            )
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(onClick = onPickFromGallery)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("从相册选择图片", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "自动居中裁剪为书架封面比例",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (hasCustom) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(onClick = onResetDefault)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Restore, contentDescription = null)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("恢复默认封面", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "移除自定义图片，恢复电子书原有封面",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
