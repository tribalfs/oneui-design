package dev.oneuiproject.oneui.utils

import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class PagerUpdateTest {
    private class Adapter : DotViewPagerAdapter<String, RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(TextView(parent.context).apply { layoutParams = ViewGroup.LayoutParams(-1, -1) }) {}
        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            (holder.itemView as TextView).text = currentList[position]
        }
    }
    @Test fun growShrinkReplaceAndClearDispatchConsistentChanges() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val adapter = Adapter()
            val events = mutableListOf<String>()
            val counts = mutableListOf<Int>()
            var observerCount = 0
            adapter.onItemCountChanged = { counts.add(it) }
            adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
                override fun onChanged() { fail("Full refresh was unnecessary") }
                override fun onItemRangeInserted(start: Int, count: Int) {
                    assertTrue(start in 0..observerCount)
                    observerCount += count
                    events.add("insert:$start:$count")
                }
                override fun onItemRangeRemoved(start: Int, count: Int) {
                    assertTrue(start + count <= observerCount)
                    observerCount -= count
                    events.add("remove:$start:$count")
                }
                override fun onItemRangeChanged(start: Int, count: Int, payload: Any?) {
                    assertTrue(start + count <= observerCount)
                    events.add("change:$start:$count")
                }
            })
            adapter.setData(listOf("A", "B", "C"))
            assertEquals(listOf("insert:0:3"), events); events.clear()
            adapter.setData(listOf("A", "B", "C", "D"))
            assertEquals(listOf("insert:3:1"), events); events.clear()
            adapter.setData(listOf("A", "X", "Y", "D"))
            assertEquals(listOf("change:1:2"), events); events.clear()
            adapter.setData(listOf("Z", "X"))
            assertEquals(listOf("remove:2:2", "change:0:1"), events); events.clear()
            adapter.setData(listOf("Z", "X"))
            assertTrue(events.isEmpty())
            adapter.setData(emptyList())
            assertEquals(listOf("remove:0:2"), events)
            assertEquals(0, observerCount)
            assertEquals(listOf(3, 4, 2, 0), counts)
        }
    }
    @Test fun attachedPagerClampsSelectionAndRendersPagesAfterShrinkClearAndGrow() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = instrumentation.startActivitySync(android.content.Intent(instrumentation.context,
            dev.oneuiproject.oneui.qr.app.internal.QrImageLoaderTestActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) as dev.oneuiproject.oneui.qr.app.internal.QrImageLoaderTestActivity
        lateinit var pager: androidx.viewpager2.widget.ViewPager2
        lateinit var recycler: RecyclerView
        val adapter = Adapter()
        fun await(condition: () -> Boolean) {
            val end = android.os.SystemClock.uptimeMillis() + 5000
            var ready = false
            while (!ready && android.os.SystemClock.uptimeMillis() < end) {
                instrumentation.runOnMainSync { ready = condition() }
                if (!ready) Thread.sleep(10)
            }
            assertTrue("Pager did not publish the expected page", ready)
        }
        fun page(position: Int) = (recycler.findViewHolderForAdapterPosition(position)?.itemView as? TextView)?.text?.toString()
        try {
            instrumentation.runOnMainSync {
                pager = androidx.viewpager2.widget.ViewPager2(activity)
                recycler = pager.getChildAt(0) as RecyclerView
                pager.adapter = adapter
                activity.setContentView(pager)
                adapter.setData(listOf("A", "B", "C"))
                pager.setCurrentItem(2, false)
            }
            await { pager.currentItem == 2 && page(2) == "C" }
            instrumentation.runOnMainSync { adapter.setData(listOf("A")) }
            await { pager.currentItem == 0 && page(0) == "A" }
            instrumentation.runOnMainSync { adapter.setData(emptyList()) }
            await { recycler.childCount == 0 }
            instrumentation.runOnMainSync { adapter.setData(listOf("Z", "Y")) }
            await { pager.currentItem == 0 && page(0) == "Z" }
        } finally { instrumentation.runOnMainSync { pager.adapter = null; activity.finish() } }
    }

}
