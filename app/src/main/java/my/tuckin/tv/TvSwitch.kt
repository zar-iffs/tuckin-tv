package my.tuckin.tv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * A settings row like the ones in Android TV's own Settings: a title and a smaller description on
 * the left, an on/off switch on the right, and the whole row lights up when the remote is on it.
 * Press OK (D-pad centre) to toggle.
 */
class TvSwitchRow(
    context: Context,
    title: String,
    description: String,
    widthDp: Int,
    private val onToggle: () -> Unit,
) : LinearLayout(context) {

    private val switchView = SwitchView(context)
    private val titleView = Ui.text(context, title, 18f)
    private val descView = Ui.text(context, description, 13f, DESC_NORMAL)

    var checked: Boolean
        get() = switchView.on
        set(value) {
            switchView.on = value
        }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isClickable = true
        setPadding(Ui.dp(context, 16), 0, Ui.dp(context, 16), 0)

        val radius = Ui.dp(context, 12).toFloat()
        background = StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_focused),
                GradientDrawable().apply {
                    setColor(Color.WHITE)
                    cornerRadius = radius
                },
            )
            addState(
                intArrayOf(),
                GradientDrawable().apply {
                    setColor(ROW)
                    cornerRadius = radius
                },
            )
        }

        val texts = LinearLayout(context).apply {
            orientation = VERTICAL
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(titleView)
        texts.addView(descView)
        addView(texts)
        addView(
            switchView,
            LayoutParams(Ui.dp(context, 52), Ui.dp(context, 32)).apply {
                leftMargin = Ui.dp(context, 12)
            },
        )

        layoutParams = LayoutParams(Ui.dp(context, widthDp), Ui.dp(context, 56)).apply {
            setMargins(Ui.dp(context, 6), Ui.dp(context, 4), Ui.dp(context, 6), Ui.dp(context, 4))
        }
        setOnClickListener { onToggle() }
        onFocusChangeListener = OnFocusChangeListener { _, focused ->
            titleView.setTextColor(if (focused) Color.BLACK else Color.WHITE)
            descView.setTextColor(if (focused) DESC_FOCUSED else DESC_NORMAL)
        }
    }

    /** The pill-shaped switch: a track with a round thumb that sits left (off) or right (on). */
    private class SwitchView(context: Context) : View(context) {
        var on = false
            set(value) {
                field = value
                invalidate()
            }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val trackH = h * 0.55f
            val top = (h - trackH) / 2f
            paint.color = if (on) TRACK_ON else TRACK_OFF
            canvas.drawRoundRect(0f, top, w, top + trackH, trackH / 2f, trackH / 2f, paint)
            val r = h * 0.42f
            paint.color = if (on) THUMB_ON else THUMB_OFF
            canvas.drawCircle(if (on) w - r else r, h / 2f, r, paint)
        }
    }

    companion object {
        private val ROW = 0xFF1B2128.toInt()
        private val DESC_NORMAL = 0xFFB0B8C0.toInt()
        private val DESC_FOCUSED = 0xFF5F6368.toInt()
        private val TRACK_ON = 0xFF5B84C4.toInt()
        private val THUMB_ON = 0xFF8AB4F8.toInt()
        private val TRACK_OFF = 0xFF6B7178.toInt()
        private val THUMB_OFF = 0xFFBDC1C6.toInt()
    }
}
