package dev.oneuiproject.oneui.recyclerview.adapter

import android.icu.text.AlphabeticIndex
import androidx.annotation.CallSuper
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout.AllSelectorState
import dev.oneuiproject.oneui.recyclerview.adapter.internal.IndexedListUpdateCoordinator
import dev.oneuiproject.oneui.recyclerview.ktx.doOnBlockMultiSelection
import dev.oneuiproject.oneui.recyclerview.model.AdapterItem
import dev.oneuiproject.oneui.recyclerview.util.MultiSelector
import dev.oneuiproject.oneui.recyclerview.util.MultiSelectorDelegate
import dev.oneuiproject.oneui.recyclerview.util.SectionIndexerDelegate
import dev.oneuiproject.oneui.recyclerview.util.SemSectionIndexer

/**
 * A [ListAdapter] with section indexing and multi-selection for OneUI RecyclerViews.
 *
 * Supports index-based fast scrolling ([RecyclerView.seslSetFastScrollerEnabled]), index tip labels
 * ([RecyclerView.seslSetIndexTipEnabled]), and multi-selection
 * ([RecyclerView.seslStartLongPressMultiSelection]). Section indexing is managed by
 * [SectionIndexerDelegate], and selection state by [MultiSelectorDelegate]. Call [configureWith]
 * after attaching the adapter to a RecyclerView to configure multi-selection.
 *
 * ### List updates and threading
 *
 * Call [submitList] on the main thread. By default, consumer-supplied label and selectable-ID
 * providers run on the submitting thread. For replacement lists, the library prepares section indexes in the
 * background, then uses [ListAdapter]'s built-in [AsyncListDiffer] to calculate and dispatch row
 * updates, including change payloads.
 *
 * The displayed list retains its existing section indexes and selectable IDs while a replacement
 * is being prepared. The replacement's metadata is installed on the main thread at the differ's
 * commit boundary, before RecyclerView update notifications. Observers, [onCurrentListChanged],
 * and commit callbacks therefore see the committed rows and their matching metadata.
 * [submitList] updates section indexes and selectable IDs automatically.
 *
 * By default, initial insertion, clearing with `null`, and resubmitting the committed list instance
 * retain [ListAdapter]'s synchronous behavior. Initial section construction also runs on the
 * submitting thread. Submissions made during update notifications or callbacks are deferred until
 * the current publication finishes.
 *
 * Enable `prepareMetadataInBackground` when both metadata providers read only immutable item
 * data and are safe to run on a worker. All nonnull submissions, including initial insertion and
 * same-instance resubmissions, then prepare asynchronously. Clearing with `null` stays synchronous.
 * Selection lookup construction is completed before publication; commit callbacks and row
 * notifications still run on main with matching metadata installed.
 *
 * A newer submission supersedes pending preparation or diff work. As with [ListAdapter], a
 * superseded submission's commit callback may not run. Submitted lists and their items must not
 * be mutated while in use; submit a new list to change the data.
 *
 * @param T The item type.
 * @param VH The [RecyclerView.ViewHolder] type.
 * @param SID The selection identifier type, such as `Long` or `String`.
 */
abstract class IndexedSelectableListAdapter<T, VH : RecyclerView.ViewHolder, SID> private constructor(
    private val coordinator: IndexedListUpdateCoordinator<T, SID>
) : ListAdapter<T, VH>(coordinator.differConfig),
    MultiSelector<SID> by coordinator.selection,
    SemSectionIndexer<T> by coordinator.sections {

    /**
     * Creates an adapter with providers for section labels and selection identifiers.
     *
     * @param indexLabelExtractor Returns an item's label for section indexing. Labels for a new
     * nonempty list are extracted on the submitting thread by default, or on a worker when
     * [prepareMetadataInBackground] is enabled.
     * With [useAlphabeticIndex] enabled, labels are mapped to alphabetic buckets; otherwise they
     * are used directly as section labels. A same-instance resubmission reuses committed sections.
     * @param onAllSelectorStateChanged Receives changes to [AllSelectorState]. During a list commit,
     * this callback runs after the new rows and selection metadata have been installed.
     * @param onBlockActionMode Called when S-Pen or mouse block selection activates action mode.
     * Use it to synchronize the action mode state of [ToolbarLayout].
     * @param selectableIdsProvider Returns the selectable identifiers for a submitted list. Called
     * on the submitting thread by default, or on a worker when [prepareMetadataInBackground] is
     * enabled, for each nonnull submission including same-instance submissions.
     * @param selectionIdProvider Returns an item's selection identifier. If omitted, the adapter
     * must provide [stable IDs][setHasStableIds], and [SID] must be `Long`.
     * @param isSelectable Determines whether an item can be selected. Defaults to allowing every
     * item. Handle null [AdapterItem.itemView] and `RecyclerView.NO_ID` because off-screen items
     * may be checked during [block selection][doOnBlockMultiSelection].
     * @param selectionChangePayload Payload used to rebind selection changes efficiently.
     * @param useAlphabeticIndex Whether to generate section labels using [AlphabeticIndex] on
     * API 24 and above. Defaults to `true`. On earlier APIs, extracted labels are used directly.
     * @param diffCallback Compares items and supplies change payloads to the built-in differ.
     * @param prepareMetadataInBackground Runs label and selectable-ID providers, section preparation,
     * and selection lookup construction on a worker for every nonnull submission. Providers must
     * be thread-safe and must not read views or mutable adapter state. Returned identifiers must
     * remain stable during preparation. Defaults to false to preserve existing callback threading.
     */
    @JvmOverloads
    constructor(
        indexLabelExtractor: (T) -> CharSequence,
        onAllSelectorStateChanged: (AllSelectorState) -> Unit,
        onBlockActionMode: (() -> Unit)? = null,
        selectableIdsProvider: (currentList: List<T>) -> List<SID>,
        selectionIdProvider: ((rv: RecyclerView, item: AdapterItem) -> SID)? = null,
        isSelectable: ((rv: RecyclerView, item: AdapterItem) -> Boolean)? = null,
        selectionChangePayload: Any? = null,
        useAlphabeticIndex: Boolean = true,
        diffCallback: DiffUtil.ItemCallback<T>,
        prepareMetadataInBackground: Boolean = false
    ) : this(IndexedListUpdateCoordinator(
        indexLabelExtractor, selectableIdsProvider, useAlphabeticIndex,
        onAllSelectorStateChanged, onBlockActionMode, selectionIdProvider,
        isSelectable, selectionChangePayload, diffCallback, prepareMetadataInBackground
    ))

    /**
     * Submits rows together with their section indexes and selectable identifiers.
     *
     * Call on the main thread. The previous list and its metadata remain active until the new list
     * commits. [commitCallback] runs after RecyclerView updates and [onCurrentListChanged], with
     * matching metadata already installed. It may not run if a newer submission supersedes this one.
     * See the class documentation for synchronous cases and submissions made during callbacks.
     *
     * @param list The new list, or `null` to clear the adapter. Do not mutate submitted data.
     * @param commitCallback Optional callback invoked when this submission commits.
     */
    @CallSuper
    override fun submitList(list: List<T>?, commitCallback: Runnable?) {
        submitIndexedList(list, commitCallback)
    }

    /**
     * Submits a list without a commit callback, using the same coordinated update behavior.
     * Call on the main thread; pass `null` to clear the adapter.
     */
    @CallSuper
    override fun submitList(list: List<T>?) {
        submitIndexedList(list, null)
    }

    private fun submitIndexedList(list: List<T>?, commitCallback: Runnable?) {
        coordinator.submitList(list, commitCallback) { submitted, committed ->
            super.submitList(submitted, committed)
        }
    }
}
