package dev.oneuiproject.oneui.utils

import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.SeslIndicator
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager2.widget.ViewPager2
import dev.oneuiproject.oneui.layout.ToolbarLayout
import org.junit.Assert.*
import org.junit.Test

class LifecycleCleanupTest {
    private class Owner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
        init { lifecycle.currentState = Lifecycle.State.CREATED }
    }
    private class Adapter : DotViewPagerAdapter<Int, RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(TextView(parent.context)) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {}
    }
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test fun destroyingPagerOwnerClearsOwnedCallbacksAndDetachesAdapter() = main {
        val owner = Owner()
        val pager = ViewPager2(instrumentation.targetContext)
        val indicator = SeslIndicator(instrumentation.targetContext)
        val adapter = Adapter()
        DottedViewPagerHelper(owner, indicator, pager, adapter)
        assertNotNull(adapter.onItemMeasured); assertNotNull(adapter.onItemCountChanged)
        owner.lifecycle.currentState = Lifecycle.State.DESTROYED
        assertNull(adapter.onItemMeasured); assertNull(adapter.onItemCountChanged)
        assertNull(pager.adapter)
    }

    @Test fun oldPagerOwnerDoesNotRemoveReplacementHelperBindings() = main {
        val first = Owner(); val replacement = Owner()
        val pager = ViewPager2(instrumentation.targetContext)
        val indicator = SeslIndicator(instrumentation.targetContext)
        val adapter = Adapter()
        DottedViewPagerHelper(first, indicator, pager, adapter)
        DottedViewPagerHelper(replacement, indicator, pager, adapter)
        val measured = adapter.onItemMeasured
        val changed = adapter.onItemCountChanged
        first.lifecycle.currentState = Lifecycle.State.DESTROYED
        assertSame(measured, adapter.onItemMeasured); assertSame(changed, adapter.onItemCountChanged)
        assertSame(adapter, pager.adapter)
        replacement.lifecycle.currentState = Lifecycle.State.DESTROYED
        assertNull(pager.adapter)
    }

    @Test fun toolbarExplicitRemovalDoesNotAccumulateLifecycleObservers() = main {
        val owner = Owner()
        val toolbar = ToolbarLayout(androidx.appcompat.view.ContextThemeWrapper(
            instrumentation.targetContext, dev.oneuiproject.oneui.design.R.style.OneUITheme))
        val appBar = ToolbarLayout.OnAppBarOffsetChangedListener { _, _, _ -> }
        val bottom = ToolbarLayout.OnBottomOcclusionChangedListener { _, _, _ -> }
        val baseline = owner.lifecycle.observerCount
        repeat(30) {
            toolbar.addOnAppBarOffsetChangedListener(owner, appBar)
            toolbar.addOnBottomOcclusionChangedListener(owner, bottom)
            assertEquals(baseline + 2, owner.lifecycle.observerCount)
            toolbar.removeOnAppBarOffsetChangedListener(appBar)
            toolbar.removeOnBottomOcclusionChangedListener(bottom)
            assertEquals(baseline, owner.lifecycle.observerCount)
        }
        toolbar.addOnAppBarOffsetChangedListener(owner, appBar)
        toolbar.addOnBottomOcclusionChangedListener(owner, bottom)
        owner.lifecycle.currentState = Lifecycle.State.DESTROYED
        var called = false
        toolbar.addOnAppBarOffsetChangedListener(owner, ToolbarLayout.OnAppBarOffsetChangedListener { _, _, _ -> called = true })
        toolbar.addOnBottomOcclusionChangedListener(owner, ToolbarLayout.OnBottomOcclusionChangedListener { _, _, _ -> called = true })
        assertFalse(called)
    }
}
