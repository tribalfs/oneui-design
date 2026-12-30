package dev.oneuiproject.oneui.recyclerview.adapter.internal

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import androidx.collection.MutableScatterSet
import androidx.recyclerview.widget.AsyncDifferConfig
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import dev.oneuiproject.oneui.layout.ToolbarLayout.AllSelectorState
import dev.oneuiproject.oneui.recyclerview.model.AdapterItem
import dev.oneuiproject.oneui.recyclerview.util.MultiSelectorDelegate
import dev.oneuiproject.oneui.recyclerview.util.SectionIndexerDelegate

/** Coordinates prepared metadata with the built-in ListAdapter/AsyncListDiffer commit. */
internal class IndexedListUpdateCoordinator<T, SID>(
    private val labelExtractor: (T) -> CharSequence,
    private val selectableIdsProvider: (List<T>) -> List<SID>,
    private val useAlphabeticIndex: Boolean,
    private val onAllSelectorStateChanged: (AllSelectorState) -> Unit,
    onBlockActionMode: (() -> Unit)?,
    selectionIdProvider: ((RecyclerView, AdapterItem) -> SID)?,
    isSelectable: ((RecyclerView, AdapterItem) -> Boolean)?,
    selectionChangePayload: Any?,
    diffCallback: DiffUtil.ItemCallback<T>,
    private val prepareMetadataInBackground: Boolean = false
) {
    private class Prepared<T, SID>(
        val generation: Int,
        val source: List<T>?,
        val sections: SectionIndexerDelegate.Snapshot,
        val selectableIds: MutableScatterSet<SID>
    )

    val sections = SectionIndexerDelegate(labelExtractor)
    val selection = MultiSelectorDelegate(
        onAllSelectorStateChanged = { state ->
            if (publishing) pendingSelectionState = state else onAllSelectorStateChanged(state)
        },
        onBlockActionMode = onBlockActionMode,
        isSelectable = isSelectable ?: { _, _ -> true },
        getSelectionId = selectionIdProvider,
        selectionChangePayload = selectionChangePayload
    )

    private val handler = Handler(Looper.getMainLooper())
    private val worker = AsyncDifferConfig.Builder(diffCallback).build().backgroundThreadExecutor
    @Volatile private var generation = 0
    private var committedSource: List<T>? = null
    private var committedSections = SectionIndexerDelegate.Snapshot()
    private var scheduledDiff: Prepared<T, SID>? = null
    private val runningDiff = ThreadLocal<Prepared<T, SID>>()
    private var publishing = false
    private var pendingSelectionState: AllSelectorState? = null
    private val deferredSubmissions = ArrayDeque<() -> Unit>()

    // AsyncListDiffer still calculates and dispatches every row update, including payloads.
    // The executors carry the matching metadata alongside its normal diff runnable.
    @SuppressLint("RestrictedApi")
    val differConfig: AsyncDifferConfig<T> = AsyncDifferConfig.Builder(diffCallback)
        .setBackgroundThreadExecutor { command ->
            val prepared = checkNotNull(scheduledDiff)
            worker.execute {
                if (prepared.generation != generation) return@execute
                runningDiff.set(prepared)
                try { command.run() } finally { runningDiff.remove() }
            }
        }
        .setMainThreadExecutor { command ->
            val prepared = checkNotNull(runningDiff.get())
            handler.post {
                if (prepared.generation == generation) publish(prepared) { command.run() }
            }
        }
        .build()

    fun submitList(
        list: List<T>?,
        commitCallback: Runnable?,
        submitToDiffer: (List<T>?, Runnable) -> Unit
    ) {
        if (publishing) {
            deferredSubmissions.addLast { submitList(list, commitCallback, submitToDiffer) }
            return
        }
        val token = ++generation
        if (prepareMetadataInBackground && list != null) {
            val existingSections = committedSections.takeIf { list === committedSource }
            worker.execute {
                if (token != generation) return@execute
                val ids = selectableIdsProvider(list)
                if (token != generation) return@execute
                val selectableIds = prepareSelectableIds(ids) { token == generation } ?: return@execute
                val preparedSections = existingSections ?: run {
                    val labels = ArrayList<String>(list.size)
                    for (item in list) {
                        if (token != generation) return@execute
                        labels.add(labelExtractor(item).toString())
                    }
                    if (token != generation) return@execute
                    sections.prepare(labels, useAlphabeticIndex) { token == generation } ?: return@execute
                }
                if (token != generation) return@execute
                val prepared = Prepared(token, list, preparedSections, selectableIds)
                handler.post {
                    if (token == generation) submitPrepared(prepared, commitCallback, submitToDiffer)
                }
            }
            return
        }

        // Preserve provider threading in compatibility mode; snapshot before handing IDs to a worker.
        val ids = list?.let { selectableIdsProvider(it).toList() } ?: emptyList()

        if (token != generation) return
        if (list === committedSource || list.isNullOrEmpty()) {
            val prepared = Prepared(
                token,
                list,
                if (list.isNullOrEmpty()) SectionIndexerDelegate.Snapshot() else committedSections,
                prepareSelectableIds(ids)
            )
            submitPrepared(prepared, commitCallback, submitToDiffer)
            return
        }

        val labels = ArrayList<String>(list.size)
        for (item in list) {
            if (token != generation) return
            labels.add(labelExtractor(item).toString())
        }

        if (token != generation) return
        // Preserve ListAdapter's synchronous initial-insert contract in compatibility mode.
        if (committedSource == null) {
            val prepared = Prepared(
                token,
                list,
                sections.prepare(labels, useAlphabeticIndex),
                prepareSelectableIds(ids)
            )
            submitPrepared(prepared, commitCallback, submitToDiffer)
            return
        }

        worker.execute {
            if (token != generation) return@execute
            val selectableIds = prepareSelectableIds(ids) { token == generation } ?: return@execute
            if (token != generation) return@execute
            val prepared = Prepared(
                token,
                list,
                sections.prepare(labels, useAlphabeticIndex) { token == generation } ?: return@execute,
                selectableIds
            )
            handler.post {
                if (token == generation) submitPrepared(prepared, commitCallback, submitToDiffer)
            }
        }
    }

    private fun prepareSelectableIds(ids: List<SID>): MutableScatterSet<SID> =
        checkNotNull(prepareSelectableIds(ids) { true })

    private fun prepareSelectableIds(ids: List<SID>, isCurrent: () -> Boolean): MutableScatterSet<SID>? {
        if (!isCurrent()) return null
        val prepared = MutableScatterSet<SID>(ids.size)
        for (id in ids) {
            if (!isCurrent()) return null
            prepared.add(id)
        }
        return prepared.takeIf { isCurrent() }
    }

    private fun submitPrepared(
        prepared: Prepared<T, SID>,
        commitCallback: Runnable?,
        submitToDiffer: (List<T>?, Runnable) -> Unit
    ) {
        val commit = Runnable {
            committedSource = prepared.source
            committedSections = prepared.sections
            flushSelectionState()
            commitCallback?.run()
        }
        scheduledDiff = prepared
        try {
            // AsyncListDiffer handles initial insertion, null clears, and same-instance submissions
            // synchronously. Other submissions use the configured executor commit boundary above.
            if (committedSource == null || prepared.source == null || prepared.source === committedSource) {
                publish(prepared) { submitToDiffer(prepared.source, commit) }
            } else {
                submitToDiffer(prepared.source, commit)
            }
        } finally {
            scheduledDiff = null
        }
    }

    private inline fun publish(prepared: Prepared<T, SID>, applyRows: () -> Unit) {
        publishing = true
        try {
            sections.install(prepared.sections)
            selection.installSelectableIds(prepared.selectableIds)
            // No consumer selection callback runs until AsyncListDiffer has latched its new rows.
            applyRows()
        } finally {
            try {
                flushSelectionState()
            } finally {
                publishing = false
                while (deferredSubmissions.isNotEmpty()) deferredSubmissions.removeFirst().invoke()
            }
        }
    }

    private fun flushSelectionState() {
        val state = pendingSelectionState ?: return
        pendingSelectionState = null
        onAllSelectorStateChanged(state)
    }
}
