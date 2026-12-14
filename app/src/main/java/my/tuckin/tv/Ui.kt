package my.tuckin.tv

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Tiny helpers so the screens can be built in code and work with a TV remote (D-pad focus). */
object Ui {
    const val BACKGROUND = 0xFF101418.toInt()
    private const val BUTTON = 0xFF2A323B.toInt()

    fun dp(context: Context, v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    fun text(context: Context, value: String, sizeSp: Float, color: Int = Color.WHITE): TextView =
        TextView(context).apply {
            text = value
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        }

    /** A button that turns white when focused, so the remote's position is always obvious. */
    fun button(
        context: Context,
        label: String,
        widthDp: Int,
        heightDp: Int,
        sizeSp: Float = 24f,
        onClick: () -> Unit,
    ): Button {
        val radius = dp(context, 12).toFloat()
        val normal = GradientDrawable().apply {
            setColor(BUTTON)
            cornerRadius = radius
        }
        val focused = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = radius
        }
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focused)
            addState(intArrayOf(), normal)
        }
        val textColors = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
            intArrayOf(Color.BLACK, Color.WHITE),
        )
        return Button(context).apply {
            text = label
            isAllCaps = false
            background = states
            setTextColor(textColors)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            isFocusable = true
            stateListAnimator = null
            if (heightDp < 56) {
                // Short buttons: drop the theme's padding and minimum height so the text is not clipped.
                setPadding(0, 0, 0, 0)
                minHeight = 0
                minimumHeight = 0
                gravity = android.view.Gravity.CENTER
            }
            layoutParams = LinearLayout.LayoutParams(dp(context, widthDp), dp(context, heightDp)).apply {
                setMargins(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6))
            }
            setOnClickListener { onClick() }
        }
    }
}
