package app.organicmaps.syria.places

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import app.organicmaps.R
import app.organicmaps.syria.ApiClient
import app.organicmaps.syria.SyriaPrefs
import app.organicmaps.syria.account.LoginActivity
import app.organicmaps.syria.tracking.ActivityTrackingService
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Sending places to my other devices and keeping lists on the server need an account with a phone number
 * (phone and PIN, or Telegram): an anonymous account belongs to one install, so it has no other devices. The
 * others are asked to sign in with their number.
 */
object PhoneAccount {
    @JvmStatic
    fun isSignedIn(context: Context): Boolean = SyriaPrefs.isLoggedIn(context) && !SyriaPrefs.isAnonymous(context)

    /** Why to sign in with a phone number, for an anonymous or a signed-out user. */
    @JvmStatic
    @StringRes
    fun reason(context: Context): Int = when {
        SyriaPrefs.isAnonymous(context) -> R.string.syria_phone_account_anonymous
        else -> R.string.syria_phone_account_signed_out
    }

    private const val BANNER_CLOSED = "phone_account_banner_closed"

    /**
     * The banner on the bookmarks screen (layout/syria_phone_account_banner): shown to anonymous and signed-out
     * users until they close it.
     */
    @JvmStatic
    fun bindBanner(banner: View, activity: Activity) {
        val show = !isSignedIn(activity) && !SyriaPrefs.isIntroSeen(activity, BANNER_CLOSED)
        banner.isVisible = show
        if (!show) return
        banner.findViewById<TextView>(R.id.syria_phone_banner_text).setText(reason(activity))
        banner.findViewById<View>(R.id.syria_phone_banner_button).setOnClickListener { signInWithPhone(activity) }
        banner.findViewById<View>(R.id.syria_phone_banner_close).setOnClickListener {
            SyriaPrefs.markIntroSeen(activity, BANNER_CLOSED)
            banner.isVisible = false
        }
    }

    @JvmStatic
    fun showPrompt(activity: Activity) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.syria_phone_account_title)
            .setMessage(reason(activity))
            .setNegativeButton(R.string.syria_phone_account_later, null)
            .setPositiveButton(R.string.syria_phone_account_button) { _, _ -> signInWithPhone(activity) }
            .show()
    }

    /**
     * Opens the sign-in screen. An anonymous account is signed out first, as Settings does: its recordings that
     * were uploaded stay on the server, and the ones still waiting go to the phone account.
     */
    @JvmStatic
    fun signInWithPhone(activity: Activity) {
        if (SyriaPrefs.isAnonymous(activity)) {
            if (ActivityTrackingService.isActive()) ActivityTrackingService.stop(activity)
            ApiClient.logoutInBackground(activity.applicationContext)
        }
        activity.startActivity(
            Intent(activity, LoginActivity::class.java).putExtra(LoginActivity.EXTRA_OPEN_TRACKING, false),
        )
    }
}
