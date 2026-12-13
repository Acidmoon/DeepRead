package com.vibecoding.reader.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun SystemStatusBarVisibility(
    hidden: Boolean,
    hideNavigationBar: Boolean = false,
    lightIcons: Boolean? = null
) {
    val view = LocalView.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val window = context.findActivity()?.window

    fun apply(controller: WindowInsetsControllerCompat) {
        WindowCompat.setDecorFitsSystemWindows(window ?: return, false)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (lightIcons != null) {
            controller.isAppearanceLightStatusBars = !lightIcons
        }
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
        if (hideNavigationBar) {
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        }
    }

    DisposableEffect(hidden, hideNavigationBar, lightIcons, view, window, lifecycleOwner) {
        if (window == null) {
            onDispose { }
        } else {
            val controller = WindowCompat.getInsetsController(window, view)
            apply(controller)
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_START) {
                    apply(controller)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }
}

@Composable
fun HideSystemStatusBar(
    hideStatusBar: Boolean = true,
    hideNavigationBar: Boolean = false,
    lightIcons: Boolean? = null
) {
    SystemStatusBarVisibility(
        hidden = hideStatusBar,
        hideNavigationBar = hideNavigationBar,
        lightIcons = lightIcons
    )
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun Window.applySystemStatusBarVisibility(hidden: Boolean) {
    WindowCompat.setDecorFitsSystemWindows(this, false)
    val controller = WindowCompat.getInsetsController(this, decorView)
    controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    if (hidden) {
        controller.hide(WindowInsetsCompat.Type.statusBars())
    } else {
        controller.show(WindowInsetsCompat.Type.statusBars())
    }
}

fun Window.applyImmersiveStatusBarHidden() {
    applySystemStatusBarVisibility(hidden = true)
}
