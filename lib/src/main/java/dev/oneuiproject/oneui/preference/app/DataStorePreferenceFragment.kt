package dev.oneuiproject.oneui.preference.app

import android.os.Bundle
import android.view.View
import androidx.annotation.CallSuper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStateAtLeast
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceDataStore
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceScreen
import androidx.preference.SeekBarPreference
import androidx.preference.TwoStatePreference
import androidx.recyclerview.widget.RecyclerView
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.FloatingScrollHost
import dev.oneuiproject.oneui.delegates.FloatingScrollDelegate.ToolbarLayoutHost
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.getRoundedCornerColor
import dev.oneuiproject.oneui.preference.BottomDummyPreferenceCategory
import dev.oneuiproject.oneui.preference.core.BooleanSetter
import dev.oneuiproject.oneui.preference.core.FloatSetter
import dev.oneuiproject.oneui.preference.core.IntegerSetter
import dev.oneuiproject.oneui.preference.core.LongSetter
import dev.oneuiproject.oneui.preference.core.StringSetSetter
import dev.oneuiproject.oneui.preference.core.StringSetter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

/**
 * A base [PreferenceFragmentCompat] implementation that automatically integrates
 * Jetpack’s [DataStore] with the AndroidX Preferences UI system, providing a
 * modern and efficient alternative to the legacy file-based [android.content.SharedPreferences].
 *
 * This fragment connects a [PreferenceDataStore] (specifically, an [ObservablePreferencesDataStore])
 * to the [androidx.preference.PreferenceManager], enabling two-way synchronization between
 * user interface preferences and a persistent [DataStore] backend.
 *
 * ## Key Features
 * - **Automatic DataStore Binding:** Subclasses only need to provide a [DataStore]
 *   instance via [DataStoreProvider.getDataStore]; this fragment handles the wiring
 *   between the [androidx.preference.PreferenceManager] and the DataStore automatically.
 * - **Lifecycle-Aware Listeners:** Automatically registers and unregisters itself
 *   as a listener to the associated [ObservablePreferencesDataStore] during
 *   initialization and `onDestroy()` to prevent leaks and dangling observers.
 * - **Wrapper Ownership:** Owns and closes the supplied wrapper in `onDestroy()`.
 *   Supply a wrapper dedicated to this fragment; the underlying DataStore may be shared.
 *
 * ## Usage
 * Subclass this fragment and implement [DataStoreProvider] to supply your
 * specific [ObservablePreferencesDataStore] instance:
 *
 * ```kotlin
 * class UserSettingsFragment : DataStorePreferenceFragment() {
 *     override fun getDataStore(): ObservablePreferencesDataStore = userSettingsDataStore
 *     override fun onCreatePreferencesLoaded(savedInstanceState: Bundle?, rootKey: String?) {
 *         setPreferencesFromResource(R.xml.preferences, rootKey)
 *     }
 * }
 * ```
 *
 * ## Threading
 * - Preferences are created in [onCreatePreferencesLoaded] after the initial snapshot loads.
 * - Reads use memory; writes persist asynchronously. Change callbacks run on the main thread.
 *
 * ## Custom value preferences
 * To support custom value preference types, have your custom [Preference] class
 * implement one of the following "Setter" interfaces:
 * - [IntegerSetter]
 * - [StringSetter]
 * - [BooleanSetter]
 * - [StringSetSetter]
 * - [FloatSetter]
 * - [LongSetter]
 *
 * ## Floating scroll integration
 * Implements [FloatingScrollHost] so the preference list is automatically bound
 * to the host [dev.oneuiproject.oneui.layout.ToolbarLayout]'s floating layouts via [FloatingScrollDelegate]:
 * binding happens only after [onCreatePreferencesLoaded] finishes and the view is resumed,
 * including when loading finishes after `onResume()`
 * (fallback for ViewPager2 hosts). The [androidx.recyclerview.widget.RecyclerView]
 * returned by [getScrollingView] is the preference list view, with bottom
 * padding automatically adjusted for floating bottom layouts.
 *
 * The host activity must implement [ToolbarLayoutHost].
 *
 * ## Notes
 * - This class assumes the use of the **Preferences DataStore** variant (not Proto).
 *
 * @see ObservablePreferencesDataStore
 * @see DataStoreProvider
 * @see FloatingScrollDelegate
 */
abstract class DataStorePreferenceFragment : PreferenceFragmentCompat(),
    DataStoreProvider, FloatingScrollHost {

    private val floatingDelegateLazy = lazy {
        FloatingScrollDelegate(this, requireActivity() as ToolbarLayoutHost)
    }

    private val floatingDelegate by floatingDelegateLazy
    private var preferencesReady = false
    private var bottomSpacerHeight = -1

    private val observableStore by lazy(LazyThreadSafetyMode.NONE) { getDataStore() }

    final override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        preferenceManager.preferenceDataStore = observableStore
        lifecycleScope.launch {
            observableStore.awaitLoaded()
            // PreferenceFragmentCompat posts adapter binding when a screen is assigned.
            // STARTED guarantees a live RecyclerView; loading may finish after onDestroyView.
            lifecycle.withStateAtLeast(Lifecycle.State.STARTED) {
                observableStore.addOnPreferencesChangeListener(onPreferencesChangeListener)
                onCreatePreferencesLoaded(savedInstanceState, rootKey)
                preferencesReady = true
                addBottomSpacer(preferenceScreen!!)
                applyPendingUpdates()
                scheduleFloatingBinding()
            }
        }
    }

    /**
     * Inflate and configure preferences here instead of in onCreatePreferences or onCreate.
     * The DataStore snapshot is available before this callback runs on the main thread.
     * Setup waits until the fragment is started and its preference list view exists.
     */
    protected abstract fun onCreatePreferencesLoaded(savedInstanceState: Bundle?, rootKey: String?)

    private val onPreferencesChangeListener =
        object : ObservablePreferencesDataStore.OnPreferencesChangeListener {
            private val pendingUpdates = mutableMapOf<String, Any?>()

            override fun onPreferenceChanged(key: String, newValue: Any?, oldValue: Any?) {
                // The widget already shows a newer local value; this snapshot lags behind it.
                if (observableStore.hasPendingWrite(key)) return
                if (isResumed) {
                    findPreference<Preference>(key)?.let { updatePreference(it, newValue) }
                } else {
                    pendingUpdates[key] = newValue
                }
            }

            fun applyPendingUpdates() {
                val updates = pendingUpdates.toMap()
                pendingUpdates.clear()
                updates.forEach { (key, value) ->
                    findPreference<Preference>(key)?.let { updatePreference(it, value) }
                }
            }
        }

    private fun updatePreference(pref: Preference, value: Any?) {
        observableStore.withoutPersistence { applyPreferenceValue(pref, value) }
    }

    private fun applyPreferenceValue(pref: Preference, value: Any?) {
        @Suppress("UNCHECKED_CAST")
        when (pref) {
            // -- androidx provided prefs --
            is TwoStatePreference -> pref.isChecked = value as? Boolean ?: false
            is SeekBarPreference -> (value as? Int)?.let { pref.value = it }
            is EditTextPreference -> pref.text = value as? String
            is ListPreference -> pref.value = value as? String
            is MultiSelectListPreference -> pref.values = value as? Set<String> ?: emptySet()

            // -- custom prefs --
            is IntegerSetter -> (value as? Int)?.let { pref.value = it }
            is StringSetter -> (value as? String)?.let { pref.value = it }
            is BooleanSetter -> (value as? Boolean)?.let { pref.value = it }
            is StringSetSetter -> (value as? Set<String>)?.let { pref.value = it }
            is FloatSetter -> (value as? Float)?.let { pref.value = it }
            is LongSetter -> (value as? Long)?.let { pref.value = it }
        }
    }

    @CallSuper
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        scheduleFloatingBinding()
    }

    @CallSuper
    override fun onResume() {
        super.onResume()
        applyPendingUpdates()
        scheduleFloatingBinding()
    }

    private fun applyPendingUpdates() {
        if (preferencesReady) onPreferencesChangeListener.applyPendingUpdates()
    }


    private fun scheduleFloatingBinding() {
        if (!preferencesReady || !isResumed) return
        val currentView = view ?: return
        currentView.post {
            // A posted bind can outlive pause or view destruction/recreation.
            if (preferencesReady && isResumed && view === currentView) floatingDelegate.bind()
        }
    }

    @CallSuper
    override fun onPause() {
        super.onPause()
        // Still on screen while the next activity animates in; keep the padding.
        if (floatingDelegateLazy.isInitialized()) floatingDelegate.unbind(restorePadding = false)
    }

    @CallSuper
    override fun onDestroyView() {
        if (floatingDelegateLazy.isInitialized()) floatingDelegate.unbind()
        super.onDestroyView()
    }

    @CallSuper
    override fun onDestroy() {
        super.onDestroy()
        observableStore.removeOnPreferencesChangeListener(onPreferencesChangeListener)
        observableStore.close()
    }

    override fun getScrollingView(): RecyclerView? = listView.apply { clipToPadding = false }

    override fun setPreferenceScreen(preferenceScreen: PreferenceScreen?) {
        super.setPreferenceScreen(preferenceScreen)
        // Screens set during onCreatePreferencesLoaded get the spacer once it returns.
        if (preferencesReady && preferenceScreen != null) addBottomSpacer(preferenceScreen)
    }

    private fun addBottomSpacer(screen: PreferenceScreen) {
        if (screen.findPreference<Preference>(BOTTOM_SPACER_KEY) != null) return
        // DEFAULT_ORDER == Int.MAX_VALUE, so an explicit MAX order is silently
        // replaced by the sequential counter; use one above all children instead.
        val nextOrder = (0 until screen.preferenceCount).maxOfOrNull { screen.getPreference(it).order }?.plus(1) ?: 0
        screen.addPreference(
            BottomDummyPreferenceCategory(requireContext()).apply {
                key = BOTTOM_SPACER_KEY
                order = nextOrder
                if (bottomSpacerHeight >= 0) setHeight(bottomSpacerHeight)
            }
        )
    }

    @CallSuper
    override fun onBottomOcclusionChanged(bottomOcclusion: Int, navBarInset: Int, ablCurrentHeight: Int) {
        bottomSpacerHeight = bottomOcclusion + 10.dpToPx(resources)
        findPreference<BottomDummyPreferenceCategory>(BOTTOM_SPACER_KEY)?.setHeight(bottomSpacerHeight)
    }

    override fun getFadingEdgeColor(): Int = requireContext().getRoundedCornerColor()

    companion object {
        private const val BOTTOM_SPACER_KEY = "oui_des_bottom_dummy_pref"
    }
}

/**
 * Supplies a fragment-owned [ObservablePreferencesDataStore] wrapper.
 * [DataStorePreferenceFragment] retains the returned instance and closes it on destruction.
 * Do not share the wrapper between fragments; share the underlying DataStore instead.
 */
fun interface DataStoreProvider {
    /** Returns a new [ObservablePreferencesDataStore] for the calling fragment. */
    fun getDataStore(): ObservablePreferencesDataStore
}


/**
 * A continuously observed, in-memory view of Preferences DataStore.
 * Call [awaitLoaded] before synchronous reads. Reads include local writes immediately;
 * listeners are notified once DataStore commits them. External edits use the same
 * notification path as local writes.
 * [DataStorePreferenceFragment] closes its wrapper automatically. Standalone owners must
 * call [close] when this wrapper is no longer needed.
 */
abstract class ObservablePreferencesDataStore @JvmOverloads constructor(
    private val store: DataStore<Preferences>,
    private val comparisonDispatcher: CoroutineDispatcher = Dispatchers.Default
) : PreferenceDataStore(), AutoCloseable {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main + CoroutineName("ObservablePrefDataStore")
    )
    private var suppressPersistence = false
    private val loaded = CompletableDeferred<Unit>()
    @Volatile private var snapshot: Preferences? = null
    private val listeners = CopyOnWriteArraySet<OnPreferencesChangeListener>()

    /** Listener for committed preference changes in an [ObservablePreferencesDataStore]. */
    fun interface OnPreferencesChangeListener {
        /** Called when the value of [key] changes from [oldValue] to [newValue]. A `null` value means the key is absent. */
        fun onPreferenceChanged(key: String, newValue: Any?, oldValue: Any?)
    }

    // Local writes DataStore has not committed yet: their count and latest value, per key.
    private class PendingWrite(@Volatile var count: Int, @Volatile var value: Any)
    private val pendingWrites = ConcurrentHashMap<String, PendingWrite>()

    private val collectJob = scope.launch {
        try {
            store.data.collect { preferences ->
                val previous = snapshot
                snapshot = preferences
                loaded.complete(Unit)
                if (previous != null) {
                    // Keep collection sequential: every snapshot and its notifications retain order.
                    val changes = withContext(comparisonDispatcher) {
                        val oldValues = previous.asMap()
                        val newValues = preferences.asMap()
                        val result = ArrayList<Triple<String, Any?, Any?>>()
                        for ((key, oldValue) in oldValues) {
                            ensureActive()
                            val newValue = newValues[key]
                            if (oldValue != newValue) result.add(Triple(key.name, newValue, oldValue))
                        }
                        for ((key, newValue) in newValues) {
                            ensureActive()
                            if (key !in oldValues) result.add(Triple(key.name, newValue, null))
                        }
                        result
                    }
                    for ((key, newValue, oldValue) in changes) {
                        for (listener in listeners) listener.onPreferenceChanged(key, newValue, oldValue)
                    }
                }
            }
        } catch (error: Exception) {
            loaded.completeExceptionally(error)
            throw error
        }
    }

    /** Suspends until the initial snapshot is available; propagates loading failures. */
    suspend fun awaitLoaded() { loaded.await() }

    private fun preferences(): Preferences = checkNotNull(snapshot) {
        "Call awaitLoaded() before reading preferences."
    }

    // Updating a preference widget can invoke its persistence methods. An observed
    // committed change must not write an echo back, especially when a key is removed.
    internal fun withoutPersistence(block: () -> Unit) {
        val previous = suppressPersistence
        suppressPersistence = true
        try { block() } finally { suppressPersistence = previous }
    }

    /** Callbacks are delivered on the main thread for committed changes. */
    fun addOnPreferencesChangeListener(listener: OnPreferencesChangeListener) {
        listeners.add(listener)
    }

    /** Removes a listener added with [addOnPreferencesChangeListener]. */
    fun removeOnPreferencesChangeListener(listener: OnPreferencesChangeListener) {
        listeners.remove(listener)
    }

    // A committed snapshot of a key with newer local writes still pending is stale for its widget.
    internal fun hasPendingWrite(key: String): Boolean = pendingWrites.containsKey(key)

    private fun <T : Any> persist(key: Preferences.Key<T>, value: T) {
        if (suppressPersistence) return
        val pending = pendingWrites.getOrPut(key.name) { PendingWrite(0, value) }
        pending.count++
        pending.value = value
        scope.launch {
            try {
                store.edit { it[key] = value }
            } finally {
                if (--pending.count == 0) pendingWrites.remove(key.name, pending)
            }
        }
    }

    // Preference.persist* skips a write equal to what it reads, so reads must include
    // local writes that are not committed yet; otherwise a quick toggle back is dropped.
    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> read(key: Preferences.Key<T>): T? =
        pendingWrites[key.name]?.value as T? ?: preferences()[key]

    /** Stops observing the DataStore and clears listeners. Writes already requested still complete. */
    override fun close() {
        collectJob.cancel()
        loaded.cancel()
        listeners.clear()
    }

    override fun putString(key: String, value: String?) {
        persist(stringPreferencesKey(key), value ?: "")
    }

    override fun getString(key: String, defValue: String?): String? =
        read(stringPreferencesKey(key)) ?: defValue

    override fun putInt(key: String, value: Int) {
        persist(intPreferencesKey(key), value)
    }

    override fun getInt(key: String, defValue: Int): Int =
        read(intPreferencesKey(key)) ?: defValue

    override fun putBoolean(key: String, value: Boolean) {
        persist(booleanPreferencesKey(key), value)
    }

    override fun getBoolean(key: String, defValue: Boolean): Boolean =
        read(booleanPreferencesKey(key)) ?: defValue

    override fun putFloat(key: String, value: Float) {
        persist(floatPreferencesKey(key), value)
    }

    override fun getFloat(key: String, defValue: Float): Float =
        read(floatPreferencesKey(key)) ?: defValue

    override fun putLong(key: String, value: Long) {
        persist(longPreferencesKey(key), value)
    }

    override fun getLong(key: String, defValue: Long): Long =
        read(longPreferencesKey(key)) ?: defValue

    override fun putStringSet(key: String, values: Set<String>?) {
        persist(stringSetPreferencesKey(key), values?.toSet() ?: emptySet())
    }

    override fun getStringSet(key: String, defValues: MutableSet<String>?): Set<String> =
        (read(stringSetPreferencesKey(key)) ?: defValues ?: emptySet()).toSet()

}
