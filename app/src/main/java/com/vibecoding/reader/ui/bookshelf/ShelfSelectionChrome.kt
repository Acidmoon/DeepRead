package com.vibecoding.reader.ui.bookshelf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibecoding.reader.domain.bookshelf.ShelfBookAction
import com.vibecoding.reader.domain.bookshelf.ShelfMultiSelect
import com.vibecoding.reader.domain.bookshelf.ShelfMultiSelectState
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.domain.model.BookFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfSelectionTopBar(
    state: ShelfMultiSelectState,
    visibleBookIds: Collection<String>,
    onExit: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onUpload: (() -> Unit)? = null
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
            if (onUpload != null && state.selectedCount > 0) {
                TextButton(onClick = onUpload) {
                    Text("上传")
                }
            }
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
    modifier: Modifier = Modifier,
    visibleBookIds: Collection<String> = emptyList(),
    onToggleSelectAll: (() -> Unit)? = null,
    onExit: (() -> Unit)? = null
) {
    val onlyCollections = selectedBooks.isNotEmpty() &&
        selectedBooks.all { it.format == BookFormat.COLLECTION }
    val showMerge = ShelfMultiSelect.showMerge(state)
    val allSelected = ShelfMultiSelect.allVisibleSelected(state, visibleBookIds)
    var moreExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            if (onToggleSelectAll != null || onExit != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (onToggleSelectAll != null) {
                        TextButton(
                            onClick = onToggleSelectAll,
                            enabled = visibleBookIds.isNotEmpty()
                        ) {
                            Text(if (allSelected) "取消全选" else "全选")
                        }
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }
                    Text(
                        text = if (state.selectedCount == 0) "点选或长按拖选" else "已选 ${state.selectedCount} 本",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (onExit != null) {
                        TextButton(onClick = onExit) {
                            Text("完成")
                        }
                    } else {
                        Spacer(Modifier.size(48.dp))
                    }
                }
                HorizontalDivider()
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionSlot(
                    icon = Icons.AutoMirrored.Filled.DriveFileMove,
                    label = "移动",
                    enabled = ShelfMultiSelect.isActionEnabled(state, ShelfBookAction.MOVE, selectedBooks),
                    onClick = {
                        if (ShelfMultiSelect.isActionEnabled(state, ShelfBookAction.MOVE, selectedBooks)) {
                            onMove()
                        } else {
                            ShelfMultiSelect.disabledReason(state, ShelfBookAction.MOVE, selectedBooks)
                                ?.let(onDisabledAction)
                        }
                    }
                )

                if (showMerge) {
                    val mergeEnabled = ShelfMultiSelect.isActionEnabled(
                        state,
                        ShelfBookAction.MERGE,
                        selectedBooks
                    )
                    ActionSlot(
                        icon = Icons.Filled.LibraryAdd,
                        label = "合并",
                        enabled = mergeEnabled,
                        onClick = {
                            if (mergeEnabled) {
                                onMerge()
                            } else {
                                ShelfMultiSelect.disabledReason(state, ShelfBookAction.MERGE, selectedBooks)
                                    ?.let(onDisabledAction)
                            }
                        }
                    )

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CompactActionButton(
                            icon = Icons.Filled.MoreHoriz,
                            label = "更多",
                            enabled = true,
                            destructive = false,
                            onClick = { moreExpanded = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(
                            expanded = moreExpanded,
                            onDismissRequest = { moreExpanded = false }
                        ) {
                            val renameEnabled = ShelfMultiSelect.isActionEnabled(
                                state,
                                ShelfBookAction.RENAME,
                                selectedBooks
                            )
                            DropdownMenuItem(
                                text = { Text("重命名") },
                                leadingIcon = {
                                    Icon(Icons.Filled.DriveFileRenameOutline, contentDescription = null)
                                },
                                onClick = {
                                    moreExpanded = false
                                    if (renameEnabled) {
                                        onRename()
                                    } else {
                                        ShelfMultiSelect.disabledReason(
                                            state,
                                            ShelfBookAction.RENAME,
                                            selectedBooks
                                        )?.let(onDisabledAction)
                                    }
                                }
                            )
                            val coverEnabled = ShelfMultiSelect.isActionEnabled(
                                state,
                                ShelfBookAction.SET_COVER,
                                selectedBooks
                            )
                            DropdownMenuItem(
                                text = { Text("封面") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Image, contentDescription = null)
                                },
                                onClick = {
                                    moreExpanded = false
                                    if (coverEnabled) {
                                        onSetCover()
                                    } else {
                                        ShelfMultiSelect.disabledReason(
                                            state,
                                            ShelfBookAction.SET_COVER,
                                            selectedBooks
                                        )?.let(onDisabledAction)
                                    }
                                }
                            )
                        }
                    }
                } else {
                    val renameEnabled = ShelfMultiSelect.isActionEnabled(
                        state,
                        ShelfBookAction.RENAME,
                        selectedBooks
                    )
                    ActionSlot(
                        icon = Icons.Filled.DriveFileRenameOutline,
                        label = "重命名",
                        enabled = renameEnabled,
                        onClick = {
                            if (renameEnabled) {
                                onRename()
                            } else {
                                ShelfMultiSelect.disabledReason(state, ShelfBookAction.RENAME, selectedBooks)
                                    ?.let(onDisabledAction)
                            }
                        }
                    )

                    val coverEnabled = ShelfMultiSelect.isActionEnabled(
                        state,
                        ShelfBookAction.SET_COVER,
                        selectedBooks
                    )
                    ActionSlot(
                        icon = Icons.Filled.Image,
                        label = "封面",
                        enabled = coverEnabled,
                        onClick = {
                            if (coverEnabled) {
                                onSetCover()
                            } else {
                                ShelfMultiSelect.disabledReason(state, ShelfBookAction.SET_COVER, selectedBooks)
                                    ?.let(onDisabledAction)
                            }
                        }
                    )
                }

                if (onlyCollections) {
                    val singleSplit = ShelfMultiSelect.showSplit(state, selectedBooks)
                    ActionSlot(
                        icon = Icons.AutoMirrored.Filled.CallSplit,
                        label = "拆分",
                        enabled = true,
                        onClick = {
                            if (singleSplit) onSplit() else onDelete()
                        }
                    )
                } else {
                    val deleteEnabled = ShelfMultiSelect.isActionEnabled(
                        state,
                        ShelfBookAction.DELETE,
                        selectedBooks
                    )
                    ActionSlot(
                        icon = Icons.Filled.Delete,
                        label = "删除",
                        enabled = deleteEnabled,
                        destructive = true,
                        onClick = {
                            if (deleteEnabled) {
                                onDelete()
                            } else {
                                ShelfMultiSelect.disabledReason(state, ShelfBookAction.DELETE, selectedBooks)
                                    ?.let(onDisabledAction)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.ActionSlot(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    CompactActionButton(
        icon = icon,
        label = label,
        enabled = enabled,
        destructive = destructive,
        onClick = onClick,
        modifier = Modifier.weight(1f)
    )
}

@Composable
private fun CompactActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    destructive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ShelfMovePickBottomBar(
    canOfferRoot: Boolean,
    onPickRoot: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    selectedCount: Int = 0,
    onCreateFolder: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Text(
                text = if (selectedCount > 0) "移动 $selectedCount 本书 · 点选目标文件夹"
                else "点选目标文件夹",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCancel) { Text("取消") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onCreateFolder != null) {
                        TextButton(onClick = onCreateFolder) { Text("新建文件夹") }
                    }
                    TextButton(onClick = onPickRoot, enabled = canOfferRoot) {
                        Text("移到根书架")
                    }
                }
            }
        }
    }
}
