package com.liskovsoft.smartyoutubetv2.mobile.ui.components

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.window.core.layout.WindowWidthSizeClass

/**
 * Shared responsive sizing for video feeds.
 * The window class is recalculated when a foldable opens, a window is resized,
 * or the device rotates; Leanback is used only as an additional TV signal.
 */
@Composable
fun adaptiveVideoCardMinWidth(): Dp {
    val context = LocalContext.current
    val widthClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val isTelevision = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    return when {
        isTelevision -> 260.dp
        widthClass == WindowWidthSizeClass.EXPANDED -> 220.dp
        widthClass == WindowWidthSizeClass.MEDIUM -> 184.dp
        else -> 160.dp
    }
}

/** Identifies Android TV reliably without treating large tablets as televisions. */
fun isTelevisionDevice(context: Context): Boolean {
    val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    return uiMode == Configuration.UI_MODE_TYPE_TELEVISION ||
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
}
