package dev.oneuiproject.oneui.recyclerview.adapter

import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.recyclerview.util.SectionIndexerDelegate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class IndexedAdapterTestActivity : AppCompatActivity() {
    lateinit var recyclerView: RecyclerView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        recyclerView = RecyclerView(this).apply { layoutManager = LinearLayoutManager(this@IndexedAdapterTestActivity) }
        setContentView(recyclerView)
    }
}

@RunWith(AndroidJUnit4::class)
class IndexedSelectableListAdapterTest {
    private data class Row(val id: Int, val section: String)
    private class Holder(view: TextView) : RecyclerView.ViewHolder(view)
    private class BlockingDiff : DiffUtil.ItemCallback<Row>() {
        val blockNext = AtomicBoolean(false)
        val started = CountDownLatch(1)
        val resume = CountDownLatch(1)
        override fun areItemsTheSame(oldItem: Row, newItem: Row): Boolean {
            assertNotEquals(Looper.getMainLooper(), Looper.myLooper())
            if (blockNext.compareAndSet(true, false)) {
                started.countDown()
                check(resume.await(5, TimeUnit.SECONDS))
            }
            return oldItem.id == newItem.id
        }
        override fun areContentsTheSame(oldItem: Row, newItem: Row) = oldItem == newItem
        override fun getChangePayload(oldItem: Row, newItem: Row): Any = "section"
    }
    private class Adapter(
        diff: BlockingDiff,
        private val spacers: Boolean,
        backgroundPreparation: Boolean = false,
        onExtract: (Row) -> Unit = {}
    ) : IndexedSelectableListAdapter<Row, Holder, Int>(
        indexLabelExtractor = {
            if (backgroundPreparation) assertNotEquals(Looper.getMainLooper(), Looper.myLooper())
            else assertEquals(Looper.getMainLooper(), Looper.myLooper())
            onExtract(it)
            it.section
        },
        onAllSelectorStateChanged = {},
        selectableIdsProvider = {
            if (backgroundPreparation) assertNotEquals(Looper.getMainLooper(), Looper.myLooper())
            else assertEquals(Looper.getMainLooper(), Looper.myLooper())
            it.map(Row::id)
        },
        selectionIdProvider = { _, item -> item.id.toInt() },
        selectionChangePayload = "selection",
        useAlphabeticIndex = false,
        diffCallback = diff,
        prepareMetadataInBackground = backgroundPreparation
    ) {
        val payloadBinds = mutableListOf<Any>()
        init { setHasStableIds(!spacers) }
        // Keep spacers present across empty/nonempty transitions so row-count notifications
        // still describe exactly the item changes dispatched by ListAdapter.
        override fun getItemCount(): Int = super.getItemCount() + if (spacers) 2 else 0
        override fun getItemId(position: Int): Long = if (spacers && (position == 0 || position == itemCount - 1))
            -position.toLong() - 1 else getItem(position - if (spacers) 1 else 0).id.toLong()
        override fun getPositionForSection(sectionIndex: Int) = super.getPositionForSection(sectionIndex) + if (spacers) 1 else 0
        override fun getSectionForPosition(position: Int) = super.getSectionForPosition((position - if (spacers) 1 else 0).coerceAtLeast(0))
        override fun getItemViewType(position: Int): Int =
            if (spacers && (position == 0 || position == itemCount - 1)) 0 else 1
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(TextView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 80)
        })
        override fun onBindViewHolder(holder: Holder, position: Int) {
            (holder.itemView as TextView).text = if (spacers && (position == 0 || position == itemCount - 1)) "Spacer"
            else getItem(position - if (spacers) 1 else 0).section
        }
        override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
            if (payloads.isEmpty()) {
                super.onBindViewHolder(holder, position, payloads)
            } else {
                payloadBinds.addAll(payloads)
                onBindViewHolder(holder, position)
            }
        }
        fun verifyPublishedState() {
            val rows = currentList
            val expected = rows.map(Row::section).distinct()
            assertArrayEquals(expected.toTypedArray(), sections)
            expected.forEachIndexed { index, label ->
                assertEquals(rows.indexOfFirst { it.section == label } + if (spacers) 1 else 0, getPositionForSection(index))
            }
            rows.forEachIndexed { position, row ->
                assertEquals(expected.indexOf(row.section), getSectionForPosition(position + if (spacers) 1 else 0))
            }
        }
    }
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun awaitMain(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            SystemClock.sleep(10)
        }
        fail("Timed out waiting for indexed list commit")
    }

    @Test fun scrollingAndSelectionKeepOldIndexesUntilReplacementCommits() = exercise(false)
    @Test fun spacerAdapterKeepsItsPositionOffsetsDuringReplacement() = exercise(true)

    private fun exercise(spacers: Boolean, backgroundPreparation: Boolean = false) {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context, IndexedAdapterTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as IndexedAdapterTestActivity
        val diff = BlockingDiff()
        var adapter: Adapter? = null
        val old = List(200) { Row(it, if (it < 100) "A" else "B") }
        val new = old.reversed().map { it.copy(id = it.id + 1_000, section = if (it.id >= 100) "C" else "D") }
        var committed = false
        try {
            main {
                adapter = Adapter(diff, spacers, backgroundPreparation).also { a ->
                    activity.recyclerView.adapter = a
                    a.configureWith(activity.recyclerView)
                    a.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
                        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = a.verifyPublishedState()
                        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = a.verifyPublishedState()
                        override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) = a.verifyPublishedState()
                        override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) = a.verifyPublishedState()
                    })
                    activity.recyclerView.seslSetFastScrollerEnabled(true)
                    a.submitList(old)
                }
            }
            awaitMain { adapter!!.currentList == old }
            main {
                adapter!!.toggleActionMode(true)
                diff.blockNext.set(true)
                adapter.submitList(new, Runnable { adapter!!.verifyPublishedState(); committed = true })
            }
            assertTrue(diff.started.await(5, TimeUnit.SECONDS))
            main {
                assertEquals(old, adapter!!.currentList)
                adapter.verifyPublishedState()
                activity.recyclerView.scrollToPosition(150)
                adapter.onToggleSelectAll(true)
                assertEquals(old.map(Row::id).toSet(), adapter!!.getSelectedIds())
            }
            diff.resume.countDown()
            awaitMain { committed }
            main {
                assertEquals(new, adapter!!.currentList)
                adapter.onToggleSelectAll(false)
                adapter.onToggleSelectAll(true)
                assertEquals(new.map(Row::id).toSet(), adapter!!.getSelectedIds())
                adapter.submitList(null, Runnable { adapter!!.verifyPublishedState() })
                assertTrue(adapter.currentList.isEmpty())
            }
        } finally {
            diff.resume.countDown()
            main { activity.finish() }
            awaitMain { activity.isDestroyed }
        }
    }

    @Test fun observerSubmissionWaitsForTheCurrentCommitToFinish() {
        main {
            val adapter = Adapter(BlockingDiff(), false)
            val events = mutableListOf<String>()
            adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
                override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                    adapter.verifyPublishedState()
                    events.add("insert")
                    adapter.submitList(null, Runnable { events.add("clear") })
                    assertEquals(listOf(Row(1, "A")), adapter.currentList)
                }
                override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) {
                    adapter.verifyPublishedState()
                    events.add("remove")
                }
            })
            adapter.submitList(listOf(Row(1, "A")), Runnable { events.add("initial") })
            assertEquals(listOf("insert", "initial", "remove", "clear"), events)
            assertTrue(adapter.currentList.isEmpty())
        }
    }

    @Test fun initialInsertAndNullClearRetainSynchronousCallbacks() {
        main {
            val adapter = Adapter(BlockingDiff(), false)
            var inserted = false
            adapter.submitList(listOf(Row(1, "A")), Runnable {
                adapter.verifyPublishedState()
                inserted = true
            })
            assertTrue(inserted)
            assertEquals(1, adapter.itemCount)
            var cleared = false
            adapter.submitList(null, Runnable {
                adapter.verifyPublishedState()
                cleared = true
            })
            assertTrue(cleared)
            assertEquals(0, adapter.itemCount)
        }
    }

    @Test fun diffPayloadAndSelectionPayloadReachAttachedViewHolders() {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.context, IndexedAdapterTestActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as IndexedAdapterTestActivity
        lateinit var adapter: Adapter
        var committed = false
        try {
            main {
                adapter = Adapter(BlockingDiff(), false)
                activity.recyclerView.itemAnimator = null
                activity.recyclerView.adapter = adapter
                adapter.configureWith(activity.recyclerView)
                adapter.submitList(listOf(Row(1, "A"), Row(2, "B")))
            }
            awaitMain { activity.recyclerView.findViewHolderForAdapterPosition(0) != null }
            main {
                adapter.submitList(listOf(Row(1, "C"), Row(2, "B")), Runnable {
                    adapter.verifyPublishedState()
                    committed = true
                })
            }
            awaitMain { committed && adapter.payloadBinds.contains("section") }
            main {
                val holder = activity.recyclerView.findViewHolderForAdapterPosition(0)!!
                assertEquals("C", (holder.itemView as TextView).text.toString())
                adapter.toggleActionMode(true)
                adapter.onToggleSelectAll(true)
            }
            awaitMain { adapter.payloadBinds.contains("selection") }
        } finally { main { activity.finish() }; awaitMain { activity.isDestroyed } }
    }

    @Test fun supersededDiffCannotReplaceIndexesOrRunItsCommitCallback() {
        val diff = BlockingDiff()
        lateinit var adapter: Adapter
        var initialCommitted = false
        var obsoleteCommitted = false
        var latestCommitted = false
        val original = listOf(Row(1, "A"), Row(2, "B"))
        try {
            main { adapter = Adapter(diff, false); adapter.submitList(original, Runnable { initialCommitted = true }) }
            awaitMain { initialCommitted }
            main {
                diff.blockNext.set(true)
                adapter.submitList(listOf(Row(3, "C")), Runnable { obsoleteCommitted = true })
            }
            assertTrue(diff.started.await(5, TimeUnit.SECONDS))
            main {
                adapter.submitList(listOf(Row(4, "D")), Runnable { latestCommitted = true })
                assertEquals(original, adapter.currentList)
                adapter.verifyPublishedState()
            }
            awaitMain { latestCommitted }
            diff.resume.countDown()
            instrumentation.waitForIdleSync()
            main {
                assertFalse(obsoleteCommitted)
                assertEquals(listOf(Row(4, "D")), adapter.currentList)
                adapter.verifyPublishedState()
            }
        } finally { diff.resume.countDown() }
    }

    @Test fun resubmittingCurrentInstanceCancelsPendingDiffAndKeepsSameInstanceCallbackSynchronous() {
        val diff = BlockingDiff()
        lateinit var adapter: Adapter
        var ready = false
        var obsolete = false
        val original = listOf(Row(1, "A"))
        try {
            main { adapter = Adapter(diff, false); adapter.submitList(original, Runnable { ready = true }) }
            awaitMain { ready }
            main {
                diff.blockNext.set(true)
                adapter.submitList(listOf(Row(2, "B")), Runnable { obsolete = true })
            }
            assertTrue(diff.started.await(5, TimeUnit.SECONDS))
            main {
                var callbackRan = false
                adapter.submitList(original, Runnable { callbackRan = true })
                assertTrue(callbackRan)
                assertEquals(original, adapter.currentList)
                adapter.verifyPublishedState()
            }
            diff.resume.countDown()
            instrumentation.waitForIdleSync()
            main { assertFalse(obsolete); adapter.verifyPublishedState() }
        } finally { diff.resume.countDown() }
    }

    @Test fun repeatedLabelsAndOutOfRangePositionsResolveToValidSections() {
        val indexer = SectionIndexerDelegate<String> { it }
        indexer.updateSections(listOf("A", "B", "A", "C"), false)
        assertArrayEquals(arrayOf("A", "B", "C"), indexer.sections)
        assertEquals(0, indexer.getSectionForPosition(2))
        assertEquals(2, indexer.getSectionForPosition(99))
        assertEquals(3, indexer.getPositionForSection(99))
        val external = indexer.sections
        external[0] = "Modified"
        assertEquals("A", indexer.sections[0])
    }

    @Test fun alphabeticSnapshotPreparationDoesNotReplacePublishedIndexes() {
        val indexer = SectionIndexerDelegate<String> { it }
        indexer.updateSections(listOf("Apple", "Banana"), true)
        val prepared = indexer.prepare(listOf("Cherry", "Date"), true)
        assertArrayEquals(arrayOf("A", "B"), indexer.sections)
        indexer.install(prepared)
        assertArrayEquals(arrayOf("C", "D"), indexer.sections)
        assertEquals(1, indexer.getSectionForPosition(1))
    }
    @Test fun backgroundPreparationKeepsSelectionAndObserverMetadataAligned() = exercise(false, true)

    @Test fun backgroundInitialPreparationDoesNotBlockMainAndSameInstanceCommitsAsynchronously() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        lateinit var adapter: Adapter
        var committed = false
        val rows = listOf(Row(1, "A"), Row(2, "B"))
        val extractions = java.util.concurrent.atomic.AtomicInteger()
        try {
            main {
                adapter = Adapter(BlockingDiff(), false, true) {
                    if (extractions.incrementAndGet() == 1) {
                        started.countDown()
                        check(release.await(5, TimeUnit.SECONDS))
                    }
                }
                adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
                    override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = adapter.verifyPublishedState()
                })
                adapter.submitList(rows, Runnable { adapter.verifyPublishedState(); committed = true })
                assertTrue(adapter.currentList.isEmpty())
                assertTrue(adapter.sections.isEmpty())
                assertFalse(committed)
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            main { assertTrue(adapter.currentList.isEmpty()) }
            release.countDown()
            awaitMain { committed }
            var resubmitted = false
            main {
                adapter.submitList(rows, Runnable {
                    assertEquals(Looper.getMainLooper(), Looper.myLooper())
                    adapter.verifyPublishedState()
                    resubmitted = true
                })
                assertFalse(resubmitted)
            }
            awaitMain { resubmitted }
            assertEquals(2, extractions.get())
        } finally { release.countDown() }
    }

    @Test fun supersededMetadataStopsExtractionAndCannotPublishOrRunCallback() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        lateinit var adapter: Adapter
        var ready = false
        var obsolete = false
        var latest = false
        val obsoleteExtractions = java.util.concurrent.atomic.AtomicInteger()
        try {
            main {
                adapter = Adapter(BlockingDiff(), false, true) { row ->
                    if (row.section == "obsolete") {
                        obsoleteExtractions.incrementAndGet()
                        started.countDown()
                        check(release.await(5, TimeUnit.SECONDS))
                    }
                }
                adapter.submitList(listOf(Row(1, "A")), Runnable { ready = true })
            }
            awaitMain { ready }
            main { adapter.submitList(List(100) { Row(it + 10, "obsolete") }, Runnable { obsolete = true }) }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            main {
                adapter.submitList(listOf(Row(2, "B")), Runnable { latest = true })
                adapter.verifyPublishedState()
            }
            awaitMain { latest }
            release.countDown()
            instrumentation.waitForIdleSync()
            main {
                assertFalse(obsolete)
                assertEquals(listOf(Row(2, "B")), adapter.currentList)
                adapter.verifyPublishedState()
            }
            assertEquals(1, obsoleteExtractions.get())
        } finally { release.countDown() }
    }

    @Test fun supersededSectionPreparationStopsInsideTheLoop() {
        val indexer = SectionIndexerDelegate<String> { it }
        indexer.updateSections(listOf("A", "B"), false)
        var checks = 0
        val prepared = indexer.prepare(List(1000) { "C" }, false) { ++checks < 5 }
        assertNull(prepared)
        assertEquals(5, checks)
        assertArrayEquals(arrayOf("A", "B"), indexer.sections)
    }

}
