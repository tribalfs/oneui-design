package dev.oneuiproject.oneui.utils

import androidx.annotation.CallSuper
import androidx.appcompat.widget.SeslIndicator
import androidx.core.view.updateLayoutParams
import dev.oneuiproject.oneui.design.R
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import dev.oneuiproject.oneui.ktx.blockHoverScroll
import dev.oneuiproject.oneui.ktx.disablePenSelection
import dev.oneuiproject.oneui.ktx.disableSeslRecoil

/**
 * Wires a [ViewPager2] to a [SeslIndicator] so the indicator dots stay in sync
 * with the pager automatically.
 *
 * The helper registers itself as a lifecycle observer on the given
 * [lifecycleOwner] and unregisters its pager callback when the owner is
 * destroyed, so no manual cleanup is needed. It also keeps the pager height
 * sized to the tallest page and lets indicator dot taps switch pages.
 *
 * @param lifecycleOwner Lifecycle used to auto-unregister the pager callback.
 * @param indicator The [SeslIndicator] showing the page dots.
 * @param viewPager2 The [ViewPager2] being tracked.
 * @param adapter The [DotViewPagerAdapter] backing [viewPager2]; its item count
 *                drives the number of indicator dots.
 */
class DottedViewPagerHelper<T: Any, VH: RecyclerView.ViewHolder>(
    lifecycleOwner: LifecycleOwner,
    private val indicator: SeslIndicator,
    private val viewPager2: ViewPager2,
    private val adapter: DotViewPagerAdapter<T, VH>
) : DefaultLifecycleObserver {

    companion object{
        /** Position reported when no page is selected. */
        const val NO_POSITION = -1
    }

    init {
        viewPager2.apply {
            disableSeslRecoil()
            blockHoverScroll()
            disablePenSelection()
        }
    }

    private var pagerMaxItemHeight: Int = 0

    private val pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
        override fun onPageSelected(position: Int) {
            indicator.selectedPosition = position
        }

        override fun onPageScrolled(
            position: Int,
            positionOffset: Float,
            positionOffsetPixels: Int
        ) {
            indicator.selectedPosition = position
        }
    }

    private val itemMeasured: (Int, Int) -> Unit = { _, newHeight ->
        if (newHeight > pagerMaxItemHeight) {
            pagerMaxItemHeight = newHeight
            viewPager2.updateLayoutParams { height = pagerMaxItemHeight }
        }
    }
    private val itemCountChanged: (Int) -> Unit = { updateIndicators(it) }

    init {
        viewPager2.setTag(R.id.tag_dotted_viewpager_helper, this)
        indicator.setTag(R.id.tag_dotted_viewpager_helper, this)
        viewPager2.registerOnPageChangeCallback(pageChangeCallback)
        indicator.setOnItemClickListener { _, i -> viewPager2.setCurrentItem(i, true) }
        adapter.onItemMeasured = itemMeasured
        adapter.onItemCountChanged = itemCountChanged
        viewPager2.adapter = adapter
        updateIndicators(adapter.itemCount)
        lifecycleOwner.lifecycle.addObserver(this)
        if (lifecycleOwner.lifecycle.currentState == androidx.lifecycle.Lifecycle.State.DESTROYED) {
            onDestroy(lifecycleOwner)
        }
    }

    /**
     * @return The position of the current selected tab or [NO_POSITION] when nothing is selected
     *
     * @see SeslIndicator.selectedPosition
     */
    val selectedPosition get() = indicator.selectedPosition

    private fun updateIndicators(count: Int) {
        val currentSize = indicator.size
        when {
            currentSize == count -> Unit
            currentSize > count -> {
                for (i in (currentSize - 1) downTo count) {
                    indicator.removeIndicator(i)
                }
            }
            else -> repeat(count - currentSize) { indicator.addIndicator() }
        }

        if (count > 0) {
            indicator.selectedPosition =
                if (indicator.selectedPosition == NO_POSITION) 0
                else indicator.selectedPosition.coerceAtMost(count - 1)
        } else {
            indicator.selectedPosition = NO_POSITION
        }
    }

    @CallSuper
    override fun onDestroy(owner: LifecycleOwner) {
        viewPager2.unregisterOnPageChangeCallback(pageChangeCallback)
        if (adapter.onItemMeasured === itemMeasured) adapter.onItemMeasured = null
        if (adapter.onItemCountChanged === itemCountChanged) adapter.onItemCountChanged = null
        if (indicator.getTag(R.id.tag_dotted_viewpager_helper) === this) {
            indicator.setOnItemClickListener { _, _ -> }
            indicator.setTag(R.id.tag_dotted_viewpager_helper, null)
        }
        if (viewPager2.getTag(R.id.tag_dotted_viewpager_helper) === this) {
            if (viewPager2.adapter === adapter) viewPager2.adapter = null
            viewPager2.setTag(R.id.tag_dotted_viewpager_helper, null)
        }
        owner.lifecycle.removeObserver(this)
    }

    /**
     * Enables or disables the interaction with the [ViewPager2].
     *
     * @param enabled If `true`, enables interaction; if `false`, disables interaction.
     */
    fun setInteractionEnabled(enabled: Boolean) {
        this@DottedViewPagerHelper.indicator.isEnabled = enabled
        viewPager2.isUserInputEnabled = enabled
    }
}

/**
 * Base [RecyclerView.Adapter] for pages in a [DottedViewPagerHelper]-managed
 * [ViewPager2].
 *
 * Subclasses supply pages from [currentList] via [setData]; the adapter reports
 * item-count changes back to the helper so the indicator dots stay in sync.
 */
abstract class DotViewPagerAdapter<T: Any, VH: RecyclerView.ViewHolder>()
: RecyclerView.Adapter<VH>() {

    /** The pages currently shown. Replace it with [setData]. */
    var currentList: List<T> = emptyList()
        private set

    internal var onItemMeasured: ((position: Int, height: Int) -> Unit)? = null
    internal var onItemCountChanged: ((count: Int) -> Unit)? = null

    /**
     * Replaces the current page list with [newList] and notifies the indicator
     * of the new item count. No-op if the list is unchanged.
     */
    @CallSuper
    open fun setData(newList: List<T>){
        if (this.currentList == newList) return
        val previous = currentList
        currentList = newList
        val commonCount = minOf(previous.size, newList.size)
        when {
            newList.size > previous.size -> notifyItemRangeInserted(previous.size, newList.size - previous.size)
            newList.size < previous.size -> notifyItemRangeRemoved(newList.size, previous.size - newList.size)
        }
        // Pages are positional: replace changed common slots without rebinding unchanged pages.
        var changedStart = -1
        for (position in 0 until commonCount) {
            if (previous[position] != newList[position]) {
                if (changedStart == -1) changedStart = position
            } else if (changedStart != -1) {
                notifyItemRangeChanged(changedStart, position - changedStart)
                changedStart = -1
            }
        }
        if (changedStart != -1) notifyItemRangeChanged(changedStart, commonCount - changedStart)
        if (previous.size != newList.size) onItemCountChanged?.invoke(newList.size)
    }

    @CallSuper
    override fun getItemCount(): Int = currentList.size
}