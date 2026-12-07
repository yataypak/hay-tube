package com.liskovsoft.smartyoutubetv2.mobile.ui.base

import android.os.Bundle
import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import com.liskovsoft.smartyoutubetv2.common.misc.MotherActivity
import com.liskovsoft.smartyoutubetv2.mobile.R
import com.liskovsoft.smartyoutubetv2.mobile.ui.components.isTelevisionDevice

/**
 * Shared activity base for the universal HayTube APK.
 * Keeps phone/tablet themes while enabling the platform-level TV behavior only on actual TVs.
 */
abstract class MobileActivity : MotherActivity() {
    // The universal APK must not force touch-device behavior on Android TV.
    // MotherActivity uses this flag for TV density, fullscreen and remote-friendly window handling.
    override fun isTvUi(): Boolean = isTelevisionDevice(this)

    override fun initTheme() {
        setTheme(themeResId)
    }

    protected open val themeResId: Int = R.style.Theme_HayTube_Mobile

    /** Always light system bar icons (black screens like the player), whatever the system theme */
    protected open val hasDarkSystemBars: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the system bars. Compose insets are applied by every screen.
        if (hasDarkSystemBars) {
            val dark = SystemBarStyle.dark(Color.TRANSPARENT)
            enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
        } else {
            enableEdgeToEdge()
        }
        super.onCreate(savedInstanceState)
    }
}
