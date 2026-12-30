@file:Suppress("unused", "NOTHING_TO_INLINE")
package dev.oneuiproject.oneui.ktx

import android.graphics.LinearGradient
import android.graphics.Shader
import android.text.Layout
import android.text.TextWatcher
import android.util.Log
import android.view.View
import android.widget.SemTextView
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.reflect.DeviceInfo
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.graphics.AI_HINT_GRADIENT_STOPS
import dev.oneuiproject.oneui.graphics.AiHintGradient
import dev.oneuiproject.oneui.graphics.aiHintGradientColors
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.rikka.tools.refine.Refine

/**
 * Enables or disables button background on this [TextView] on OneUI systems
 * and optionally sets the text color to [textColor] if provided.
 *
 * @param enabled
 * @param textColor Optional text color to set.
 */
@JvmOverloads
inline fun TextView.semSetButtonShapeEnabled(enabled: Boolean, textColor: Int = -1) {
    if (DeviceInfo.isOneUI()) {
        try {
            if (textColor != -1) {
                Refine.unsafeCast<SemTextView>(this).semSetButtonShapeEnabled(enabled, textColor)
            }else{
                Refine.unsafeCast<SemTextView>(this).semSetButtonShapeEnabled(enabled)
            }
        } catch (e: Throwable){
            Log.e(this::class.simpleName, "semAddExtensionFlags, error: ${e.message}")
        }
    }

}

/**
 * Colors this [TextView]'s text with the gradient of One UI's AI search ([ToolbarLayout.SearchViewStyle.AI]),
 * the one [AiHintGradient] gives a hint.
 *
 * The gradient runs from where the text starts, also in right-to-left text, across its widest line, wherever the
 * view's gravity places it. It keeps up with the text and the view's size until [clearAiTextGradient]; calling this
 * again while it's applied does nothing. It colors through the view's paint, so don't combine it with
 * [AiHintGradient] on the same view.
 */
fun TextView.applyAiTextGradient() {
    if (getTag(R.id.tag_ai_text_gradient) != null) return
    val watcher = doAfterTextChanged { updateAiTextGradient() }
    val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateAiTextGradient() }
    addOnLayoutChangeListener(layoutListener)
    setTag(R.id.tag_ai_text_gradient, AiTextGradientListeners(watcher, layoutListener))
    updateAiTextGradient()
}

/** Stops coloring the text with [applyAiTextGradient] and leaves it in its normal color. */
fun TextView.clearAiTextGradient() {
    val listeners = getTag(R.id.tag_ai_text_gradient) as? AiTextGradientListeners ?: return
    removeTextChangedListener(listeners.watcher)
    removeOnLayoutChangeListener(listeners.layoutListener)
    setTag(R.id.tag_ai_text_gradient, null)
    clearTextShader()
}

private class AiTextGradientListeners(
    val watcher: TextWatcher,
    val layoutListener: View.OnLayoutChangeListener
)

private fun TextView.updateAiTextGradient() {
    if (text.isNullOrEmpty()) {
        // The hint draws with the same paint.
        clearTextShader()
        return
    }
    // Null while a layout pass is pending, which calls back here.
    val layout: Layout = layout ?: return
    var left = Float.MAX_VALUE
    var right = -Float.MAX_VALUE
    for (line in 0 until layout.lineCount) {
        left = minOf(left, layout.getLineLeft(line))
        right = maxOf(right, layout.getLineRight(line))
    }
    if (right <= left) {
        clearTextShader()
        return
    }
    val rtl = layout.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
    paint.shader = LinearGradient(
        if (rtl) right else left, 0f, if (rtl) left else right, 0f,
        aiHintGradientColors(context), AI_HINT_GRADIENT_STOPS, Shader.TileMode.CLAMP
    )
    invalidate()
}

private fun TextView.clearTextShader() {
    if (paint.shader == null) return
    paint.shader = null
    invalidate()
}
