package dev.oneuiproject.oneui.preference.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObservablePreferencesDataStoreTest {
    private class FakeStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        var writes = 0
        // Each write suspends on the next gate, if any, before committing.
        val gates = ArrayDeque<CompletableDeferred<Unit>>()
        // Like DataStore, writes run one at a time in call order.
        private val writeLock = Mutex()
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            writeLock.withLock {
                gates.removeFirstOrNull()?.await()
                writes++
                transform(data.value).also { data.value = it }
            }
    }

    @Test fun loadsThenObservesExternalChangesAndRemoval() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val backing = FakeStore()
        val key = intPreferencesKey("count")
        backing.data.value = emptyPreferences().toMutablePreferences().apply { this[key] = 7 }
        val wrapper = object : ObservablePreferencesDataStore(backing, StandardTestDispatcher(testScheduler)) {}
        try {
            assertThrows(IllegalStateException::class.java) { wrapper.getInt("count", 0) }
            runCurrent()
            wrapper.awaitLoaded()
            assertEquals(7, wrapper.getInt("count", 0))
            val changes = mutableListOf<Pair<Any?, Any?>>()
            wrapper.addOnPreferencesChangeListener { _, new, old -> changes += new to old }
            backing.data.value = emptyPreferences().toMutablePreferences().apply { this[key] = 8 }
            runCurrent()
            assertEquals(8, wrapper.getInt("count", 0))
            backing.data.value = emptyPreferences()
            runCurrent()
            assertEquals(42, wrapper.getInt("count", 42))
            assertEquals(listOf(8 to 7, null to 8), changes)
        } finally { wrapper.close(); Dispatchers.resetMain() }
    }

    @Test fun localWritesNotifyOnceAndWidgetUpdatesDoNotPersist() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val backing = FakeStore()
        val wrapper = object : ObservablePreferencesDataStore(backing, StandardTestDispatcher(testScheduler)) {}
        try {
            runCurrent()
            var notifications = 0
            wrapper.addOnPreferencesChangeListener { _, _, _ ->
                notifications++
                wrapper.withoutPersistence { wrapper.putInt("count", 99) }
            }
            wrapper.putInt("count", 3)
            runCurrent()
            assertEquals(3, wrapper.getInt("count", 0))
            assertEquals(1, notifications)
            assertEquals(1, backing.writes)
            wrapper.putInt("count", 3)
            runCurrent()
            assertEquals(1, notifications)
            wrapper.close()
            backing.data.value = emptyPreferences()
            runCurrent()
            assertEquals(1, notifications)
        } finally { wrapper.close(); Dispatchers.resetMain() }
    }

    @Test fun closeKeepsQueuedAndInFlightWrites() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val backing = FakeStore()
        val wrapper = object : ObservablePreferencesDataStore(backing, StandardTestDispatcher(testScheduler)) {}
        try {
            runCurrent()
            val gate = CompletableDeferred<Unit>().also { backing.gates += it }
            wrapper.putInt("started", 1)
            runCurrent()
            wrapper.putInt("queued", 2)
            wrapper.close()
            gate.complete(Unit)
            runCurrent()
            assertEquals(1, backing.data.value[intPreferencesKey("started")])
            assertEquals(2, backing.data.value[intPreferencesKey("queued")])
        } finally { wrapper.close(); Dispatchers.resetMain() }
    }

    @Test fun snapshotsOlderThanPendingLocalWritesAreFlagged() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val backing = FakeStore()
        val wrapper = object : ObservablePreferencesDataStore(backing, StandardTestDispatcher(testScheduler)) {}
        try {
            runCurrent()
            val seen = mutableListOf<Pair<Any?, Boolean>>()
            wrapper.addOnPreferencesChangeListener { key, new, _ -> seen += new to wrapper.hasPendingWrite(key) }
            val first = CompletableDeferred<Unit>().also { backing.gates += it }
            val second = CompletableDeferred<Unit>().also { backing.gates += it }
            wrapper.putBoolean("flag", true)
            wrapper.putBoolean("flag", false)
            runCurrent()
            assertTrue(wrapper.hasPendingWrite("flag"))
            assertFalse(wrapper.hasPendingWrite("other"))
            first.complete(Unit)
            runCurrent()
            second.complete(Unit)
            runCurrent()
            assertFalse(wrapper.hasPendingWrite("flag"))
            assertEquals(false, backing.data.value[booleanPreferencesKey("flag")])
            // The listener still sees every commit; the lagging one is marked as pending.
            assertEquals(listOf<Pair<Any?, Boolean>>(true to true, false to false), seen)
        } finally { wrapper.close(); Dispatchers.resetMain() }
    }

    @Test fun readsIncludeUncommittedLocalWritesSoAQuickToggleBackPersists() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val backing = FakeStore()
        val key = booleanPreferencesKey("flag")
        backing.data.value = emptyPreferences().toMutablePreferences().apply { this[key] = false }
        val wrapper = object : ObservablePreferencesDataStore(backing, StandardTestDispatcher(testScheduler)) {}
        try {
            runCurrent()
            val gate = CompletableDeferred<Unit>().also { backing.gates += it }
            wrapper.putBoolean("flag", true)
            runCurrent()
            assertTrue(wrapper.getBoolean("flag", false))
            // Preference.persistBoolean writes only when the value differs from what it reads.
            if (wrapper.getBoolean("flag", true)) wrapper.putBoolean("flag", false)
            gate.complete(Unit)
            runCurrent()
            assertEquals(false, backing.data.value[key])
            assertFalse(wrapper.getBoolean("flag", true))
            assertFalse(wrapper.hasPendingWrite("flag"))
        } finally { wrapper.close(); Dispatchers.resetMain() }
    }
}
