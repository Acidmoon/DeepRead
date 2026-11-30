package com.vibecoding.reader.ui.bookshelf

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibecoding.reader.domain.bookshelf.ShelfBookAction
import com.vibecoding.reader.domain.bookshelf.ShelfMultiSelect
import com.vibecoding.reader.domain.bookshelf.ShelfMultiSelectState
import com.vibecoding.reader.domain.model.Book

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfSelectionTopBar(
    state: ShelfMultiSelectState,
    visibleBookIds: Collection<String>,
    onExit: () -> Unit,
    onToggleSelectAll: () -> Unit
) {
    val allSelected = ShelfMultiSelect.allVisibleSelected(state, visibleBookIds)
    TopAppBar(
        title = {
            Text(
                text = if (state.selectedCount == 0) "选择书籍"
                else "已选择 ${state.selectedCount} 本",
                fontWeight = FontWeight.SemiBold
            )
        },
        navigationIcon = {
            IconButton(onClick = onExit) {
                Icon(Icons.Filled.Close, contentDescription = "退出多选")
            }
        },
        actions = {
            if (visibleBookIds.isNotEmpty()) {
                TextButton(onClick = onToggleSelectAll) {
                    Text(if (allSelected) "取消全选" else "全选")
                }
            }
        }
    )
}

@Composable
fun ShelfActionBottomBar(
    state: ShelfMultiSelectState,
    selectedBooks: List<Book>,
    onRename: () -> Unit,
    onSetCover: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    onMerge: () -> Unit = {},
    onSplit: () -> Unit = {},
    onDisabledAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionItem(
                state = state,
                selectedBooks = selectedBooks,
                action = ShelfBookAction.RENAME,
                icon = Icons.Filled.DriveFileRenameOutline,
                label = "重命名",
                onEnabled = onRename,
                onDisabled = onDisabledAction
            )
            ActionItem(
                state = state,
                selectedBooks = selectedBooks,
                action = ShelfBookAction.SET_COVER,
                icon = Icons.Filled.Image,
                label = "设置封面",
                onEnabled = onSetCover,
                onDisabled = onDisabledAction
            )
            if (ShelfMultiSelect.showMerge(state)) {
                ActionItem(
                    state = state,
                    selectedBooks = selectedBooks,
                    action = ShelfBookAction.MERGE,
                    icon = Icons.Filled.LibraryAdd,
                    label = "合并",
                    onEnabled = onMerge,
                    onDisabled = onDisabledAction
                )
            }
            if (ShelfMultiSelect.showSplit(state, selectedBooks)) {
                ActionItem(
                    state = state,
                    selectedBooks = selectedBooks,
                    action = ShelfBookAction.SPLIT,
                    icon = Icons.AutoMirrored.Filled.CallSplit,
                    label = "拆分",
                    onEnabled = onSplit,
                    onDisabled = onDisabledAction
                )
            }
            ActionItem(
                state = state,
                selectedBooks = selectedBooks,
                action = ShelfBookAction.DELETE,
                icon = Icons.Filled.Delete,
                label = "删除",
                onEnabled = onDelete,
                onDisabled = onDisabledAction,
                destructive = true
            )
            ActionItem(
                state = state,
                selectedBooks = selectedBooks,
                action = ShelfBookAction.MOVE,
                icon = Icons.AutoMirrored.Filled.DriveFileMove,
                label = "移动到文件夹",
                onEnabled = onMove,
                onDisabled = onDisabledAction
            )
        }
    }
}

@Composable
private fun RowScope.ActionItem(
    state: ShelfMultiSelectState,
    selectedBooks: List<Book>,
    action: ShelfBookAction,
    icon: ImageVector,
    label: String,
    onEnabled: () -> Unit,
    onDisabled: (String) -> Unit,
    destructive: Boolean = false
) {
    val enabled = ShelfMultiSelect.isActionEnabled(state, action, selectedBooks)
    val color = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    TextButton(
        onClick = {
            if (enabled) {
                onEnabled()
            } else {
                ShelfMultiSelect.disabledReason(state, action, selectedBooks)?.let(onDisabled)
            }
        },
        modifier = Modifier.weight(1f),
        enabled = true
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = color)
            Text(
                text = label,
                color = color,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
fun ShelfMovePickBottomBar(
    canOfferRoot: Boolean,
    onPickRoot: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) { Text("取消") }
            Text(
                text = "请选择目标文件夹",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            TextButton(onClick = onPickRoot, enabled = canOfferRoot) {
                Text("移到根书架")
            }
        }
    }
}

