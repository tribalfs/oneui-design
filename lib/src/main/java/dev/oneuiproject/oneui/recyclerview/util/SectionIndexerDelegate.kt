package dev.oneuiproject.oneui.recyclerview.util

import android.icu.text.AlphabeticIndex
import android.widget.SectionIndexer
import androidx.appcompat.app.AppCompatDelegate
import dev.oneuiproject.oneui.recyclerview.adapter.IndexedSelectableListAdapter
import java.util.Locale


/**
 * Delegate class for implementing [SemSectionIndexer] in RecyclerView.Adapter instance
 * that accepts generic type of list items.
 *
 * ## Example usage:
 *```
 * class IconsAdapter() : RecyclerView.Adapter<IconsAdapter.ViewHolder>(),
 *     SemSectionIndexer<Int> by SectionIndexerDelegate(
 *        labelExtractor = {iconId -> getLabel(mContext, iconId)}){
 *
 *
 *   fun submitList(list: List<Icon>) {
 *       asyncListDiffer.submitList(list)
 *       //submit the same list to the delegate everytime a
 *       //new list is submitted to the adapter.
 *       updateSections(list, false)
 *   }
 *
 *   //rest of the adapter's implementations
 * }
 * ```
 * @param labelExtractor lambda function to be invoked to get the item's label.
 * This should directly return index chars for api level <24.
 *
 * @see IndexedSelectableListAdapter
 */
class SectionIndexerDelegate<T>(
    private val labelExtractor: (T) -> CharSequence
) : SemSectionIndexer<T> {

    internal class Snapshot(
        val sections: Array<String> = emptyArray(),
        val firstPositions: Map<String, Int> = emptyMap(),
        val positionToSectionIndex: IntArray = IntArray(0)
    )

    @Volatile private var snapshot = Snapshot()
    @Volatile private var cachedAlphabeticIndex: AlphabeticIndex.ImmutableIndex<Int>? = null

    override fun updateSections(list: List<T>, useAlphabeticIndex: Boolean) {
        install(prepare(list.map { labelExtractor(it).toString() }, useAlphabeticIndex))
    }

    /** Builds an isolated snapshot without changing the index currently used by the adapter. */
    internal fun prepare(labels: List<String>, useAlphabeticIndex: Boolean): Snapshot =
        checkNotNull(prepare(labels, useAlphabeticIndex) { true })

    /** Returns null as soon as a superseded preparation is detected. */
    internal fun prepare(labels: List<String>, useAlphabeticIndex: Boolean, isCurrent: () -> Boolean): Snapshot? {
        if (!isCurrent()) return null
        val firstPositions = LinkedHashMap<String, Int>()
        val sectionIndices = HashMap<String, Int>()
        val positions = IntArray(labels.size)
        val alphabeticIndex = if (labels.isNotEmpty() && useAlphabeticIndex) getAlphabeticIndex() else null

        labels.forEachIndexed { position, label ->
            if (!isCurrent()) return null
            val section = alphabeticIndex?.let { it.getBucket(it.getBucketIndex(label)).label } ?: label
            if (!firstPositions.containsKey(section)) {
                sectionIndices[section] = firstPositions.size
                firstPositions[section] = position
            }
            positions[position] = checkNotNull(sectionIndices[section])
        }

        if (!isCurrent()) return null
        return Snapshot(firstPositions.keys.toTypedArray(), firstPositions, positions)
    }

    internal fun install(prepared: Snapshot) {
        snapshot = prepared
    }

    private fun getAlphabeticIndex(): AlphabeticIndex.ImmutableIndex<Int> {
        cachedAlphabeticIndex?.let { return it }
        synchronized(this) {
            cachedAlphabeticIndex?.let { return it }
            val locales = AppCompatDelegate.getApplicationLocales()
            val primaryLocale = if (!locales.isEmpty) locales[0] else Locale.getDefault()
            val alphabeticIndexBuilder = AlphabeticIndex<Int>(primaryLocale)

            for (i in 0 until locales.size()) {
                locales[i]?.let { alphabeticIndexBuilder.addLabels(it) }
            }
            alphabeticIndexBuilder.addLabels(Locale.ENGLISH)
            val newIndex = alphabeticIndexBuilder.buildImmutableIndex()
            cachedAlphabeticIndex = newIndex
            return newIndex
        }
    }

    override fun getPositionForSection(sectionIndex: Int): Int {
        val current = snapshot
        val section = current.sections.getOrNull(sectionIndex)
        return section?.let { current.firstPositions[it] }
            ?: (current.positionToSectionIndex.size - 1).coerceAtLeast(0)
    }

    override fun getSectionForPosition(position: Int): Int {
        val current = snapshot
        return current.positionToSectionIndex.getOrNull(position)
            ?: (current.sections.size - 1).coerceAtLeast(0)
    }

    override fun getSections(): Array<String> = snapshot.sections.copyOf()

}

/**
 * An interface that extends [SectionIndexer] to provide additional functionality for managing
 * sections in a list, particularly for use with RecyclerView adapters.
 * This is designed to work with generic data types and introduces a method to update the sections dynamically.
 *
 * @param T The type of data items in the list that this indexer will manage.
 */
interface SemSectionIndexer<T> : SectionIndexer {
    /**
     * Updates the section indexer with a new or modified list of data items. This method should
     * be called every time the data set is updated.
     *
     * @param list The updated list of data items for the adapter.
     * @param useAlphabeticIndex Whether to generate index characters automatically using
     * [AlphabeticIndex]. This is applicable only for API level 24 and above. Defaults to `true`
     * for API level >= 24, and `false` for lower API levels.
     */
    fun updateSections(list: List<T>, useAlphabeticIndex: Boolean = true)
}