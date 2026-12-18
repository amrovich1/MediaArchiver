package com.mediaarchiver.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Switches Velo's launcher icon cleanly between Turquoise (free) and static rich Gold (Premium)
 * via mutually exclusive activity-aliases in AndroidManifest.xml.
 * Guarantees exactly one launcher icon is enabled at all times.
 */
object LauncherIconManager {
    private const val ALIAS_TURQUOISE = "com.mediaarchiver.LauncherTurquoise"
    private const val ALIAS_GOLD = "com.mediaarchiver.LauncherGold"

    fun applyLauncherColor(context: Context, useGold: Boolean) {
        val pm = context.applicationContext.packageManager
        val pkg = context.applicationContext.packageName
        val turquoiseComp = ComponentName(pkg, ALIAS_TURQUOISE)
        val goldComp = ComponentName(pkg, ALIAS_GOLD)

        val enableComp = if (useGold) goldComp else turquoiseComp
        val disableComp = if (useGold) turquoiseComp else goldComp

        runCatching {
            pm.setComponentEnabledSetting(
                enableComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                disableComp,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }

    fun isGoldEnabled(context: Context): Boolean {
        val pm = context.applicationContext.packageManager
        val goldComp = ComponentName(context.applicationContext.packageName, ALIAS_GOLD)
        return runCatching {
            pm.getComponentEnabledSetting(goldComp) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }.getOrDefault(false)
    }
}
