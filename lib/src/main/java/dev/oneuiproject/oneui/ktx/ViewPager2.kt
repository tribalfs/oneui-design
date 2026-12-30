package dev.oneuiproject.oneui.ktx

import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

/** Disables S Pen multi-selection on this pager's internal [RecyclerView]. */
fun ViewPager2.disablePenSelection() {
    val childAt = getChildAt(0)
    (childAt as? RecyclerView)?.seslSetPenSelectionEnabled(false)
}

/** Disables hover (S Pen/mouse) auto-scrolling on this pager's internal [RecyclerView]. */
fun ViewPager2.blockHoverScroll() {
    val childAt = getChildAt(0)
    (childAt as? RecyclerView)?.seslSetHoverScrollEnabled(false)
}

/** Disables the SESL recoil (press-shrink) effect on this pager's internal [RecyclerView]. */
fun ViewPager2.disableSeslRecoil() {
    val childAt = getChildAt(0)
    (childAt as? RecyclerView)?.seslSetRecoilEnabled(false)
}

