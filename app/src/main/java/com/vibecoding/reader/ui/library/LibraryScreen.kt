package com.vibecoding.reader.ui.library

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vibecoding.reader.data.cloud.CloudBook
import com.vibecoding.reader.domain.model.Book
import com.vibecoding.reader.ui.common.LocalFrostTransparency
import com.vibecoding.reader.ui.common.frostSurfaceAlpha
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val cloudCoverCache = LruCache<String, ImageBitmap>(80)

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    isLoggedIn: Boolean,
    onOpenCloudBook: (String) -> Unit,
    onPickUpload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val localByRemote by viewModel.localByRemote.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = ui.query,
                onValueChange = viewModel::setQuery,
                singleLine = true,
                placeholder = { Text("搜索图书馆藏书") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = viewModel::refresh, enabled = !ui.loading) {
                Icon(Icons.Filled.Refresh, contentDescription = "刷新图书馆")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = ui.categoryFilter.isEmpty(),
                onClick = { viewModel.setCategoryFilter("") },
                label = { Text("全部") }
            )
            categories.forEach { category ->
                FilterChip(
                    selected = ui.categoryFilter == category,
                    onClick = { viewModel.setCategoryFilter(category) },
                    label = { Text(category) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(onClick = onPickUpload, enabled = !ui.uploading) {
                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("上传图书")
            }
            if (ui.uploading) {
                Column(Modifier.weight(1f)) {
                    Text("上传中 ${ui.uploadProgress}%", style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator(
                        progress = { ui.uploadProgress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Text(
                    if (isLoggedIn) "共 ${ui.books.size} 本云端图书" else "登录后即可上传和下载",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when {
            ui.error != null && ui.books.isEmpty() && !ui.loading -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(ui.error ?: "加载失败", color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = viewModel::refresh) { Text("重试") }
                }
            }

            ui.loading && ui.books.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            ui.books.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("图书馆还没有书", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "上传一本你的书，和其他读者分享吧",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(132.dp),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(ui.books, key = { it.id }) { book ->
                        val local = localByRemote[book.id]
                        val downloading = ui.downloadingId == book.id
                        CloudBookCard(
                            book = book,
                            localBook = local,
                            downloading = downloading,
                            downloadProgress = if (downloading) ui.downloadProgress else 0,
                            onClick = {
                                onOpenCloudBook(book.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudBookDetailScreen(
    book: CloudBook,
    localBook: Book?,
    isOwner: Boolean,
    downloading: Boolean,
    downloadProgress: Int,
    onBack: () -> Unit,
    onOpenBook: (String) -> Unit,
    onDownload: () -> Unit,
    onUpdateAuthor: (String) -> Unit,
    onUpdateCover: (Uri) -> Unit
) {
    var editingAuthor by remember { mutableStateOf(false) }
    var authorDraft by remember(book.author) { mutableStateOf(book.author.orEmpty()) }
    val coverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onUpdateCover(uri)
    }
    val frostAlpha = frostSurfaceAlpha(LocalFrostTransparency.current)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回图书馆")
            }
            Text(
                "图书详情",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = frostAlpha),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.72f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    CloudCoverImage(
                        url = book.coverUrl,
                        title = book.title,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text(
                    book.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                DetailRow("作者", book.author?.takeIf { it.isNotBlank() } ?: "未知作者")
                DetailRow("上传者", book.ownerNickname?.takeIf { it.isNotBlank() } ?: "未知")
                DetailRow("格式", book.format)
                DetailRow("大小", formatSize(book.size))
                if (book.createdAt > 0L) {
                    DetailRow(
                        "上传时间",
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(book.createdAt))
                    )
                }
            }
        }

        if (localBook != null) {
            Button(
                onClick = { onOpenBook(localBook.id) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("打开阅读") }
        } else {
            Button(
                onClick = onDownload,
                enabled = !downloading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (downloading) "下载中 $downloadProgress%" else "下载到书架")
            }
            if (downloading) {
                LinearProgressIndicator(
                    progress = { downloadProgress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (isOwner) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = frostAlpha),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("上传者管理", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "只有上传者本人可以修改作者和封面",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            authorDraft = book.author.orEmpty()
                            editingAuthor = true
                        }) { Text("编辑作者") }
                        OutlinedButton(onClick = { coverPicker.launch(arrayOf("image/*")) }) {
                            Text("更换封面")
                        }
                    }
                }
            }
        }
    }

    if (editingAuthor) {
        AlertDialog(
            onDismissRequest = { editingAuthor = false },
            title = { Text("修改作者") },
            text = {
                OutlinedTextField(
                    value = authorDraft,
                    onValueChange = { authorDraft = it },
                    label = { Text("作者") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    editingAuthor = false
                    onUpdateAuthor(authorDraft.trim())
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { editingAuthor = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CloudBookCard(
    book: CloudBook,
    localBook: Book?,
    downloading: Boolean,
    downloadProgress: Int,
    onClick: () -> Unit
) {
    val frostAlpha = frostSurfaceAlpha(LocalFrostTransparency.current)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = frostAlpha),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                CloudCoverImage(
                    url = book.coverUrl,
                    title = book.title,
                    modifier = Modifier.fillMaxSize()
                )
                if (localBook != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(bottomEnd = 10.dp),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            "已在书架",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (downloading) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(30.dp),
                                strokeWidth = 2.5.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "$downloadProgress%",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    book.author?.takeIf { it.isNotBlank() } ?: "未知作者",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${book.category?.takeIf { it.isNotBlank() } ?: "未分类"} · ${book.format} · ${formatSize(book.size)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun CloudCoverImage(url: String?, title: String, modifier: Modifier = Modifier) {
    var bitmap by remember(url) { mutableStateOf(url?.let { cloudCoverCache.get(it) }) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        cloudCoverCache.get(url)?.let {
            bitmap = it
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                URL(url).openStream().use { stream ->
                    BitmapFactory.decodeStream(stream).asImageBitmap()
                }
            }.getOrNull()
        }
        loaded?.let { cloudCoverCache.put(url, it) }
        bitmap = loaded
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(
                title.take(2),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

internal fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "未知大小"
    val mb = bytes / (1024.0 * 1024.0)
    if (mb >= 1.0) return "${(mb * 10).roundToInt() / 10.0} MB"
    return "${(bytes / 1024).coerceAtLeast(1)} KB"
}
