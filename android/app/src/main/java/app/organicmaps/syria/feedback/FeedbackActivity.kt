package app.organicmaps.syria.feedback

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateUtils
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.organicmaps.MwmApplication
import app.organicmaps.R
import app.organicmaps.sdk.util.log.Logger
import app.organicmaps.syria.SyriaLocale
import app.organicmaps.syria.places.PhoneAccount
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The feedback chat: a panel floating above the bottom buttons of the map, which stays visible around it. A tap
 * outside, Back or a swipe down closes it; the draft is kept. While the car moves it offers only a big "hold to
 * talk" button, so a driver never has to read or type.
 */
class FeedbackActivity :
    AppCompatActivity(),
    FeedbackAdapter.Actions {
    private lateinit var root: View
    private lateinit var panel: View
    private lateinit var list: RecyclerView
    private lateinit var empty: View
    private lateinit var signIn: View
    private lateinit var compose: View
    private lateinit var driving: View
    private lateinit var recordingBar: View
    private lateinit var recordingTime: TextView
    private lateinit var recordingHint: TextView
    private lateinit var input: EditText
    private lateinit var action: ImageButton

    private val adapter = FeedbackAdapter(this)
    private val store by lazy { FeedbackStore.get(this) }
    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val recorder by lazy { VoiceRecorder(applicationContext) }
    private var recordingId: String? = null
    private var cancelArmed = false
    private var downX = 0f
    private var downY = 0f
    private var drivingMode = false
    private var stillTicks = 0
    private var shown: List<FeedbackMessage> = emptyList()
    private var tts: TextToSpeech? = null

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Toast.makeText(
            this,
            if (granted) R.string.syria_feedback_record else R.string.syria_feedback_mic_needed,
            Toast.LENGTH_LONG,
        ).show()
    }

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) usePhoto()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_syria_feedback)
        root = findViewById(R.id.feedback_root)
        panel = findViewById(R.id.feedback_panel)
        list = findViewById(R.id.feedback_list)
        empty = findViewById(R.id.feedback_empty)
        signIn = findViewById(R.id.feedback_signin)
        compose = findViewById(R.id.feedback_compose)
        driving = findViewById(R.id.feedback_driving)
        recordingBar = findViewById(R.id.feedback_recording)
        recordingTime = findViewById(R.id.feedback_rec_time)
        recordingHint = findViewById(R.id.feedback_rec_hint)
        input = findViewById(R.id.feedback_text)
        action = findViewById(R.id.feedback_action)

        // A tap on the map around the panel closes it.
        root.setOnClickListener { finish() }
        findViewById<View>(R.id.feedback_close).setOnClickListener { finish() }
        swipeDownToClose(findViewById(R.id.feedback_header))
        fitPanel()

        list.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        list.adapter = adapter
        VoicePlayer.setListener { id, progress, playing -> adapter.setPlaying(id, progress, playing) }

        input.setText(draft)
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                draft = s?.toString().orEmpty()
                showAction()
            }
        })
        showAction()
        action.setOnClickListener { sendText() }
        holdToRecord(action)
        holdToRecord(findViewById(R.id.feedback_talk))
        findViewById<View>(R.id.feedback_camera).setOnClickListener { takePhoto() }
        findViewById<View>(R.id.feedback_not_driving).setOnClickListener {
            notDriving = true
            // A passenger: typing comes back now, without the wait used when the car stops.
            drivingMode = false
            updateMode()
        }
        findViewById<View>(R.id.feedback_signin_button).setOnClickListener { PhoneAccount.signInWithPhone(this) }

        FeedbackStore.changes().observe(this) { refresh() }
    }

    override fun onResume() {
        super.onResume()
        FeedbackSync.panelOpen = true
        FeedbackSync.cancelNotification(this)
        updateMode()
        refresh()
        handler.post(poll)
        handler.post(watchSpeed)
    }

    override fun onPause() {
        super.onPause()
        FeedbackSync.panelOpen = false
        handler.removeCallbacks(poll)
        handler.removeCallbacks(watchSpeed)
        if (recorder.recording) finishRecording(cancel = true)
        VoicePlayer.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        VoicePlayer.setListener(null)
        tts?.shutdown()
        executor.shutdown()
    }

    // ---- panel

    /** About 60% of the screen high (more in landscape, where it is narrower), above the keyboard when it shows. */
    private fun fitPanel() {
        val bottomGap = resources.getDimensionPixelSize(R.dimen.syria_feedback_panel_bottom)
        val small = resources.getDimensionPixelSize(R.dimen.margin_half)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            root.setPadding(bars.left, bars.top, bars.right, max(bars.bottom, imeBottom))
            val params = panel.layoutParams as FrameLayout.LayoutParams
            params.bottomMargin = if (imeBottom > 0) small else bottomGap
            panel.layoutParams = params
            insets
        }
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val dm = resources.displayMetrics
            val landscape = dm.widthPixels > dm.heightPixels
            val params = panel.layoutParams as FrameLayout.LayoutParams
            val available = root.height - root.paddingTop - root.paddingBottom - params.bottomMargin - small
            val wanted = (dm.heightPixels * if (landscape) LANDSCAPE_HEIGHT else PORTRAIT_HEIGHT).toInt()
            val maxWidth = resources.getDimensionPixelSize(R.dimen.syria_feedback_panel_max_width)
            val width =
                min(if (landscape) (dm.widthPixels * LANDSCAPE_WIDTH).toInt() else dm.widthPixels - 2 * small, maxWidth)
            val height = min(wanted, available)
            if (params.height != height || params.width != width) {
                params.height = height
                params.width = width
                panel.post { panel.layoutParams = params }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility") // The close button does the same for accessibility.
    private fun swipeDownToClose(header: View) {
        var startY = 0f
        header.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> startY = e.rawY

                MotionEvent.ACTION_MOVE -> panel.translationY = max(0f, e.rawY - startY)

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (panel.translationY > panel.height * CLOSE_FRACTION) {
                        finish()
                    } else {
                        panel.animate().translationY(0f).setDuration(SNAP_MS).start()
                    }
                }
            }
            true
        }
    }

    /** Signed in or not, driving or not. */
    private fun updateMode() {
        val signedIn = PhoneAccount.isSignedIn(this)
        signIn.isVisible = !signedIn
        list.isVisible = signedIn
        empty.isVisible = signedIn && shown.isEmpty()
        compose.isVisible = signedIn && !drivingMode
        driving.isVisible = signedIn && drivingMode
        if (drivingMode) {
            input.clearFocus()
            ContextCompat.getSystemService(this, InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(input.windowToken, 0)
        }
    }

    /** The voice button replaces the send button while the box is empty. */
    private fun showAction() {
        val typing = input.text.isNotBlank()
        action.setImageResource(if (typing) R.drawable.ic_syria_send else R.drawable.ic_syria_search_mic)
        action.contentDescription =
            getString(if (typing) R.string.syria_feedback_send else R.string.syria_feedback_record)
    }

    private fun refresh() {
        executor.execute {
            val messages = store.all()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val grew = messages.size > shown.size
                shown = messages
                adapter.submitList(messages) { if (grew) list.scrollToPosition(messages.size - 1) }
                updateMode()
                markRead(messages)
            }
        }
    }

    /** Replies shown in the open panel are read: the badge goes, and the team sees it with the next sync. */
    private fun markRead(messages: List<FeedbackMessage>) {
        if (!FeedbackSync.panelOpen) return
        val upTo = FeedbackRules.readUpTo(messages) ?: return
        executor.execute { store.markRead(upTo) }
        FeedbackSync.enqueue(this)
    }

    private val poll = object : Runnable {
        override fun run() {
            if (PhoneAccount.isSignedIn(this@FeedbackActivity)) {
                val app = applicationContext
                executor.execute { FeedbackSync.syncQuietly(app) }
            }
            handler.postDelayed(this, POLL_MS)
        }
    }

    /** Voice only while the car moves (from the last position), back to typing a few seconds after it stops. */
    private val watchSpeed = object : Runnable {
        override fun run() {
            val location = MwmApplication.from(this@FeedbackActivity).locationHelper.savedLocation
            val age = location?.let { (SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos) / 1_000_000 }
            val speed = location?.takeIf { it.hasSpeed() }?.speed
            val moving = FeedbackRules.drivingMode(speed, age ?: Long.MAX_VALUE, notDriving)
            stillTicks = if (moving) 0 else stillTicks + 1
            val next = moving || (drivingMode && stillTicks < STILL_TICKS)
            if (next != drivingMode) {
                drivingMode = next
                updateMode()
            }
            handler.postDelayed(this, SPEED_MS)
        }
    }

    // ---- sending

    private fun sendText() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        add(UUID.randomUUID().toString(), FeedbackMessage.Kind.TEXT, text = text)
        input.setText("")
    }

    /** A voice note or a photo file of a message. */
    private class Attachment(val path: String, val type: String, val durationMs: Long? = null)

    /** A new message with the current position, into the outbox. */
    private fun add(id: String, kind: FeedbackMessage.Kind, text: String? = null, media: Attachment? = null) {
        val location = MwmApplication.from(this).locationHelper.savedLocation
        val message = FeedbackMessage(
            id = id,
            seq = null,
            fromTeam = false,
            kind = kind,
            text = text,
            mediaPath = media?.path,
            mediaType = media?.type,
            durationMs = media?.durationMs,
            lat = location?.latitude,
            lon = location?.longitude,
            accuracy = location?.takeIf { it.hasAccuracy() }?.accuracy,
            createdAtMs = System.currentTimeMillis(),
            seenAtMs = null,
            state = FeedbackMessage.State.QUEUED,
            adminName = null,
        )
        val app = applicationContext
        executor.execute {
            store.add(message, location?.time)
            FeedbackSync.enqueue(app)
        }
    }

    // ---- voice notes

    @SuppressLint("ClickableViewAccessibility") // performClick() is called on release.
    private fun holdToRecord(button: View) {
        button.setOnTouchListener { v, e ->
            // With text in the box, the button sends it.
            if (v === action && input.text.isNotBlank()) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!hasMic()) {
                        askMic.launch(Manifest.permission.RECORD_AUDIO)
                        return@setOnTouchListener true
                    }
                    v.isPressed = true
                    downX = e.rawX
                    downY = e.rawY
                    startRecording()
                }

                MotionEvent.ACTION_MOVE -> if (recorder.recording) {
                    val far = hypot(e.rawX - downX, e.rawY - downY) > CANCEL_DP * resources.displayMetrics.density
                    if (far != cancelArmed) {
                        cancelArmed = far
                        recordingHint.setText(
                            if (far) {
                                R.string.syria_feedback_release_to_cancel
                            } else {
                                R.string.syria_feedback_slide_to_cancel
                            },
                        )
                    }
                }

                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    finishRecording(cancelArmed)
                    v.performClick()
                }

                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    finishRecording(cancel = true)
                }
            }
            true
        }
    }

    private fun hasMic() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun startRecording() {
        val id = UUID.randomUUID().toString()
        VoicePlayer.stop()
        try {
            recorder.start(File(store.mediaDir, "$id.m4a")) { runOnUiThread { finishRecording(cancel = false) } }
        } catch (e: java.io.IOException) {
            Logger.w(TAG, "Voice recording not started", e)
            Toast.makeText(this, R.string.syria_feedback_mic_needed, Toast.LENGTH_LONG).show()
            return
        }
        recordingId = id
        cancelArmed = false
        recordingHint.setText(R.string.syria_feedback_slide_to_cancel)
        recordingBar.isVisible = true
        handler.post(recordingClock)
    }

    private val recordingClock = object : Runnable {
        override fun run() {
            if (!recorder.recording) return
            recordingTime.text = DateUtils.formatElapsedTime(recorder.elapsedMs / 1000)
            handler.postDelayed(this, CLOCK_MS)
        }
    }

    private fun finishRecording(cancel: Boolean) {
        val id = recordingId ?: return
        recordingId = null
        handler.removeCallbacks(recordingClock)
        recordingBar.isVisible = false
        if (cancel) {
            recorder.cancel()
            Toast.makeText(this, R.string.syria_feedback_recording_cancelled, Toast.LENGTH_SHORT).show()
            return
        }
        val duration = recorder.stop()
        if (duration == null) {
            Toast.makeText(this, R.string.syria_feedback_too_short, Toast.LENGTH_SHORT).show()
            return
        }
        val file = File(store.mediaDir, "$id.m4a")
        add(id, FeedbackMessage.Kind.VOICE, media = Attachment(file.path, "audio/mp4", duration))
    }

    // ---- photos

    private val cameraFile: File
        get() = File(cacheDir, "feedback-camera.jpg")

    private fun takePhoto() {
        val uri = FileProvider.getUriForFile(this, "$packageName.provider", cameraFile)
        try {
            takePicture.launch(uri)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.syria_feedback_photo_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun usePhoto() {
        val source = cameraFile
        executor.execute {
            val id = UUID.randomUUID().toString()
            val target = File(store.mediaDir, "$id.jpg")
            val ok = FeedbackPhoto.shrink(source, target)
            source.delete()
            runOnUiThread {
                if (ok) {
                    add(id, FeedbackMessage.Kind.IMAGE, media = Attachment(target.path, "image/jpeg"))
                } else {
                    Toast.makeText(this, R.string.syria_feedback_photo_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // ---- bubble actions

    override fun onRetry(m: FeedbackMessage) {
        val app = applicationContext
        executor.execute {
            store.setState(m.id, FeedbackMessage.State.QUEUED)
            FeedbackSync.enqueue(app)
        }
    }

    /** Shows the place of the message on the map. */
    override fun onPlace(m: FeedbackMessage) {
        val uri = Uri.parse("geo:${m.lat},${m.lon}?z=17")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(packageName))
            finish()
        } catch (_: ActivityNotFoundException) {
            // No map screen to open: nothing to do.
        }
    }

    /** Reads a reply aloud, in the app's language. */
    override fun onSpeak(m: FeedbackMessage) {
        val text = m.text ?: return
        val speak = { engine: TextToSpeech ->
            engine.language = Locale.forLanguageTag(SyriaLocale.currentLanguage(this))
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, m.id)
        }
        val engine = tts
        if (engine != null) {
            speak(engine)
            return
        }
        var created: TextToSpeech? = null
        created = TextToSpeech(this) { status -> if (status == TextToSpeech.SUCCESS) created?.let(speak) }
        tts = created
    }

    override fun onPhoto(m: FeedbackMessage) {
        val path = m.mediaPath ?: return
        val image = ImageView(this).apply {
            adjustViewBounds = true
            setImageBitmap(FeedbackPhoto.thumbnail(path, FULL_PX))
        }
        MaterialAlertDialogBuilder(this).setView(image).setPositiveButton(R.string.syria_feedback_close, null).show()
    }

    companion object {
        private const val TAG = "SyriaFeedback"
        private const val POLL_MS = 15_000L
        private const val SPEED_MS = 1_000L
        private const val CLOCK_MS = 250L
        private const val STILL_TICKS = 5
        private const val CANCEL_DP = 90
        private const val PORTRAIT_HEIGHT = 0.6
        private const val LANDSCAPE_HEIGHT = 0.85
        private const val LANDSCAPE_WIDTH = 0.5
        private const val CLOSE_FRACTION = 0.25f
        private const val SNAP_MS = 150L
        private const val FULL_PX = 1600

        /** The text not sent yet, kept when the panel closes. */
        private var draft = ""

        /** A passenger said they are not driving: typing stays while the app runs. */
        private var notDriving = false

        @JvmStatic
        fun open(context: Context) {
            context.startActivity(Intent(context, FeedbackActivity::class.java))
        }
    }
}
