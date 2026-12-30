package dev.oneuiproject.oneui.utils

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.annotation.IdRes
import androidx.appcompat.view.menu.MenuBuilder
import androidx.appcompat.view.menu.MenuItemImpl
import androidx.appcompat.widget.Toolbar
import androidx.core.view.MenuItemCompat
import androidx.core.view.forEach
import androidx.core.view.isVisible
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.oneui.dividerbuttonlayout.DividerButtonLayout
import dev.oneuiproject.oneui.design.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.util.ArrayList
import androidx.core.view.size
import androidx.core.view.get

/**
 * Handles the synchronization of menu items between a bottom menu view (such as a [BottomNavigationView]
 * or [DividerButtonLayout]) and a [Toolbar].
 *
 * This can be used to adapt menus dynamically to different device configurations, multi-window states,
 * or orientation changes.
 *
 * @param bottomView The bottom menu view ([BottomNavigationView] or [DividerButtonLayout]).
 * @param toolbar The [Toolbar] to synchronize menu items with.
 * @param onMenuItemClick A callback invoked when a menu item is clicked.
 * @param initialState Optional initial state of the menu: [State.PORTRAIT], [State.LANDSCAPE], or [State.HIDDEN].
 * @param maxActionItems Maximum number of action items to display in the [Toolbar]. Defaults to `4`.
 * @param copyIcon Controls whether icons are copied to [Toolbar] menu items. If `null`, icons are shown when there are more than 1 item.
 */
@SuppressLint("RestrictedApi")
class MenuSynchronizer private constructor(
    private val bottomView: View,
    private val toolbar: Toolbar,
    onMenuItemClick: (menuItem: MenuItem) -> Boolean,
    initialState: State?,
    maxActionItems: Int,
    copyIcon: Boolean?,
    onStateChanged: ((state: State) -> Unit)?
) {

    /**
     * Constructs a [MenuSynchronizer] for a [BottomNavigationView].
     *
     * @param bottomNavView The [BottomNavigationView] to synchronize menu items with.
     * @param toolbar The [Toolbar] to synchronize menu items with.
     * @param onMenuItemClick Callback invoked when a menu item is clicked.
     * @param initialState Optional initial state of the menu ([State.PORTRAIT], [State.LANDSCAPE], or [State.HIDDEN]).
     * @param maxActionItems Maximum number of action items to display in the [Toolbar]. Defaults to `4`.
     * @param copyIcon Controls whether icons are copied to [Toolbar] menu items.
     */
    @JvmOverloads
    constructor(
        bottomNavView: BottomNavigationView,
        toolbar: Toolbar,
        onMenuItemClick: (menuItem: MenuItem) -> Boolean,
        initialState: State? = null,
        maxActionItems: Int = 4,
        copyIcon: Boolean? = null,
        onStateChanged: ((state: State) -> Unit)? = null,
    ) : this(
        bottomView = bottomNavView as View,
        toolbar = toolbar,
        onMenuItemClick = onMenuItemClick,
        initialState = initialState,
        maxActionItems = maxActionItems,
        copyIcon = copyIcon,
        onStateChanged = onStateChanged
    )

    /**
     * Constructs a [MenuSynchronizer] for a [DividerButtonLayout].
     *
     * @param dividerButtonLayout The [DividerButtonLayout] to synchronize menu items with.
     * @param toolbar The [Toolbar] to synchronize menu items with.
     * @param onMenuItemClick Callback invoked when a menu item is clicked.
     * @param initialState Optional initial state of the menu ([State.PORTRAIT], [State.LANDSCAPE], or [State.HIDDEN]).
     * @param maxActionItems Maximum number of action items to display in the [Toolbar]. Defaults to `4`.
     * @param copyIcon Controls whether icons are copied to [Toolbar] menu items.
     */
    @JvmOverloads
    constructor(
        dividerButtonLayout: DividerButtonLayout,
        toolbar: Toolbar,
        onMenuItemClick: (menuItem: MenuItem) -> Boolean,
        initialState: State? = null,
        maxActionItems: Int = 4,
        copyIcon: Boolean? = null,
        onStateChanged: ((state: State) -> Unit)? = null,
    ) : this(
        bottomView = dividerButtonLayout as View,
        toolbar = toolbar,
        onMenuItemClick = onMenuItemClick,
        initialState = initialState,
        maxActionItems = maxActionItems,
        copyIcon = copyIcon,
        onStateChanged = onStateChanged
    )

    /**
     * The [SynchronizedMenuBuilder] used to populate and manage synchronized menu items.
     */
    val menu: SynchronizedMenuBuilder
    private val context = toolbar.context
    private val bottomMenu: Menu = when (bottomView) {
        is BottomNavigationView -> bottomView.menu
        is DividerButtonLayout -> bottomView.getMenu()
        else -> throw IllegalArgumentException("Unsupported bottom view type: ${bottomView.javaClass.name}")
    }

    private fun setOnItemSelectedListener(listener: ((menuItem: MenuItem) -> Boolean)?) {
        toolbar.setOnMenuItemClickListener(listener)

        when (bottomView) {
            is BottomNavigationView -> bottomView.setOnItemSelectedListener(listener)
            is DividerButtonLayout -> bottomView.setOnMenuItemClickListener(listener)
        }
    }

    init {
        setOnItemSelectedListener(onMenuItemClick)

        menu = SynchronizedMenuBuilder(
            context,
            toolbar.menu,
            bottomMenu,
            bottomView,
            maxActionItems,
            copyIcon,
            onStateChanged = onStateChanged,
            onClear = { setOnItemSelectedListener(null) },
            onRepopulate = { setOnItemSelectedListener(onMenuItemClick) }
        )

        initialState?.let {
            menu.setState(it)
        }
    }

    /**
     * Gets or sets the current presentation state of the menu.
     *
     * See [State] for available options.
     */
    var state: State
        get() = menu.getState()
        set(value) {
            if (menu.getState() == value) return
            menu.setState(value)
        }

    /**
     * Enables or disables a menu item with the specified ID.
     *
     * @param menuItemId The resource ID of the menu item.
     * @param enabled `true` to enable the item, `false` to disable it.
     */
    fun setMenuItemEnabled(@IdRes menuItemId: Int, enabled: Boolean) =
        menu.setMenuItemEnabled(menuItemId, enabled)

    /**
     * Shows or hides a menu item with the specified ID.
     *
     * @param menuItemId The resource ID of the menu item.
     * @param isHidden `true` to hide the item, `false` to show it.
     */
    fun setMenuItemHidden(@IdRes menuItemId: Int, isHidden: Boolean) =
        menu.setMenuItemHidden(menuItemId, isHidden)

    /**
     * Clears all menu items, releases listener references and cancels any pending sync.
     * Listeners are reinstalled when items are added to [menu] again.
     */
    fun clear() = menu.clearAll()

    /**
     * A specialized [MenuBuilder] that synchronizes items between the top [Toolbar] and the bottom menu host view.
     */
    class SynchronizedMenuBuilder(
        context: Context,
        private val toolbarMenu: Menu,
        private val bottomMenu: Menu,
        private val bottomView: View,
        private val maxActionItems: Int,
        private val copyIcon: Boolean? = null,
        private val onStateChanged: ((state: State) -> Unit)? = null,
        private val onClear: (() -> Unit)? = null,
        private val onRepopulate: (() -> Unit)? = null
    ) : MenuBuilder(context) {

        private var currentState: State = State.HIDDEN
        private var refreshToolbarMenu = false
        private var refreshBottomMenu = false
        private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
        private var refreshJob: Job? = null
        private var pendingStructureChanged = true
        private var cleared = false

        override fun onItemsChanged(structureChanged: Boolean) {
            if (cleared && size() > 0) {
                cleared = false
                onRepopulate?.invoke()
            }
            pendingStructureChanged = pendingStructureChanged || structureChanged
            if (refreshJob?.isActive == true) return
            refreshJob = scope.launch {
                yield()
                val rebuild = pendingStructureChanged
                pendingStructureChanged = false
                performSync(rebuild)
            }
        }

        private fun performSync(rebuild: Boolean) {
            when (currentState) {
                State.PORTRAIT -> {
                    if (rebuild) toolbarMenu.removeGroup(AMT_GROUP_MENU_ID)
                    val needsRefresh = rebuild || refreshBottomMenu
                    refreshBottomMenu = false
                    refreshToolbarMenu = true
                    if (needsRefresh || !updateMenuProperties(bottomMenu, true)) refreshBottomMenu()
                }

                State.LANDSCAPE -> {
                    if (rebuild) bottomMenu.clear()
                    val needsRefresh = rebuild || refreshToolbarMenu
                    refreshBottomMenu = true
                    refreshToolbarMenu = false
                    if (needsRefresh || !updateMenuProperties(toolbarMenu, copyIcon ?: (size() > 1), AMT_GROUP_MENU_ID)) {
                        refreshToolbarMenu()
                    }
                }

                State.HIDDEN -> {
                    if (rebuild) {
                        bottomMenu.clear()
                        toolbarMenu.removeGroup(AMT_GROUP_MENU_ID)
                    }
                    refreshBottomMenu = true
                    refreshToolbarMenu = true
                }
            }
        }

        private fun updateMenuProperties(target: Menu, addIcon: Boolean, groupId: Int? = null): Boolean {
            val builder = target as? MenuBuilder
            builder?.stopDispatchingItemsChanged()
            return try {
                updateMenuPropertiesInternal(target, addIcon, groupId)
            } finally {
                builder?.startDispatchingItemsChanged()
            }
        }

        private fun updateMenuPropertiesInternal(target: Menu, addIcon: Boolean, groupId: Int?): Boolean {
            var targetIndex = 0
            var matches = true
            forEach { source ->
                if (!source.isVisible || !matches) return@forEach
                if (groupId != null) {
                    while (targetIndex < target.size && target[targetIndex].groupId != groupId) targetIndex++
                }
                val destination = if (targetIndex < target.size) target[targetIndex++] else null
                if (destination == null || destination.itemId != source.itemId || destination.order != source.order) {
                    matches = false
                } else {
                    copyProperties(source, destination, addIcon)
                }
            }
            if (!matches) return false
            while (targetIndex < target.size) {
                if (groupId == null || target[targetIndex].groupId == groupId) return false
                targetIndex++
            }
            return true
        }

        private fun copyProperties(source: MenuItem, destination: MenuItem, addIcon: Boolean) {
            if (destination.title != source.title) destination.title = source.title
            if (destination.isEnabled != source.isEnabled) destination.isEnabled = source.isEnabled
            if (addIcon) {
                if (destination.icon !== source.icon) destination.icon = source.icon
                val tint = MenuItemCompat.getIconTintList(source)
                if (MenuItemCompat.getIconTintList(destination) != tint) MenuItemCompat.setIconTintList(destination, tint)
            }
            if (Build.VERSION.SDK_INT >= 26 && destination.tooltipText != source.tooltipText) {
                MenuItemCompat.setTooltipText(destination, source.tooltipText)
            }
        }

        private fun refreshToolbarMenu() {
            toolbarMenu.removeGroup(AMT_GROUP_MENU_ID)
            var menuItemsAdded = 0
            val size = size()
            forEach {
                if (!it.isVisible) return@forEach
                menuItemsAdded++
                val showIcon = copyIcon ?: (size > 1)
                addMenuItem(toolbarMenu, it, showIcon, AMT_GROUP_MENU_ID).apply {
                    if (menuItemsAdded <= maxActionItems) {
                        setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                    }
                }
            }
        }

        private fun refreshBottomMenu() {
            bottomMenu.clear()
            var menuItemsAdded = 0
            forEach {
                if (!it.isVisible) return@forEach
                menuItemsAdded++
                addMenuItem(bottomMenu, it, true).apply {
                    if ((it as MenuItemImpl).requiresActionButton()) {
                        setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                    }
                }
            }
        }

        @Suppress("RedundantOverride")
        // To suppress restricted api lint warning on caller
        override fun findItem(id: Int): MenuItem? = super.findItem(id)

        @Suppress("RedundantOverride")
        // To suppress restricted api lint warning on caller
        override fun getVisibleItems(): ArrayList<MenuItemImpl?> = super.getVisibleItems()

        internal fun getState(): State = currentState

        internal fun setState(state: State) {
            val isChanged = currentState != state
            currentState = state

            if (isChanged) {
                onStateChanged?.invoke(state)
            }

            when (state) {
                State.PORTRAIT -> {
                    if (refreshBottomMenu) {
                        refreshBottomMenu = false
                        refreshBottomMenu()
                    }
                    bottomView.isVisible = true
                    toolbarMenu.setGroupVisible(AMT_GROUP_MENU_ID, false)
                }

                State.LANDSCAPE -> {
                    if (refreshToolbarMenu) {
                        refreshToolbarMenu = false
                        refreshToolbarMenu()
                    }
                    toolbarMenu.setGroupVisible(AMT_GROUP_MENU_ID, true)
                    bottomView.isVisible = false
                }

                State.HIDDEN -> {
                    toolbarMenu.setGroupVisible(AMT_GROUP_MENU_ID, false)
                    bottomView.isVisible = false
                }
            }
        }

        internal fun setMenuItemEnabled(@IdRes menuItemId: Int, enabled: Boolean) {
            val menuItem = findItem(menuItemId) ?: return
            if (menuItem.isEnabled != enabled) {
                menuItem.isEnabled = enabled
            }
        }

        internal fun setMenuItemHidden(@IdRes menuItemId: Int, isHidden: Boolean) {
            val menuItem = findItem(menuItemId) ?: return
            if (menuItem.isVisible == isHidden) {
                menuItem.isVisible = !isHidden
            }
        }

        override fun clearAll() {
            super.clearAll()
            // Keep the scope usable: the builder can be repopulated after being cleared.
            refreshJob?.cancel()
            refreshJob = null
            pendingStructureChanged = true
            cleared = true
            onClear?.invoke()
            toolbarMenu.clear()
            bottomMenu.clear()
            currentState = State.HIDDEN
        }

        private fun addMenuItem(
            menu: Menu,
            item: MenuItem,
            addIcon: Boolean,
            groupId: Int? = null
        ): MenuItem {
            return menu.add(groupId ?: item.groupId, item.itemId, item.order, item.title).apply {
                isEnabled = item.isEnabled
                if (addIcon) {
                    icon = item.icon
                    MenuItemCompat.setIconTintList(this, MenuItemCompat.getIconTintList(item))
                }
                if (Build.VERSION.SDK_INT >= 26) {
                    item.tooltipText?.let { t -> MenuItemCompat.setTooltipText(this, t) }
                }
            }
        }
    }

    /**
     * Represents the display state of the synchronized menu.
     */
    enum class State {
        /** Menu items are displayed in the bottom menu view. */
        PORTRAIT,

        /** Menu items are displayed in the top [Toolbar]. */
        LANDSCAPE,

        /** Menu items are hidden in both views. */
        HIDDEN
    }

    companion object {
        @IdRes
        private val AMT_GROUP_MENU_ID = R.id.tbl_action_mode_menu_group_id
    }
}
