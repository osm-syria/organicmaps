package app.organicmaps.syria.tracking

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import androidx.annotation.StringRes
import app.organicmaps.R

/**
 * Phone makers with their own background switches on top of Android's battery setting (auto start, sleeping
 * apps, app launch), which the app cannot read. Steps and screens from dontkillmyapp.com.
 */
enum class PhoneMaker(@StringRes val steps: Int) {
    SAMSUNG(R.string.syria_battery_steps_samsung),
    XIAOMI(R.string.syria_battery_steps_xiaomi),
    HUAWEI(R.string.syria_battery_steps_huawei),
    OPPO(R.string.syria_battery_steps_oppo),
    VIVO(R.string.syria_battery_steps_vivo),
    OTHER(0),
    ;

    /** The maker's own screens, most likely first; they move between system versions. */
    private fun intents(): List<Intent> = when (this) {
        SAMSUNG -> listOf(
            // Battery > Background usage limits > Never sleeping apps.
            Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY")
                .setPackage("com.samsung.android.lool")
                .putExtra("activity_type", 2),
        )

        XIAOMI -> listOf(
            component("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        )

        HUAWEI -> listOf(
            component(
                "com.huawei.systemmanager",
                "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            ),
            component("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
        )

        OPPO -> listOf(
            component("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            component("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            component("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
        )

        VIVO -> listOf(
            component("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            component("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
        )

        OTHER -> emptyList()
    }

    /** Opens the maker's screen, or the app's info screen when none opens. */
    fun open(activity: Activity) {
        if (intents().none { tryStart(activity, it) }) BackgroundMode.openSettings(activity)
    }

    // Maker screens differ between system versions: some are missing, some are not exported.
    private fun tryStart(activity: Activity, intent: Intent): Boolean = try {
        activity.startActivity(intent)
        true
    } catch (ignored: ActivityNotFoundException) {
        false
    } catch (ignored: SecurityException) {
        false
    }

    companion object {
        @JvmStatic
        fun current(): PhoneMaker = of(Build.MANUFACTURER, Build.BRAND)

        @JvmStatic
        fun of(manufacturer: String?, brand: String?): PhoneMaker {
            val name = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase()
            return when {
                "samsung" in name -> SAMSUNG
                "xiaomi" in name || "redmi" in name || "poco" in name -> XIAOMI
                "huawei" in name || "honor" in name -> HUAWEI
                "oppo" in name || "realme" in name || "oneplus" in name -> OPPO
                "vivo" in name || "iqoo" in name -> VIVO
                else -> OTHER
            }
        }

        private fun component(pkg: String, cls: String) = Intent().setComponent(ComponentName(pkg, cls))
    }
}
