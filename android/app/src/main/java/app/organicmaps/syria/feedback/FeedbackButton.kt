package app.organicmaps.syria.feedback

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.lifecycle.LifecycleOwner
import app.organicmaps.R
import java.text.NumberFormat

/** The chat button on the map: opens the panel, with a red badge counting the team's replies not read. */
object FeedbackButton {
    @JvmStatic
    fun bind(owner: LifecycleOwner, button: View) {
        val context = button.context
        button.setOnClickListener { FeedbackActivity.open(it.context) }
        val badge = CountBadge(
            ContextCompat.getColor(context, R.color.syria_traffic_red),
            context.resources.displayMetrics.density,
        )
        val inset = context.resources.getDimensionPixelSize(R.dimen.margin_quarter)
        val place = {
            val size = badge.intrinsicWidth
            val left = if (button.layoutDirection == View.LAYOUT_DIRECTION_RTL) inset else button.width - inset - size
            badge.setBounds(left, inset, left + size, inset + badge.intrinsicHeight)
        }
        button.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> place() }
        FeedbackStore.unread(context).observe(owner) { unread ->
            val count = unread ?: 0
            button.overlay.remove(badge)
            badge.count = count
            if (count > 0) {
                place()
                button.overlay.add(badge)
            }
            button.contentDescription = if (count > 0) {
                context.getString(R.string.syria_feedback_button_unread, count)
            } else {
                context.getString(R.string.syria_feedback_button)
            }
            ViewCompat.setTooltipText(button, button.contentDescription)
        }
        // Replies are fetched when the map opens.
        FeedbackSync.enqueue(context)
    }

    /** A pill with a number, drawn over a map button. */
    internal class CountBadge(color: Int, private val density: Float) : Drawable() {
        var count = 0
            set(value) {
                field = value
                text = if (value > MAX) "$MAX+" else NumberFormat.getInstance().format(value)
                invalidateSelf()
            }
        private var text = ""
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = android.graphics.Color.WHITE
            textSize = TEXT_SP * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        override fun getIntrinsicHeight(): Int = (SIZE_DP * density).toInt()

        override fun getIntrinsicWidth(): Int =
            maxOf(intrinsicHeight, (label.measureText(text) + PADDING_DP * 2 * density).toInt())

        override fun draw(canvas: Canvas) {
            val b = bounds
            val radius = b.height() / 2f
            canvas.drawRoundRect(
                b.left.toFloat(),
                b.top.toFloat(),
                b.right.toFloat(),
                b.bottom.toFloat(),
                radius,
                radius,
                fill,
            )
            val y = b.exactCenterY() - (label.descent() + label.ascent()) / 2
            canvas.drawText(text, b.exactCenterX(), y, label)
        }

        override fun setAlpha(alpha: Int) {
            fill.alpha = alpha
            label.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fill.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

        private companion object {
            const val MAX = 99
            const val SIZE_DP = 18f
            const val TEXT_SP = 11f
            const val PADDING_DP = 4f
        }
    }
}
