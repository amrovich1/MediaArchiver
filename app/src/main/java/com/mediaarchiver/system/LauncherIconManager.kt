package com.mediaarchiver.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Manages launcher icon compatibility.
 *
 * MAIN/LAUNCHER lives directly on [com.mediaarchiver.MainActivity] so Android emulators,
 * preview installers, and `aapt2 dump badging` always detect a single launchable activity.
 * The in-app Velo logo switches live between Turquoise (Free) and animated Gold (Premium)
 * via SettingsDataStore.
 */
object LauncherIconManager {
    fun applyLauncherColor(context: Context, useGold: Boolean) {
        // Intentionally kept as a no-op so MainActivity remains the sole enabled
        // launcher component across emulators, devices, and Play/CI tooling.
    }

    fun isGoldEnabled(context: Context): Boolean = false
}
