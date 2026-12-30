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
import androidx.datastore.preferences.core.emptyPreferences
import androidx.preference.PreferenceViewHolder
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.preference.BottomDummyPreferenceCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

class DeferredPreferenceStore : DataStore<Preferences> {
    val snapshot = MutableStateFlow<Preferences?>(null)
    override val data = snapshot.filterNotNull()
    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
        transform(checkNotNull(snapshot.value)).also { snapshot.value = it }
}

class PreferenceLifecycleTestActivity : AppCompatActivity(), ToolbarLayoutHost {
    lateinit var toolbar: ToolbarLayout
    val store = DeferredPreferenceStore()
    val fragment = OcclusionPreferenceFragment()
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

class OcclusionPreferenceFragment : DataStorePreferenceFragment() {
    private val store by lazy {
        object : ObservablePreferencesDataStore((requireActivity() as PreferenceLifecycleTestActivity).store) {}
    }
    var setupComplete = false
    var destroyed = false
    var autoPad = false
    val occlusions = mutableListOf<Int>()
    override fun getDataStore(): ObservablePreferencesDataStore = store
    override fun autoApplyBottomPadding() = autoPad
    override fun onCreatePreferencesLoaded(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceScreen = preferenceManager.createPreferenceScreen(requireContext()).apply {
            addPreference(BottomDummyPreferenceCategory(requireContext()).apply { key = "bottom_dummy" })
        }
        setupComplete = true
    }
    override fun onDestroy() {
        super.onDestroy()
        destroyed = true
    }
    override fun onBottomOcclusionChanged(bottomOcclusion: Int, navBarInset: Int, ablCurrentHeight: Int) {
        // Keep the same strict lookup as the consuming app to catch an early callback.
        val dummy = findPreference<BottomDummyPreferenceCategory>("bottom_dummy")!!
        dummy.setHeight(bottomOcclusion)
        val holder = PreferenceViewHolder.createInstanceForTests(FrameLayout(requireContext()).apply {
            layoutParams = ViewGroup.LayoutParams(-1, 0)
        })
        dummy.onBindViewHolder(holder)
        check(holder.itemView.layoutParams.height == bottomOcclusion) { "Footer height was not applied" }
        check(setupComplete) { "Occlusion dispatched before preference setup completed" }
        occlusions += bottomOcclusion
    }
}

@RunWith(AndroidJUnit4::class)
class DataStorePreferenceFragmentLifecycleTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private fun withActivity(test: (PreferenceLifecycleTestActivity) -> Unit) {
        val intent = Intent(instrumentation.context, PreferenceLifecycleTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(intent) as PreferenceLifecycleTestActivity
        instrumentation.waitForIdleSync()
        awaitMain { activity.lifecycle.currentState == Lifecycle.State.RESUMED && !activity.supportFragmentManager.isStateSaved }
        try { test(activity) } finally {
            instrumentation.runOnMainSync { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun awaitMain(details: () -> String = { "" }, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var success = false
            instrumentation.runOnMainSync { success = condition() }
            if (success) return
            SystemClock.sleep(10)
        }
        var diagnostic = ""
        instrumentation.runOnMainSync { diagnostic = details() }
        fail("Timed out waiting for preference lifecycle state $diagnostic")
    }

    @Test fun delayedLoadReplaysCurrentOcclusionAfterSetup() = withActivity { activity ->
        awaitMain { activity.toolbar.getBottomOcclusion() > 0 }
        instrumentation.runOnMainSync {
            assertTrue(activity.fragment.isResumed)
            assertFalse(activity.fragment.setupComplete)
            assertTrue(activity.fragment.occlusions.isEmpty())
            activity.store.snapshot.value = emptyPreferences()
        }
        awaitMain { activity.fragment.occlusions.isNotEmpty() }
        instrumentation.runOnMainSync {
            assertTrue(activity.fragment.setupComplete)
            assertEquals(activity.toolbar.getBottomOcclusion(), activity.fragment.occlusions.last())
        }
    }

    @Test fun loadWhilePausedBindsOnResume() = withActivity { activity ->
        instrumentation.runOnMainSync {
            activity.supportFragmentManager.beginTransaction()
                .setMaxLifecycle(activity.fragment, Lifecycle.State.STARTED).commitNow()
            activity.store.snapshot.value = emptyPreferences()
        }
        awaitMain { activity.fragment.setupComplete }
        instrumentation.runOnMainSync {
            assertTrue(activity.fragment.occlusions.isEmpty())
            activity.supportFragmentManager.beginTransaction()
                .setMaxLifecycle(activity.fragment, Lifecycle.State.RESUMED).commitNow()
        }
        awaitMain { activity.fragment.occlusions.isNotEmpty() }
    }

    @Test fun recreatedViewReceivesOcclusionAgain() = withActivity { activity ->
        instrumentation.runOnMainSync { activity.store.snapshot.value = emptyPreferences() }
        awaitMain { activity.fragment.occlusions.isNotEmpty() }
        var oldView: View? = null
        var count = 0
        instrumentation.runOnMainSync {
            oldView = activity.fragment.view
            count = activity.fragment.occlusions.size
            activity.supportFragmentManager.beginTransaction().detach(activity.fragment).commitNow()
        }
        awaitMain { activity.fragment.view == null }
        instrumentation.runOnMainSync {
            activity.supportFragmentManager.beginTransaction().attach(activity.fragment).commitNow()
        }
        awaitMain { activity.fragment.occlusions.size > count }
        instrumentation.runOnMainSync {
            assertNotSame(oldView, activity.fragment.view)
            assertEquals(activity.toolbar.getBottomOcclusion(), activity.fragment.occlusions.last())
        }
    }

    @Test fun loadWithoutViewBindsAfterViewRecreation() = withActivity { activity ->
        instrumentation.runOnMainSync {
            activity.supportFragmentManager.beginTransaction().detach(activity.fragment).commitNow()
        }
        awaitMain { activity.fragment.view == null }
        instrumentation.runOnMainSync { activity.store.snapshot.value = emptyPreferences() }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            assertFalse(activity.fragment.setupComplete)
            assertTrue(activity.fragment.occlusions.isEmpty())
            activity.supportFragmentManager.beginTransaction().attach(activity.fragment).commitNow()
        }
        awaitMain { activity.fragment.occlusions.isNotEmpty() }
        instrumentation.runOnMainSync {
            assertEquals(activity.toolbar.getBottomOcclusion(), activity.fragment.occlusions.last())
        }
    }

    @Test fun resumedExistingViewReceivesCurrentOcclusionAgain() = withActivity { activity ->
        instrumentation.runOnMainSync { activity.store.snapshot.value = emptyPreferences() }
        awaitMain { activity.fragment.occlusions.isNotEmpty() }
        var count = 0
        instrumentation.runOnMainSync {
            count = activity.fragment.occlusions.size
            activity.supportFragmentManager.beginTransaction()
                .setMaxLifecycle(activity.fragment, Lifecycle.State.STARTED).commitNow()
            activity.supportFragmentManager.beginTransaction()
                .setMaxLifecycle(activity.fragment, Lifecycle.State.RESUMED).commitNow()
        }
        awaitMain { activity.fragment.occlusions.size > count }
        instrumentation.runOnMainSync {
            assertEquals(activity.toolbar.getBottomOcclusion(), activity.fragment.occlusions.last())
        }
    }

    @Test fun pausedAutoPaddedListKeepsPadding() = withActivity { activity ->
        var basePadding = 0
        instrumentation.runOnMainSync {
            basePadding = activity.fragment.listView.paddingBottom
            activity.fragment.autoPad = true
            activity.store.snapshot.value = emptyPreferences()
        }
        awaitMain(details = {
            "base=$basePadding padding=${activity.fragment.listView.paddingBottom} " +
                "occlusions=${activity.fragment.occlusions}"
        }) {
            activity.fragment.occlusions.isNotEmpty() && activity.fragment.listView.paddingBottom > basePadding
        }
        var padding = 0
        instrumentation.runOnMainSync {
            padding = activity.fragment.listView.paddingBottom
            activity.supportFragmentManager.beginTransaction()
                .setMaxLifecycle(activity.fragment, Lifecycle.State.STARTED).commitNow()
            assertFalse(activity.fragment.isResumed)
            assertEquals("Padding when paused", padding, activity.fragment.listView.paddingBottom)
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            assertEquals("Padding while paused", padding, activity.fragment.listView.paddingBottom)
        }
    }

    @Test fun destroyedFragmentDoesNotFinishDeferredSetup() = withActivity { activity ->
        instrumentation.runOnMainSync {
            activity.supportFragmentManager.beginTransaction().remove(activity.fragment).commitNow()
        }
        awaitMain { activity.fragment.destroyed }
        instrumentation.runOnMainSync {
            activity.store.snapshot.value = emptyPreferences()
        }
        instrumentation.waitForIdleSync()
        instrumentation.runOnMainSync {
            assertFalse(activity.fragment.setupComplete)
            assertTrue(activity.fragment.occlusions.isEmpty())
        }
    }
}
