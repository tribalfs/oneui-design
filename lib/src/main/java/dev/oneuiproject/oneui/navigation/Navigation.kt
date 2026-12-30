
@file:Suppress("NOTHING_TO_INLINE")
@file:JvmName("DrawerNavigation")

package dev.oneuiproject.oneui.navigation

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.annotation.FloatRange
import androidx.navigation.ActivityNavigator
import androidx.navigation.ActivityNavigator.Destination
import androidx.navigation.FloatingWindow
import androidx.navigation.NavController
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavGraph
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptions
import androidx.navigation.createGraph
import androidx.navigation.fragment.FragmentNavigator
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.AppBarConfiguration
import androidx.reflect.DeviceInfo
import androidx.savedstate.SavedState
import com.google.android.material.appbar.AppBarLayout
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.activity
import dev.oneuiproject.oneui.ktx.semSetPopOverOptions
import dev.oneuiproject.oneui.layout.DrawerLayout
import dev.oneuiproject.oneui.layout.NavDrawerLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.internal.controller.AppBarStateRestorer
import dev.oneuiproject.oneui.navigation.delegates.OnBackAppBarHandler
import dev.oneuiproject.oneui.navigation.widget.DrawerNavigationView
import dev.oneuiproject.oneui.popover.PopOverOptions
import dev.oneuiproject.oneui.widget.BottomTabLayout
import kotlin.reflect.KClass

private const val EXTRA_NAV_SOURCE = "android-support-navigation:ActivityNavigator:source"
private const val EXTRA_NAV_CURRENT = "android-support-navigation:ActivityNavigator:current"
private const val EXTRA_POP_ENTER_ANIM = "android-support-navigation:ActivityNavigator:popEnterAnim"
private const val EXTRA_POP_EXIT_ANIM = "android-support-navigation:ActivityNavigator:popExitAnim"
private const val APP_BAR_HIDDEN_STATE = "dev.oneuiproject.oneui.navigation.appBarHidden"

/** One binding per navigation control; drawer and bottom tabs may coexist on the same toolbar. */
private class NavigationBinding(
    private val layout: ToolbarLayout,
    private val host: NavHostFragment,
    private val handler: OnBackAppBarHandler<*>,
    private val tagId: Int,
    private val onDestination: (NavDestination) -> Unit,
    private val onDispose: () -> Unit
) : View.OnAttachStateChangeListener, DefaultLifecycleObserver {
    private val controller = host.navController
    private val fragmentManager = host.childFragmentManager
    private var connected = false
    private var disposed = false
    private var lifecycle: Lifecycle? = null
    private var displayedEntry: NavBackStackEntry? = null
    private val appBarStateListener = AppBarLayout.AppBarStateChangedListener { _, newState ->
        if (!appBarStateRestorer.isPending()) {
            rememberAppBarState((newState and AppBarLayout.SESL_STATE_HIDE) != 0)
        }
    }
    private val appBarStateRestorer = AppBarStateRestorer.get(layout)
    private val destinationView = {
        fragmentManager.primaryNavigationFragment
            ?.takeIf { it.tag == controller.currentBackStackEntry?.id }?.view
    }

    /** A destination whose title waits for its first shown frame (see [destinationListener]). */
    private var pendingToolbar: NavDestination? = null
    private var toolbarWatch: FirstShownFrame? = null
    private val toolbarOnFirstFrame = object : FragmentManager.FragmentLifecycleCallbacks() {
        // A fragment without a view has no frame to wait for.
        override fun onFragmentStarted(fm: FragmentManager, f: Fragment) {
            if (f.view == null) applyPendingToolbar(f)
        }
    }

    private fun isShown(entry: NavBackStackEntry) = fragmentManager.isDestinationShown(entry)

    private fun applyPendingToolbar(fragment: Fragment) {
        if (fragment.tag != controller.currentBackStackEntry?.id) return
        applyPendingToolbar()
    }

    private fun applyPendingToolbar() {
        val destination = pendingToolbar ?: return
        cancelPendingToolbar()
        handler.applyToolbar(destination)
    }

    private fun cancelPendingToolbar() {
        pendingToolbar = null
        toolbarWatch?.cancel()
        toolbarWatch = null
    }

    private val destinationListener = NavController.OnDestinationChangedListener { _, destination, _ ->
        val wasRestoring = appBarStateRestorer.isPending()
        appBarStateRestorer.cancel(this)
        if (destination !is FloatingWindow) {
            val entry = controller.currentBackStackEntry
            if (entry !== displayedEntry) {
                if (!wasRestoring) rememberAppBarState()
                displayedEntry = entry
            }
            val hidden = entry?.savedStateHandle?.get<Boolean>(APP_BAR_HIDDEN_STATE)
            onDestination(destination)
            handler.onDestinationChanged(destination)
            // The title changes in the destination's first shown frame, with its app-bar state. The listener
            // runs when navigation is requested; the fragment is built later, and a fade-through shows it only
            // once the previous destination has faded out.
            cancelPendingToolbar()
            if (destination is FragmentNavigator.Destination && entry != null && !isShown(entry)) {
                pendingToolbar = destination
                toolbarWatch = FirstShownFrame(layout, { fragmentManager.findFragmentByTag(entry.id)?.view }) {
                    toolbarWatch = null
                    applyPendingToolbar()
                }.also { it.start() }
            } else {
                handler.applyToolbar(destination)
            }
            appBarStateRestorer.restoreNavigation(
                token = this,
                content = destinationView,
                hidden = hidden,
                onRestored = { rememberAppBarState() }
            )
        }
    }

    private fun rememberAppBarState(hidden: Boolean = layout.appBarLayout.seslHasAppBarState(AppBarLayout.SESL_STATE_HIDE)) {
        val entry = displayedEntry ?: return
        if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            entry.savedStateHandle[APP_BAR_HIDDEN_STATE] = hidden
        }
    }

    fun start() {
        layout.setTag(tagId, this)
        layout.addOnAttachStateChangeListener(this)
        connect()
    }

    private fun connect() {
        if (connected || disposed) return
        val owner = layout.findViewTreeLifecycleOwner() ?: host.viewLifecycleOwnerLiveData.value ?: host
        if (owner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
            dispose()
            return
        }
        connected = true
        lifecycle = owner.lifecycle
        lifecycle?.addObserver(this)
        appBarStateRestorer.registerNavigation(this, destinationView)
        layout.appBarLayout.seslAddAppBarStateChangedListener(appBarStateListener)
        fragmentManager.addOnBackStackChangedListener(handler)
        fragmentManager.registerFragmentLifecycleCallbacks(toolbarOnFirstFrame, false)
        controller.addOnDestinationChangedListener(destinationListener)
    }

    private fun disconnect() {
        appBarStateRestorer.unregisterNavigation(this)
        if (!connected) return
        connected = false
        layout.appBarLayout.seslRemoveAppBarStateChangedListener(appBarStateListener)
        controller.removeOnDestinationChangedListener(destinationListener)
        fragmentManager.removeOnBackStackChangedListener(handler)
        fragmentManager.unregisterFragmentLifecycleCallbacks(toolbarOnFirstFrame)
        cancelPendingToolbar()
        lifecycle?.removeObserver(this)
        lifecycle = null
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        disconnect()
        layout.removeOnAttachStateChangeListener(this)
        if (layout.getTag(tagId) === this) layout.setTag(tagId, null)
        onDispose()
    }

    override fun onViewAttachedToWindow(view: View) {
        // Replace a fallback lifecycle used when setup occurred before attachment.
        disconnect()
        connect()
    }
    override fun onViewDetachedFromWindow(view: View) = disconnect()
    override fun onDestroy(owner: LifecycleOwner) = dispose()
}

/**
 * Whether [entry]'s fragment shows already without a frame to wait for: started without a view. A view is
 * checked frame by frame ([FirstShownFrame]): even one laid out and opaque may be about to start its
 * transition (going back, the destination changes once the fragments have switched); one already showing (a
 * back gesture's preview, a reselection) passes in the next frame.
 */
internal fun FragmentManager.isDestinationShown(entry: NavBackStackEntry): Boolean {
    val fragment = findFragmentByTag(entry.id) ?: return false
    return fragment.view == null && fragment.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
}

/**
 * Calls [listener] with each destination this host navigates to (not floating windows) in the first frame
 * that destination shows: the frame its app bar takes its title and state (see [setupNavigation]). With a
 * fade-through, that is once the previous destination has faded out; without a transition, the
 * destination's first drawn frame; for a destination already on screen (a back gesture's preview), at once.
 *
 * Use it for what belongs to the shown destination outside it, such as a window background or toolbar
 * items, so they don't change over the previous destination while it is still showing.
 *
 * @return removes the listener.
 */
fun NavHostFragment.addOnDestinationShownListener(listener: (NavDestination) -> Unit): () -> Unit {
    val fragmentManager = childFragmentManager
    var watch: FirstShownFrame? = null
    val destinationListener = NavController.OnDestinationChangedListener { controller, destination, _ ->
        // A dialog over the destination doesn't replace it.
        if (destination is FloatingWindow) return@OnDestinationChangedListener
        watch?.cancel()
        watch = null
        val entry = controller.currentBackStackEntry
        if (destination !is FragmentNavigator.Destination || entry == null || fragmentManager.isDestinationShown(entry)) {
            listener(destination)
            return@OnDestinationChangedListener
        }
        val root = requireActivity().window.decorView
        watch = FirstShownFrame(root, { fragmentManager.findFragmentByTag(entry.id)?.view }) {
            watch = null
            listener(destination)
        }.also { it.start() }
    }
    navController.addOnDestinationChangedListener(destinationListener)
    return {
        navController.removeOnDestinationChangedListener(destinationListener)
        watch?.cancel()
        watch = null
    }
}

/**
 * Name of a destination argument whose default value (string or string resource) is used as
 * the destination's title in the app bar back preview. Falls back to the destination label.
 */
const val navArgTitle: String = "toolbarLayoutTitle"
/**
 * Name of a destination argument whose default value (string or string resource) is used as
 * the destination's subtitle in the app bar.
 */
const val navArgSubTitle: String = "toolbarLayoutSubtitle"
/**
 * Name of a boolean destination argument whose default value sets whether the app bar is expandable
 * on that destination.
 */
const val navArgExpandable: String = "toolbarLayoutIsExpandable"
/**
 * Name of a boolean destination argument whose default value sets whether the activity destination
 * opens as pop-over activity on a One UI tablet. No effect on non-tablet devices and non-oneui devices.
 * The pop-over is anchored to the top-start corner when launched from a [DrawerNavigationView],
 * and centered otherwise.
 */
const val navArgPopOver: String = "activityIsPopOver"

/**
 * Consulted by [DrawerLayout.setupNavigation] before a drawer item navigates away from the current
 * destination. Reselecting the current destination does not consult the guard.
 */
fun interface NavigationGuard {
    /**
     * @param item The selected drawer menu item.
     * @param proceed Completes the selection later, e.g. from a confirmation dialog. Only the first
     * call has an effect, and it is ignored once the destination has changed or the binding has been
     * replaced or disposed.
     * @return true to navigate immediately; false to hold the selection, leaving the drawer open on
     * the current destination until [proceed] is called (if ever).
     */
    fun onBeforeNavigate(item: MenuItem, proceed: () -> Unit): Boolean
}

/**
 * Sets up navigation for [DrawerLayout] with a [DrawerNavigationView] and [NavHostFragment].
 * Supports both XML and programmatically created navigation graphs (NavGraphBuilder DSL).
 * Repeated setup replaces this control's previous binding. Listeners and app-bar reset callbacks are
 * removed on detach and restored on reattachment; lifecycle destruction disposes the binding.
 *
 * @param drawerNavigationView The [DrawerNavigationView] containing the [navigation menu][dev.oneuiproject.oneui.navigation.widget.DrawerMenuView] to be linked with navigation actions.
 * @param navHostFragment The [NavHostFragment] that hosts the navigation graph and manages navigation transactions.
 * @param configuration Optional [AppBarConfiguration] to customize top-level destinations and drawer behavior.
 *                      By default, uses the menu from [drawerNavigationView] and this [DrawerLayout] as the drawer layout.
 * @param toolbarBackThreshold The threshold (from 0.0 to 1.0) at which the [DrawerLayout] toolbar switches its title, subtitle and navigation icon
 * to those of the back destination during predictive back animation progress. Defaults to 0.75f.
 * @param lockWithDrawer Whether to update the lock state of the [DrawerNavigationView] when the drawer's lock state changes. Defaults to true.
 * @param navigationGuard Optional [NavigationGuard] consulted before a drawer item navigates away from
 * the current destination, e.g. to confirm discarding unsaved changes. Defaults to null (no guard).
 *
 * By default, the back stack will be popped back to the navigation graph's start destination except
 * for Activity and FloatingWindow destinations and for menu items that have `android:menuCategory="secondary"`.
 *
 * Usage example:
 * ```
 * drawerLayout.setupNavigation(drawerNavigationView, navHostFragment)
 * ```
 *
 * @see DrawerNavigationView
 * @see NavHostFragment
 * @see AppBarConfiguration
 */
@JvmName("setup")
@JvmOverloads
fun <T: DrawerLayout> T.setupNavigation(
    drawerNavigationView: DrawerNavigationView,
    navHostFragment: NavHostFragment,
    configuration: AppBarConfiguration = AppBarConfiguration(drawerNavigationView.getDrawerMenu(), this),
    @FloatRange(0.0, 1.0)
    toolbarBackThreshold: Float = 0.75f,
    lockWithDrawer: Boolean = true,
    navigationGuard: NavigationGuard? = null
) {

    (getTag(R.id.tag_drawer_navigation_binding) as? NavigationBinding)?.dispose()

    if (lockWithDrawer) {
        setDrawerLockListener { isLocked ->
            drawerNavigationView.updateLock(isLocked)
        }
    }

    val navController = navHostFragment.navController
    val startDestination = navController.graph.findStartDestination()

    val onBackAppBarHandler = OnBackAppBarHandler(this, navController, configuration, toolbarBackThreshold)
        .apply { this.startDestination = startDestination }

    fun select(item: MenuItem): DrawerNavigationView.ItemSelectionResult {
        // Anchor to the side the drawer is on.
        val handled = onDestinationSelected(item, navController) { PopOverOptions.topStartAnchored(it) }
        val destinationNode = if (handled) navController.currentDestination!!.parent!!.findNode(item.itemId) else null
        val dismissModalDrawer = handled && destinationNode !is FloatingWindow &&
            destinationNode !is ActivityNavigator.Destination
        if (dismissModalDrawer) {
            if (isActionMode) endActionMode()
            if (isSearchMode) endSearchMode()
            if (this is NavDrawerLayout) {
                closeNavRailOnBack = item.itemId == startDestination.id
            }
        } else if (!handled) {
            navController.currentDestination?.let {
                drawerNavigationView.updateSelectedItem(it)
            }
        }
        return DrawerNavigationView.ItemSelectionResult(handled, dismissModalDrawer)
    }

    lateinit var binding: NavigationBinding
    drawerNavigationView.setNavigationItemSelectionHandler { item ->
        if (item.itemId == navController.currentDestination?.id) {
            val dismissModalDrawer =
                this !is NavDrawerLayout || !isFloatingDrawerActive()
            return@setNavigationItemSelectionHandler DrawerNavigationView.ItemSelectionResult(
                handled = false, dismissModalDrawer = dismissModalDrawer)
        }

        if (navigationGuard != null) {
            val origin = navController.currentBackStackEntry
            var settled = false
            val proceed = proceed@{
                // Only the first call counts, and only while this binding and its origin are current.
                if (settled || getTag(R.id.tag_drawer_navigation_binding) !== binding ||
                    navController.currentBackStackEntry !== origin) return@proceed
                settled = true
                val result = select(item)
                drawerNavigationView.finishItemSelection(result.handled, result.dismissModalDrawer)
            }
            if (!navigationGuard.onBeforeNavigate(item, proceed)) {
                navController.currentDestination?.let { drawerNavigationView.updateSelectedItem(it) }
                return@setNavigationItemSelectionHandler DrawerNavigationView.ItemSelectionResult(
                    handled = false, dismissModalDrawer = false)
            }
            if (settled) {
                // proceed() ran synchronously inside the guard and already finished the selection.
                return@setNavigationItemSelectionHandler DrawerNavigationView.ItemSelectionResult(
                    handled = true, dismissModalDrawer = false)
            }
            settled = true
        }

        select(item)
    }

    binding = NavigationBinding(
        this,
        navHostFragment,
        onBackAppBarHandler,
        R.id.tag_drawer_navigation_binding,
        onDestination = { drawerNavigationView.updateSelectedItem(it) },
        onDispose = {
            drawerNavigationView.setNavigationItemSelectedListener(null)
            if (lockWithDrawer) setDrawerLockListener(null)
        }
    )
    binding.start()
}

/**
 * Overload for programmatic navigation graph creation using NavGraphBuilder DSL.
 *
 * Example usage:
 * ```
 * navDrawerLayout.setupNavigation(
 *     drawerNavigationView,
 *     navHostFragment,
 *     startDestination = "widgets_dest"
 * ) {
 *     mainNavGraph()
 * }
 * ```
 */
@JvmName("setupDsl")
@JvmOverloads
fun <T: DrawerLayout> T.setupNavigation(
    drawerNavigationView: DrawerNavigationView,
    navHostFragment: NavHostFragment,
    startDestination: KClass<*>,
    route: KClass<*>? = null,
    configuration: AppBarConfiguration = AppBarConfiguration(drawerNavigationView.getDrawerMenu(), this),
    @FloatRange(0.0, 1.0)
    toolbarBackThreshold: Float = 0.75f,
    lockWithDrawer: Boolean = true,
    navigationGuard: NavigationGuard? = null,
    builder: NavGraphBuilder.() -> Unit
) {
    val navController = navHostFragment.navController
    (getTag(R.id.tag_drawer_navigation_binding) as? NavigationBinding)?.dispose()

    val graph: NavGraph = navController.createGraph(
        startDestination = startDestination,
        route = route,
        builder = builder
    )
    navController.graph = graph
    setupNavigation(drawerNavigationView, navHostFragment, configuration, toolbarBackThreshold, lockWithDrawer, navigationGuard)
}

private fun onDestinationSelected(
    item: MenuItem,
    navController: NavController,
    popOverOptions: (Context) -> PopOverOptions = { PopOverOptions.centerAnchored(it) }
): Boolean {
    val builder = NavOptions.Builder()
        .setLaunchSingleTop(true)
        .setRestoreState(true)

    val destinationNode = navController.currentDestination!!.parent!!.findNode(item.itemId)
    val isDestinationActivity = destinationNode is ActivityNavigator.Destination
    if (!isDestinationActivity
        && destinationNode !is FloatingWindow
        && item.order and Menu.CATEGORY_SECONDARY == 0) {
        builder.setPopUpTo(navController.graph.findStartDestination().id, inclusive = false, saveState = true)
    }

    return try {
        if (isDestinationActivity) {
            navController.navigateToActivity(destinationNode, null, builder.build(), popOverOptions)
        } else {
            navController.navigate(item.itemId, null, builder.build())
        }
        true
    } catch (_: IllegalArgumentException) {
        false
    }
}

/**
 * Sets up navigation for [ToolbarLayout] with a [BottomTabLayout] and [NavHostFragment].
 * Supports both XML and programmatically created navigation graphs (NavGraphBuilder DSL).
 * Repeated setup replaces this control's previous binding. Listeners and app-bar reset callbacks are
 * removed on detach and restored on reattachment; lifecycle destruction disposes the binding.
 *
 * @param bottomTabLayout The [BottomTabLayout] to be linked with navigation actions.
 * @param navHostFragment The [NavHostFragment] that hosts the navigation graph and manages navigation transactions.
 * @param configuration Optional [AppBarConfiguration] to customize top-level destinations and drawer behavior.
 *                      By default, uses the menu from the [bottomTabLayout].
 * @param toolbarBackThreshold The threshold (from 0.0 to 1.0) at which the [ToolbarLayout] toolbar switches its title, subtitle and navigation icon
 * to those of the back destination during predictive back animation progress. Defaults to 0.75f.
 *
 * By default, the back stack will be popped back to the navigation graph's start destination except
 * for Activity and FloatingWindow destinations and for menu items that have `android:menuCategory="secondary"`.
 *
 * Usage example:
 * ```
 * toolbarLayout.setupNavigation(bottomTabLayout, navHostFragment)
 * ```
 *
 * @see NavHostFragment
 * @see AppBarConfiguration
 */
@JvmName("setup")
@JvmOverloads
fun <T: ToolbarLayout>T.setupNavigation(
    bottomTabLayout: BottomTabLayout,
    navHostFragment: NavHostFragment,
    configuration: AppBarConfiguration = AppBarConfiguration(bottomTabLayout.bottomTabLayoutMenu, null),
    @FloatRange(0.0, 1.0)
    toolbarBackThreshold: Float = 0.75f
) {
    (getTag(R.id.tag_bottom_navigation_binding) as? NavigationBinding)?.dispose()
    val navController = navHostFragment.navController
    val startDestination = navController.graph.findStartDestination()

    val onBackAppBarHandler = OnBackAppBarHandler(this, navController, configuration, toolbarBackThreshold)
        .apply { this.startDestination = startDestination }

    bottomTabLayout.setOnMenuItemClickListener { item ->
        if (item.itemId == navController.currentDestination?.id) {
            return@setOnMenuItemClickListener true
        }

        onDestinationSelected(item, navController).also { handled ->
            if (handled) {
                val destinationNode = navController.currentDestination!!.parent!!.findNode(item.itemId)
                if (destinationNode !is FloatingWindow
                    && destinationNode !is ActivityNavigator.Destination) {
                    if (isActionMode) endActionMode()
                    if (isSearchMode) endSearchMode()
                    bottomTabLayout.setSelectedItem(item.itemId)
                    return@also
                }
            }
            navController.currentDestination?.let {
                bottomTabLayout.setSelectedItem(it.id)
            }
        }
    }

    NavigationBinding(
        this,
        navHostFragment,
        onBackAppBarHandler,
        R.id.tag_bottom_navigation_binding,
        onDestination = { bottomTabLayout.setSelectedItem(it.id) },
        onDispose = { bottomTabLayout.setOnMenuItemClickListener(null) }
    ).start()
}

/**
 * Overload for programmatic navigation graph creation using NavGraphBuilder DSL.
 *
 * Example usage:
 * ```
 * toolbarLayout.setupNavigation(
 *     bottomTabLayout,
 *     navHostFragment,
 *     startDestination = "widgets_dest"
 * ) {
 *     mainNavGraph()
 * }
 * ```
 */
@JvmName("setupDsl")
@JvmOverloads
fun <T: ToolbarLayout>T.setupNavigation(
    bottomTabLayout: BottomTabLayout,
    navHostFragment: NavHostFragment,
    startDestination: KClass<*>,
    route: KClass<*>? = null,
    configuration: AppBarConfiguration = AppBarConfiguration(bottomTabLayout.bottomTabLayoutMenu, null),
    @FloatRange(0.0, 1.0)
    toolbarBackThreshold: Float = 0.75f,
    builder: NavGraphBuilder.() -> Unit
) {
    val navController = navHostFragment.navController

    (getTag(R.id.tag_bottom_navigation_binding) as? NavigationBinding)?.dispose()
    val graph: NavGraph = navController.createGraph(
        startDestination = startDestination,
        route = route,
        builder = builder
    )
    navController.graph = graph
    setupNavigation(bottomTabLayout, navHostFragment, configuration, toolbarBackThreshold)
}


private fun NavController.navigateToActivity(
    destination: Destination,
    args: SavedState?,
    navOptions: NavOptions?,
    popOverOptions: (Context) -> PopOverOptions
): NavDestination? {
    checkNotNull(destination.intent) {
        ("Destination ${destination.id} does not have an Intent set.")
    }
    val intent = Intent(destination.intent)

    val hostActivity = context.activity

    if (hostActivity == null) {
        // If we're not launching from an Activity context we have to launch in a new task.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (navOptions != null && navOptions.shouldLaunchSingleTop()) {
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
    if (hostActivity != null) {
        val hostIntent = hostActivity.intent
        if (hostIntent != null) {
            val hostCurrentId = hostIntent.getIntExtra(EXTRA_NAV_CURRENT, 0)
            if (hostCurrentId != 0) {
                intent.putExtra(EXTRA_NAV_SOURCE, hostCurrentId)
            }
        }
    }
    val destId = destination.id
    intent.putExtra(EXTRA_NAV_CURRENT, destId)
    val resources = context.resources
    if (navOptions != null) {
        val popEnterAnim = navOptions.popEnterAnim
        val popExitAnim = navOptions.popExitAnim
        if (
            popEnterAnim > 0 && resources.getResourceTypeName(popEnterAnim) == "animator" ||
            popExitAnim > 0 && resources.getResourceTypeName(popExitAnim) == "animator"
        ) {
            Log.w(
                "Navigation",
                "Activity destinations do not support Animator resource. Ignoring " +
                        "popEnter resource ${resources.getResourceName(popEnterAnim)} and " +
                        "popExit resource ${resources.getResourceName(popExitAnim)} when " +
                        "launching $destination"
            )
        } else {
            // For use in applyPopAnimationsToPendingTransition()
            intent.putExtra(EXTRA_POP_ENTER_ANIM, popEnterAnim)
            intent.putExtra(EXTRA_POP_EXIT_ANIM, popExitAnim)
        }
    }
    if (hostActivity != null && DeviceInfo.isOneUI()) {
        // We're not allowed to use ActivityOptions for non-activity context
        val isPopOverActivity = destination.arguments[navArgPopOver]?.defaultValue == true
        if (isPopOverActivity) {
            val popoverOptions = popOverOptions(context)
            @SuppressLint("NewApi")//OneUI starts with API 28+
            val activityOptions = ActivityOptions.makeBasic().apply {
                semSetPopOverOptions(
                    popoverOptions.popOverSize.getWidthArray(),
                    popoverOptions.popOverSize.getHeightArray(),
                    popoverOptions.anchor.getPointArray(),
                    popoverOptions.anchorPositions.getFlagArray()
                )
            }
            context.startActivity(intent, activityOptions.toBundle())
        } else {
            context.startActivity(intent)
        }
    }else {
        context.startActivity(intent)
    }

    if (navOptions != null && hostActivity != null) {
        var enterAnim = navOptions.enterAnim
        var exitAnim = navOptions.exitAnim
        if (
            enterAnim > 0 && (resources.getResourceTypeName(enterAnim) == "animator") ||
            exitAnim > 0 && (resources.getResourceTypeName(exitAnim) == "animator")
        ) {
            Log.w(
                "Navigation",
                "Activity destinations do not support Animator resource. " +
                        "Ignoring " +
                        "enter resource " +
                        resources.getResourceName(enterAnim) +
                        " and exit resource " +
                        resources.getResourceName(exitAnim) +
                        "when " +
                        "launching " +
                        destination
            )
        } else if (enterAnim >= 0 || exitAnim >= 0) {
            enterAnim = enterAnim.coerceAtLeast(0)
            exitAnim = exitAnim.coerceAtLeast(0)
            @Suppress("DEPRECATION")
            hostActivity.overridePendingTransition(enterAnim, exitAnim)
        }
    }

    // You can't pop the back stack from the caller of a new Activity,
    // so we don't add this navigator to the controller's back stack
    return null
}
