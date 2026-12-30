package dev.oneuiproject.oneui.delegates

import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SeslSwipeListAnimator
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import dev.oneuiproject.oneui.design.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SwipeItemCallbackDelegateTest {

    private fun swipeFlags(layoutDirection: Int): Int {
        var flags = 0
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            val context = ContextThemeWrapper(instrumentation.targetContext, R.style.OneUITheme)
            val recyclerView = RecyclerView(context).apply { this.layoutDirection = layoutDirection }
            val delegate = SwipeItemCallbackDelegate(
                SeslSwipeListAnimator(recyclerView, context),
                object : SwipeActionListener {
                    override fun onSwiped(position: Int, swipeDirection: Int, actionState: Int) = true
                    override fun isLeftSwipeEnabled(viewHolder: RecyclerView.ViewHolder) = true
                    override fun isRightSwipeEnabled(viewHolder: RecyclerView.ViewHolder) = false
                    override fun onCleared() {}
                }
            )
            val holder = object : RecyclerView.ViewHolder(View(context)) {}
            flags = delegate.getMovementFlags(recyclerView, holder)
        }
        return flags
    }

    // makeFlag(ACTION_STATE_SWIPE, dirs) stores the swipe directions in the second byte.
    private fun swipeDirs(flags: Int) = (flags shr 8) and 0xFF

    @Test
    fun leftToRightSwipe_followsRecyclerViewLayoutDirection() {
        assertEquals(ItemTouchHelper.END, swipeDirs(swipeFlags(View.LAYOUT_DIRECTION_LTR)))
        assertEquals(ItemTouchHelper.START, swipeDirs(swipeFlags(View.LAYOUT_DIRECTION_RTL)))
    }
}
