package app.organicmaps.syria.update

import android.app.Activity
import android.content.Context

/** Builds without Google Play (Huawei, F-Droid, web): updates are announced by [ServerUpdateCheck] instead. */
@Suppress("UnusedParameter", "FunctionOnlyReturningConstant")
object PlayInAppUpdate {
    fun check(activity: Activity): Boolean = false

    fun onResume(activity: Activity) = Unit

    fun availableUpdate(context: Context, result: (Long?, Boolean) -> Unit) = result(null, false)

    fun startUpdate(activity: Activity) = Unit

    fun completeUpdate() = Unit

    fun simulated(context: Context): Boolean = false
}
