package com.vibecoding.reader.ui.reader.text

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface ImageLoadState {
    data object Loading : ImageLoadState
    data class Ready(val bitmap: ImageBitmap) : ImageLoadState
    data object Failed : ImageLoadState
}

@Composable
fun EbookImageView(
    path: String,
    alt: String,
    textColor: Color,
    paperColor: Color,
    modifier: Modifier = Modifier,
    maxHeightDp: Int = 520
) {
    val secondary = ReaderPalette.secondary(textColor, paperColor)
    val tertiary = ReaderPalette.tertiary(textColor, paperColor)
    val placeholderBg = ReaderPalette.blend(textColor, paperColor, 0.08f)
    val density = LocalDensity.current
    val maxHpx = with(density) { maxHeightDp.dp.roundToPx() }
    var retryKey by remember(path, maxHpx) { mutableIntStateOf(0) }
    var loadState by remember(path, maxHpx, retryKey) {
        mutableStateOf<ImageLoadState>(ImageLoadState.Loading)
    }
    var showLightbox by remember(path) { mutableStateOf(false) }

    LaunchedEffect(path, maxHpx, retryKey) {
        loadState = ImageLoadState.Loading
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(path)
                if (!file.exists()) return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                val target = 1600
                while (maxSide / sample > target) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(path, opts)?.asImageBitmap()
            }.getOrNull()
        }
        loadState = if (decoded != null) {
            ImageLoadState.Ready(decoded)
        } else {
            ImageLoadState.Failed
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (val state = loadState) {
            ImageLoadState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(textColor.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = textColor.copy(alpha = 0.55f)
                    )
                }
            }
            is ImageLoadState.Ready -> {
                Image(
                    bitmap = state.bitmap,
                    contentDescription = alt.ifBlank { "插图" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxHeightDp.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            showLightbox = true
                        }
                )
                if (showLightbox) {
                    EbookImageLightboxDialog(
                        bitmap = state.bitmap,
                        alt = alt,
                        onDismiss = { showLightbox = false }
                    )
                }
            }
            ImageLoadState.Failed -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(placeholderBg)
                        .clickable { retryKey++ },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BrokenImage,
                            contentDescription = null,
                            tint = secondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "图片加载失败，点击重试",
                            color = secondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        if (alt.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = alt,
                color = tertiary,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun EbookImageLightboxDialog(
    bitmap: ImageBitmap,
    alt: String,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(raw: Offset, forScale: Float): Offset {
        val maxX = ((forScale - 1f) * viewport.width / 2f).coerceAtLeast(0f)
        val maxY = ((forScale - 1f) * viewport.height / 2f).coerceAtLeast(0f)
        return Offset(raw.x.coerceIn(-maxX, maxX), raw.y.coerceIn(-maxY, maxY))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .onSizeChanged { viewport = it }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val old = scale
                        val next = (old * zoom).coerceIn(1f, 5f)
                        val anchor = centroid - Offset(viewport.width / 2f, viewport.height / 2f)
                        val raw = offset * (next / old) + anchor * (1f - next / old) + pan
                        scale = next
                        offset = if (next <= 1.05f) {
                            Offset.Zero
                        } else {
                            clampOffset(raw, next)
                        }
                        if (scale <= 1.02f) {
                            scale = 1f
                            offset = Offset.Zero
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { tap ->
                            if (scale > 1.05f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val target = 2.2f
                                val anchor = tap - Offset(viewport.width / 2f, viewport.height / 2f)
                                scale = target
                                offset = clampOffset(anchor * (1f - target), target)
                            }
                        }
                    )
                }
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = alt.ifBlank { "大图预览" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭图片预览",
                    tint = Color.White
                )
            }

            if (alt.isNotBlank()) {
                Text(
                    text = alt,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.52f))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}
