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
 * through the device's launcher mask. Alias names are new in 1.5.0, so the
 * shipped default is enabled again for everyone after updating from the old icons.
 */
enum class AppIcon(val alias: String, val iconRes: Int, val labelRes: Int, val previewRes: Int? = null) {
    Default("LauncherAuroraNote", R.mipmap.ic_lyra_aurora_note, R.string.app_icon_aurora_note, R.drawable.lyra_icon_aurora_note_preview),
    Aurora("LauncherAurora", R.mipmap.ic_lyra_aurora, R.string.app_icon_aurora, R.drawable.lyra_icon_aurora_preview),
    Vinyl("LauncherVinyl", R.mipmap.ic_lyra_vinyl, R.string.app_icon_vinyl, R.drawable.lyra_icon_vinyl_preview),
    Headphones("LauncherHeadphones", R.mipmap.ic_lyra_headphones, R.string.app_icon_headphones, R.drawable.lyra_icon_headphones_preview);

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
