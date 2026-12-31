package app.organicmaps.syria.feedback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.organicmaps.sdk.util.log.Logger
import java.io.File
import java.io.IOException

/** Records a voice note: AAC in MP4, mono, about 24 kbps, at most 2 minutes. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val recording: Boolean
        get() = recorder != null

    val elapsedMs: Long
        get() = if (recorder == null) 0 else SystemClock.elapsedRealtime() - startedAt

    /** Starts recording to [target]; [onLimit] is called when the 2 minutes are reached. */
    @Throws(IOException::class)
    fun start(target: File, onLimit: () -> Unit) {
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else newRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(SAMPLE_RATE)
            r.setAudioEncodingBitRate(BIT_RATE)
            r.setMaxDuration(FeedbackRules.MAX_VOICE_MS.toInt())
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onLimit()
            }
            r.setOutputFile(target.path)
            r.prepare()
            r.start()
        } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
            // MediaRecorder reports a busy or missing microphone with a plain RuntimeException.
            r.release()
            throw IOException("Microphone not available", e)
        }
        recorder = r
        file = target
        startedAt = SystemClock.elapsedRealtime()
    }

    @Suppress("DEPRECATION")
    private fun newRecorder() = MediaRecorder()

    /** Stops; the length of the note, or null when it was too short or failed (the file is deleted then). */
    fun stop(): Long? {
        val r = recorder ?: return null
        val duration = elapsedMs
        recorder = null
        val ok = try {
            r.stop()
            true
        } catch (_: RuntimeException) {
            // Stopped right after starting: no audio.
            false
        } finally {
            r.release()
        }
        // The recorder can start late on slow devices: the file knows how long the note really is.
        val length = if (ok) fileDuration() ?: duration else 0
        if (length >= FeedbackRules.MIN_VOICE_MS) return minOf(length, FeedbackRules.MAX_VOICE_MS)
        file?.delete()
        return null
    }

    private fun fileDuration(): Long? {
        val path = file?.path ?: return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: RuntimeException) {
            null
        } finally {
            retriever.release()
        }
    }

    fun cancel() {
        stop()
        file?.delete()
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val BIT_RATE = 24_000
    }
}

/** Plays one voice note at a time, with its progress. */
object VoicePlayer {
    private const val TAG = "SyriaFeedback"
    private var player: MediaPlayer? = null
    private var playingId: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private var listener: ((id: String, progress: Float, playing: Boolean) -> Unit)? = null

    fun isPlaying(id: String): Boolean = playingId == id

    fun setListener(l: ((id: String, progress: Float, playing: Boolean) -> Unit)?) {
        listener = l
    }

    fun toggle(id: String, path: String) {
        if (playingId == id) {
            stop()
            return
        }
        stop()
        val p = MediaPlayer()
        try {
            p.setDataSource(path)
            p.prepare()
        } catch (e: IOException) {
            Logger.w(TAG, "Voice note not played", e)
            p.release()
            return
        }
        p.setOnCompletionListener { stop() }
        p.start()
        player = p
        playingId = id
        tick()
    }

    private fun tick() {
        val p = player ?: return
        val id = playingId ?: return
        val progress = if (p.duration > 0) p.currentPosition.toFloat() / p.duration else 0f
        listener?.invoke(id, progress, true)
        handler.postDelayed(::tick, TICK_MS)
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        val id = playingId
        player?.release()
        player = null
        playingId = null
        if (id != null) listener?.invoke(id, 0f, false)
    }

    private const val TICK_MS = 100L
}

/** A camera photo made small for sending: at most 1600 px, JPEG 80%, turned upright, without its EXIF data. */
object FeedbackPhoto {
    private const val MAX_SIDE = 1600
    private const val QUALITY = 80

    fun shrink(source: File, target: File): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeFile(source.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return false
        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation(source).toFloat())
        }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        // A new JPEG carries no EXIF data (no camera, time or position).
        target.outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
        if (upright !== decoded) upright.recycle()
        decoded.recycle()
        return true
    }

    private fun rotation(file: File): Int = try {
        when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } catch (_: IOException) {
        0
    }

    /** A small copy for the chat bubble. */
    fun thumbnail(path: String, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
