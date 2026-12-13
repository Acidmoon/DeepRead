package com.vibecoding.reader.ui.common

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vibecoding.reader.domain.reader.StatusOverlayTitle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppBottomStatusBar(
    progressPercent: Float? = null,
    chapterTitle: String? = null,
    modifier: Modifier = Modifier,
    onBackground: Color? = null,
    contentColor: Color? = null,
    applyNavPadding: Boolean = true,
    onLongPressHide: (() -> Unit)? = null,
    showBackgroundBar: Boolean = false
) {
    val battery = rememberBatteryStatus()
    val nowText = rememberFormattedTime()

    val barBaseColor = onBackground ?: MaterialTheme.colorScheme.surface
    val fg = contentColor
        ?: onBackground?.let { contrastOn(it) }
        ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)

    val leftText = StatusOverlayTitle.buildLeftLabel(progressPercent, chapterTitle)
    val labelStyle = MaterialTheme.typography.labelMedium.copy(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(8f)
            .then(
                if (showBackgroundBar) {
                    Modifier.background(barBaseColor.copy(alpha = 0.92f))
                } else {
                    Modifier
                }
            )
            .then(if (applyNavPadding) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .then(
                if (onLongPressHide != null) {
                    Modifier.pointerInput(onLongPressHide) {
                        detectTapGestures(onLongPress = { onLongPressHide() })
                    }
                } else {
                    Modifier
                }
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = leftText,
            color = fg,
            style = labelStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (battery.percent >= 0) {
                Icon(
                    imageVector = if (battery.isCharging) {
                        Icons.Filled.BatteryChargingFull
                    } else {
                        Icons.Filled.BatteryStd
                    },
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = "${battery.percent}% · ",
                    color = fg,
                    style = labelStyle,
                    maxLines = 1
                )
            }
            Text(
                text = nowText,
                color = fg,
                style = labelStyle,
                maxLines = 1
            )
        }
    }
}

fun contrastOn(background: Color): Color {
    return if (background.luminance() > 0.5f) {
        Color(0xFF1C1C1E).copy(alpha = 0.72f)
    } else {
        Color(0xFFECEDF0).copy(alpha = 0.78f)
    }
}

private data class BatteryStatus(
    val percent: Int,
    val isCharging: Boolean
)

@Composable
private fun rememberFormattedTime(): String {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var nowText by remember { mutableStateOf(formatNow()) }

    DisposableEffect(context, lifecycleOwner) {
        nowText = formatNow()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                nowText = formatNow()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowText = formatNow()
            }
        }
        runCatching { registerReceiverCompat(context, receiver, filter) }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return nowText
}

@Composable
private fun rememberBatteryStatus(): BatteryStatus {
    val context = LocalContext.current
    var status by remember { mutableStateOf(readBatteryStatus(context)) }

    DisposableEffect(context) {
        status = readBatteryStatus(context)
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent == null) return
                val parsed = batteryStatusFromIntent(intent)
                status = if (parsed.percent >= 0) {
                    parsed
                } else {
                    readBatteryStatus(context)
                }
            }
        }
        runCatching { registerReceiverCompat(context, receiver, filter) }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return status
}

private fun registerReceiverCompat(
    context: Context,
    receiver: BroadcastReceiver,
    filter: IntentFilter
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    } else {
        @Suppress("UnspecifiedRegisterReceiverFlag")
        context.registerReceiver(receiver, filter)
    }
}

private fun readBatteryStatus(context: Context): BatteryStatus {
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val capacity = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    val stickyIntent = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                Context.RECEIVER_NOT_EXPORTED
            )
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }
    }.getOrNull()

    val fromSticky = stickyIntent?.let { batteryStatusFromIntent(it) }
    val percent = if (capacity in 0..100) capacity else (fromSticky?.percent ?: -1)
    val charging = fromSticky?.isCharging ?: (bm?.isCharging == true)
    return BatteryStatus(percent = percent, isCharging = charging)
}

private fun batteryStatusFromIntent(intent: Intent): BatteryStatus {
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    val percent = if (level >= 0 && scale > 0) {
        ((level * 100f) / scale).toInt().coerceIn(0, 100)
    } else {
        -1
    }
    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || plugged != 0
    return BatteryStatus(percent = percent, isCharging = isCharging)
}

private fun formatNow(): String {
    val fmt = SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)
    return fmt.format(Date())
}
