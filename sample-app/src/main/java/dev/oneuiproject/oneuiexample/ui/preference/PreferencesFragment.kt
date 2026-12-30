package dev.oneuiproject.oneuiexample.ui.preference

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.preference.DropDownPreference
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.SeslSwitchPreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import androidx.recyclerview.widget.RecyclerView
import com.sec.sesl.tester.R
import dagger.hilt.android.AndroidEntryPoint
import dev.oneuiproject.oneui.ktx.addRelativeLinksCard
import dev.oneuiproject.oneui.ktx.onClick
import dev.oneuiproject.oneui.ktx.provideSummary
import dev.oneuiproject.oneui.ktx.setSummaryUpdatable
import dev.oneuiproject.oneui.preference.ColorPickerPreference
import dev.oneuiproject.oneui.preference.HorizontalRadioPreference
import dev.oneuiproject.oneui.preference.InsetPreferenceCategory
import dev.oneuiproject.oneui.preference.SuggestionCardPreference
import dev.oneuiproject.oneui.preference.TipsCardPreference
import dev.oneuiproject.oneui.preference.UpdatableWidgetPreference
import dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment
import dev.oneuiproject.oneui.preference.app.ObservablePreferencesDataStore
import dev.oneuiproject.oneui.widget.RelativeLink
import dev.oneuiproject.oneui.widget.RelativeLinksCard
import dev.oneuiproject.oneui.widget.replaceLinks
import dev.oneuiproject.oneuiexample.OneUIApp
import dev.oneuiproject.oneuiexample.data.SettingsRepo
import dev.oneuiproject.oneuiexample.data.SettingsRepo.Companion.darkModePrefKey
import dev.oneuiproject.oneuiexample.debugging.debugFlag_drawAvailableRect
import dev.oneuiproject.oneuiexample.debugging.setDebugDrawAvailRect
import dev.oneuiproject.oneuiexample.ui.about.SampleAboutActivity
import dev.oneuiproject.oneuiexample.ui.main.RecreatingMainActivity
import dev.oneuiproject.oneuiexample.ui.main.core.util.semToast
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Random
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

class SampleObservablePreferencesDataStore(sampleAppPreferences: DataStore<Preferences>) :
    ObservablePreferencesDataStore(sampleAppPreferences)

@AndroidEntryPoint
class PreferencesFragment : DataStorePreferenceFragment() {

    @Inject lateinit var settingsRepo: SettingsRepo

    private var relativeLinksCard: RelativeLinksCard? = null

    private val preferencesStore by lazy {
        SampleObservablePreferencesDataStore(settingsRepo.dataStore)
    }

    override fun getDataStore(): ObservablePreferencesDataStore = preferencesStore

    override fun onCreatePreferencesLoaded(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.app_preferences, rootKey)
        initPreferences()
        observeDarkModePrefs()
        relativeLinksCard = addRelativeLinksCard()
        if (isResumed) refreshRelativeLinks()
    }

    private fun observeDarkModePrefs() {
        viewLifecycleOwner.lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settingsRepo.getDarkModeFlow()
                    .distinctUntilChanged()
                    .collectLatest { applyDarkModePrefs() }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        if (debugFlag_drawAvailableRect) {
            (getScrollingView() as RecyclerView).setDebugDrawAvailRect(true)
        }

        refreshRelativeLinks()
    }

    private fun refreshRelativeLinks() {
        relativeLinksCard?.replaceLinks(
            randomRelativeLink(),
            randomRelativeLink(),
            randomRelativeLink()
        )
    }

    private fun initPreferences() {
        findPreference<TipsCardPreference>("tip")!!
            .addButton("Button") { semToast("TipsCardPreference button clicked!") }

        val suggestionInsetPref = findPreference<InsetPreferenceCategory>("suggestion_inset")!!
        findPreference<SuggestionCardPreference>("suggestion")!!.apply {
            setOnClosedClickedListener { _ -> preferenceScreen.removePreference(suggestionInsetPref) }
            setActionButtonOnClickListener { v: View? ->
                startTurnOnAnimation("Turned on")
                lifecycleScope.launch {
                    delay(1_500.milliseconds)
                    preferenceScreen.removePreference(this@apply)
                    preferenceScreen.removePreference(suggestionInsetPref)
                }
            }
        }

        findPreference<HorizontalRadioPreference>(darkModePrefKey.name)!!.apply {
            setDividerEnabled(false)
            setTouchEffectEnabled(false)
        }

        findPreference<UpdatableWidgetPreference>("updatablePref")!!.apply {
            onClick {
                widgetLayoutResource = R.layout.view_pref_widget_progress
                lifecycleScope.launch {
                    delay(2_000.milliseconds)
                    widgetLayoutResource = R.layout.view_pref_widget_check
                }
            }
        }

        findPreference<SwitchPreferenceCompat>("switchPref")!!
            .provideSummary(true) { if (it.isChecked) "On" else "Off" }

        findPreference<SeslSwitchPreferenceScreen>("switchPrefScreen")!!.apply {
            provideSummary(true) { if (it.isChecked) "On" else "Off" }
            onClick { semToast( "${it.key} clicked!") }
        }

        findPreference<EditTextPreference>("editTextPref")!!.setSummaryUpdatable(true)

        findPreference<ColorPickerPreference>("colorPickerPref")!!.apply {
            @OptIn(ExperimentalStdlibApi::class)
            provideSummary(true) {
                "#${it.value.toHexString(HexFormat.UpperCase)}"
            }
        }

        findPreference<MultiSelectListPreference>("multiSelectPref")!!.apply {
            provideSummary(true) {
                it.values
                    .map { i -> it.entryValues.indexOf(i) }
                    .joinToString(", ") { i -> it.entries[i] }
            }
        }

        findPreference<DropDownPreference>("dropDownPref")!!.setSummaryUpdatable(true)

        findPreference<ListPreference>("listPref")!!.setSummaryUpdatable(true)

        findPreference<Preference>("launchRecreatingMain")!!.onClick {
            startActivity(
                Intent(requireActivity(), RecreatingMainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        }

        findPreference<Preference>("aboutPref")!!.onClick {
            startActivity(Intent(requireActivity(), SampleAboutActivity::class.java))
        }
    }

    private fun randomRelativeLink(): RelativeLink {
        return RelativeLink(
            "Related link " + (Random().nextInt(20) + 1)
        ) { v: View -> semToast((v as TextView).text.toString()) }
    }

    private suspend fun applyDarkModePrefs() {
        if (activity?.let {it.isDestroyed || it.isFinishing} != false ) return
        (requireContext().applicationContext as OneUIApp).applyDarkModePrefs()
    }
}
