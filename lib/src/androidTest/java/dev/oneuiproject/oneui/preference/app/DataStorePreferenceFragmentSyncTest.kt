package dev.oneuiproject.oneui.preference.app

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.Lifecycle
import androidx.preference.SwitchPreferenceCompat
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.preference.BottomDummyPreferenceCategory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.ConcurrentLinkedQueue

class GatedPreferenceStore : DataStore<Preferences> {
    override val data = MutableStateFlow(emptyPreferences())
    // Each write suspends on the next gate, if any, before committing.
    val gates = ConcurrentLinkedQueue<CompletableDeferred<Unit>>()
    // Like DataStore, writes run one at a time in call order.
    private val writeLock = Mutex()
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        writeLock.withLock {
            gates.poll()?.await()
            transform(data.value).also { data.value = it }
        }
}

class PreferenceSyncTestActivity : AppCompatActivity(), ToolbarLayoutHost {
    lateinit var toolbar: ToolbarLayout
    val store = GatedPreferenceStore()
    val fragment = SyncPreferenceFragment()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        toolbar = ToolbarLayout(this)
        val content = FrameLayout(this).apply { id = View.generateViewId() }
        toolbar.addView(content, ViewGroup.LayoutParams(-1, -1))
        // layout_location="bottom_floating" is enum value 2.
        toolbar.addView(View(this), ToolbarLayout.ToolbarLayoutParams(-1, 120).apply {
            layoutLocation = 2
        })
        setContentView(toolbar)
        supportFragmentManager.beginTransaction().add(content.id, fragment).commitNow()
    }
    override fun getLayout(): ToolbarLayout = toolbar
}

class SyncPreferenceFragment : DataStorePreferenceFragment() {
    private val store by lazy {
        object : ObservablePreferencesDataStore((requireActivity() as PreferenceSyncTestActivity).store) {}
    }
    var setupComplete = false
    override fun getDataStore(): ObservablePreferencesDataStore = store
    override fun onCreatePreferencesLoaded(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = createScreen()
        setupComplete = true
    }
    fun createScreen() = preferenceManager.createPreferenceScreen(requireContext()).apply {
        addPreference(SwitchPreferenceCompat(requireContext()).apply { key = SWITCH_KEY; title = "Switch" })
    }
    fun bottomSpacer() = findPreference<BottomDummyPreferenceCategory>("oui_des_bottom_dummy_pref")

    companion object {
        const val SWITCH_KEY = "switch"
    }
}

@RunWith(AndroidJUnit4::class)
class DataStorePreferenceFragmentSyncTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private fun withLoadedActivity(test: (PreferenceSyncTestActivity) -> Unit) {
        val intent = Intent(instrumentation.context, PreferenceSyncTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent) as PreferenceSyncTestActivity
        instrumentation.waitForIdleSync()
        awaitMain { activity.lifecycle.currentState == Lifecycle.State.RESUMED && activity.fragment.setupComplete }
        try { test(activity) } finally {
            instrumentation.runOnMainSync { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun awaitMain(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var success = false
            instrumentation.runOnMainSync { success = condition() }
            if (success) return
            SystemClock.sleep(10)
        }
        fail("Timed out waiting for preference state")
    }

    private fun switchPref(activity: PreferenceSyncTestActivity) =
        activity.fragment.findPreference<SwitchPreferenceCompat>(SyncPreferenceFragment.SWITCH_KEY)!!

    @Test fun laggingCommitOfOwnWriteDoesNotRevertWidget() = withLoadedActivity { activity ->
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        instrumentation.runOnMainSync {
            activity.store.gates += first
            activity.store.gates += second
            switchPref(activity).isChecked = true
            switchPref(activity).isChecked = false
        }
        first.complete(Unit)
        awaitMain { activity.store.data.value[booleanPreferencesKey(SyncPreferenceFragment.SWITCH_KEY)] == true }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { assertFalse(switchPref(activity).isChecked) }
        second.complete(Unit)
        awaitMain { activity.store.data.value[booleanPreferencesKey(SyncPreferenceFragment.SWITCH_KEY)] == false }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync { assertFalse(switchPref(activity).isChecked) }
    }

    @Test fun externalCommitUpdatesWidget() = withLoadedActivity { activity ->
        instrumentation.runOnMainSync {
            activity.store.data.value = emptyPreferences().toMutablePreferences().apply {
                this[booleanPreferencesKey(SyncPreferenceFragment.SWITCH_KEY)] = true
            }
        }
        awaitMain { switchPref(activity).isChecked }
    }

    @Test fun replacedScreenKeepsBottomSpacerAndSurvivesOcclusionChange() = withLoadedActivity { activity ->
        awaitMain { activity.fragment.bottomSpacer() != null && activity.toolbar.getBottomOcclusion() > 0 }
        instrumentation.runOnMainSync {
            activity.fragment.preferenceScreen = activity.fragment.createScreen()
            assertNotNull(activity.fragment.bottomSpacer())
            // Re-dispatch directly; a missing spacer used to throw here.
            activity.fragment.onBottomOcclusionChanged(240, 0, 0)
        }
    }
}
