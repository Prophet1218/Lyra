package com.music.bitchord

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The home-screen icon choices. Each is an `<activity-alias>` in the manifest
 * carrying the launcher intent filter; exactly one is enabled at a time.
 *
 * The glass icons are adaptive icons whose foreground already holds the finished
 * icon in its own shape (Apple squircle, Samsung squircle or Pixel circle), so
 * [previewRes] — that foreground — shows the variant as designed rather than
 * through the device's launcher mask. The first two keep yesterday's alias
 * names so a choice made before the update stays enabled.
 */
enum class AppIcon(val alias: String, val iconRes: Int, val labelRes: Int, val previewRes: Int? = null) {
    Default("LauncherDefault", R.mipmap.ic_lyra_constellation, R.string.app_icon_constellation, R.drawable.lyra_icon_constellation_preview),
    ConstellationDuo("LauncherConstellationDuo", R.mipmap.ic_lyra_constellation_duo, R.string.app_icon_constellation_duo, R.drawable.lyra_icon_constellation_duo_preview),
    Vega("LauncherVega", R.mipmap.ic_lyra_vega, R.string.app_icon_vega, R.drawable.lyra_icon_vega_preview),
    Lyre("LauncherLyre", R.mipmap.ic_lyra_lyre, R.string.app_icon_lyre, R.drawable.lyra_icon_lyre_preview),
    Wave("LauncherWave", R.mipmap.ic_lyra_wave, R.string.app_icon_wave, R.drawable.lyra_icon_wave_preview),
    Drop("LauncherDrop", R.mipmap.ic_lyra_drop, R.string.app_icon_drop, R.drawable.lyra_icon_drop_preview);

    private fun component(context: Context) =
        ComponentName(context.packageName, "com.music.bitchord.$alias")

    companion object {
        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            return entries.firstOrNull {
                pm.getComponentEnabledSetting(it.component(context)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } ?: Default
        }

        /** Enables [icon] before disabling the rest so there is never a moment with no launcher entry. */
        fun apply(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            pm.setComponentEnabledSetting(
                icon.component(context),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            entries.filter { it != icon }.forEach {
                pm.setComponentEnabledSetting(
                    it.component(context),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
