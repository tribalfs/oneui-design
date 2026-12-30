package dev.oneuiproject.oneui.utils.internal

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Main-thread registrations whose explicit removal also removes their lifecycle observer.
 * Listeners are held strongly until removed or, when registered with an owner, until it is destroyed.
 */
internal class LifecycleListenerRegistry<L : Any> {
    private class Registration<L : Any>(
        val listener: L,
        val lifecycle: WeakReference<Lifecycle>?,
        val observer: DefaultLifecycleObserver?
    ) { var active = true }
    private val registrations = CopyOnWriteArrayList<Registration<L>>()

    fun add(owner: LifecycleOwner?, listener: L): Boolean {
        if (registrations.any { it.listener === listener }) return false
        val lifecycle = owner?.lifecycle
        if (lifecycle?.currentState == Lifecycle.State.DESTROYED) return false
        val observer = lifecycle?.let {
            object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) { remove(listener) }
            }
        }
        registrations.add(Registration(listener, lifecycle?.let(::WeakReference), observer))
        observer?.let { lifecycle.addObserver(it) }
        return true
    }

    fun remove(listener: L) {
        for (registration in registrations) {
            if (registration.listener === listener) removeRegistration(registration)
        }
    }

    fun forEach(action: (L) -> Unit) {
        for (registration in registrations) {
            if (registration.active) action(registration.listener)
        }
    }

    private fun removeRegistration(registration: Registration<L>) {
        registration.active = false
        registrations.remove(registration)
        registration.observer?.let { registration.lifecycle?.get()?.removeObserver(it) }
    }
}
