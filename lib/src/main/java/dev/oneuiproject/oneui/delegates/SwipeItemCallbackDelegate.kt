package dev.oneuiproject.oneui.delegates

import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.View
import android.view.View.LAYOUT_DIRECTION_RTL
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_DRAG
import androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_IDLE
import androidx.recyclerview.widget.ItemTouchHelper.ACTION_STATE_SWIPE
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.recyclerview.widget.SeslSwipeListAnimator


/**
 * A delegate class that extends [ItemTouchHelper.Callback] to handle swipe gestures on RecyclerView items.
 *
 * This class works in conjunction with [SeslSwipeListAnimator] and a [SwipeActionListener]
 * to provide swipe-to-action functionality for RecyclerView items. It manages the swipe states,
 * animations, and communicates swipe events to the [SwipeActionListener].
 *
 * @property seslSwipeListAnimator The animator responsible for swipe animations.
 * @property swipeActionCallback The listener for swipe actions.
 */
class SwipeItemCallbackDelegate(
    private val seslSwipeListAnimator: SeslSwipeListAnimator,
    private val swipeActionCallback: SwipeActionListener
) : ItemTouchHelper.Callback() {

    private var swipeItemView: View? = null
    private var isSwipeInProgress = false

    private var startX = 0f
    private var allowAction = false

    private val outlineClipper = ItemOutlineClipper()

    override fun onSelectedChanged(viewholder: ViewHolder?, actionState: Int) {
        super.onSelectedChanged(viewholder, actionState)

        if (viewholder != null) {
            when (actionState) {
                ACTION_STATE_SWIPE -> {
                    allowAction = true
                    if (isSwipeInProgress && swipeItemView != null) {
                        seslSwipeListAnimator.clearSwipeAnimation(swipeItemView!!)
                        swipeItemView!!.translationX = 0.0f
                        swipeItemView!!.setAlpha(1.0f)
                    }
                    swipeItemView = viewholder.itemView
                    isSwipeInProgress = true

                }
            }
        }
    }

    override fun onSwiped(viewholder: ViewHolder, direction: Int) {
        if (allowAction) {
            val state = if (startX > 0.0f) ACTION_STATE_IDLE else ACTION_STATE_SWIPE
            swipeActionCallback.onSwiped(viewholder.layoutPosition, direction, state)

            seslSwipeListAnimator.onSwiped(swipeItemView!!)
            isSwipeInProgress = false
        }
        allowAction = false
    }

    override fun clearView(
        recyclerView: RecyclerView,
        viewholder: ViewHolder
    ) {
        seslSwipeListAnimator.clearSwipeAnimation(swipeItemView!!)
        isSwipeInProgress = true
        super.clearView(recyclerView, viewholder)
        swipeActionCallback.onCleared()
    }

    override fun getAnimationDuration(
        recyclerView: RecyclerView,
        animationType: Int,
        animateDx: Float,
        animateDy: Float
    ): Long {
        return seslSwipeListAnimator.getAnimationDuration(recyclerView, animationType, animateDx, animateDy)
    }

    override fun getMovementFlags(
        recyclerView: RecyclerView,
        viewholder: ViewHolder
    ): Int {
        return makeFlag(ACTION_STATE_SWIPE,
            getSwipeDir(swipeActionCallback.isLeftSwipeEnabled(viewholder),
                swipeActionCallback.isRightSwipeEnabled(viewholder),
                recyclerView.layoutDirection == LAYOUT_DIRECTION_RTL)
        )
    }

    override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: ViewHolder,
        target: ViewHolder
    ): Boolean {
        return true
    }

    override fun onChildDraw(
        canvas: Canvas,
        recyclerView: RecyclerView,
        viewholder: ViewHolder,
        dX: Float,
        dY: Float,
        actionState: Int,
        isCurrentlyActive: Boolean
    ) {
        if (allowAction) {
            startX = dX
            val itemView = swipeItemView!!
            val saveCount = canvas.save()
            // The swipe overlay is drawn on the RecyclerView canvas, so the item's own
            // clipToOutline doesn't apply to it. Clip it to the item's outline instead.
            outlineClipper.clip(canvas, itemView)
            seslSwipeListAnimator.doMoveAction(canvas, itemView, dX, isCurrentlyActive)
            canvas.restoreToCount(saveCount)
        }
    }

    private fun getSwipeDir(isLeftSwipeEnabled: Boolean, isRightSwipeEnabled: Boolean, isRTL: Boolean): Int {
        var flags = 0
        if (isRightSwipeEnabled) {
            flags += if (isRTL) ItemTouchHelper.END else ItemTouchHelper.START
        }
        if (isLeftSwipeEnabled) {
            flags += if (isRTL) ItemTouchHelper.START else ItemTouchHelper.END
        }
        return flags
    }
}


/**
 * Clips a canvas to an item view's rounded outline. Swipe overlays are drawn on the
 * [RecyclerView] canvas, where the item's own `clipToOutline` doesn't apply.
 */
internal class ItemOutlineClipper {
    private val outline = Outline()
    private val outlineRect = Rect()
    private val clipRect = RectF()
    private val clipPath = Path()

    fun clip(canvas: Canvas, itemView: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        val provider = itemView.outlineProvider ?: return
        outline.setEmpty()
        provider.getOutline(itemView, outline)
        if (outline.isEmpty || !outline.getRect(outlineRect)) return
        clipRect.set(outlineRect)
        clipRect.offset(itemView.left.toFloat(), itemView.top.toFloat())
        clipPath.rewind()
        clipPath.addRoundRect(clipRect, outline.radius, outline.radius, Path.Direction.CW)
        canvas.clipPath(clipPath)
    }
}

/**
 * Listener interface for swipe actions handled by [SwipeItemCallbackDelegate].
 *
 * Reports swipe events per item and lets the app decide, per [ViewHolder],
 * which swipe directions are enabled.
 */
interface SwipeActionListener {
    /**
     * Called when a ViewHolder is swiped by the user.
     * If you are returning relative directions (START , END) from the getMovementFlags(RecyclerView, RecyclerView. ViewHolder) method, this method will also use relative directions. Otherwise, it will use absolute directions.
     * If you don't support swiping, this method will never be called.
     *
     * @param position The position returned by [RecyclerView.ViewHolder.getLayoutPosition]
     * @param swipeDirection One of [ItemTouchHelper.START], [ItemTouchHelper.END], [ItemTouchHelper.LEFT] or [ItemTouchHelper.RIGHT]
     * @param actionState One of [ACTION_STATE_IDLE], [ACTION_STATE_SWIPE] or [ACTION_STATE_DRAG].
     */
    fun onSwiped(position: Int, swipeDirection: Int, actionState: Int): Boolean

    /**
     * Specify if swiping left-to-right is enabled for this item viewHolder
     * @param viewHolder The [RecyclerView.ViewHolder] of the recyclerview item
     */
    fun isLeftSwipeEnabled(viewHolder: ViewHolder): Boolean
    /**
     * Specify if swiping right-to-left is enabled for this item viewHolder
     * @param viewHolder The [RecyclerView.ViewHolder] of the recyclerview item
     */
    fun isRightSwipeEnabled(viewHolder: ViewHolder): Boolean

    /**
     * Called when the swiped item view has been cleared and its swipe
     * animation finished, i.e. the item is back to its resting state.
     */
    fun onCleared()
}