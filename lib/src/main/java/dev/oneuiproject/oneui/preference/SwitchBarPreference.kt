package dev.oneuiproject.oneui.preference

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.SeslSwitchBar
import androidx.appcompat.widget.SeslSwitchBar.OnSwitchChangeListener
import androidx.appcompat.widget.SwitchCompat
import androidx.preference.PreferenceViewHolder
import androidx.preference.TwoStatePreference
import dev.oneuiproject.oneui.design.R

/**
 * A Preference that provides a two-state toggleable option using a [SeslSwitchBar].
 *
 * This preference will store a boolean into the SharedPreferences.
 *
 * @attr ref androidx.preference.R.styleable#SwitchPreference_summaryOff
 * @attr ref androidx.preference.R.styleable#SwitchPreference_summaryOn
 * @attr ref androidx.preference.R.styleable#SwitchPreference_switchTextOff
 * @attr ref androidx.preference.R.styleable#SwitchPreference_switchTextOn
 * @attr ref androidx.preference.R.styleable#TwoStatePreference_disableDependentsState
 */
class SwitchBarPreference @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
    defStyleRes: Int = 0
) : TwoStatePreference(context, attrs, defStyleAttr, defStyleRes) {
    init {
        setLayoutResource(R.layout.oui_des_preference_switch_bar_layout)
    }

    private var boundSwitchBar: SeslSwitchBar? = null

    private val switchChangeListener = OnSwitchChangeListener { _: SwitchCompat?, isChecked: Boolean ->
        if (isChecked == mChecked) return@OnSwitchChangeListener
        if (!callChangeListener(isChecked)) {
            boundSwitchBar?.setChecked(!isChecked)
            return@OnSwitchChangeListener
        }
        setChecked(isChecked)
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val switchBar = holder.itemView as SeslSwitchBar
        // The view may be recycled from another SwitchBarPreference; drop its listener first.
        (switchBar.getTag(R.id.tag_switch_bar_change_listener) as? OnSwitchChangeListener)
            ?.let { switchBar.removeOnSwitchChangeListener(it) }
        switchBar.setChecked(mChecked)
        switchBar.addOnSwitchChangeListener(switchChangeListener)
        switchBar.setTag(R.id.tag_switch_bar_change_listener, switchChangeListener)
        boundSwitchBar = switchBar
        holder.setDividerAllowedAbove(false)
        holder.setDividerAllowedBelow(false)
    }
}
