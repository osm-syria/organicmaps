package app.organicmaps.syria.feedback

import android.graphics.Bitmap
import android.text.SpannableString
import android.text.Spanned
import android.text.format.DateUtils
import android.text.method.LinkMovementMethod
import android.text.style.URLSpan
import android.util.LruCache
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import app.organicmaps.R
import app.organicmaps.syria.feedback.FeedbackMessage.Kind

/** The bubbles of the feedback chat. */
class FeedbackAdapter(private val actions: Actions) : ListAdapter<FeedbackMessage, FeedbackAdapter.Holder>(Diff) {
    interface Actions {
        fun onRetry(m: FeedbackMessage)

        fun onPlace(m: FeedbackMessage)

        fun onSpeak(m: FeedbackMessage)

        fun onPhoto(m: FeedbackMessage)
    }

    private val thumbnails = LruCache<String, Bitmap>(THUMBNAILS)
    private var playing: Pair<String, Float>? = null

    /** The voice note playing and how far, to move its bar. */
    fun setPlaying(id: String, progress: Float, isPlaying: Boolean) {
        val before = playing?.first
        playing = if (isPlaying) id to progress else null
        currentList.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { notifyItemChanged(it, PAYLOAD_PROGRESS) }
        if (before != null && before != id) {
            currentList.indexOfFirst { it.id == before }.takeIf { it >= 0 }?.let { notifyItemChanged(it) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_syria_feedback_message, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(
                PAYLOAD_PROGRESS,
            )
        ) {
            holder.bindProgress(getItem(position))
        } else {
            onBindViewHolder(holder, position)
        }
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
        private val row = view as LinearLayout
        private val bubble: View = view.findViewById(R.id.bubble)
        private val who: TextView = view.findViewById(R.id.bubble_who)
        private val photo: ImageView = view.findViewById(R.id.bubble_photo)
        private val voice: View = view.findViewById(R.id.bubble_voice)
        private val play: ImageButton = view.findViewById(R.id.bubble_play)
        private val progress: ProgressBar = view.findViewById(R.id.bubble_progress)
        private val duration: TextView = view.findViewById(R.id.bubble_duration)
        private val text: TextView = view.findViewById(R.id.bubble_text)
        private val place: TextView = view.findViewById(R.id.bubble_place)
        private val speak: ImageButton = view.findViewById(R.id.bubble_speak)
        private val retry: TextView = view.findViewById(R.id.bubble_retry)
        private val time: TextView = view.findViewById(R.id.bubble_time)
        private val ticks: TextView = view.findViewById(R.id.bubble_ticks)

        fun bind(m: FeedbackMessage) {
            val context = itemView.context
            row.gravity = if (m.fromTeam) Gravity.START else Gravity.END
            bubble.setBackgroundResource(
                if (m.fromTeam) R.drawable.syria_feedback_bubble_in else R.drawable.syria_feedback_bubble_out,
            )
            who.isVisible = m.fromTeam
            who.text = m.adminName ?: context.getString(R.string.syria_feedback_title)

            photo.isVisible = m.kind == Kind.IMAGE
            if (m.kind == Kind.IMAGE) bindPhoto(m)
            voice.isVisible = m.kind == Kind.VOICE
            if (m.kind == Kind.VOICE) bindVoice(m)

            text.isVisible = !m.text.isNullOrBlank()
            text.text = m.text?.let(::linked)
            text.movementMethod = LinkMovementMethod.getInstance()

            place.isVisible = !m.fromTeam && m.located
            place.setOnClickListener { actions.onPlace(m) }
            speak.isVisible = m.fromTeam && m.kind == Kind.TEXT
            speak.setOnClickListener { actions.onSpeak(m) }
            retry.isVisible = m.state == FeedbackMessage.State.FAILED
            retry.setOnClickListener { actions.onRetry(m) }

            time.text = DateUtils.formatSameDayTime(
                m.createdAtMs,
                System.currentTimeMillis(),
                java.text.DateFormat.SHORT,
                java.text.DateFormat.SHORT,
            )
            bindTicks(m)
        }

        private fun bindPhoto(m: FeedbackMessage) {
            val bitmap = m.mediaPath?.let { path ->
                thumbnails.get(path)
                    ?: FeedbackPhoto.thumbnail(path, THUMBNAIL_PX)?.also { thumbnails.put(path, it) }
            }
            photo.setImageBitmap(bitmap)
            photo.minimumHeight = if (bitmap == null) PLACEHOLDER_PX else 0
            photo.setOnClickListener { if (m.mediaPath != null) actions.onPhoto(m) }
        }

        private fun bindVoice(m: FeedbackMessage) {
            // Rounded: a note under a second does not read 00:00.
            duration.text = DateUtils.formatElapsedTime(((m.durationMs ?: 0) + MS_HALF) / 1000)
            play.isEnabled = m.mediaPath != null
            play.setOnClickListener { m.mediaPath?.let { VoicePlayer.toggle(m.id, it) } }
            bindProgress(m)
        }

        fun bindProgress(m: FeedbackMessage) {
            val now = playing?.takeIf { it.first == m.id }
            progress.progress = ((now?.second ?: 0f) * progress.max).toInt()
            val playingNow = now != null
            play.setImageResource(if (playingNow) R.drawable.ic_syria_pause else R.drawable.ic_syria_play)
            play.contentDescription = itemView.context.getString(
                if (playingNow) R.string.syria_feedback_pause else R.string.syria_feedback_play,
            )
        }

        private fun bindTicks(m: FeedbackMessage) {
            val context = itemView.context
            val state = FeedbackRules.ticks(m)
            ticks.isVisible = state != null
            val (mark, color, description) = when (state) {
                Ticks.CLOCK -> Triple("🕓", android.R.color.darker_gray, R.string.syria_feedback_waiting)
                Ticks.FAILED -> Triple("!", R.color.syria_sync_red, R.string.syria_feedback_failed)
                Ticks.SENT -> Triple("✓", android.R.color.darker_gray, R.string.syria_feedback_sent)
                Ticks.SEEN -> Triple("✓✓", R.color.syria_feedback_seen, R.string.syria_feedback_seen)
                null -> return
            }
            ticks.text = mark
            ticks.setTextColor(ContextCompat.getColor(context, color))
            ticks.contentDescription = context.getString(description)
        }
    }

    /** Web addresses and phone numbers open outside the app. */
    private fun linked(text: String): CharSequence {
        val links = FeedbackLinks.find(text)
        if (links.isEmpty()) return text
        val spannable = SpannableString(text)
        for (link in links) spannable.setSpan(URLSpan(link.url), link.start, link.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return spannable
    }

    private object Diff : DiffUtil.ItemCallback<FeedbackMessage>() {
        override fun areItemsTheSame(a: FeedbackMessage, b: FeedbackMessage) = a.id == b.id

        override fun areContentsTheSame(a: FeedbackMessage, b: FeedbackMessage) = a == b
    }

    private companion object {
        const val PAYLOAD_PROGRESS = "progress"
        const val THUMBNAILS = 24
        const val THUMBNAIL_PX = 480
        const val PLACEHOLDER_PX = 160
        const val MS_HALF = 500
    }
}
