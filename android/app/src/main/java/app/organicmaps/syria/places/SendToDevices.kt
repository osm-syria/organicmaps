package app.organicmaps.syria.places

import android.app.Activity
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import app.organicmaps.R
import app.organicmaps.sdk.bookmarks.data.MapObject
import app.organicmaps.sdk.util.concurrency.UiThread
import app.organicmaps.syria.ApiClient
import app.organicmaps.syria.ApiException
import app.organicmaps.syria.SyriaPrefs
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.IOException
import java.time.Instant
import org.json.JSONObject

/**
 * "Send to my devices" on the place page: lists the other devices signed in with the same phone number, with their
 * last upload, and sends the place to the ones the user picks. It arrives in their "Incoming locations" list
 * (IncomingPlaces) when they are next online. Anonymous and signed-out users are asked to sign in with their number.
 */
object SendToDevices {
    /** A device not seen for this long is shown greyed out: it may be gone. */
    private const val STALE_MS = 30L * DateUtils.DAY_IN_MILLIS

    private class Device(val id: String, val label: String, val detail: String, val stale: Boolean)

    @JvmStatic
    fun show(activity: Activity, place: MapObject) {
        if (!PhoneAccount.isSignedIn(activity)) {
            PhoneAccount.showPrompt(activity)
            return
        }
        val view = LayoutInflater.from(activity).inflate(R.layout.syria_send_devices, null)
        val title = place.title.ifEmpty { place.subtitle }
        view.findViewById<TextView>(R.id.send_devices_place).text = title
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.syria_send_devices_title)
            .setView(view)
            .setNegativeButton(R.string.syria_cancel, null)
            .setPositiveButton(R.string.syria_send, null)
            .show()
        val send = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        send.isEnabled = false
        val selected = LinkedHashSet<String>()
        send.setOnClickListener { sendTo(activity, dialog, selected.toList(), place, title) }
        load(activity, dialog, view, selected)
    }

    private fun load(activity: Activity, dialog: AlertDialog, view: View, selected: MutableSet<String>) {
        val progress = view.findViewById<View>(R.id.send_devices_progress)
        val message = view.findViewById<TextView>(R.id.send_devices_message)
        progress.isVisible = true
        message.isVisible = false
        Thread {
            val result = runCatching { ApiClient.devices(activity.applicationContext) }
            UiThread.run {
                if (!dialog.isShowing) return@run
                progress.isVisible = false
                result.onSuccess { bind(activity, dialog, view, it, selected) }.onFailure { e ->
                    message.isVisible = true
                    message.text = errorText(activity, e)
                }
            }
        }.start()
    }

    private fun bind(
        activity: Activity,
        dialog: AlertDialog,
        view: View,
        res: JSONObject,
        selected: MutableSet<String>,
    ) {
        val list = view.findViewById<LinearLayout>(R.id.send_devices_list)
        val message = view.findViewById<TextView>(R.id.send_devices_message)
        val send = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        list.removeAllViews()
        selected.clear()
        send.isEnabled = false
        val devices = res.getJSONArray("devices")
        val now = System.currentTimeMillis()
        var current: JSONObject? = null
        val others = ArrayList<Device>()
        for (i in 0 until devices.length()) {
            val d = devices.getJSONObject(i)
            if (d.optBoolean("current")) current = d else others.add(device(activity, d, now))
        }
        message.isVisible = others.isEmpty()
        message.setText(R.string.syria_send_devices_none)
        for (device in others) {
            val row = LayoutInflater.from(activity).inflate(R.layout.item_syria_device, list, false)
            val check = row.findViewById<MaterialCheckBox>(R.id.device_check)
            row.findViewById<TextView>(R.id.device_name).text = device.label
            row.findViewById<TextView>(R.id.device_detail).text = device.detail
            row.alpha = if (device.stale) STALE_ALPHA else 1f
            row.setOnClickListener {
                check.isChecked = !check.isChecked
                if (check.isChecked) selected.add(device.id) else selected.remove(device.id)
                send.isEnabled = selected.isNotEmpty()
            }
            row.setOnLongClickListener {
                confirmRemove(activity, dialog, view, device, selected)
                true
            }
            list.addView(row)
        }
        // The only device: picked already.
        if (others.size == 1 && !others[0].stale) list.getChildAt(0).performClick()

        val thisDevice = view.findViewById<TextView>(R.id.send_devices_this)
        current?.let { me ->
            thisDevice.isVisible = true
            thisDevice.text = activity.getString(R.string.syria_send_devices_this, deviceLabel(activity, me))
            thisDevice.setOnClickListener { rename(activity, dialog, view, me, selected) }
        }
    }

    private fun device(activity: Activity, d: JSONObject, now: Long): Device {
        val lastSync = d.text("lastSyncAt")?.let { Instant.parse(it).toEpochMilli() }
        val lastSeen = d.text("lastSeenAt")?.let { Instant.parse(it).toEpochMilli() } ?: 0L
        val stale = now - maxOf(lastSeen, lastSync ?: 0L) > STALE_MS
        val detail = when {
            stale -> activity.getString(R.string.syria_send_devices_stale)

            lastSync != null ->
                activity.getString(R.string.syria_send_devices_last_upload, relativeTime(activity, lastSync, now))

            else -> activity.getString(R.string.syria_send_devices_last_seen, relativeTime(activity, lastSeen, now))
        }
        return Device(d.getString("id"), deviceLabel(activity, d), detail, stale)
    }

    /** The name the user gave the device, else its model. */
    private fun deviceLabel(activity: Activity, d: JSONObject): String =
        d.text("name") ?: d.text("model") ?: activity.getString(R.string.syria_send_devices_unknown)

    private fun rename(
        activity: Activity,
        dialog: AlertDialog,
        view: View,
        me: JSONObject,
        selected: MutableSet<String>,
    ) {
        val input = EditText(activity)
        input.setText(me.text("name") ?: me.text("model").orEmpty())
        input.setSelectAllOnFocus(true)
        input.setSingleLine()
        val padding = activity.resources.getDimensionPixelSize(R.dimen.margin_base)
        val frame = LinearLayout(activity)
        frame.setPadding(padding, 0, padding, 0)
        frame.addView(
            input,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.syria_send_devices_rename)
            .setMessage(R.string.syria_send_devices_rename_hint)
            .setView(frame)
            .setNegativeButton(R.string.syria_cancel, null)
            .setPositiveButton(R.string.syria_save) { _, _ ->
                val name = input.text.toString().trim().take(MAX_NAME).ifEmpty { null }
                val app = activity.applicationContext
                Thread {
                    val result = runCatching { ApiClient.renameDevice(app, SyriaPrefs.deviceId(app), name) }
                    UiThread.run {
                        result.onFailure { Toast.makeText(app, errorText(activity, it), Toast.LENGTH_LONG).show() }
                        if (dialog.isShowing) load(activity, dialog, view, selected)
                    }
                }.start()
            }
            .show()
    }

    /** A replaced phone: signed out on the server, and the places waiting for it are deleted. */
    private fun confirmRemove(
        activity: Activity,
        dialog: AlertDialog,
        view: View,
        device: Device,
        selected: MutableSet<String>,
    ) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(R.string.syria_send_devices_remove_title, device.label))
            .setMessage(R.string.syria_send_devices_remove_text)
            .setNegativeButton(R.string.syria_cancel, null)
            .setPositiveButton(R.string.syria_send_devices_remove) { _, _ ->
                val app = activity.applicationContext
                Thread {
                    val result = runCatching { ApiClient.removeDevice(app, device.id) }
                    UiThread.run {
                        result.onSuccess {
                            Toast.makeText(app, R.string.syria_send_devices_removed, Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            val text = errorText(activity, it, R.string.syria_send_devices_remove_failed)
                            Toast.makeText(app, text, Toast.LENGTH_LONG).show()
                        }
                        if (dialog.isShowing) load(activity, dialog, view, selected)
                    }
                }.start()
            }
            .show()
    }

    private fun sendTo(activity: Activity, dialog: AlertDialog, ids: List<String>, place: MapObject, title: String) {
        if (ids.isEmpty()) return
        val send = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        send.isEnabled = false
        val app = activity.applicationContext
        val json = JSONObject()
            .put("lat", place.lat)
            .put("lon", place.lon)
            .put("name", title.ifEmpty { JSONObject.NULL })
        Thread {
            val result = runCatching { ApiClient.sendPlace(app, ids, json) }
            UiThread.run {
                result.onSuccess {
                    Toast.makeText(app, R.string.syria_send_devices_sent, Toast.LENGTH_LONG).show()
                    dialog.dismiss()
                }.onFailure {
                    send.isEnabled = true
                    Toast.makeText(app, errorText(activity, it), Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun errorText(
        activity: Activity,
        e: Throwable,
        @StringRes failed: Int = R.string.syria_send_devices_failed,
    ): String = when {
        e is ApiException && e.status == HTTP_TOO_MANY -> activity.getString(R.string.syria_send_devices_too_many)
        e is IOException -> activity.getString(R.string.syria_send_devices_offline)
        else -> activity.getString(failed, e.message)
    }

    private const val STALE_ALPHA = 0.5f
    private const val MAX_NAME = 60
    private const val HTTP_TOO_MANY = 429
}
