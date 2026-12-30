package dev.oneuiproject.oneui.utils.internal

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.ref.WeakReference

class LifecycleListenerRegistryTest {
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this).apply {
            currentState = Lifecycle.State.STARTED
        }
    }

    // Keeps the only strong reference to the listener inside the registry.
    private fun registerOwnerless(registry: LifecycleListenerRegistry<Runnable>, calls: IntArray) =
        WeakReference(Runnable { calls[0]++ }.also { registry.add(null, it) })

    @Test fun ownerlessListenerIsHeldUntilRemoved() {
        val registry = LifecycleListenerRegistry<Runnable>()
        val calls = IntArray(1)
        val ref = registerOwnerless(registry, calls)
        // The unit-test JVM clears soft references on every collection (see lib/build.gradle.kts).
        repeat(3) {
            System.gc()
            Thread.sleep(20)
        }
        registry.forEach { it.run() }
        assertEquals("An owner-less listener must not be collected", 1, calls[0])
        val listener = ref.get()
        assertNotNull(listener)
        registry.remove(listener!!)
        registry.forEach { it.run() }
        assertEquals(1, calls[0])
    }

    @Test fun ownerDestructionRemovesListener() {
        val registry = LifecycleListenerRegistry<Runnable>()
        val owner = Owner()
        var calls = 0
        val listener = Runnable { calls++ }
        assertTrue(registry.add(owner, listener))
        assertFalse("Duplicate registrations are ignored", registry.add(owner, listener))
        registry.forEach { it.run() }
        assertEquals(1, calls)
        owner.lifecycle.currentState = Lifecycle.State.DESTROYED
        registry.forEach { it.run() }
        assertEquals(1, calls)
        assertFalse("A destroyed owner cannot register", registry.add(owner, listener))
    }
}
