@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Build.VERSION.SDK_INT
import android.os.Parcel
import android.os.Parcelable
import android.os.Parcelable.ClassLoaderCreator
import android.util.AttributeSet
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.AnimationUtils
import androidx.annotation.IntegerRes
import androidx.annotation.MenuRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.view.SupportMenuInflater
import androidx.appcompat.view.menu.MenuBuilder
import androidx.appcompat.view.menu.MenuItemImpl
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.withStyledAttributes
import androidx.core.view.doOnLayout
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.customview.view.AbsSavedState
import com.google.android.material.R as MaterialR
import com.google.android.material.tabs.TabLayout
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.dialog.GridMenuDialog
import dev.oneuiproject.oneui.dialog.internal.toGridDialogItem
import dev.oneuiproject.oneui.ktx.addCustomTab
import dev.oneuiproject.oneui.ktx.addTab
import dev.oneuiproject.oneui.ktx.clearCustomTabListeners
import dev.oneuiproject.oneui.ktx.doOnEnd
import dev.oneuiproject.oneui.ktx.getTabView
import dev.oneuiproject.oneui.ktx.isNumericValue
import dev.oneuiproject.oneui.ktx.partitionIndexed
import dev.oneuiproject.oneui.ktx.setBadge
import dev.oneuiproject.oneui.ktx.setListener
import dev.oneuiproject.oneui.layout.Badge
import dev.oneuiproject.oneui.utils.internal.CachedInterpolatorFactory
import dev.oneuiproject.oneui.utils.internal.CachedInterpolatorFactory.Type.SINE_IN_OUT_90
import dev.oneuiproject.oneui.utils.internal.toBadge

/**
 * A widget that displays a row of tabs with an optional overflow menu for additional items.
 *
 * It is designed to be used as a bottom navigation bar, providing quick access to different
 * sections or actions within an application.
 *
 * Features:
 * - Supports 3 to 5 visible tabs (configurable via [maxVisibleTabs]), with additional items accessible through an overflow menu.
 * - Customizable appearance with attributes for minimum side margin and menu resource.
 * - Integrates with [GridMenuDialog] for displaying overflow items in a grid layout.
 * - Supports visibility animations (slide up/down) .
 * - Supports navigation integration via [setupNavigation][dev.oneuiproject.oneui.navigation.setupNavigation]
 * for navigation handling when used in conjunction with a [ToolbarLayout][dev.oneuiproject.oneui.layout.ToolbarLayout].
 *
 * ## Example usage:
 * ```xml
 * <dev.oneuiproject.oneui.widget.BottomTabLayout
 *     android:layout_width="match_parent"
 *     android:layout_height="wrap_content"
 *     app:layout_location="bottom_floating"
 *     app:menu="@menu/menu_bottom_tabs"/>
 * ```
 *
 * @param context The Context the view is running in, through which it can access the
 * current theme, resources, etc.
 * @param attrs (Optional) The attributes of the XML tag that is inflating the view.
 */
@SuppressLint("NewApi", "RestrictedApi")
class BottomTabLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : TabLayout(context, attrs), TabLayout.OnTabSelectedListener {

    /**
     * The maximum number of visible tabs (from 3 to 5, including the overflow "More" tab if present).
     *
     * If the total number of visible menu items exceeds this value,
     * `maxVisibleTabs - 1` items will be displayed as tabs, and the remaining items
     * will be accessible via an overflow "More" tab.
     *
     * Defaults to 4.
     *
     * When set in XML from an integer resource (e.g. `@integer/max_tabs` with width
     * qualifiers), the value is re-resolved on configuration changes. Setting this property
     * in code overrides the resource and is retained across configuration changes and
     * recreation.
     */
    var maxVisibleTabs: Int
        get() = _maxVisibleTabs
        set(value) {
            isMaxVisibleTabsSetInCode = true
            applyMaxVisibleTabs(value)
        }

    private var _maxVisibleTabs = 4

    // Integer resource maxVisibleTabs was inflated from; re-resolved on configuration changes.
    @IntegerRes
    private var maxVisibleTabsResId = 0
    private var isMaxVisibleTabsSetInCode = false

    private val slideDownAnim by lazy(LazyThreadSafetyMode.NONE) {
        AnimationUtils.loadAnimation(context, R.anim.oui_des_bottom_tab_slide_down).apply {
            startOffset = 100L
            interpolator = CachedInterpolatorFactory.getOrCreate(SINE_IN_OUT_90)
            setListener(
                onStart = {this@BottomTabLayout.visibility = VISIBLE},
                onEnd = {
                    this@BottomTabLayout.visibility = GONE
                    transientState = TRANSIENT_NONE
                },
            )
        }
    }

    private val slideUpAnim by lazy(LazyThreadSafetyMode.NONE) {
        AnimationUtils.loadAnimation(context, R.anim.oui_des_bottom_tab_slide_up).apply {
            startOffset = 240
            interpolator = CachedInterpolatorFactory.getOrCreate(SINE_IN_OUT_90)
            doOnEnd { transientState = TRANSIENT_NONE }
        }
    }

    private var transientState = TRANSIENT_NONE

    private var gridMenuDialog: GridMenuDialog? = null
    private var itemClickedListener: MenuItem.OnMenuItemClickListener? = null

    private var isPopulatingTabs = false
    private var overFLowItems: ArrayList<MenuItemImpl>? = null
    private var selectedItemId: Int = -1
    private var customOverflowBtnLabel: CharSequence? = null

    //Keep internal for consistency and prevent leaks
    internal val bottomTabLayoutMenu by lazy { BottomTabLayoutMenu(context) { structureChanged ->
        if (structureChanged) populateItems() else updateItems()
    } }

    /**
     * A custom [MenuBuilder] for the [BottomTabLayout].
     *
     * This class extends [MenuBuilder] to provide specific functionality for managing menu items
     * within the [BottomTabLayout].
     *
     * @param context The context in which the menu is operating.
     * @param onItemsChanged A callback function to be invoked when the menu items change.
     * The `structureChanged` parameter indicates whether the structure
     * of the menu (e.g., number of items, order) has changed.
     *
     * @see setBadge
     */
    internal class BottomTabLayoutMenu(
        context: Context,
        private var onItemsChanged: ((structureChanged: Boolean) -> Unit)? = null
    ): MenuBuilder(context){

        @JvmField
        internal var suspendUpdate = false

        override fun onItemsChanged(structureChanged: Boolean) {
            super.onItemsChanged(structureChanged)
            if (!suspendUpdate) {
                onItemsChanged?.invoke(structureChanged)
            }
        }

        fun visibleItemCount(): Int {
            var count = 0
            for (i in 0 until size()) {
                if (getItem(i).isVisible) count++
            }
            return count
        }

        fun partitionVisibleItems(firstPartitionCount: Int) : Pair<ArrayList<MenuItemImpl>, ArrayList<MenuItemImpl>> {
            val visibleMenuItems = ArrayList<MenuItemImpl>()
            val menuSize = size()
            for (i in 0 until menuSize) {
                val menuItem = getItem(i) as MenuItemImpl
                if (menuItem.isVisible) {
                    visibleMenuItems.add(menuItem)
                }
            }

            @Suppress("UNCHECKED_CAST")
            return visibleMenuItems.partitionIndexed { index, _ ->  index < firstPartitionCount }
                    as Pair<ArrayList<MenuItemImpl>, ArrayList<MenuItemImpl>>
        }
    }

    init {
        isFocusable = false
        context.withStyledAttributes(attrs, R.styleable.BottomTabLayout, 0, 0) {
            maxVisibleTabsResId = getResourceId(R.styleable.BottomTabLayout_maxVisibleTabs, 0)
            applyMaxVisibleTabs(getInt(R.styleable.BottomTabLayout_maxVisibleTabs, 4))
            if (hasValue(R.styleable.BottomTabLayout_menu)) {
                inflateMenu((getResourceId(R.styleable.BottomTabLayout_menu, 0)))
            }
        }
        addOnTabSelectedListener(this)
    }

    /**
     * Inflates a menu resource into this BottomTabLayout.
     *
     * This method clears any existing tabs and populates the layout with items from the specified menu resource.
     * It also sets up an optional listener for menu item clicks.
     *
     * @param menuResId The resource ID of the menu to inflate.
     * @param onMenuItemClicked An optional listener to be notified when a menu item is clicked.
     */
    @JvmOverloads
    fun inflateMenu(
        @MenuRes menuResId: Int,
        onMenuItemClicked: MenuItem.OnMenuItemClickListener? = null
    ){
        this.itemClickedListener = onMenuItemClicked

        bottomTabLayoutMenu.apply {
            suspendUpdate = true
            SupportMenuInflater(context).inflate(menuResId, this)
            suspendUpdate = false
        }
        populateItems()
    }

    private fun applyMaxVisibleTabs(value: Int) {
        val clamped = value.coerceIn(3, 5)
        if (_maxVisibleTabs == clamped) return
        _maxVisibleTabs = clamped
        if (bottomTabLayoutMenu.size() > 0) {
            populateItems()
        }
    }

    private fun populateItems() {
        isPopulatingTabs = true
        for (i in 0 until tabCount) {
            getTabAt(i)?.view?.apply {
                clearCustomTabListeners()
                // TabLayout reuses this view for another tab and does not reset its enabled state.
                setTabEnabled(true)
            }
        }
        gridMenuDialog?.setAnchor(null)
        removeAllTabs()

        val (tabItems, overflowItems) = partitionMenuItems()
        this.overFLowItems = overflowItems
        populateTabs(tabItems)

        isPopulatingTabs = false

        if (selectedItemId != -1) {
            applySelectedItem()
        }

        gridMenuDialog?.apply {
            if (!isShowing)  return
            if (overflowItems.isNotEmpty()) {
                updateItems(overflowItems.map { it.toGridDialogItem() })
                val overflowTabIdx = findTab(R.id.bottom_tab_menu_show_grid_dialog)?.position ?: (maxVisibleTabs - 1)
                setAnchor(getTabView(overflowTabIdx))
            } else {
                dismiss()
            }
        }
    }

    private fun partitionMenuItems() =
        if (bottomTabLayoutMenu.visibleItemCount() <= maxVisibleTabs) {
            bottomTabLayoutMenu.partitionVisibleItems(maxVisibleTabs)
        } else {
            bottomTabLayoutMenu.partitionVisibleItems(maxVisibleTabs - 1)
        }

    /** Applies changed item properties to the existing tabs, so that no tab gets selected again. */
    private fun updateItems() {
        val (tabItems, overflowItems) = partitionMenuItems()
        tabItems.forEachIndexed { index, menuItem ->
            getTabAt(index)?.apply {
                // Setting the text and icon also updates the highlight, which a disabled view ignores.
                view.isEnabled = true
                text = menuItem.title
                icon = menuItem.icon
                view.setTabEnabled(menuItem.isEnabled)
                updateBadgeAnchor()
                setBadge(index, menuItem.badgeText.toBadge())
            }
        }
        findTab(R.id.bottom_tab_menu_show_grid_dialog)?.let {
            seslShowDotBadge(it.position, hasBadgeOnOverFlow())
        }
        gridMenuDialog?.apply {
            if (isShowing) updateItems(overflowItems.map { it.toGridDialogItem() })
        }
    }

    /** TabLayout does not dim a disabled tab, so dim it like a disabled item in the overflow grid. */
    private fun View.setTabEnabled(enabled: Boolean) {
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.4f
    }

    /** A disabled tab view ignores setSelected(), so enable it while its highlight is updated. */
    private fun syncHighlight(tab: Tab) {
        // The tab has no view if another listener has already rebuilt the tabs.
        if (tab.parent == null || tab.view.isEnabled) return
        tab.view.isEnabled = true
        tab.view.isSelected = tab.isSelected
        tab.view.isEnabled = false
    }

    /** TabLayout sets the anchor only when it creates a badge view. */
    @SuppressLint("PrivateResource")
    private fun Tab.updateBadgeAnchor() {
        val anchorId = if (icon != null) MaterialR.id.icon else MaterialR.id.title
        for (badgeId in intArrayOf(MaterialR.id.sesl_badge_dot, MaterialR.id.sesl_badge_n)) {
            view.findViewById<View>(badgeId)?.updateLayoutParams<ConstraintLayout.LayoutParams> {
                topToTop = anchorId
                startToEnd = anchorId
            }
        }
    }

    @SuppressLint("PrivateResource")
    private fun populateTabs(
        bottomMenuItems: ArrayList<MenuItemImpl>
    ) {
        for (menuItem in bottomMenuItems) {
            addTabForMenu(menuItem)
        }

        if (hasOverflowItems()) {
            var lastClicked = 0L
            addCustomTab(
                tabTitle = customOverflowBtnLabel ?: context.getString(androidx.appcompat.R.string.sesl_more_item_label),
                tabIcon = AppCompatResources.getDrawable(context, R.drawable.oui_des_ic_ab_drawer),
                listener = {
                    val now = System.currentTimeMillis()
                    if (now - lastClicked > 400) {
                        lastClicked = now
                        createAndShowGridDialog()
                    }
                }
            ).apply{
                tabIconTint = getTabTextColors()
                id = R.id.bottom_tab_menu_show_grid_dialog
                setTabContentDescription(this, view)
                if (isInSmallScreenMainTabMode()) {
                    setTabLabelVisibility(TAB_LABEL_VISIBILITY_UNLABELED)
                }
                val overflowPos = position
                post { setBadge(overflowPos, if (hasBadgeOnOverFlow()) "" else null) }
            }

            gridMenuDialog?.apply {
                if (isShowing) {
                    updateItems(overFLowItems!!.map { it.toGridDialogItem()})
                }
            }
        }
    }

    private fun addTabForMenu(menuItem: MenuItemImpl) {
        addTab(
            tabTitle = menuItem.title,
            tabIcon = menuItem.icon
        ).apply {
            id = menuItem.itemId
            view.setTabEnabled(menuItem.isEnabled)
            menuItem.badgeText?.let { setBadge(position, it.toBadge()) }
            setTabContentDescription(this, view)
        }
    }

    private fun TabLayout.setBadge(position: Int, badgeText: String?) {
        badgeText?.let {
            if (it.isNumericValue()) {
                seslShowBadge(position, true, it)
            } else {
                seslShowDotBadge(position, true)
            }
        }
    }

    private fun createAndShowGridDialog(){
        gridMenuDialog = createGridMenuDialog(overFLowItems!!).apply {
            if (findTab(selectedItemId) == null) {
                setSelectedItem(selectedItemId)
            }
            show()
        }
    }

    private fun hasOverflowItems(): Boolean = overFLowItems?.isNotEmpty() == true

    private fun createGridMenuDialog(menu: ArrayList<MenuItemImpl>) =
        GridMenuDialog(context).apply {
            create()
            updateItems(menu.map { it.toGridDialogItem() })
            setOnItemClickListener{item: GridMenuDialog.GridItem ->
                itemClickedListener?.apply {
                    bottomTabLayoutMenu.findItem(item.itemId)?.let {
                        onMenuItemClick(it)
                    }
                }
                true
            }
            val overflowTabPos = findTab(R.id.bottom_tab_menu_show_grid_dialog)?.position ?: (maxVisibleTabs - 1)
            setAnchor(getTabView(overflowTabPos)!!)
        }


    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        when (transientState){
            ABOUT_TO_HIDE -> isGone = true
            ABOUT_TO_SHOW -> {
                isVisible = false
                doSlideUpAnimation()
            }
        }
        transientState = TRANSIENT_NONE
        //Block touch on parent
        @Suppress("ClickableViewAccessibility")
        (parent as View).setOnTouchListener { _, _ -> true }
    }


    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        (parent as View).setOnTouchListener(null)
        //Dismiss to prevent activity window from leaking
        gridMenuDialog?.dismiss()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateGridDialogSizeAndHeight()
    }

    private fun updateGridDialogSizeAndHeight(){
        gridMenuDialog?.apply {
            if (isShowing) updateDialog()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isMaxVisibleTabsSetInCode && maxVisibleTabsResId != 0) {
            applyMaxVisibleTabs(context.resources.getInteger(maxVisibleTabsResId))
        }
        updateGridDialogSizeAndHeight()
        // Superclass only restores label visibility for tabs it saved at a small-screen
        // transition; the overflow tab we hid manually must be synced by us.
        findTab(R.id.bottom_tab_menu_show_grid_dialog)?.setTabLabelVisibility(
            if (isInSmallScreenMainTabMode()) TAB_LABEL_VISIBILITY_UNLABELED
            else TAB_LABEL_VISIBILITY_LABELED
        )
    }

    override fun onSaveInstanceState(): Parcelable {
        val superState = super.onSaveInstanceState()
        val state = SavedState(superState)
        state.isGridDialogShowing = gridMenuDialog?.isShowing == true
        state.selectedItemId = if (selectedItemId != -1) {
            selectedItemId
        } else getTabAt(selectedTabPosition)?.id ?: -1
        // Values from XML are re-read on inflation; only persist one set in code.
        state.maxVisibleTabs =
            if (isMaxVisibleTabsSetInCode) _maxVisibleTabs else UNSET_MAX_VISIBLE_TABS
        return state
    }

    override fun onRestoreInstanceState(state: Parcelable?) {
        if (state !is SavedState) {
            super.onRestoreInstanceState(state)
            return
        }
        super.onRestoreInstanceState(state.superState)
        if (state.maxVisibleTabs != UNSET_MAX_VISIBLE_TABS) {
            maxVisibleTabs = state.maxVisibleTabs
        }
        if (state.selectedItemId != -1 && selectedItemId == -1) {
            setSelectedItem(state.selectedItemId)
        }
        if (state.isGridDialogShowing) {
            doOnLayout { createAndShowGridDialog() }
        }
    }

    private fun clearBadge() {
        val tabCount = tabCount
        for (i in 0 until tabCount) {
            seslShowDotBadge(i, false)
            seslShowBadge(i, false, "")
        }
    }

    private fun doSlideDownAnimation() {
        if (isGone) return
        transientState = ABOUT_TO_HIDE
        startAnimation(slideDownAnim)
    }

    private fun doSlideUpAnimation() {
        if (isVisible) return
        transientState = ABOUT_TO_SHOW
        visibility = VISIBLE
        startAnimation(slideUpAnim)
    }

    private fun getTabCountWithoutOverflow() = if (hasOverflowItems()) tabCount - 1 else tabCount

    // Mirrors superclass' private isSmallScreen() gate for main-tab mode
    private fun isInSmallScreenMainTabMode(): Boolean =
        tabMode == SESL_MODE_MAIN && with(resources.configuration) {
            screenWidthDp <= 400 && screenHeightDp <= 442 }

    private fun hasBadgeOnOverFlow() = overFLowItems?.any { it.badgeText != null } == true
    private fun isOverflowMenuTab(tab: Tab) = tab.id == R.id.bottom_tab_menu_show_grid_dialog

    private fun setTabContentDescription(tab: Tab?, view: View?) {
        if (tab == null || view == null) return

        if (isOverflowMenuTab(tab)) {
            view.setContentDescription(
                @Suppress("PrivateResource")
                context.getString(androidx.appcompat.R.string.sesl_more_item_label))
        }
    }

    /**
     * Shows the BottomTabLayout.
     *
     * @param animate `true` to animate the appearance (slide up), `false` to show it immediately.
     * Defaults to `true`.
     */
    @JvmOverloads
    fun show(animate: Boolean = false) {
        if (animate) {
            doSlideUpAnimation()
        }else{
            isVisible = true
        }
    }

    /**
     * Hides the BottomTabLayout.
     *
     * @param animate True to animate the transition, false to hide immediately.
     * Defaults to true.
     */
    @JvmOverloads
    fun hide(animate: Boolean = false) {
        if (animate) {
            doSlideDownAnimation()
        }else{
            isVisible = false
        }
    }


    /**
     * Sets whether this [BottomTabLayout] should block focus for its descendants.
     *
     * When focus is blocked, this view group will prevent its descendant views from receiving focus.
     * This can be useful in scenarios where you want to temporarily disable interaction with the
     * tabs.
     *
     * @param block `true` to block descendant focus, `false` to allow descendant focus.
     */
    fun blockFocus(block: Boolean) {
        setDescendantFocusability(if (block) FOCUS_BLOCK_DESCENDANTS else FOCUS_AFTER_DESCENDANTS)
    }

    override fun onInitializeAccessibilityNodeInfo(nodeInfo: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(nodeInfo)
        if (SDK_INT >= Build.VERSION_CODES.R) {
            AccessibilityNodeInfo.CollectionInfo(
                1,
                getTabCountWithoutOverflow(),
                false
            )
        }else{
            @Suppress("DEPRECATION")
            AccessibilityNodeInfo.CollectionInfo.obtain(
                1,
                getTabCountWithoutOverflow(),
                false
            )
        }.let {
            nodeInfo.setCollectionInfo(it)
        }
    }

    /**
     * Refreshes the BottomTabLayout's visibility and clears any badges.
     *
     * @param show `true` to make the BottomTabLayout visible, `false` to hide it.
     */
    fun refresh(show: Boolean) {
        isVisible = show
        clearBadge()
        invalidate()
    }

    /**
     * Selects the item with the specified id
     *
     * @param itemId The id of the item to select.
     */
    fun setSelectedItem(itemId: Int) {
        if (itemId == selectedItemId) return
        selectedItemId = itemId
        if (isPopulatingTabs) return
        applySelectedItem()
    }

    private fun applySelectedItem() {
        findTab(selectedItemId)?.apply {
            select()
            gridMenuDialog?.setSelectedItem(-1)
        } ?:
        run {
            if (bottomTabLayoutMenu.findItem(selectedItemId) != null) {
                findTab(R.id.bottom_tab_menu_show_grid_dialog)?.select()
                gridMenuDialog?.setSelectedItem(selectedItemId)
            }
        }
    }

    /**
     * Sets a badge on a specific menu item.
     *
     * @param itemId The ID of the menu item to set the badge on.
     * @param badge The [Badge] to display on the menu item.
     */
    fun setItemBadge(itemId: Int, badge: Badge) = findMenuItem(itemId)?.setBadge(badge)

    /**
     * Sets the enabled state of a menu item.
     *
     * @param itemId The ID of the menu item to update.
     * @param enabled `true` to enable the item, `false` to disable it.
     */
    fun setItemEnabled(itemId: Int, enabled: Boolean){
        bottomTabLayoutMenu.findItem(itemId)?.setEnabled(enabled)
            ?: Log.w(TAG, "setItemEnabled: ${context.resources.getResourceEntryName(itemId)} item id is invalid.")
    }

    /**
     * Sets the visibility of a menu item in the BottomTabLayout.
     *
     * @param itemId The resource ID of the menu item to modify.
     * @param visible `true` to make the item visible, `false` to make it invisible.
     */
    fun setItemVisible(itemId: Int, visible: Boolean){
        bottomTabLayoutMenu.findItem(itemId)?.setVisible(visible)
            ?: Log.w(TAG, "`setItemVisible`, ${context.resources.getResourceEntryName(itemId)} item id is invalid.")
    }

    /**
     * Finds a tab by its ID.
     *
     * @param tabId The ID of the tab to find.
     * @return The [Tab] with the specified ID, or `null` if not found.
     */
    fun findTab(tabId: Int): Tab? {
        for (i in 0 until tabCount) {
            val tab = getTabAt(i)
            if (tab?.id == tabId) {
                return tab
            }
        }
        return null
    }

    override fun onTabSelected(tab: Tab) {
        syncHighlight(tab)
        if (tab.id != -1) selectedItemId = tab.id
        itemClickedListener?.apply {
            bottomTabLayoutMenu.findItem(tab.id)?.let {
                onMenuItemClick(it)
            }
        }
    }

    override fun onTabUnselected(tab: Tab) = syncHighlight(tab)

    override fun onTabReselected(tab: Tab) = Unit

    /**
     * Sets a listener to be notified when a menu item is clicked.
     *
     * This listener will be invoked when a tab representing a menu item is selected
     * or when an item in the overflow [GridMenuDialog] is clicked.
     *
     * @param onMenuItemClickedListener The listener to set.
     */
    fun setOnMenuItemClickListener(onMenuItemClickedListener: MenuItem.OnMenuItemClickListener?){
        this.itemClickedListener = onMenuItemClickedListener
    }

    /**
     * Finds a menu item by its ID.
     *
     * @param itemId The ID of the menu item to find.
     * @return The [MenuItem] with the specified ID, or `null` if not found.
     */
    fun findMenuItem(itemId: Int): MenuItem? = bottomTabLayoutMenu.findItem(itemId)

    /**
     * Adds a new menu item to the BottomTabLayout.
     *
     * This method programmatically adds a tab to the layout with the given title.
     *
     * @param itemTitle The title of the menu item to add.
     * @return The newly created [MenuItem].
     */
    fun addMenuItem(itemTitle: String): MenuItem =  bottomTabLayoutMenu.add(itemTitle)

    /**
     * Removes a menu item from the BottomTabLayout.
     *
     * This method removes the menu item with the specified ID and then re-populates the tabs
     * to reflect the change.
     *
     * @param id The ID of the menu item to remove.
     */
    fun removeMenuItem(id: Int) { bottomTabLayoutMenu.removeItem(id) }

    /** Sets the label of the overflow ("More") tab. Pass null to restore the default label. */
    fun setOverflowTabLabel(label: CharSequence?) {
        if (customOverflowBtnLabel == label) return
        customOverflowBtnLabel = label
        findTab(R.id.bottom_tab_menu_show_grid_dialog)?.text =
            customOverflowBtnLabel
                ?: context.getString(androidx.appcompat.R.string.sesl_more_item_label)
    }

    private class SavedState : AbsSavedState {
        var isGridDialogShowing = false
        var selectedItemId = -1
        var maxVisibleTabs = UNSET_MAX_VISIBLE_TABS

        constructor(superState: Parcelable?) : super(superState!!)
        constructor(parcel: Parcel, loader: ClassLoader?) : super(parcel, loader) {
            isGridDialogShowing = parcel.readInt() != 0
            selectedItemId = parcel.readInt()
            maxVisibleTabs = parcel.readInt()
        }

        override fun writeToParcel(out: Parcel, flags: Int) {
            super.writeToParcel(out, flags)
            out.writeInt(if (isGridDialogShowing) 1 else 0)
            out.writeInt(selectedItemId)
            out.writeInt(maxVisibleTabs)
        }

        companion object {
            @JvmField
            val CREATOR: Parcelable.Creator<SavedState> =
                object :
                    ClassLoaderCreator<SavedState> {
                    override fun createFromParcel(parcel: Parcel,
                                                  loader: ClassLoader): SavedState = SavedState(parcel, loader)
                    override fun createFromParcel(parcel: Parcel): SavedState = SavedState(parcel, SavedState::class.java.classLoader)
                    override fun newArray(size: Int): Array<SavedState?> = arrayOfNulls(size)
                }
        }
    }


    @Deprecated("This does nothing in BottomTabLayout",
        level = DeprecationLevel.HIDDEN)
    override fun seslSetSubTabStyle() {
        //No op
    }

    private companion object{
        const val TAG = "BottomTabLayout"
        const val ABOUT_TO_HIDE = 1
        const val ABOUT_TO_SHOW = 2
        const val TRANSIENT_NONE = 0
        const val UNSET_MAX_VISIBLE_TABS = -1
    }
}