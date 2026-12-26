package com.vibecoding.reader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.vibecoding.reader.domain.reader.ExternalOpenIntent
import com.vibecoding.reader.ui.bookshelf.BookshelfScreen
import com.vibecoding.reader.ui.bookshelf.BookshelfViewModel
import com.vibecoding.reader.ui.bookshelf.ShelfMovePickViewModel
import com.vibecoding.reader.ui.common.AppBackground
import com.vibecoding.reader.ui.common.SystemStatusBarVisibility
import com.vibecoding.reader.ui.common.applySystemStatusBarVisibility
import com.vibecoding.reader.ui.home.HomeScreen
import com.vibecoding.reader.ui.library.CloudBookDetailScreen
import com.vibecoding.reader.ui.reader.ReaderScreen
import com.vibecoding.reader.ui.reader.ReaderViewModel
import com.vibecoding.reader.ui.theme.ReaderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

class MainActivity : ComponentActivity() {
    private var statusBarHidden: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ReaderApp
        if (savedInstanceState == null) {
            offerViewIntent(intent, app)
        }
        setContent {
            ReaderTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ReaderNavHost(
                        app = app,
                        onStatusBarHiddenChange = { hidden -> statusBarHidden = hidden }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offerViewIntent(intent, application as ReaderApp)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.applySystemStatusBarVisibility(hidden = statusBarHidden)
        }
    }

    private fun offerViewIntent(intent: Intent?, app: ReaderApp) {
        val data = ExternalOpenIntent.dataUri(intent?.action, intent?.dataString) ?: return
        app.container.externalOpen.offer(Uri.parse(data))
    }
}

@Composable
private fun ReaderNavHost(
    app: ReaderApp,
    onStatusBarHiddenChange: (Boolean) -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val isReaderRoute = navBackStackEntry?.destination?.route?.startsWith("reader/") == true
    LaunchedEffect(isReaderRoute) {
        onStatusBarHiddenChange(isReaderRoute)
    }
    SystemStatusBarVisibility(hidden = isReaderRoute)

    val container = app.container
    val context = LocalContext.current
    val movePickViewModel: ShelfMovePickViewModel = viewModel()
    val folders by container.folderRepository.observeFolders()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val pendingUri by container.externalOpen.pendingUri.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var openingExternal by remember { mutableStateOf(false) }
    var homePage by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(pendingUri) {
        val uri = pendingUri ?: return@LaunchedEffect
        openingExternal = true
        val result = withContext(Dispatchers.IO) {
            runCatching { container.bookImporter.importOrReuse(uri) }
        }
        container.externalOpen.consume()
        openingExternal = false
        result.onSuccess { outcome ->
            navController.navigate("reader/${outcome.book.id}") {
                launchSingleTop = true
            }
        }.onFailure { e ->
            snackbar.showSnackbar(formatExternalOpenError(e))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = "home"
        ) {
            composable("home") {
                HomeScreen(
                    container = container,
                    rootFolders = folders,
                    onOpenBook = { id ->
                        navController.navigate("reader/$id") { launchSingleTop = true }
                    },
                    onOpenFolder = { id -> navController.navigate("folder/$id") },
                    onOpenCloudBook = { id ->
                        navController.navigate("cloud-book/$id") { launchSingleTop = true }
                    },
                    movePickViewModel = movePickViewModel,
                    initialPage = homePage,
                    onPageChanged = { homePage = it }
                )
            }
            composable(
                route = "folder/{folderId}",
                arguments = listOf(navArgument("folderId") { type = NavType.StringType })
            ) { entry ->
                val folderId = entry.arguments?.getString("folderId") ?: return@composable
                val vm: BookshelfViewModel = viewModel(
                    key = "folder-$folderId",
                    factory = BookshelfViewModel.Factory(
                        bookRepository = container.bookRepository,
                        folderRepository = container.folderRepository,
                        shelfRepository = container.shelfRepository,
                        bookImporter = container.bookImporter,
                        folderId = folderId
                    )
                )
                val homeBg by container.backgroundRepository.homePath.collectAsStateWithLifecycle()
                val frostTransparency by container.backgroundRepository.transparency.collectAsStateWithLifecycle()
                Box(modifier = Modifier.fillMaxSize()) {
                    AppBackground(
                        path = homeBg,
                        modifier = Modifier.fillMaxSize(),
                        scrimAlpha = (1f - frostTransparency).coerceIn(0.02f, 0.95f)
                    )
                    BookshelfScreen(
                        viewModel = vm,
                        onOpenBook = { id ->
                            navController.navigate("reader/$id") { launchSingleTop = true }
                        },
                        onOpenFolder = { },
                        onBackFromFolder = { navController.popBackStack() },
                        rootFolders = folders,
                        embeddedInHome = false,
                        transparentBackground = true,
                        movePickViewModel = movePickViewModel
                    )
                }
            }
            composable(
                route = "cloud-book/{bookId}",
                arguments = listOf(navArgument("bookId") { type = NavType.StringType })
            ) { entry ->
                val bookId = entry.arguments?.getString("bookId") ?: return@composable
                CloudBookDetailScreen(
                    container = container,
                    bookId = bookId,
                    onBack = { navController.popBackStack() },
                    onOpenBook = { id ->
                        navController.navigate("reader/$id") { launchSingleTop = true }
                    }
                )
            }
            composable(
                route = "reader/{bookId}",
                arguments = listOf(navArgument("bookId") { type = NavType.StringType })
            ) { entry ->
                val bookId = entry.arguments?.getString("bookId") ?: return@composable
                val vm: ReaderViewModel = viewModel(
                    key = "reader-$bookId",
                    factory = ReaderViewModel.Factory(
                        bookId = bookId,
                        appContext = context.applicationContext,
                        bookRepository = container.bookRepository,
                        bookmarkRepository = container.bookmarkRepository,
                        settingsRepository = container.settingsRepository,
                        progressSync = container.progressSync
                    )
                )
                ReaderScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() },
                    readerBackgroundPath = container.backgroundRepository.readerPath
                        .collectAsStateWithLifecycle().value,
                    readerFrostTransparency = container.backgroundRepository.transparency
                        .collectAsStateWithLifecycle().value
                )
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        )

        if (openingExternal) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {},
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp
                        )
                        Text(
                            text = "正在打开文件…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

private fun formatExternalOpenError(e: Throwable): String {
    if (e is SecurityException) {
        return "没有读取该文件的权限，请在来源应用中重新打开或改用应用内导入"
    }
    if (e is FileNotFoundException) {
        return "找不到该文件，可能已被移动或删除"
    }
    if (e is OutOfMemoryError) {
        return "文件过大，暂无法直接打开"
    }
    val raw = e.message?.trim().orEmpty()
    if (raw.any { it in '\u4E00'..'\u9FFF' }) {
        return raw
    }
    val lower = raw.lowercase()
    return when {
        "permission" in lower || "denied" in lower || "security" in lower ->
            "没有读取该文件的权限，请改用应用内导入"
        "not found" in lower || "enoent" in lower || "no such file" in lower ->
            "找不到该文件，可能已被移动或删除"
        "unsupported" in lower || "format" in lower || "mime" in lower ->
            "不支持该文件格式（支持 TXT / MD / EPUB / PDF / DOCX）"
        "large" in lower || "limit" in lower || "too big" in lower || "out of memory" in lower ->
            "文件过大，暂无法直接打开"
        "space" in lower || "enospc" in lower ->
            "设备存储空间不足，无法打开该文件"
        else -> "无法打开该文件，请确认文件完整且为支持的格式"
    }
}
