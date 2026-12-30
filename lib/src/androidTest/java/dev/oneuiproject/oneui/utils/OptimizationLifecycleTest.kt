package dev.oneuiproject.oneui.utils

import android.content.Intent
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.lifecycleScope
import androidx.test.platform.app.InstrumentationRegistry
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.preference.SeekBarPreferencePro
import dev.oneuiproject.oneui.qr.app.internal.QrImageLoaderTestActivity
import dev.oneuiproject.oneui.widget.TipPopup
import kotlinx.coroutines.Job
import org.junit.Assert.*
import org.junit.Test

class OptimizationLifecycleTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
        init { lifecycle.currentState = Lifecycle.State.STARTED }
    }

    @Test fun popupDismissalRemovesObserverAndPreservesReplacementCallback() {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext,
            QrImageLoaderTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as QrImageLoaderTestActivity
        instrumentation.waitForIdleSync()
        try {
            main {
                val owner = Owner()
                // Account for the owner's persistent coroutine-scope observer.
                owner.lifecycleScope
                val baseline = owner.lifecycle.observerCount
                var calls = 0
                lateinit var popup: TipPopup
                owner.showTipPopUp("Cleanup test", expanded = true, getAnchor = { activity.imageView }) {
                    popup = this
                    setOnDismissListener { calls += 100 }
                }
                assertTrue(popup.isShowing)
                assertEquals(baseline + 1, owner.lifecycle.observerCount)
                popup.setOnDismissListener { calls++ }
                popup.dismiss(false)
                assertEquals(baseline, owner.lifecycle.observerCount)
                // Some implementations report dismissal for both popup windows.
                assertTrue(calls in 1..2)
                val callsAfterDismissal = calls
                owner.lifecycle.currentState = Lifecycle.State.DESTROYED
                assertEquals(callsAfterDismissal, calls)
            }
        } finally { main { activity.finish() } }
    }

    @Test fun seekBarRepeatEndsAtBothLimitsAndWorksAfterReattachment() {
        lateinit var preference: SeekBarPreferencePro
        lateinit var add: View
        lateinit var subtract: View
        fun job(): Job? = SeekBarPreferencePro::class.java.getDeclaredField("longPressJob")
            .apply { isAccessible = true }.get(preference) as? Job
        try {
            main {
                val context = ContextThemeWrapper(instrumentation.targetContext, R.style.OneUITheme)
                preference = SeekBarPreferencePro(context, null).apply {
                    isPersistent = false
                    min = 0
                    max = 2
                    seekBarIncrement = 1
                    isAdjustable = true
                    value = 1
                }
                add = View(context).apply { id = R.id.add_button }
                subtract = View(context).apply { id = R.id.delete_button }
                preference.onLongClick(add)
            }
            instrumentation.waitForIdleSync()
            main {
                assertEquals(2, preference.value)
                assertFalse(job()!!.isActive)
                preference.onDetached()
                preference.onAttached()
                preference.value = 1
                preference.onLongClick(subtract)
            }
            instrumentation.waitForIdleSync()
            main {
                assertEquals(0, preference.value)
                assertFalse(job()!!.isActive)
            }
        } finally { main { preference.onDetached() } }
    }
}
