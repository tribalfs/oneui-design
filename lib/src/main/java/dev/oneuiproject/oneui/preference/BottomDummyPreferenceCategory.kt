package dev.oneuiproject.oneui.preference

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.annotation.Px
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceViewHolder
import dev.oneuiproject.oneui.design.R

/**
 * A non-selectable [PreferenceCategory] used as the last item of a preference screen
 * to reserve space for the bottom window insets. Update the reserved space via
 * [setHeight] when insets change.
 *
 * Example usage in XML:
 * ```xml
 * <dev.oneuiproject.oneui.preference.BottomDummyPreferenceCategory
 *     android:key="bottom_dummy_preference_category" />
 * ```
 */
class BottomDummyPreferenceCategory @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : PreferenceCategory(context, attrs) {
    private var dummyHeight = 0

    init {
        layoutResource = R.layout.oui_des_preference_bottom_dummy_layout
        isEnabled = false
        isSelectable = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.itemView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val dummyView = holder.itemView.findViewById<View>(R.id.bottom_dummy_view) ?: holder.itemView
        dummyView.layoutParams = dummyView.layoutParams.apply { height = dummyHeight }
    }

    /** Sets the height of the bottom spacer, in pixels, and rebinds the preference if it changed. */
    fun setHeight(@Px height: Int) {
        if (dummyHeight != height) {
            dummyHeight = height
            notifyChanged()
        }
    }
}
