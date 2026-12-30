package dev.oneuiproject.oneui.preference

import android.view.LayoutInflater
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.SeslSwitchBar
import androidx.preference.PreferenceViewHolder
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.design.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SwitchBarPreferenceTest {

    @Test
    fun recycledSwitchBar_onlyTogglesTheLastBoundPreference() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = ContextThemeWrapper(instrumentation.targetContext, R.style.OneUITheme)
            val switchBar = LayoutInflater.from(context)
                .inflate(R.layout.oui_des_preference_switch_bar_layout, null) as SeslSwitchBar
            val holder = PreferenceViewHolder.createInstanceForTests(switchBar)

            val first = SwitchBarPreference(context).apply { isChecked = false }
            val second = SwitchBarPreference(context).apply { isChecked = false }
            var firstChanges = 0
            var secondChanges = 0
            first.setOnPreferenceChangeListener { _, _ -> firstChanges++; true }
            second.setOnPreferenceChangeListener { _, _ -> secondChanges++; true }

            // Bind the same view repeatedly, as RecyclerView does when recycling.
            first.onBindViewHolder(holder)
            first.onBindViewHolder(holder)
            second.onBindViewHolder(holder)

            switchBar.setChecked(true)

            assertEquals(0, firstChanges)
            assertEquals(1, secondChanges)
            assertFalse(first.isChecked)
            assertTrue(second.isChecked)
        }
    }

    @Test
    fun rejectedChange_revertsSwitchBar() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = ContextThemeWrapper(instrumentation.targetContext, R.style.OneUITheme)
            val switchBar = LayoutInflater.from(context)
                .inflate(R.layout.oui_des_preference_switch_bar_layout, null) as SeslSwitchBar
            val holder = PreferenceViewHolder.createInstanceForTests(switchBar)

            val preference = SwitchBarPreference(context).apply { isChecked = false }
            preference.setOnPreferenceChangeListener { _, _ -> false }
            preference.onBindViewHolder(holder)

            switchBar.setChecked(true)

            assertFalse(preference.isChecked)
            assertFalse(switchBar.isChecked)
        }
    }
}
