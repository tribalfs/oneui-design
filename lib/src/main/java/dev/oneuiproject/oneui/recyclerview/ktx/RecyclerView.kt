@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.recyclerview.ktx

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import android.widget.SectionIndexer
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.FloatRange
import androidx.annotation.Px
import androidx.appcompat.content.res.AppCompatResources
import androidx.collection.MutableScatterSet
import androidx.core.graphics.toColorInt
import androidx.core.view.doOnLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.NO_ID
import androidx.recyclerview.widget.RecyclerView.NO_POSITION
import dev.oneuiproject.oneui.recyclerview.model.AdapterItem
import androidx.recyclerview.widget.RecyclerView.OnScrollListener
import androidx.recyclerview.widget.RecyclerView.SCROLL_STATE_DRAGGING
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.recyclerview.widget.SeslSwipeListAnimator
import androidx.recyclerview.widget.SeslSwipeListAnimator.SwipeConfiguration
import dev.oneuiproject.oneui.delegates.ItemOutlineClipper
import dev.oneuiproject.oneui.delegates.SwipeActionListener
import dev.oneuiproject.oneui.delegates.SwipeItemCallbackDelegate
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.activity
import dev.oneuiproject.oneui.ktx.doOnAttachedStateChanged
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.hideSoftInput
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.recyclerview.model.FastScrollerAppBarBinding
import dev.oneuiproject.oneui.utils.internal.areAnimatorsEnabledCompat
import kotlin.math.max
import kotlin.math.min

/**
 * Registers a long-press multi-selection listener.
 *
 * @param onStarted Function called when a long multi-selection session has [started][RecyclerView.seslStartLongPressMultiSelection].
 *
 * @param onItemSelected Function called when a `selectable` [item][AdapterItem] is selected.
 *
 * @param onEnded Function called when the current long-press multi-selection has ended.
 *
 * @param isSelectable Function use to check if an [item][AdapterItem] is allowed to be selected.
 * [onItemSelected] will only be  invoked for an item when this returns true.
 * This by default always returns `true`.
 */
inline fun RecyclerView.doOnLongPressMultiSelection(
    crossinline onStarted: () -> Unit,
    crossinline onItemSelected: (selectedItem: AdapterItem) -> Unit,
    crossinline onEnded: () -> Unit,
    crossinline isSelectable: (RecyclerView, item: AdapterItem) -> Boolean =
        {_, _ -> true }
) {
    seslSetLongPressMultiSelectionListener(
        object : RecyclerView.SeslLongPressMultiSelectionListener {

            override fun onItemSelected(
                view: RecyclerView,
                child: View,
                position: Int,
                id: Long
            ) {
                val item = AdapterItem(child, position, id)
                if (!isSelectable(view, item)) return
                onItemSelected.invoke(item)
            }

            override fun onLongPressMultiSelectionStarted(x: Int, y: Int) {
                onStarted.invoke()
                val child = findChildViewUnder(x.toFloat(), y.toFloat())
                if (child != null) {
                    val position = getChildAdapterPosition(child)
                    val itemId = getChildItemId(child)
                    val item = AdapterItem(child, position, itemId)
                    if (!isSelectable(this@doOnLongPressMultiSelection, item)) return
                    onItemSelected.invoke(item)
                }
            }

            override fun onLongPressMultiSelectionEnded(x: Int, y: Int) {
                onEnded.invoke()
            }
        })
}


/**
 * Registers a multi-selection listener for block selection started by an S-Pen or mouse input.
 *
 * @param onStarted Lambda to be invoked when block selection has started.
 *
 * @param onCompleted Lambda to be invoked when block selection has completed.
 * This includes the resulting `selectedItems` parameter - the set of [items][AdapterItem] selected
 * after filtering out those which are not allowed to be selected.
 *
 * **Note**: The start and end positions are inclusive and can be the same
 * or different (which one is larger depends on the direction of the selection).
 *
 * @param isSelectable Lambda to be invoked to check if an [item][AdapterItem] is
 * allowed to be selected. Default always returns `true`.
 *
 * - **Important note**: during block selection, some items may be off-screen so their child view can be null.
 * In such cases, AdapterItem.itemView is null and the computed id will be RecyclerView.NO_ID.
 * If your isSelectable logic relies on a stable id or a non-null view, account for these cases accordingly.
 */
inline fun RecyclerView.doOnBlockMultiSelection(
    crossinline onStarted: () -> Unit,
    crossinline onCompleted: (selectedItems: Set<AdapterItem>) -> Unit,
    crossinline isSelectable: (RecyclerView, AdapterItem) -> Boolean = { _, _ -> true },
) {
    seslSetOnMultiSelectedListener(
        object : RecyclerView.SeslOnMultiSelectedListener {

            private var startPosition: Int = NO_POSITION
            private var endPosition: Int = NO_POSITION

            override fun onMultiSelectStart(startX: Int, startY: Int) {
                val fStartX = startX.toFloat()
                val fStartY = startY.toFloat()
                val child = findChildViewUnder(fStartX, fStartY)
                    ?: seslFindNearChildViewUnder(fStartX, fStartY) ?: return
                startPosition = getChildLayoutPosition(child)
                onStarted()
            }

            override fun onMultiSelectStop(endX: Int, endY: Int) {
                val fEndX = endX.toFloat()
                val fEndY = endY.toFloat()
                val child = findChildViewUnder(fEndX, fEndY)
                    ?: seslFindNearChildViewUnder(fEndX, fEndY) ?: return
                endPosition = getChildLayoutPosition(child)
                onCompleted.invoke(getSelectedItems())
            }

            override fun onMultiSelected(
                view: RecyclerView,
                child: View?,
                position: Int,
                id: Long
            ) {} //not implemented in sesl recyclerview

            private fun getSelectedItems(): Set<AdapterItem> {
                val top = min(startPosition, endPosition).coerceAtLeast(0)
                val bottom = max(startPosition, endPosition).coerceAtMost(adapter!!.itemCount - 1)
                val selectedItems = MutableScatterSet<AdapterItem>(bottom - top + 1)

                if (getLayoutManager() is GridLayoutManager) {
                    val glm = getLayoutManager() as GridLayoutManager?
                    val spanCount = glm!!.getSpanCount()
                    val adapterCount = adapter?.getItemCount() ?: 0

                    if (spanCount <= 0 || adapterCount <= 0 ) {
                        // Nothing to do
                    } else {
                        // Compute logical (row, col) for both corners.
                        val startRow: Int = top / spanCount
                        val startCol: Int = top % spanCount
                        val endRow: Int = bottom / spanCount
                        val endCol: Int = bottom % spanCount

                        val minRow = min(startRow, endRow)
                        val maxRow = max(startRow, endRow)
                        val minCol = min(startCol, endCol)
                        val maxCol = max(startCol, endCol)

                        // Build the full rectangle in row/col space, including off-screen positions.
                        // Support custom span sizes via SpanSizeLookup by iterating logical rows
                        // and mapping to adapter positions whose (row, col) fall within bounds.
                        val spanLookup = glm.spanSizeLookup
                        var currentPos = 0
                        var currentRow = 0
                        while (currentPos < adapterCount && currentRow <= maxRow) {
                            // compute columns for the current row by simulating span accumulation
                            var usedSpan = 0
                            var col = 0
                            while (currentPos < adapterCount && usedSpan < spanCount) {
                                val itemSpan = spanLookup.getSpanSize(currentPos).coerceAtLeast(1)
                                val startsNewRow = usedSpan + itemSpan > spanCount
                                if (startsNewRow) {
                                    // move to next row
                                    break
                                }

                                if (currentRow in minRow..maxRow && col in minCol..maxCol) {
                                    val pos = currentPos
                                    val child = findViewHolderForLayoutPosition(pos)?.itemView
                                    val item = AdapterItem(child, pos, child?.let { getChildItemId(it) } ?: NO_ID)
                                    if (isSelectable(this@doOnBlockMultiSelection, item)) {
                                        selectedItems.add(item)
                                    }
                                }

                                usedSpan += itemSpan
                                col++
                                currentPos++
                            }
                            // if row not fully filled but next item doesn't fit, keep same position but advance row
                            if (currentPos < adapterCount) {
                                // if we broke due to overflow, keep position; else we're at end of row already
                                // advance to next row boundary if not already at boundary
                                while (currentPos < adapterCount && spanLookup.getSpanSize(currentPos) > spanCount) {
                                    // guard against invalid span sizes; skip
                                    currentPos++
                                }
                            }
                            currentRow++
                        }
                    }
                } else {
                    for (pos in top until  bottom + 1) {
                        val child = findViewHolderForLayoutPosition(pos)?.itemView
                        val item = AdapterItem(child, pos, child?.let {getChildItemId(it)} ?: NO_ID)
                        if (isSelectable(this@doOnBlockMultiSelection, item)) {
                            selectedItems.add(item)
                        }
                    }
                }
                return selectedItems.asSet()
            }
        }
    )
}

/**
 * Enables core Samsung OneUI (SESL) features and extensions on this [RecyclerView].
 *
 * @param fillBottom Whether to enable filling empty space at the bottom of the list. Default is `true`.
 * @param lastRoundedCorner Whether to enable rounded bottom corners on the last list item. Default is `true`.
 * @param fastScrollerEnabled Whether to enable the SESL fast scroller. Default is `true`.
 * @param fastScrollerTopPadding Additional top padding for the fast scroller in pixels. Default is `0`.
 * @param fastScrollerBottomPadding Additional bottom padding for the fast scroller in pixels. Default is `0`.
 * @param showFastScrollerOnlyOnHiddenAppBar Whether to show the fast scroller only while the associated
 * app bar is hidden. Lists without an app bar always show it. Default is `true`.
 * @param goToTopEnabled Whether to enable the "go to top" button when scrolling down. Default is `true`.
 * @param smoothScrollEnabled Whether to enable smooth scrolling for fast scroller or "go to top" actions. Default is `true`.
 * @param indexTipEnabled Whether to display index tip popups during fast scrolling.
 * Defaults to `true` if [adapter][RecyclerView.getAdapter] implements [SectionIndexer], `false` otherwise.
 * @param indexTipTopPadding Additional top padding offset for the index tip popup in pixels. Default is `0`.
 * @param fillHorizontalPadding Whether to enable horizontal padding filling behavior. Default is `true`.
 */
@JvmOverloads
inline fun RecyclerView.enableCoreSeslFeatures(
    fillBottom: Boolean = true,
    lastRoundedCorner: Boolean = true,
    fastScrollerEnabled: Boolean = true,
    fastScrollerTopPadding: Int = 0,
    fastScrollerBottomPadding: Int = 0,
    showFastScrollerOnlyOnHiddenAppBar: Boolean = true,
    goToTopEnabled: Boolean = true,
    smoothScrollEnabled: Boolean = true,
    indexTipEnabled: Boolean = adapter is SectionIndexer,
    indexTipTopPadding: Int = 0,
    fillHorizontalPadding: Boolean = true
) {
    if (fillBottom) seslSetFillBottomEnabled(true)
    // This is already enabled by default
    if (!lastRoundedCorner) seslSetLastRoundedCorner(false)
    if (fastScrollerEnabled) {
        // The fast scroller is the vertical scroll affordance and drag target.
        seslSetFastScrollerEnabled(true)
        showFastScrollerOnlyOnHiddenAppBar(showFastScrollerOnlyOnHiddenAppBar)
        isVerticalScrollBarEnabled = false
    } else {
        showFastScrollerOnlyOnHiddenAppBar(false)
        seslSetFastScrollerEnabled(false)
    }
    if (goToTopEnabled) seslSetGoToTopEnabled(true)
    if (smoothScrollEnabled) seslSetSmoothScrollEnabled(true)
    if (indexTipEnabled) seslSetIndexTipEnabled(true, indexTipTopPadding)
    if (fillHorizontalPadding) seslSetFillHorizontalPaddingEnabled(true)
    seslSetFastScrollerAdditionalPadding(fastScrollerTopPadding, fastScrollerBottomPadding)
}

/**
* Show the fast scroller only while the app bar is on hidden state.
* The app bar is resolved on attachment from the nearest [ToolbarLayout], or the
* root view's toolbar app bar for navigation content outside the toolbar.
* Without an app bar, the fast scroller stays shown.
*
* @param enabled Whether to enable or disable hiding fast scroller when app bar is expanded.
*/
@PublishedApi
internal fun RecyclerView.showFastScrollerOnlyOnHiddenAppBar(enabled: Boolean = true) {
    val previous = getTag(R.id.tag_rv_fast_scroller_app_bar) as? FastScrollerAppBarBinding
    previous?.dispose()
    if (enabled) {
        val binding = FastScrollerAppBarBinding(this)
        setTag(R.id.tag_rv_fast_scroller_app_bar, binding)
        binding.start()
    }
}

/**
 * Configures swipe animation functionality for a [RecyclerView] using Samsung's SESL Swipe List Animator.
 *
 * @param leftToRightLabel Text label to display when swiping items from left to right. Default is an empty string.
 * @param rightToLeftLabel Text label to display when swiping items from right to left. Default is an empty string.
 * @param leftToRightColor Color of the swipe indicator for left-to-right swipe. Default is unset (-1).
 * @param rightToLeftColor Color of the swipe indicator for right-to-left swipe. Default is unset (-1).
 * @param leftToRightDrawableRes Drawable resource ID for the swipe indicator icon when swiping from left to right. Default is null.
 * @param rightToLeftDrawableRes Drawable resource ID for the swipe indicator icon when swiping from right to left. Default is null.
 * @param drawablePadding Padding between the swipe indicator icon and the swipe label text. Default is 20dp converted to pixels.
 * @param textColor Color of the swipe label text. Default is unset (-1).
 * @param onSwiped Lambda function to be invoked when an item is swiped. Return true to dismiss the item, false to cancel. Receives position, direction, and action state.
 * @param isLeftSwipeEnabled Lambda function to determine if left swipe is enabled for a specific view holder. Default always returns true.
 * @param isRightSwipeEnabled Lambda function to determine if right swipe is enabled for a specific view holder. Default always returns true.
 */
inline fun RecyclerView.configureItemSwipeAnimator(
    leftToRightLabel: String = "",
    rightToLeftLabel: String = "",
    @ColorInt
    leftToRightColor: Int = -1,//UNSET_VALUE
    @ColorInt
    rightToLeftColor: Int = -1,
    @DrawableRes
    leftToRightDrawableRes: Int? = null,
    @DrawableRes
    rightToLeftDrawableRes: Int? = null,
    @Px
    drawablePadding: Int = 20.dpToPx(resources),
    @ColorInt
    textColor: Int = -1,
    crossinline onSwiped: (position: Int, direction: Int, actionState: Int) -> Boolean,
    crossinline onCleared: () -> Unit = {},
    crossinline isLeftSwipeEnabled: (viewHolder: ViewHolder) -> Boolean = { true },
    crossinline isRightSwipeEnabled: (viewHolder: ViewHolder) -> Boolean = { true }
): ItemTouchHelper {

    val context = context
    val swipeConfiguration = SwipeConfiguration().apply sc@{
        textLeftToRight = leftToRightLabel
        textRightToLeft = rightToLeftLabel
        this@sc.drawablePadding = drawablePadding
        this@sc.textColor = textColor
        colorLeftToRight = leftToRightColor
        colorRightToLeft = rightToLeftColor
        drawableLeftToRight = leftToRightDrawableRes?.let {
            AppCompatResources.getDrawable(context, it)?.apply {
                mutate()
                setTint("#CCFAFAFF".toColorInt())
                setBounds(0, 0, intrinsicWidth, intrinsicHeight)
            }
        }
        drawableRightToLeft = rightToLeftDrawableRes?.let {
            AppCompatResources.getDrawable(context, it)?.apply {
                mutate()
                setTint("#CCFAFAFF".toColorInt())
                setBounds(0, 0, intrinsicWidth, intrinsicHeight)
            }
        }
    }

    val seslSwipeListAnimator = SeslSwipeListAnimator(this, context).apply {
        setSwipeConfiguration(swipeConfiguration)
    }
    setTag(R.id.tag_rv_swipe_list_animator, seslSwipeListAnimator)

    val swipeActionListener = object : SwipeActionListener {
        override fun isLeftSwipeEnabled(viewHolder: ViewHolder): Boolean {
            return isLeftSwipeEnabled.invoke(viewHolder)
        }

        override fun isRightSwipeEnabled(viewHolder: ViewHolder): Boolean {
            return isRightSwipeEnabled.invoke(viewHolder)
        }

        override fun onCleared() {
            onCleared()
        }

        override fun onSwiped(
            position: Int,
            swipeDirection: Int,
            actionState: Int
        ): Boolean {
            return onSwiped.invoke(position, swipeDirection, actionState)
        }
    }

    return ItemTouchHelper(
        SwipeItemCallbackDelegate(
            seslSwipeListAnimator,
            swipeActionListener
        )
    ).apply {
        attachToRecyclerView(this@configureItemSwipeAnimator)
    }
}

/**
 * Plays a one-shot demo of the swipe actions configured with [configureItemSwipeAnimator]
 * on the item at [position]: the item slides partway to reveal the left-to-right action,
 * springs back, then does the same for the right-to-left action.
 *
 * Drawing goes through the same [SeslSwipeListAnimator] used for real swipes, so the hint
 * looks identical to a user swipe. It is cancelled when the user touches the list or when
 * this [RecyclerView] is detached.
 *
 * @param position Layout position of the item to animate. It must be laid out.
 * @param peekFraction Fraction of the item width to slide in each direction.
 * @param leftToRight Whether to demo the left-to-right swipe.
 * @param rightToLeft Whether to demo the right-to-left swipe.
 * @param onEnd Invoked once when the hint ends or is cancelled.
 * @return The running [Animator], or null if nothing was played: [configureItemSwipeAnimator]
 * was not called, the item is not laid out, or animators are disabled.
 */
fun RecyclerView.playItemSwipeHint(
    position: Int,
    @FloatRange(from = 0.0, to = 1.0) peekFraction: Float = 0.3f,
    leftToRight: Boolean = true,
    rightToLeft: Boolean = true,
    onEnd: () -> Unit = {}
): Animator? {
    val swipeAnimator = getTag(R.id.tag_rv_swipe_list_animator) as? SeslSwipeListAnimator ?: return null
    val itemView = findViewHolderForLayoutPosition(position)?.itemView ?: return null
    if (!context.areAnimatorsEnabledCompat() || itemView.width == 0 || (!leftToRight && !rightToLeft)) return null

    val peek = itemView.width * peekFraction
    // (target dX, duration ms) segments; positive dX is a left-to-right swipe.
    val segments = buildList {
        if (leftToRight) {
            add(peek to 400L); add(0f to 350L)
        }
        if (leftToRight && rightToLeft) add(0f to 450L)
        if (rightToLeft) {
            add(-peek to 400L); add(0f to 350L)
        }
    }
    val interpolator = PathInterpolator(0.22f, 0.25f, 0f, 1f)
    var currentDx = 0f

    val outlineClipper = ItemOutlineClipper()
    val decoration = object : RecyclerView.ItemDecoration() {
        override fun onDraw(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            val saveCount = c.save()
            outlineClipper.clip(c, itemView)
            swipeAnimator.doMoveAction(c, itemView, currentDx, true)
            c.restoreToCount(saveCount)
        }
    }

    val animator = ValueAnimator.ofFloat(0f, segments.sumOf { it.second }.toFloat()).apply {
        duration = segments.sumOf { it.second }
        this.interpolator = LinearInterpolator()
        addUpdateListener {
            var elapsed = it.animatedValue as Float
            var fromDx = 0f
            for ((toDx, segDuration) in segments) {
                if (elapsed <= segDuration) {
                    currentDx = fromDx + (toDx - fromDx) * interpolator.getInterpolation(elapsed / segDuration)
                    break
                }
                elapsed -= segDuration
                fromDx = toDx
                currentDx = toDx
            }
            invalidate()
        }
    }

    val touchListener = object : RecyclerView.SimpleOnItemTouchListener() {
        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            // Cancel outside of touch dispatch: cleanup removes this listener.
            if (e.actionMasked == MotionEvent.ACTION_DOWN) post { animator.cancel() }
            return false
        }
    }
    val detachListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) = animator.cancel()
    }

    animator.addListener(object : AnimatorListenerAdapter() {
        private var done = false
        override fun onAnimationCancel(animation: Animator) = onAnimationEnd(animation)
        override fun onAnimationEnd(animation: Animator) {
            if (done) return
            done = true
            removeItemDecoration(decoration)
            removeOnItemTouchListener(touchListener)
            removeOnAttachStateChangeListener(detachListener)
            swipeAnimator.clearSwipeAnimation(itemView)
            itemView.alpha = 1f
            invalidate()
            onEnd()
        }
    })

    addItemDecoration(decoration)
    addOnItemTouchListener(touchListener)
    addOnAttachStateChangeListener(detachListener)
    animator.start()
    return animator
}

/**
 * Hides soft input if showing when this [RecyclerView] is scrolled
 * and optionally clear  focus on the text input view.
 */
@JvmOverloads
fun RecyclerView.hideSoftInputOnScroll(clearFocus: Boolean = true) {
    class HideOnScrollListener(
        private val activity: Activity,
        val clearFocus: Boolean
    ) : OnScrollListener() {
        override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
            if (newState == SCROLL_STATE_DRAGGING) {
                activity.hideSoftInput(clearFocus, windowToken)
            }
        }
    }

    (getTag(R.id.tag_rv_hide_soft_input) as? HideOnScrollListener)?.let {
        if (it.clearFocus == clearFocus) return@hideSoftInputOnScroll
        removeOnScrollListener(it)
    }

    // Ensure is laid out
    doOnLayout {
        val scrollListener = HideOnScrollListener(context.activity!!, clearFocus)
        setTag(R.id.tag_rv_hide_soft_input, scrollListener)
        addOnScrollListener(scrollListener)

        doOnAttachedStateChanged { _, isAttached ->
            if (isAttached) {
                addOnScrollListener(scrollListener)
            } else {
                removeOnScrollListener(scrollListener)
            }
        }
    }
}

/** Sets the same extra top and bottom padding, in pixels, for the fast scroller track. */
inline fun RecyclerView.seslSetFastScrollerAdditionalPadding(verticalPadding: Int) {
    seslSetFastScrollerAdditionalPadding(verticalPadding, verticalPadding)
}
