package app.organicmaps.syria.messages

import android.app.Activity
import android.content.ActivityNotFoundException
import android.os.Bundle
import androidx.core.app.TaskStackBuilder
import app.organicmaps.sdk.util.log.Logger

/** A tap on a message or one of its buttons: counts it, then opens what the admin chose. Has no screen. */
class MessageActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID)
        val kind = intent.getStringExtra(EXTRA_KIND)
        if (id != null && kind != null) AppMessages.onOpened(this, id, kind)
        val action = MessageAction(
            intent.getStringExtra(EXTRA_TARGET) ?: MessageTarget.MAP.key,
            intent.getStringExtra(EXTRA_VALUE),
            if (intent.hasExtra(EXTRA_LAT)) intent.getDoubleExtra(EXTRA_LAT, 0.0) else null,
            if (intent.hasExtra(EXTRA_LON)) intent.getDoubleExtra(EXTRA_LON, 0.0) else null,
        )
        val stack = TaskStackBuilder.create(this)
        MessageTarget.intents(this, action).forEach { stack.addNextIntent(it) }
        try {
            stack.startActivities()
        } catch (e: ActivityNotFoundException) {
            // No browser, or no settings page on this phone: the map instead.
            Logger.w(TAG, "Cannot open ${action.target}: ${e.message}")
            startActivity(MessageTarget.intents(this, MessageAction(MessageTarget.MAP.key)).first())
        }
        finish()
    }

    companion object {
        private const val TAG = "SyriaMessages"
        const val EXTRA_ID = "message_id"
        const val EXTRA_KIND = "message_kind"
        const val EXTRA_TARGET = "message_target"
        const val EXTRA_VALUE = "message_value"
        const val EXTRA_LAT = "message_lat"
        const val EXTRA_LON = "message_lon"
    }
}
