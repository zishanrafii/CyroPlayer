package com.rafi.cyroplayer.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.rafi.cyroplayer.data.local.IconPack
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Switches the app's launcher icon by enabling exactly one <activity-alias> (declared in
 * the manifest, all targeting MainActivity) and disabling the rest. This is the standard
 * Android "icon pack" mechanism — there's no runtime API to swap a single icon's bitmap,
 * only to toggle which of several pre-declared, differently-iconed aliases is active.
 *
 * Note: applying a change kills and relaunches the launcher's icon cache on most OEM
 * launchers (sometimes with a brief "app installed" style toast) — this is OS behavior,
 * not something the app controls.
 */
@Singleton
class IconPackController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val aliasSuffix = mapOf(
        IconPack.DEFAULT to "LauncherDefault",
        IconPack.AMOLED to "LauncherAmoled",
        IconPack.GOLD to "LauncherGold",
        IconPack.NEON to "LauncherNeon"
    )

    fun applyIconPack(pack: IconPack) {
        val pm = context.packageManager
        aliasSuffix.forEach { (candidate, suffix) ->
            val component = ComponentName(context, "com.rafi.cyroplayer.$suffix")
            val state = if (candidate == pack) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            runCatching {
                pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
