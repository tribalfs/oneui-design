package dev.oneuiproject.oneui.graphics

import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Shader
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristic
import android.text.TextDirectionHeuristics
import android.text.TextWatcher
import android.view.View
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.layout.ToolbarLayout

/**
 * Colors a [TextView]'s hint with the gradient of One UI's AI search ([ToolbarLayout.SearchViewStyle.AI]) while
 * its text is empty, for inputs on an [AiGlowDrawable].
 *
 * The gradient runs from where the hint starts, also in right-to-left text, across its longest line, and is meant
 * for start-aligned text. It keeps up with the text and the view's size until [detach]; call [update] after
 * changing the hint. What the user types keeps the normal text color.
 *
 * @param textView The view whose hint to color, such as an `EditText`.
 */
class AiHintGradient(private val textView: TextView) {

    private val watcher: TextWatcher = textView.doAfterTextChanged { update() }
    private val layoutListener = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
        if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) update()
    }

    init {
        textView.addOnLayoutChangeListener(layoutListener)
        update()
    }

    /** Colors the hint for the current text, hint and size, or clears the color while there's text. */
    fun update() {
        val paint = textView.paint
        val hint = textView.hint
        val width = textView.width - textView.totalPaddingLeft - textView.totalPaddingRight
        if (!textView.text.isNullOrEmpty() || hint.isNullOrEmpty() || width <= 0) {
            clear()
            return
        }
        // The hint as the view lays it out, for its longest line and the direction it runs in.
        val layout = StaticLayout.Builder.obtain(hint, 0, hint.length, paint, width)
            .setTextDirection(textDirection())
            .setIncludePad(textView.includeFontPadding)
            .setLineSpacing(textView.lineSpacingExtra, textView.lineSpacingMultiplier)
            .setBreakStrategy(textView.breakStrategy)
            .setHyphenationFrequency(textView.hyphenationFrequency)
            .build()
        val lineWidth = (0 until layout.lineCount).maxOf { layout.getLineWidth(it) }
        val rtl = layout.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
        paint.shader = LinearGradient(
            if (rtl) width.toFloat() else 0f, 0f, if (rtl) width - lineWidth else lineWidth, 0f,
            aiHintGradientColors(textView.context), AI_HINT_GRADIENT_STOPS, Shader.TileMode.CLAMP
        )
        textView.invalidate()
    }

    /** Stops coloring the hint and leaves it in its normal color. */
    fun detach() {
        textView.removeTextChangedListener(watcher)
        textView.removeOnLayoutChangeListener(layoutListener)
        clear()
    }

    private fun clear() {
        if (textView.paint.shader == null) return
        textView.paint.shader = null
        textView.invalidate()
    }

    private fun textDirection(): TextDirectionHeuristic = when {
        Build.VERSION.SDK_INT >= 29 -> textView.textDirectionHeuristic
        textView.layoutDirection == View.LAYOUT_DIRECTION_RTL -> TextDirectionHeuristics.FIRSTSTRONG_RTL
        else -> TextDirectionHeuristics.FIRSTSTRONG_LTR
    }
}

/** Where the AI hint gradient's colors sit along the hint. */
internal val AI_HINT_GRADIENT_STOPS = floatArrayOf(0f, 0.4f, 0.8f, 1f)

/** The AI hint gradient's colors, light or dark with [context]. */
internal fun aiHintGradientColors(context: Context) = intArrayOf(
    context.getColor(R.color.oui_des_search_ai_hint_gradient_color_1),
    context.getColor(R.color.oui_des_search_ai_hint_gradient_color_2),
    context.getColor(R.color.oui_des_search_ai_hint_gradient_color_3),
    context.getColor(R.color.oui_des_search_ai_hint_gradient_color_4)
)
