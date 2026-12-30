@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.layout

import android.annotation.SuppressLint
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Configuration.ORIENTATION_LANDSCAPE
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.AttributeSet
import android.util.Log
import android.graphics.Rect
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.MotionEvent
import android.view.RoundedCorner
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.ViewStub
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
import android.widget.TextView
import androidx.annotation.CallSuper
import androidx.annotation.IntRange
import androidx.annotation.RequiresApi
import androidx.annotation.RestrictTo
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.appcompat.oneui.common.BlurSupportable
import androidx.appcompat.oneui.common.internal.policy.BlurInfoState
import androidx.appcompat.view.ActionMode
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.SemSearchView
import androidx.appcompat.widget.Toolbar
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.ContextCompat
import androidx.core.content.res.use
import androidx.core.content.withStyledAttributes
import androidx.core.view.OnApplyWindowInsetsListener
import androidx.core.view.SemBlurCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type.displayCutout
import androidx.core.view.WindowInsetsCompat.Type.ime
import androidx.core.view.WindowInsetsCompat.Type.navigationBars
import androidx.core.view.WindowInsetsCompat.Type.systemBars
import androidx.core.view.children
import androidx.core.view.descendants
import androidx.core.view.doOnLayout
import androidx.core.view.doOnNextLayout
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePaddingRelative
import androidx.core.widget.SeslScrollable
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.flowWithLifecycle
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.AppBarLayout.SESL_STATE_COLLAPSED
import com.google.android.material.appbar.CollapsingToolbarLayout
import com.google.android.material.appbar.model.AppBarModel
import com.google.android.material.appbar.model.view.AppBarView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.oneui.floatingactioncontainer.FloatingAware
import com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingGroupLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingGroupLayout.FloatingGroupAware
import com.google.android.material.oneui.floatingactioncontainer.FloatingToolbarLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingToolbarLayout.Companion.APP_BAR_STATE_HIDE
import com.google.android.material.oneui.floatingactioncontainer.FloatingTopLayout
import com.google.android.material.tabs.TabLayout
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.appCompatActivity
import dev.oneuiproject.oneui.ktx.asInflated
import dev.oneuiproject.oneui.ktx.fitsSystemWindows
import dev.oneuiproject.oneui.ktx.getThemeAttributeValue
import dev.oneuiproject.oneui.ktx.hideSoftInput
import dev.oneuiproject.oneui.ktx.isSoftKeyboardShowing
import dev.oneuiproject.oneui.layout.ToolbarLayout.ActionModeListener
import dev.oneuiproject.oneui.layout.ToolbarLayout.ActionModeMenuBehavior.BOTTOM_BAR
import dev.oneuiproject.oneui.layout.ToolbarLayout.ActionModeMenuBehavior.DYNAMIC
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.CLEAR_CLOSE
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.CLEAR_DISMISS
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.DISMISS
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchOnActionMode
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchOnActionMode.Concurrent
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchOnActionMode.Dismiss
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchOnActionMode.NoDismiss
import dev.oneuiproject.oneui.layout.internal.backapi.OnBackCallbackSynchronizer
import dev.oneuiproject.oneui.layout.internal.controller.inset.FloatingInsetController
import dev.oneuiproject.oneui.layout.internal.controller.AppBarContentStateController
import dev.oneuiproject.oneui.layout.internal.controller.SearchWidthAnimator
import dev.oneuiproject.oneui.layout.internal.backapi.BackHandlerToolbarLayoutImpl
import dev.oneuiproject.oneui.layout.internal.controller.navbuttons.NavButtonsControllerToolbarLayoutImpl
import dev.oneuiproject.oneui.layout.internal.suggestion.ToolbarLayoutSuggestionDelegate
import dev.oneuiproject.oneui.layout.internal.controller.navbuttons.NavButtonsController
import dev.oneuiproject.oneui.layout.internal.util.ActionModeBarFit
import dev.oneuiproject.oneui.layout.internal.util.Pill
import dev.oneuiproject.oneui.layout.internal.util.ToolbarLayoutUtils.hasCustomFloatingAware
import dev.oneuiproject.oneui.layout.internal.util.ToolbarLayoutUtils.reapplyCustomFloatingAware
import dev.oneuiproject.oneui.layout.internal.util.ToolbarLayoutUtils.setCustomFloatingAwareIfNone
import dev.oneuiproject.oneui.layout.internal.util.ToolbarLayoutUtils.setEnableFloatingItemBackground
import dev.oneuiproject.oneui.layout.internal.util.TopCorner
import dev.oneuiproject.oneui.layout.internal.util.topCornerClearance
import dev.oneuiproject.oneui.layout.internal.widget.SemActionModeToolbar
import dev.oneuiproject.oneui.layout.internal.widget.SemSearchModeToolbar
import dev.oneuiproject.oneui.layout.internal.widget.SemToolbar
import dev.oneuiproject.oneui.layout.suggestion.SuggestAppBarData
import dev.oneuiproject.oneui.layout.suggestion.SuggestionStyle
import dev.oneuiproject.oneui.utils.DeviceLayoutUtil
import dev.oneuiproject.oneui.utils.MenuSynchronizer
import dev.oneuiproject.oneui.utils.MenuSynchronizer.State
import dev.oneuiproject.oneui.utils.applyEdgeToEdge
import dev.oneuiproject.oneui.utils.internal.BADGE_LIMIT_NUMBER
import dev.oneuiproject.oneui.utils.internal.badgeCountToText
import dev.oneuiproject.oneui.widget.AdaptiveCoordinatorLayout
import dev.oneuiproject.oneui.widget.AdaptiveCoordinatorLayout.Companion.DEFAULT_SIDE_INSET_STRATEGY
import dev.oneuiproject.oneui.widget.AdaptiveCoordinatorLayout.SideInsetStrategy
import dev.oneuiproject.oneui.widget.DynamicPaddingFrameLayout
import dev.oneuiproject.oneui.widget.DynamicPaddingFrameLayout.PaddingProvider
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import dev.oneuiproject.oneui.utils.internal.LifecycleListenerRegistry
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import androidx.appcompat.R as appcompatR

//TODO(update kdoc for showTopFloatingBackground, showBottomFloatingBackground, resizeTopFloating
/**
 *  Custom collapsing Appbar like in any App from Samsung. Includes a [SearchView] and Samsung's ActionMode.
 *
 * **Important:**
 * - This view must be hosted within an [AppCompatActivity][androidx.appcompat.app.AppCompatActivity]
 * as it relies on AppCompat-specific features and theming. Otherwise, it will result to runtime exceptions.
 *
 * ## XML Attributes
 * The following XML attributes are supported:
 *
 * - `app:title`: Sets the toolbar's collapsed and expanded title.
 *    Can also be set programmatically via [setTitle].
 * - `app:subtitle`: Sets the toolbar's collapsed and expanded subtitle.
 *    Can also be set programmatically via [setSubtitle].
 * - `app:expandable`: Enables or disables the expanding toolbar. When disabled, the app bar stays collapsed;
 *    it still hides while the content scrolls and shows again at its top.
 *    Also accessible via the [isExpandable] property. Default is `true`.
 * - `app:expanded`: Sets the initial expanded/collapsed state when `app:expandable` is `true`.
 *    Also accessible via the [isExpanded] property. Default is `true`.
 * - `app:navigationIcon`: Sets the toolbar's navigation icon when [showNavigationButtonAsBack] is `false` (default).
 *    Tooltip should be set programmatically using [setNavigationButtonTooltip].
 * - `app:showNavButtonAsBack`: Displays the navigation button as a "back/up" affordance.
 *    When `true`, the button shows a back icon, sets the tooltip to "Navigate up", and invokes [androidx.activity.OnBackPressedDispatcher.onBackPressed] when clicked.
 *    Also accessible via the [showNavigationButtonAsBack] property. Default is `false`.
 * - `app:handleInsets`: Handles system and IME insets internally. Default is `true`.
 * - `app:toolbarGravity`: Sets the gravity for the toolbar(s). Default is `bottom`.
 * - `app:resizeTopFloating`: Applies the side inset strategy to the top floating container.
 *    Default is `false`; its normal width and margins are preserved.
 * - `app:landscapeHeightForStatusBar`: Sets the AppBar height threshold used for the
 *    landscape layout with a status bar. Default is `420`.
 *
 *  ## Setting the locations of the direct child views
 *  The locations of direct child views can be set by setting any of the following values to the
 *  `app:layout_location` attribute of the child view
 *
 * - `main_content` (default): The child will be added as the primary content of this layout.
 *    This view will have adaptive margins applied, which are managed by the layout.
 * - `appbar_header`: Sets this view as the custom title view for the expanded AppBarLayout.
 *    This is equivalent to invoking [setCustomTitleView].
 * - `appbar_overlay`: Adds the view over the expanded AppBarLayout, as Samsung Tips' category header.
 *    It is as tall as the expanded app bar and stays where it is while the app bar collapses: the
 *    content below covers it and it fades out by half way. Hidden while the app bar can't expand.
 * - `root`: Adds the view as a direct child of the CoordinatorLayout.
 *    Typically overlaps with the `main_content` view.
 * - `root_bounded`: Similar to `root`, but constrained within the same side margins
 *    applied to `main_content`.
 * - `backdrop`: Adds the view behind the entire internal content and drawer hierarchy.
 *    Uses normal FrameLayout sizing, margins, gravity, and parent padding without adaptive
 *    content margins. Opaque foreground surfaces cover it. Decorative backdrops should
 *    remain noninteractive and use the default elevation.
 * - `top_floating`: Adds the view to the top floating layout.
 * - `bottom_floating`: Adds the view to the bottom floating layout.
 * - `toolbar_floating`: Adds the view to a floating layout centered at toolbar level,
 *    anchored to the collapsed toolbar row itself. Unlike `top_floating`, which sits below
 *    the toolbar, this projects its content into the toolbar row with a wrapping pill
 *    background. Visibility is controlled through [toolbarFloatingLayout].
 * - `top_floating_blur`: Same as `top_floating` but also applies dynamic blur
 *    to be handled by the floating layout for views implementing [BlurSupportable].
 *    Otherise, this behaves exactly the same as `top_floating`.
 * - `toolbar_floating_blur`: Same as `toolbar_floating` but also applies dynamic blur
 *    to be handled by the floating layout for views implementing [BlurSupportable].
 * - `bottom_floating_blur`: Same as `bottom_floating` but also applies dynamic blur
 *    to be handled by the floating layout for views implementing BlurSupportable.
 *    Behaves the exactly same as `bottom_floating` for non-BlurSupportable views.
 *
 * In the `*_floating_blur` locations, SESL floating bars ([BottomNavigationView], [TabLayout])
 * keep their own blur setting, as in SESL: they blur themselves only with a `*.BlurBackground`
 * style (rounded background); otherwise the floating layout's rounded, blurred projection is
 * their background.
 *
 * Bottom floating content wraps its content by default, even for a match_parent child. Set
 * `app:layout_fillFloatingWidth="true"` on the child to stretch it to the floating layout's width.
 */
open class ToolbarLayout @JvmOverloads constructor(
    @JvmField protected var context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs), OnApplyWindowInsetsListener {

    /**
     * Defines the behavior and location of the action mode menu.
     * This is returned by [ActionModeListener.getActionModeMenuBehavior].
     */
    enum class ActionModeMenuBehavior {
        /**
         * The menu's location is determined dynamically based on the screen width.
         * It will be shown in the toolbar on wider screens and in a bottom bar on narrower screens.
         */
        DYNAMIC,

        /** The menu is always displayed in a bottom bar, regardless of screen width. */
        BOTTOM_BAR,

        /** The menu is always displayed in the toolbar, regardless of screen width. */
        TOOLBAR
    }

    /**
     * Callbacks for an action mode session.
     *
     * @see startActionMode
     */
    interface ActionModeListener {
        /** Called at the start of [startActionMode].
         * These object references passed in the parameter should be used
         * during the lifetime of this action mode.
         *
         * @param menu The [Menu] to be used for action menu items.
         * @param menuInflater The [MenuInflater] to use for inflating the menu.
         *
         * Inflate the menu items for this action mode session using this menu and menuInflater.
         *
         * @see onMenuItemClicked */
        fun onInflateActionMenu(menu: Menu, menuInflater: MenuInflater)

        /** Called when the current action mode session is ended.*/
        fun onEndActionMode()

        /** Called when an action mode menu item is clicked.
         * @see onInflateActionMenu*/
        fun onMenuItemClicked(item: MenuItem): Boolean

        /** Called when the 'All' selector is clicked. This will not be triggered with [updateAllSelector].*/
        fun onSelectAll(isChecked: Boolean)

        /**
         * Determines the behavior and location of the action mode menu.
         *
         * Override this method to specify whether the menu should appear in the
         * [ActionModeMenuBehavior.TOOLBAR], a [ActionModeMenuBehavior.BOTTOM_BAR],
         * or be [ActionModeMenuBehavior.DYNAMIC] based on screen width.
         *
         * @return The desired [ActionModeMenuBehavior]. Defaults to [ActionModeMenuBehavior.DYNAMIC].
         */
        fun getActionModeMenuBehavior(): ActionModeMenuBehavior = DYNAMIC
    }

    /**
     * Options for the 'on back' behavior of when on search mode.
     *
     * @see startSearchMode
     * @see endSearchMode
     */
    enum class SearchModeOnBackBehavior {
        /**
         * Swipe gesture or back button press ends the search mode
         * and then unregisters its on back callback. This is intended to be used
         * in a search fragment of a multi-fragment activity
         */
        DISMISS,

        /** Similar to [DISMISS] but checks and clears the non-empty input query first. */
        CLEAR_DISMISS,

        /** Similar to [CLEAR_DISMISS] but it unregisters its onBackPressed callback
         * without ending the search mode. Intended to be used on a dedicated search activity. */
        CLEAR_CLOSE
    }

    /**
     * Styles of the bottom [SearchView] shown in [search mode][startSearchMode].
     *
     * @see startSearchMode
     * @see showHomeSearchView
     */
    enum class SearchViewStyle {
        /** One UI's bottom search view: an opaque search plate, blurred on supported devices. */
        DEFAULT,

        /**
         * A search plate lit by a soft pastel glow, with a gradient-coloured hint,
         * like the AI search bar of One UI apps.
         */
        AI
    }


    /**
     * Options for search mode behavior when [starting action mode][startActionMode]:
     *  Choose either [Dismiss], [NoDismiss] or [Concurrent].
     */
    sealed interface SearchOnActionMode {
        /**
         * Search mode will be dismissed if active. This is the default behavior if not specified.
         */
        data object Dismiss : SearchOnActionMode

        /**
         * Search mode will not be dismissed if active. It will return to search interface once action mode is ended.
         */
        data object NoDismiss : SearchOnActionMode

        /**
         * Same as [NoDismiss] but also show the search interface while in action mode.
         *
         * The [searchModeListener] is required if the search mode is inactive when initiating action mode.
         * If the search mode is active and no [SearchModeListener] is specified,
         * the existing listener for the current search mode will be used.
         * If specified, it overrides the current search mode listener.
         *
         * @property searchModeListener The listener for search mode events.
         * This is nullable, but a non-null listener is required if search mode is inactive.
         */
        data class Concurrent(internal val searchModeListener: SearchModeListener?) :
            SearchOnActionMode
    }

    /**
     * Model to represent the state of an "All" selector button for an action/selection mode.
     *
     * @property totalSelected The total number of items currently selected.
     * @property isChecked Indicates whether the "select all" checkbox should be checked.
     * Set to `true` if all visible items are selected. Set to `false` if not all visible items are selected.
     * Set to `null` if the state of the checkbox should remain unchanged.
     * @property isEnabled (Optional) Determines if the "select all" button is enabled.
     * Defaults to `true`. Set to `false` to disable the button.
     */
    data class AllSelectorState(
        @JvmField
        val totalSelected: Int = 0,
        @JvmField
        val isChecked: Boolean? = null,
        @JvmField
        val isEnabled: Boolean = true
    )

    internal val activity by lazy(LazyThreadSafetyMode.NONE) { context.appCompatActivity }

    private var allSelectorItemsCount = SELECTED_ITEMS_UNSET
    private var allSelectorEnabled = true
    private var allSelectorChecked: Boolean? = null

    private var actionModeListener: ActionModeListener? = null

    private var isSofInputShowing: Boolean = isSoftKeyboardShowing(true)

    internal open val backHandler by lazy(LazyThreadSafetyMode.NONE) {
        BackHandlerToolbarLayoutImpl(this@ToolbarLayout)
    }

    private val onBackCallbackSynchronizer: OnBackCallbackSynchronizer by lazy {
        OnBackCallbackSynchronizer(activity!!, this, backHandler)
    }

    private val floatingInsetController by lazy(LazyThreadSafetyMode.NONE) {
        FloatingInsetController(this)
    }

    internal val appBarContentStateController by lazy(LazyThreadSafetyMode.NONE) {
        AppBarContentStateController(this)
    }

    private val searchWidthAnimator by lazy(LazyThreadSafetyMode.NONE) {
        SearchWidthAnimator(floatingBottomLayoutSearch.findViewById(R.id.oui_des_floating_search_content))
    }

    internal var ablVerticalOffset = 0
        private set
    internal var navBarInsetBottom = 0
        private set

    /**
     * Interface definition for a callback to be invoked when the [AppBarLayout][appBarLayout]'s vertical
     * offset changes.
     */
    fun interface OnAppBarOffsetChangedListener {
        /**
         * Called when the app bar offset changes.
         *
         * @param abl The app bar layout.
         * @param verticalOffset The app bar's vertical offset, in pixels: 0 when expanded, negative when scrolled.
         * @param offsetRatio The expanded fraction, from 1 (fully expanded) to 0 (collapsed or hidden).
         */
        fun onOffsetChanged(abl: AppBarLayout, verticalOffset: Int, offsetRatio: Float)
    }

    /**
     * Interface definition for a callback to be invoked when the [bottom occlusion][getBottomOcclusion]
     * changes.
     */
    fun interface OnBottomOcclusionChangedListener {
        /**
         * Called when the bottom occlusion changes.
         *
         * @param occlusion The new []bottom occlusion][ToolbarLayout.getBottomOcclusion].
         * @param navBarInset The new bottom navigation bar inset.
         * @param ablCurrentHeight The current visible height of the AppBarLayout computed by adding
         * its static height and scrolled vertical offset.
         */
        fun onBottomOcclusionChanged(occlusion: Int, navBarInset: Int, ablCurrentHeight: Int)
    }


    /**
     * List of listeners to be invoked he [AppBarLayout][appBarLayout]'s vertical offset changes.
     **/
    private val appBarOffsetListeners =
        LifecycleListenerRegistry<OnAppBarOffsetChangedListener>()

    private val appBarOffsetListener by lazy (LazyThreadSafetyMode.NONE) {
        AppBarLayout.OnOffsetChangedListener { layout, verticalOffset ->
            updateAppBarOverlays()
            if (this@ToolbarLayout.ablVerticalOffset != verticalOffset) {
                this@ToolbarLayout.ablVerticalOffset = verticalOffset
                dispatchAppBarOffsetChanged()
            }

            if (isActionMode && actionModeToolbar!!.isVisible) {
                val layoutPosition = abs(appBarLayout.top)
                val collapsingTblHeight = collapsingToolbarLayout.height
                val alphaRange = collapsingTblHeight * 0.17999999f
                val toolbarTitleAlphaStart = collapsingTblHeight * 0.35f

                val actionModeTitleAlpha = if (appBarLayout.seslIsCollapsed()) {
                    1.0f
                } else {
                    (150.0f / alphaRange * (layoutPosition - toolbarTitleAlphaStart) / 255f).coerceIn(
                        0f,
                        1f
                    )
                }
                actionModeToolbar?.setTitleAlpha(actionModeTitleAlpha)
            }
        }
    }

    private var layoutRes: Int = 0

    private var _expandable: Boolean = false
    private var expandedPortrait: Boolean = true
    private var _collapsedTitle: CharSequence? = null
    private var _titleExpanded: CharSequence? = null
    private var customTitleViewReference: WeakReference<View>? = null
    private var _collapsedSubtitle: CharSequence? = null
    private var _subtitleExpanded: CharSequence? = null
    private var navigationIcon: Drawable? = null

    private var _showNavigationButtonAsBack = false
    private var _showNavigationButton = false

    /**
     * Whether the floating bottom layout draws its rounded background behind the `bottom_floating`
     * children, as [R.attr.showBottomFloatingBackground] sets. Lets one screen of a shared layout
     * opt back in. Action mode uses its own and applies this again when it ends.
     */
    var showBottomFloatingBackground = true
        set(value) {
            if (field == value) return
            field = value
            if (::floatingBottomLayout.isInitialized && !isActionMode) {
                floatingBottomLayout.setEnableFloatingItemBackground(value)
            }
        }
    private var resizeTopFloating = false

    internal lateinit var mainContainer: FrameLayout
        private set

    private lateinit var collapsingToolbarLayout: CollapsingToolbarLayout

    /** The [AppBarLayout] use by this view.*/
    lateinit var appBarLayout: AppBarLayout
        private set

    /** The main [Toolbar] use by this view.*/
    lateinit var toolbar: Toolbar
        private set

    /** The [FloatingToolbarLayout] used by this view. */
    lateinit var floatingToolbarLayout: FloatingToolbarLayout
        private set

    /** The [FloatingTopLayout] used by this view. */
    lateinit var floatingTopLayout: FloatingTopLayout
        private set

    /**
     * The [FloatingTopLayout] anchored at the vertical center of the toolbar row, used by
     * children placed with [ToolbarLayoutParams.TOOLBAR_FLOATING]. Unlike [floatingTopLayout]
     * (which sits below the toolbar) this one overlays the toolbar itself and wraps its
     * content, so the projection background hugs the child.
     */
    lateinit var toolbarFloatingLayout: FloatingTopLayout
        private set

    /** The [FloatingBottomLayout] used by this view. */
    lateinit var floatingBottomLayout: FloatingBottomLayout
        private set

    internal lateinit var adpCoordinatorLayout: AdaptiveCoordinatorLayout
        private set
    internal lateinit var footerParent: FrameLayout
        private set

    private var actionModeToolbar: SemActionModeToolbar? = null
    private var updateAllSelectorJob: Job? = null

    private var customFooterContainer: DynamicPaddingFrameLayout? = null
    private var customFooterPaddingProvider: PaddingProvider? = null
    private var bottomActionModeBar: BottomNavigationView? = null
    private var actionModeBarFit: ActionModeBarFit? = null
    private var toolbarGravity = Gravity.BOTTOM

    /** The [FloatingBottomLayout] that contains the search view. */
    internal lateinit var floatingBottomLayoutSearch: FloatingBottomLayout
        private set

    internal var searchToolbar: SemSearchModeToolbar? = null
    internal var homeSearchView: LinearLayout? = null
    private var homeSearchViewWidth = 0
    private var homeSearchModeListener: SearchModeListener? = null
    private var searchViewFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
    private var homeSearchViewVoiceButtonEnabled = true
    private var homeSearchViewHint: CharSequence? = null
    private var homeSearchPredictiveBackEnabled = true
    private var homeSearchViewStyle = SearchViewStyle.DEFAULT
    private var searchViewStyle = SearchViewStyle.DEFAULT
    private var searchModeOnBackBehavior: SearchModeOnBackBehavior = CLEAR_DISMISS

    /** For back callback state to react from search query.*/
    private var queryState: MutableStateFlow<String>? = null

    /**
     * The [SearchView] for [search mode][startSearchMode] or [action mode search][SearchOnActionMode].
     */
    internal var searchView: SearchView? = null
        private set

    private var searchModeListener: SearchModeListener? = null
    private var searchMenuItem: MenuItem? = null
    private var searchOnActionMode: SearchOnActionMode? = null
    private var showActionModeSearchPending = false
    private var backCallbackUpdaterJob: Job? = null
    private var menuSynchronizer: MenuSynchronizer? = null
    private var actionModeMenuBehavior: ActionModeMenuBehavior = DYNAMIC
    private var syncMenuPending = false

    private val suggestionDelegate by lazy(LazyThreadSafetyMode.NONE) {
        ToolbarLayoutSuggestionDelegate(this)
    }

    /**
     * Check if SearchMode is currently active.
     * @see startSearchMode
     * @see endSearchMode
     */
    var isSearchMode: Boolean = false
        private set

    /**
     * Active native [ActionMode] session, or `null` if inactive.
     */
    var actionMode: ActionMode? = null
        private set

    /**
     * Checks if the ActionMode is currently active.
     * @see startActionMode
     * @see endActionMode
     */
    var isActionMode: Boolean = false
        private set

    private var _handleInsets: Boolean = false

    internal var isImeAnimationRunning = false
        private set

    private var appliedImeInsetBottom = 0
    private var appliedTopInset = -1

    // Added to the top inset where the status bar doesn't keep the floating toolbar's pills clear of
    // the display's rounded top corners, as in landscape with the status bar hidden.
    private var cornerTopInset = 0
    private val cornerTopInsetUpdate = Runnable { updateCornerTopInset() }

    private fun ownsImeFocus(): Boolean {
        val focused = findFocus() ?: return false
        return hasWindowFocus() &&
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .isActive(focused)
    }

    private fun insetsForThisWindow(insets: WindowInsetsCompat): WindowInsetsCompat {
        val imeBottom = insets.getInsets(ime()).bottom
        val effectiveBottom = when {
            // Dialogs have their own input window. Keep the covered activity at its
            // place instead of following the dialog's keyboard.
            !hasWindowFocus() -> appliedImeInsetBottom
            // A dialog's closing IME animation can reach this window after it has
            // already received hidden insets. Do not replay that.
            appliedImeInsetBottom == 0 && !ownsImeFocus() -> 0
            else -> imeBottom
        }
        if (effectiveBottom == imeBottom) return insets
        return WindowInsetsCompat.Builder(insets)
            .setInsets(ime(), androidx.core.graphics.Insets.of(0, 0, 0, effectiveBottom))
            .setVisible(ime(), effectiveBottom > 0)
            .build()
    }

    /** The IME inset is held while the window is unfocused; re-dispatch only if it has since changed. */
    private fun imeInsetStaleAfterFocusLoss(): Boolean {
        val insets = ViewCompat.getRootWindowInsets(this) ?: return true
        return insetsForThisWindow(insets).getInsets(ime()).bottom != appliedImeInsetBottom
    }

    @VisibleForTesting
    internal val imeAnimationCallback by lazy(LazyThreadSafetyMode.NONE) {
        object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
            private fun WindowInsetsAnimationCompat.isImeAnimation() = (typeMask and ime()) != 0

            override fun onPrepare(animation: WindowInsetsAnimationCompat) {
                if (animation.isImeAnimation()) {
                    isImeAnimationRunning = true
                    if (appliedImeInsetBottom > 0 || ownsImeFocus()) {
                        floatingInsetController.onImeAnimationStart()
                        // A hidden app bar keeps its scroll position while the IME changes the content viewport.
                        applyExpanded(expanded = false, animate = true)
                    }
                }
            }

            override fun onProgress(
                insets: WindowInsetsCompat,
                runningAnimations: MutableList<WindowInsetsAnimationCompat>
            ): WindowInsetsCompat {
                if (isImeAnimationRunning) {
                    applyWindowInsets(insetsForThisWindow(insets))
                }
                return insets
            }

            override fun onEnd(animation: WindowInsetsAnimationCompat) {
                if (animation.isImeAnimation()) {
                    isImeAnimationRunning = false
                    floatingInsetController.onImeAnimationEnd()
                    // Ensure the final insets is applied
                    requestApplyInsets()
                }
            }
        }
    }

    internal var landscapeHeightForStatusBar: Int = 420
        private set

    internal open fun updateOnBackCallbackState() {
        if (isInEditMode) return
        if (getBackCallbackStateUpdate()) {
            onBackCallbackSynchronizer.startListening(true)
        } else {
            onBackCallbackSynchronizer.stopListening()
        }
    }

    /**
     * return true if on back callback should be registered.
     */
    @CallSuper
    protected open fun getBackCallbackStateUpdate(): Boolean {
        return when {
            //Let the system handle the dismissing
            //of the keyboard
            isSofInputShowing -> false
            isActionMode -> true
            isSearchMode -> {
                val searchView = searchView!!
                when ((searchView as SemSearchView).searchModeOBPBehavior) {
                    DISMISS, CLEAR_DISMISS -> true
                    CLEAR_CLOSE -> searchView.query.isNotEmpty()
                }
            }

            else -> false
        }
    }

    /**
     * Listener for the search mode.
     *
     * @see startSearchMode
     * @see endSearchMode
     */
    interface SearchModeListener : SearchView.OnQueryTextListener {
        /**
         * Called when search mode is toggled active or inactive.
         */
        fun onSearchModeToggle(searchView: SearchView, isActive: Boolean)
    }

    protected open fun getDefaultNavigationIconResource(): Int? = null

    override fun addView(child: View, index: Int, params: ViewGroup.LayoutParams) {
        val toolbarLp = params as? ToolbarLayoutParams ?: ToolbarLayoutParams(LayoutParams(params))
        when (toolbarLp.layoutLocation) {
            APPBAR_HEADER -> setCustomTitleView(
                child,
                CollapsingToolbarLayout.LayoutParams(toolbarLp).apply { seslSetIsTitleCustom(true) }
            )

            ROOT, ROOT_BOUNDED -> {
                if (toolbarLp.layoutLocation == ROOT) {
                    child.setTag(R.id.tag_side_resize_excluded_view, true)
                }
                adpCoordinatorLayout.addView(child, cllpWrapper(toolbarLp))
                if (child is FloatingBottomLayout) {
                    child.setTag(R.id.tag_bind_scrollable, toolbarLp.bindToScrollable)
                    floatingInsetController.customBottomFloatingLayouts.add(child)
                }
            }

            APPBAR_OVERLAY -> {
                // Right after the app bar: drawn over its background, below the floating toolbar.
                adpCoordinatorLayout.addView(
                    child,
                    adpCoordinatorLayout.indexOfChild(appBarLayout) + 1,
                    cllpWrapper(toolbarLp).apply {
                        gravity = Gravity.TOP
                        height = appBarLayout.height
                    }
                )
                appBarOverlays += child
                updateAppBarOverlays()
            }

            BACKDROP -> {
                // Keep backdrops below the internal hierarchy, in their addition order.
                var backdropIndex = 0
                while (backdropIndex < childCount &&
                    (getChildAt(backdropIndex).layoutParams as? ToolbarLayoutParams)
                        ?.layoutLocation == BACKDROP
                ) {
                    backdropIndex++
                }
                super.addView(child, backdropIndex, toolbarLp)
            }

            TOP_FLOATING -> {
                floatingTopLayout.findViewById<LinearLayout>(R.id.top_floating_bar_container)
                    .addView(child, toolbarLp)
                floatingTopLayout.isVisible = true
                if (child is FloatingAware) floatingTopLayout.setCustomFloatingAwareIfNone(child)
            }

            TOP_FLOATING_BLUR -> {
                floatingTopLayout.findViewById<LinearLayout>(R.id.top_floating_bar_container)
                    .addView(child, toolbarLp)
                floatingTopLayout.isVisible = true
                if (::floatingTopLayout.isInitialized) attachFloatingBlur(child, floatingTopLayout)
                if (child is FloatingAware) floatingTopLayout.setCustomFloatingAwareIfNone(child)
            }

            TOOLBAR_FLOATING -> {
                toolbarFloatingLayout.findViewById<LinearLayout>(R.id.toolbar_floating_bar_container)
                    .addView(child, toolbarLp)
                toolbarFloatingLayout.isVisible = true
                if (child is FloatingAware) toolbarFloatingLayout.setCustomFloatingAwareIfNone(child)
                syncToolbarFloatingPill()
            }

            TOOLBAR_FLOATING_BLUR -> {
                toolbarFloatingLayout.findViewById<LinearLayout>(R.id.toolbar_floating_bar_container)
                    .addView(child, toolbarLp)
                toolbarFloatingLayout.isVisible = true
                if (::toolbarFloatingLayout.isInitialized) attachFloatingBlur(child, toolbarFloatingLayout)
                if (child is FloatingAware) toolbarFloatingLayout.setCustomFloatingAwareIfNone(child)
                syncToolbarFloatingPill()
            }

            BOTTOM_FLOATING -> {
                ensureCustomFooterContainer().addView(child, toolbarLp)
                syncFooterParentWidth()
                if (child is FloatingAware) floatingBottomLayout.setCustomFloatingAwareIfNone(child)
            }

            BOTTOM_FLOATING_BLUR -> {
                ensureCustomFooterContainer().addView(child, toolbarLp)
                syncFooterParentWidth()
                if (::floatingBottomLayout.isInitialized) attachFloatingBlur(child, floatingBottomLayout)
                if (child is FloatingAware) floatingBottomLayout.setCustomFloatingAwareIfNone(child)
            }

            DIRECT_CHILD -> {
                super.addView(child, index, toolbarLp)
            }

            // Defaults to MAIN_CONTENT
            else -> {
                if (child.id == R.id.toolbarlayout_coordinator_layout) {
                    super.addView(child, index, toolbarLp)
                } else {
                    mainContainer.addView(child, toolbarLp)
                }
            }
        }
    }

    override fun generateDefaultLayoutParams() =
        ToolbarLayoutParams(LayoutParams(MATCH_PARENT, MATCH_PARENT))

    override fun generateLayoutParams(attrs: AttributeSet) = ToolbarLayoutParams(context, attrs)

    /**
     * Hooks a [BlurSupportable] child of a `*_floating_blur` location into [floatingLayout]'s blur.
     *
     * SESL floating bars ([BottomNavigationView], [TabLayout]) blur themselves only when their style
     * asks for it (`seslBottomBarApplyBlur`/`seslTabApplyBlur`, i.e. the `*.BlurBackground` styles
     * with a rounded background). Canvas blur takes the shape of the view's outline, so forcing it
     * on such a bar with a transparent background paints a square over the floating layout's
     * rounded projection. As in SESL, those bars are left to the projection unless they blur
     * themselves. Other [BlurSupportable] views get blur applied here.
     */
    @SuppressLint("RestrictedApi")
    private fun attachFloatingBlur(child: View, floatingLayout: FloatingGroupLayout) {
        if (child !is BlurSupportable) return
        val isSeslBar = child is BottomNavigationView || child is TabLayout
        // Not registered either: the floating layout re-applies blur to all registered targets.
        if (isSeslBar && !child.isBlurApplied()) return
        floatingLayout.addBlurInvalidateTargetViews(child)
        if (!isSeslBar) child.applyBlurInfo(context)
    }

    private fun ensureCustomFooterContainer(): DynamicPaddingFrameLayout {
        if (customFooterContainer == null) {
            customFooterContainer = DynamicPaddingFrameLayout(context).apply {
                layoutParams = LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                setPaddingProvider(customFooterPaddingProvider)
            }
            footerParent.addView(customFooterContainer, 0)
        }
        return customFooterContainer!!
    }

    private fun setCustomFooterVisible(visible: Boolean) {
        customFooterContainer?.isVisible = visible
        syncFooterParentWidth()
    }

    /**
     * [footerParent] is wrap_content, so custom footer children wrap their content by default.
     * Let it fill the floating layout while the visible custom footer has a non-GONE child that
     * opted in with [ToolbarLayoutParams.fillFloatingWidth], and restore wrap_content otherwise
     * (e.g. while the footer is hidden for action/search mode, or that child is gone).
     *
     * A gone child must not count: a screen that keeps a hidden fill-width bar beside its own
     * buttons would otherwise show those buttons in a full-width floating background.
     *
     * @param inMeasure Called from [onMeasure]. A child's visibility change requests layout up
     * through this layout, so the width is picked again before the footer is measured; the views
     * down to [footerParent] are marked instead of requesting another layout pass.
     */
    private fun syncFooterParentWidth(inMeasure: Boolean = false) {
        val container = customFooterContainer ?: return
        val fill = container.isVisible && container.children.any {
            !it.isGone && (it.layoutParams as? ToolbarLayoutParams)?.fillFloatingWidth == true
        }
        val width = if (fill) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
        val lp = footerParent.layoutParams ?: return
        if (lp.width == width) return
        lp.width = width
        if (!inMeasure) {
            footerParent.layoutParams = lp
            return
        }
        var view: View? = footerParent
        while (view != null && view !== this) {
            view.forceLayout()
            view = view.parent as? View
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        syncFooterParentWidth(inMeasure = true)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    /**
     * Sets a custom [PaddingProvider] for the footer view.
     *
     * This allows for dynamic adjustment of the footer's horizontal padding. The provider
     * will be used to calculate the appropriate horizontal padding, which are then applied
     * to the custom footer view.
     *
     * The padding is automatically recalculated and applied when the layout's configuration
     * or size changes.
     *
     * @param provider The [PaddingProvider] to use for calculating the footer's horizontal padding.
     *
     * @see [R.attr.layout_location]
     */
    fun setCustomFooterPaddingProvider(provider: PaddingProvider) {
        if (provider === customFooterPaddingProvider) return
        customFooterPaddingProvider = provider
        customFooterContainer?.setPaddingProvider(customFooterPaddingProvider)
    }

    internal open val navButtonsController: NavButtonsController by lazy(LazyThreadSafetyMode.NONE) {
        NavButtonsControllerToolbarLayoutImpl(toolbar)
    }

    init {
        setWillNotDraw(true)
        activity?.applyEdgeToEdge()
        clipChildren = false
        clipToPadding = false
        context.withStyledAttributes(attrs, R.styleable.ToolbarLayout, 0, 0) {
            layoutRes = getResourceId(
                R.styleable.ToolbarLayout_android_layout,
                0
            )
            toolbarGravity = getInt(R.styleable.ToolbarLayout_toolbarGravity, Gravity.BOTTOM)

            if (layoutRes != 0) {
                Log.w(this@ToolbarLayout::class.simpleName, "Inflating custom layout")
                LayoutInflater.from(context).inflate(layoutRes, this@ToolbarLayout, true)
            } else {
                inflateDefaultView()
            }

            showBottomFloatingBackground = getBoolean(R.styleable.ToolbarLayout_showBottomFloatingBackground, true)
            resizeTopFloating = getBoolean(R.styleable.ToolbarLayout_resizeTopFloating, false)

            setupViews()
            setupActionBar()

            _expandable = getBoolean(R.styleable.ToolbarLayout_expandable, true)
            if (hasValue(R.styleable.ToolbarLayout_expanded)) {
                if (_expandable) {
                    expandedPortrait = getBoolean(R.styleable.ToolbarLayout_expanded, true)
                } else {
                    Log.w(
                        TAG,
                        "`app:expanded` attribute is ignored when `app:expandable` is false."
                    )
                }
            }

            _showNavigationButtonAsBack =
                getBoolean(R.styleable.ToolbarLayout_showNavButtonAsBack, false)
            navigationIcon = getDrawable(R.styleable.ToolbarLayout_navigationIcon)
                ?: getDefaultNavigationIconResource()?.let { d ->
                    ContextCompat.getDrawable(
                        context,
                        d
                    )
                }
            _collapsedTitle = getString(R.styleable.ToolbarLayout_title)
            _titleExpanded = _collapsedTitle
            _subtitleExpanded = getString(R.styleable.ToolbarLayout_subtitle)
            _collapsedSubtitle = _subtitleExpanded
            _handleInsets = getBoolean(R.styleable.ToolbarLayout_handleInsets, true)
            landscapeHeightForStatusBar =
                getInt(R.styleable.ToolbarLayout_landscapeHeightForStatusBar, 420)

            if (hasValue(R.styleable.ToolbarLayout_android_background)) {
                background = getDrawable(R.styleable.ToolbarLayout_android_background)
            } else {
                setBackgroundColor(context.getThemeAttributeValue(androidx.appcompat.R.attr.roundedCornerColor)!!.data)
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener  (this@ToolbarLayout, this@ToolbarLayout)
    }

    open fun inflateDefaultView() {
        LayoutInflater.from(context)
            .inflate(R.layout.oui_des_layout_tbl_main, this@ToolbarLayout, true)
    }

    private fun setupViews() {
        adpCoordinatorLayout =
            findViewById<AdaptiveCoordinatorLayout>(R.id.toolbarlayout_coordinator_layout).apply {
                landscapeHeightForStatusBar = this@ToolbarLayout.landscapeHeightForStatusBar
            }

        appBarLayout = adpCoordinatorLayout.findViewById<AppBarLayout>(R.id.toolbarlayout_app_bar)
            .apply {
                setTag(R.id.tag_side_resize_excluded_view, true)
                setUseFloatingToolbar(true)
            }

        collapsingToolbarLayout = appBarLayout.findViewById(R.id.toolbarlayout_collapsing_toolbar)

        floatingToolbarLayout =
            adpCoordinatorLayout.findViewById<FloatingToolbarLayout>(R.id.sesl_floating_toolbar_layout)
                .apply {
                    setTag(R.id.tag_side_resize_excluded_view, true)
                    enableAutoFadingEdgeBottomOffset(true)
                    // The pills follow the row's buttons, e.g. a menu change or action mode.
                    addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> scheduleCornerTopInsetUpdate() }
                }

        floatingTopLayout = adpCoordinatorLayout.findViewById<FloatingTopLayout>(R.id.top_floating_bar)
            .apply {
                setTag(R.id.tag_side_resize_excluded_view, !resizeTopFloating)
            }

        toolbarFloatingLayout = adpCoordinatorLayout.findViewById<FloatingTopLayout>(R.id.toolbar_floating_bar)
            .apply {
                setTag(R.id.tag_side_resize_excluded_view, true)
                // The pill is centered on its content, so content that is shown, hidden or resized later moves it.
                findViewById<View>(R.id.toolbar_floating_bar_container)
                    .addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                        if (bottom - top != oldBottom - oldTop) syncToolbarFloatingPill()
                    }
            }

        floatingBottomLayout = adpCoordinatorLayout.findViewById<FloatingBottomLayout>(R.id.floating_bottom_layout)
            .apply {
                setEnableFloatingItemBackground(showBottomFloatingBackground)
                manageFadingEdgeBottomOffset = true
            }

        floatingBottomLayoutSearch =
            adpCoordinatorLayout.findViewById<FloatingBottomLayout>(R.id.floating_bottom_layout_search)
                .apply { manageFadingEdgeBottomOffset = true }

        toolbar = floatingToolbarLayout.findViewById<Toolbar>(R.id.toolbarlayout_main_toolbar).apply {
            // SESL's Toolbar sets its top padding and height on attach and configuration changes, which moves the
            // row's middle that the toolbar-level pill centers on.
            addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (top != oldTop || bottom - top != oldBottom - oldTop) syncToolbarFloatingPill()
            }
        }

        mainContainer = adpCoordinatorLayout.findViewById(R.id.tbl_main_content)

        footerParent = floatingBottomLayout.findViewById(R.id.tbl_footer_parent)

        floatingBottomLayoutSearch.enableAutoGoToTopOffsetMove()
        floatingBottomLayoutSearch.addOnLayoutChangeListener {
                _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) post { updateSearchContentWidths() }
        }

        floatingBottomLayout.enableAutoGoToTopOffsetMove()

        // Registered here rather than in onFinishInflate, which never runs for code-built layouts.
        appBarLayout.addOnOffsetChangedListener(appBarOffsetListener)
        appBarLayout.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            syncAppBarOverlayHeights()
            updateAppBarOverlays()
        }

        if (toolbarGravity != Gravity.BOTTOM) {
            floatingTopLayout.updateLayoutParams<CoordinatorLayout.LayoutParams> {
                anchorId = R.id.toolbarlayout_app_bar
                anchorGravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            }
            appBarLayout.addOnOffsetChangedListener { layout, verticalOffset ->
                // Keep the floating tab bar pinned at the collapsed app bar position
                // while the toolbar keeps floating into the app bar hide state.
                val ty = (layout.seslGetCollapsedHeight().toInt() - layout.bottom).coerceAtLeast(0)
                    .toFloat()
                if (floatingTopLayout.translationY != ty) floatingTopLayout.translationY = ty
            }

            floatingToolbarLayout.updateLayoutParams<CoordinatorLayout.LayoutParams> {
                anchorGravity = toolbarGravity or Gravity.CENTER_HORIZONTAL
            }
        }
    }

    private fun setupActionBar() {
        activity?.apply {
            try {
                setSupportActionBar(toolbar)
                supportActionBar!!.apply {
                    setDisplayHomeAsUpEnabled(false)
                    setDisplayShowTitleEnabled(false)
                }
            } catch (_: Throwable) {
                Log.e(TAG, "An error occurred while setting up the action bar.")
            }
        }
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        adpCoordinatorLayout.setSideInsetStrategy(sideInsetStrategyImpl, getResizeChildViews())
        navButtonsController.apply {
            showNavigationButtonAsBack = _showNavigationButtonAsBack
            showNavigationButton = _showNavigationButton
        }
        setNavigationButtonIcon(navigationIcon)
        applyCachedTitles()
        updateAppbarHeight()
    }

    /**
     * SESL's FloatingToolbarLayout sets the collapsing toolbar's minimum height while it measures (as sesl9 does),
     * after the app bar has been measured. The app bar is then laid out without being measured again, which clears
     * its layout request but not the collapsing toolbar's, so later requests from inside the collapsing toolbar (a
     * custom title view that changes size, for one) stop there and are never carried out. Hand such a request to
     * the app bar after each layout.
     */
    private val strandedTitleLayoutRepair = ViewTreeObserver.OnGlobalLayoutListener {
        if (collapsingToolbarLayout.isLayoutRequested && !appBarLayout.isLayoutRequested) {
            appBarLayout.requestLayout()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalLayoutListener(strandedTitleLayoutRepair)
        refreshLayout(resources.configuration)
        if (_handleInsets) {
            ViewCompat.setWindowInsetsAnimationCallback(this, imeAnimationCallback)
        }
        syncActionModeMenu()
        // The query observer is cancelled on detach; resume it for an active search.
        launchBackCallbackUpdater()
        updateOnBackCallbackState()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        viewTreeObserver.removeOnGlobalLayoutListener(strandedTitleLayoutRepair)
        ViewCompat.setWindowInsetsAnimationCallback(this, null)
        isImeAnimationRunning = false
        floatingInsetController.onImeAnimationEnd()
        backCallbackUpdaterJob?.cancel()
        searchWidthAnimator.end()
        // Re-registered by updateOnBackCallbackState() on the next attach.
        if (!isInEditMode) onBackCallbackSynchronizer.release()
        clearAppBarSuggestion()
        isTouching = false
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && _handleInsets && imeInsetStaleAfterFocusLoss()) requestApplyInsets()
        if (!hasWindowFocus && isTouching) {
            isTouching = false
            handlePendingActions()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        isTouching = false
        if (!isAttachedToWindow) return
        post { updateSearchContentWidths() }
        refreshLayout(newConfig)
        configExpandedPending = !isLandscape(newConfig) && expandedPortrait
        appBarLayout.doOnNextLayout { configExpandedPending = null }
        updateAppbarHeight()
        syncActionModeMenu()
        updateOnBackCallbackState()
        doOnLayout { floatingInsetController.onConfigurationChanged() }
    }

    /** The state a configuration change asked for, until the app bar's next layout applies it. */
    private var configExpandedPending: Boolean? = null

    private fun isLandscape(config: Configuration) = config.orientation == ORIENTATION_LANDSCAPE

    private fun refreshLayout(newConfig: Configuration) {
        applyExpanded(!isLandscape(newConfig) && expandedPortrait, appBarLayout.isLaidOut)
    }

    // Transient collapses (landscape, IME) must not overwrite the app's portrait expanded state.
    // A hidden or partly hidden bar is left alone: collapsing or expanding it brings it back onscreen over
    // content that is still scrolled, e.g. after a configuration change or its replay from insets.
    private fun applyExpanded(expanded: Boolean, animate: Boolean) {
        if (_expandable && !isAppBarHidden()) appBarLayout.setExpanded(expanded, animate)
    }

    private fun isAppBarHidden() = (appBarLayout.seslGetCurrentAppBarState() and APP_BAR_STATE_HIDE) != 0

    override fun dispatchConfigurationChanged(newConfig: Configuration) {
        val wasHidden = isAttachedToWindow && isAppBarHidden()
        super.dispatchConfigurationChanged(newConfig)
        // SESL keeps a fully hidden bar hidden but collapses a partly hidden one, which a window that grew
        // taller leaves behind (its old offset shows a strip). Hide it again unless hiding isn't allowed now.
        if (wasHidden) appBarLayout.seslSetHide(false)
    }

    private var sideInsetStrategyImpl: SideInsetStrategy = DEFAULT_SIDE_INSET_STRATEGY

    /**
     * Assigns a custom implementation of [SideInsetStrategy] to be used
     * for determining the side insets of the main content of this [ToolbarLayout].
     *
     * This will override the default behavior provided by
     * [DEFAULT_SIDE_INSET_STRATEGY][AdaptiveCoordinatorLayout.DEFAULT_SIDE_INSET_STRATEGY].
     *
     * @param sideInsetStrategy The custom [SideInsetStrategy] implementation to use.
     *
     * @see [AdaptiveCoordinatorLayout.ZERO_SIDE_INSET_STRATEGY].
     */
    @CallSuper
    open fun setSideInsetStrategy(sideInsetStrategy: SideInsetStrategy) {
        // For functional interfaces (lambdas), equality is by reference, not by logic.
        if (sideInsetStrategyImpl === sideInsetStrategy) return
        sideInsetStrategyImpl = sideInsetStrategy
        adpCoordinatorLayout.setSideInsetStrategy(sideInsetStrategy, getResizeChildViews())
    }

    internal open fun getResizeChildViews(): Set<View>? =
        adpCoordinatorLayout.children.filterNot { it.getTag(R.id.tag_side_resize_excluded_view) == true }
            .toSet()


    private fun updateAppbarHeight() {
        appBarLayout.isEnabled = _expandable
        // A bar that can't expand is as tall as its collapsed height, status bar inset included, as Samsung's
        // collapsed-only bars are (proportion 0). A fixed toolbar height left the inset out: the bar then sat below
        // its own collapsed line, read as hidden at rest, and the top of the content pushed it down to a collapsed
        // offset it could not leave.
        appBarLayout.seslSetCustomHeightProportion(!_expandable, 0f)
    }

    //
    // AppBar methods
    //

    /**
     * Set the title of both the collapsed and expanded Toolbar.
     * The expanded title might not be visible in landscape or on devices with small dpi.
     *
     * @see setTitle for setting the collapsed and expanded titles independently.
     * @see setCustomTitleView
     */
    open fun setTitle(title: CharSequence?) = setTitle(title, title)

    /**
     * Set the title of the collapsed and expanded Toolbar independently.
     * The expanded title might not be visible in landscape or on devices with small dpi.
     *
     * @see setCustomTitleView
     * @see expandedTitle
     * @see collapsedTitle
     */
    fun setTitle(expandedTitle: CharSequence?, collapsedTitle: CharSequence?) {
        this.collapsedTitle = collapsedTitle
        this.expandedTitle = expandedTitle
    }

    /**
     * The title for the expanded Toolbar.
     *
     * @see setCustomTitleView
     * @see collapsedTitle
     */
    var expandedTitle: CharSequence?
        get() = _titleExpanded
        set(value) {
            if (_titleExpanded == value) return
            collapsingToolbarLayout.title = value.also { _titleExpanded = it }
        }

    /**
     * The title for the collapsed Toolbar.
     *
     * @see expandedTitle
     */
    var collapsedTitle: CharSequence?
        get() = _collapsedTitle
        set(value) {
            if (_collapsedTitle == value) return
            toolbar.title = value.also { _collapsedTitle = it }
        }

    /**
     * Set the subtitle of both the collapsed and expanded Toolbar.
     * The expanded title might not be visible in landscape or on devices with small dpi.
     *
     * @see expandedSubtitle
     * @see collapsedSubtitle
     */
    fun setSubtitle(subtitle: CharSequence?) {
        this.expandedSubtitle = subtitle
        this.collapsedSubtitle = subtitle
    }

    /**
     * The subtitle of the expanded Toolbar.
     * This might not be visible in landscape or on devices with small dpi.
     *
     * @see collapsedSubtitle
     */
    var expandedSubtitle: CharSequence?
        get() = _subtitleExpanded
        set(value) {
            if (_subtitleExpanded == value) return
            collapsingToolbarLayout.seslSetSubtitle(value.also { _subtitleExpanded = it })
        }

    /**
     * The subtitle of the collapsed Toolbar.
     *
     * @see expandedSubtitle
     */
    var collapsedSubtitle: CharSequence?
        get() = _collapsedSubtitle
        set(value) {
            if (_collapsedSubtitle == value) return
            toolbar.subtitle = value.also { _collapsedSubtitle = it }
        }

    /** Shows the given titles without replacing the cached ones restored by [applyCachedTitles]. */
    @RestrictTo(RestrictTo.Scope.LIBRARY)
    fun setTitlesNoCache(
        expandedTitle: CharSequence?,
        collapsedTitle: CharSequence?,
        expandedSubTitle: CharSequence?,
        collapsedSubtitle: CharSequence?
    ) {
        toolbar.title = collapsedTitle
        collapsingToolbarLayout.title = expandedTitle
        toolbar.subtitle = collapsedSubtitle
        collapsingToolbarLayout.seslSetSubtitle(expandedSubTitle)
    }

    /** Restore the original toolbar titles*/
    @RestrictTo(RestrictTo.Scope.LIBRARY)
    fun applyCachedTitles() {
        toolbar.title = _collapsedTitle
        collapsingToolbarLayout.title = _titleExpanded
        toolbar.subtitle = _collapsedSubtitle
        collapsingToolbarLayout.seslSetSubtitle(_subtitleExpanded)
    }

    /**
     * Represents whether the Toolbar can be expanded or collapsed.
     *
     * @see setExpanded
     */
    var isExpandable: Boolean
        get() = _expandable
        set(expandable) {
            if (_expandable != expandable) {
                _expandable = expandable
                updateAppbarHeight()
            }
        }

    /**
     * Programmatically expand or collapse the Toolbar with an optional animation.
     * If the Toolbar is not [expandable][isExpandable], this method will do nothing.
     *
     * @see isExpanded
     * @param animate whether or not to animate the expanding or collapsing.
     */
    fun setExpanded(expanded: Boolean, animate: Boolean) {
        configExpandedPending = null
        if (_expandable) {
            expandedPortrait = expanded
            appBarLayout.setExpanded(expanded, animate)
        } else Log.w(TAG, "`setExpanded` call is ignored because `isExpandable` is false")
    }

    /**
     * Represents the expanded state of the Toolbar.
     *
     * @see setExpanded
     */
    var isExpanded: Boolean
        get() = _expandable && !appBarLayout.seslIsCollapsed()
        set(expanded) {
            setExpanded(expanded, appBarLayout.isLaidOut)
        }

    /**
     * Replace the title of the expanded Toolbar with a custom View including LayoutParams.
     * This might not be visible in landscape or on devices with small dpi.
     * This is similar to setting the child's `app:layout_location`
     * to `appbar_header`.
     *
     * @see customSubtitleView
     */
    @JvmOverloads
    fun setCustomTitleView(view: View, params: CollapsingToolbarLayout.LayoutParams? = null) {
        val lp = params ?: CollapsingToolbarLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            .apply { seslSetIsTitleCustom(true) }
        collapsingToolbarLayout.seslSetCustomTitleView(view, lp)

        // SESL nests the title and converts its layout params, losing the custom-title flag.
        // We need to remember which view is the title, without owning its lifetime.
        if (lp.seslIsTitleCustom()) {
            customTitleViewReference = WeakReference(view)
        }
    }

    /**
     * The custom View that replaces the title of the expanded Toolbar.
     * This might not be visible in landscape or on devices with small dpi.
     */
    fun getCustomTitleView(): View? {
        customTitleViewReference?.get()?.let { title ->
            if (collapsingToolbarLayout.descendants.any { it === title }) return title
            customTitleViewReference = null
        }
        return null
    }

    /**
     * The custom View that replaces the subtitle of the expanded Toolbar.
     * This might not be visible in landscape or on devices with small dpi.
     */
    var customSubtitleView: View?
        get() = collapsingToolbarLayout.seslGetCustomSubtitle()
        set(value) {
            if (value == collapsingToolbarLayout.seslGetCustomSubtitle()) return
            collapsingToolbarLayout.seslSetCustomSubtitle(value)
        }


    /**
     * Sets the suggestion view for the AppBarLayout.
     *
     * <p>The suggestion view is dedicated for displaying contextual suggestions or actions,
     * such as quick actions, recommendations, or dynamic content relevant to the current screen.
     * Unlike [setCustomTitleView] and [customSubtitleView], which permanently replace the title and
     * subtitle of the toolbar, the suggestion view can be made removable and is intended for transient
     * or auxiliary content, rather than for primary titles or subtitles.
     *
     * @param appBarModel The [AppBarModel] implementation representing the suggested view. If null, any existing
     * suggestion view will be removed.
     *
     * @see setAppBarSuggestion
     * @see clearAppBarSuggestion
     */
    fun setAppBarSuggestView(appBarModel: AppBarModel<out AppBarView>?) {
        collapsingToolbarLayout.seslSetSuggestView(appBarModel)
    }

    /**
     * Clears the suggestion view and releases all callback references and lifecycle observers.
     *
     * @see setAppBarSuggestion
     */
    fun clearAppBarSuggestion() {
        suggestionDelegate.clearAppBarSuggestion()
    }

    /**
     * Sets the suggestion view for the AppBarLayout in a lifecycle-aware manner.
     *
     * When [lifecycleOwner] reaches [androidx.lifecycle.Lifecycle.State.DESTROYED],
     * the suggestion view will automatically be cleared to avoid memory leaks.
     *
     * @param appbarData List of [SuggestAppBarData] to display, or `null` to clear suggestions.
     * @param lifecycleOwner The [LifecycleOwner] observing this suggestion (e.g. Fragment's `viewLifecycleOwner`).
     *                       If `null`, attempts to resolve via `ViewTreeLifecycleOwner`.
     * @param style The [SuggestionStyle] to apply.
     *
     * @see getAppBarSuggestionCount
     */
    @JvmOverloads
    fun setAppBarSuggestion(
        appbarData: List<SuggestAppBarData>?,
        lifecycleOwner: LifecycleOwner? = null,
        style: SuggestionStyle = SuggestionStyle.SUGGEST_WHITE_CASE
    ) {
        suggestionDelegate.setAppBarSuggestion(appbarData, lifecycleOwner, style)
    }

    /**
     * Returns the number of items in the suggestion view.
     *
     * @see setAppBarSuggestion
     */
    fun getAppBarSuggestionCount(): Int = suggestionDelegate.getItemCount()

    /**
     * Sets whether to enable or disable the fade effect of the collapsed title.
     * This is set to `true` by default.
     */
    fun setEnableFadeToolbarTitle(enable: Boolean) =
        collapsingToolbarLayout.seslEnableFadeToolbarTitle(enable)

    //
    // Navigation Button methods
    //
    /**
     * Set the icon on the navigation button.
     * Don't forget to also set a tooltip description with [setNavigationButtonTooltip].
     * This applies only when [showNavigationButtonAsBack] is `false` (default).
     *
     * @see setNavigationButtonOnClickListener
     */
    fun setNavigationButtonIcon(icon: Drawable?) {
        navButtonsController.setNavigationButtonIcon(icon)
    }

    /**
     * Set a badge to the navigation button.
     *
     * @param badge The [Badge] to be displayed.
     */
    fun setNavigationButtonBadge(badge: Badge) {
        navButtonsController.setNavigationButtonBadge(badge)
    }

    /**
     * Set the tooltip description on the navigation button.
     * This applies only when [showNavigationButtonAsBack] is `false` (default).
     *
     * @see setNavigationButtonIcon
     * @see setNavigationButtonOnClickListener
     *
     */
    fun setNavigationButtonTooltip(tooltipText: CharSequence?) {
        navButtonsController.setNavigationButtonTooltip(tooltipText)
    }


    /**
     * Set the click listener for the navigation button click event.
     * This applies only when [showNavigationButtonAsBack] is `false` (default).
     *
     * @see setNavigationButtonTooltip
     * @see setNavigationButtonIcon
     */
    fun setNavigationButtonOnClickListener(listener: OnClickListener?) {
        navButtonsController.setNavigationButtonOnClickListener(listener)
    }


    /**
     * Indicates whether the toolbar navigation button should be displayed as a "back/up" affordance.
     * Set this to `true` if clicking the navigation button returns the user up by a single level in your UI;
     * the navigation button will display a back icon, set the tooltip to 'Navigate up', and
     * invoke OnBackPressedDispatcher#onBackPressed when clicked.
     *
     * This is `false` by default.
     *
     * @see setNavigationButtonOnClickListener
     * @see setNavigationButtonIcon
     * @see setNavigationButtonTooltip
     */
    var showNavigationButtonAsBack
        get() = navButtonsController.showNavigationButtonAsBack
        set(value) {
            if (_showNavigationButtonAsBack == value) return
            _showNavigationButtonAsBack = value
            navButtonsController.showNavigationButtonAsBack = value
        }

    /**
     * Represents the visibility of the toolbar navigation button.
     * This applies only when [showNavigationButtonAsBack] is `false` (default).
     * This is `false` by default.
     *
     * @see setNavigationButtonOnClickListener
     * @see setNavigationButtonIcon
     * @see setNavigationButtonTooltip
     */
    var showNavigationButton
        get() = navButtonsController.showNavigationButton
        set(value) {
            if (_showNavigationButton == value) return
            _showNavigationButton = value
            navButtonsController.showNavigationButton = value
        }

    //
    // Search Mode methods
    //
    /**
     * Shows the [SearchView] widget in the Toolbar.
     *
     * @param listener [SearchModeListener] to apply.
     * @param searchModeOnBackBehavior (optional) [SearchModeOnBackBehavior] to apply.
     * Defaults to [CLEAR_DISMISS] when not set.
     * @param predictiveBackEnabled (optional) to enable predictive back animation for
     * search mode. Defaults to true.
     * @param searchViewStyle (optional) [SearchViewStyle] of the search view.
     * Defaults to [SearchViewStyle.DEFAULT].
     *
     * @see [endSearchMode]
     * @see [showHomeSearchView]
     * @see [dev.oneuiproject.oneui.ktx.setSearchableInfoFrom]
     */
    @JvmOverloads
    open fun startSearchMode(
        listener: SearchModeListener,
        searchModeOnBackBehavior: SearchModeOnBackBehavior = CLEAR_DISMISS,
        predictiveBackEnabled: Boolean = true,
        searchViewStyle: SearchViewStyle = SearchViewStyle.DEFAULT
    ) {
        searchModeListener = listener
        this.searchModeOnBackBehavior = searchModeOnBackBehavior
        this.searchViewStyle = searchViewStyle

        if (isActionMode) {
            if (searchOnActionMode is Concurrent) {
                if (!isTouching && (!searchView!!.isVisible ||
                            searchWidthAnimator.isSwappingTo(homeSearchView))
                ) {
                    (searchView as SemSearchView).searchViewStyle = searchViewStyle
                    showSearchView(invokeCb = true)
                    updateOnBackCallbackState()
                }
                return
            } else {
                endActionMode()
            }
        }

        isSearchMode = true
        setCustomFooterVisible(false)
        toolbar.isVisible = false
        setupSearchView(predictiveBackEnabled)
        showSearchToolbar()
        collapseForSearch()
        @SuppressLint("PrivateResource")
        showSearchView(invokeCb = true)
        updateOnBackCallbackState()
    }

    /**
     * Dismiss the [SearchView] in the Toolbar.
     *
     * @see startSearchMode
     */
    open fun endSearchMode() {
        if (!isSearchMode) return
        isSearchMode = false

        removeSearchToolbar()
        restoreMainToolbar()
        clearSearchView()
        setCustomFooterVisible(true)
        updateOnBackCallbackState()
    }

    /**
     * As `setExpanded(false, true)`, but a hidden bar stays hidden: collapsing it brings it back over content that
     * is still scrolled, and takes the background of [floatingTopLayout], which shows only while the bar is hidden.
     */
    private fun collapseForSearch() {
        if (!_expandable) return
        configExpandedPending = null
        expandedPortrait = false
        applyExpanded(expanded = false, animate = true)
    }

    private fun showSearchToolbar() {
        val searchToolbar = searchToolbar ?: SemSearchModeToolbar(context).also {
            val height = context.getThemeAttributeValue(android.R.attr.actionBarSize)!!.data
            floatingToolbarLayout.addView(it, LayoutParams(MATCH_PARENT, height))
            @SuppressLint("PrivateResource")
            it.setupNavigation(appcompatR.drawable.sesl_ic_search_back) {
                when (searchModeOnBackBehavior) {
                    SearchModeOnBackBehavior.DISMISS -> endSearchMode()
                    SearchModeOnBackBehavior.CLEAR_DISMISS -> {
                        val hasQuery = searchView?.query?.isNotEmpty() == true
                        if (hasQuery) {
                            searchView?.setQuery("", true)
                        } else {
                            endSearchMode()
                        }
                    }

                    SearchModeOnBackBehavior.CLEAR_CLOSE -> {
                        val hasQuery = searchView?.query?.isNotEmpty() == true
                        if (hasQuery) {
                            searchView?.setQuery("", true)
                        } else {
                            endSearchMode()
                            activity?.onBackPressedDispatcher?.onBackPressed()
                        }
                    }

                }

            }
            searchToolbar = it
        }

        @SuppressLint("PrivateResource")
        val searchToolbarTitle = resources.getString(appcompatR.string.sesl_searchview_description_search)
        setTitlesNoCache(searchToolbarTitle, searchToolbarTitle, null, null)
        searchToolbar.isVisible = true
        floatingToolbarLayout.floatingAware = searchToolbar.floatingAware
        // Adding the toolbar hid the pills, which show again by themselves only when the app bar next hides.
        if (isAppBarHidden()) floatingToolbarLayout.showFloatingItemBackground(true)
    }

    private fun removeSearchToolbar() {
        floatingToolbarLayout.floatingAware = null
        searchToolbar?.let { floatingToolbarLayout.removeView(it) }
        searchToolbar = null
    }

    private fun showSearchView(invokeCb: Boolean, requestFocus: Boolean = true) {
        val searchView = searchView as? SemSearchView ?: return
        val homeSearchView = homeSearchView

        if (homeSearchView != null &&
            (searchWidthAnimator.isRunning || searchWidthAnimator.canAnimate(homeSearchView))
        ) {
            // Morph the pill into the SearchView, continuing from a running morph back to it.
            searchView.setFocusBlocked(false)
            showViews(searchView.queryContentViews)
            showViews(homeSearchView.hintViews)
            searchWidthAnimator.swap(homeSearchView, searchView, searchContentFullWidth) {}
        } else {
            homeSearchView?.apply {
                animate().cancel()
                alpha = 1f
                isVisible = false
            }
            searchView.animate().cancel()
            searchView.alpha = 0f
            searchView.isVisible = true
            searchView.animate().setDuration(100).alpha(1f).start()
        }
        floatingInsetController.onSearchContentVisibilityChanged()
        if (requestFocus || searchView.isIconified) {
            searchView.isIconified = false
        }
        setupSearchModeListener()
        if (invokeCb) {
            searchModeListener?.onSearchModeToggle(searchView, true)
        }

        if (searchView.searchModeOBPBehavior == CLEAR_CLOSE && queryState == null) {
            queryState = MutableStateFlow("")
            launchBackCallbackUpdater()
        }
    }

    /** Width available to the floating search content inside [floatingBottomLayoutSearch]. */
    private val searchContentAvailableWidth: Int
        get() = with(floatingBottomLayoutSearch) { width - paddingLeft - paddingRight }

    /** SESL's inset of the bottom search plate on each side of the SearchView. */
    private val searchPlateHorizontalMargin: Int
        @SuppressLint("PrivateResource")
        get()  = resources.getDimensionPixelSize(appcompatR.dimen.sesl_search_bottom_horizontal_margin)

    /**
     * Width of the search plate in search mode: the whole width below
     * 400dp, 380dp up to 760dp and half the page beyond, less the plate's insets.
     */
    @VisibleForTesting
    internal val searchContentFullWidth: Int
        get() {
            val available = searchContentAvailableWidth
            val page = with(floatingBottomLayoutSearch.parent as View) { width - paddingLeft - paddingRight }
            val density = resources.displayMetrics.density
            val plateInsets = 2 * searchPlateHorizontalMargin
            return when {
                page < 400 * density -> available
                page < 760 * density -> min(available, (380 * density).roundToInt() - plateInsets)
                else -> min(available, page / 2 - plateInsets)
            }
        }

    // Sizes the pill and caps the SearchView to One UI's widths for the current page width.
    private fun updateSearchContentWidths() {
        if (floatingBottomLayoutSearch.width == 0) return
        val homeSearchViewWidth = min(
            resources.getDimensionPixelSize(R.dimen.oui_des_home_search_view_width),
            searchContentAvailableWidth
        )
        // The SearchView overhangs the plate by its insets on both sides.
        val searchViewMaxWidth = searchContentFullWidth + 2 * searchPlateHorizontalMargin
        val searchView = searchView
        if (homeSearchViewWidth == this.homeSearchViewWidth &&
            (searchView == null || searchView.maxWidth == searchViewMaxWidth)
        ) return
        searchWidthAnimator.end()
        this.homeSearchViewWidth = homeSearchViewWidth
        this.homeSearchView?.updateLayoutParams { width = homeSearchViewWidth }
        searchView?.maxWidth = searchViewMaxWidth
    }

    private fun launchBackCallbackUpdater() {
        val queryState = queryState ?: return
        backCallbackUpdaterJob?.cancel()
        backCallbackUpdaterJob = activity!!.lifecycleScope.launch {
            @OptIn(FlowPreview::class)
            queryState.debounce(200.milliseconds)
                .collect {
                    updateOnBackCallbackState()
                }
        }
    }

    private fun setupSearchModeListener() {
        searchView?.setOnQueryTextListener(
            object : SearchView.OnQueryTextListener {

                override fun onQueryTextSubmit(query: String): Boolean {
                    searchView?.clearFocus()
                    return searchModeListener?.onQueryTextSubmit(query) == true
                }

                override fun onQueryTextChange(newText: String): Boolean {
                    queryState?.value = newText
                    return searchModeListener?.onQueryTextChange(newText) == true
                }
            })
    }

    private fun setupSearchView(predictiveBackEnabled: Boolean? = null) {
        val searchView = ensureSearchModeViews()
        predictiveBackEnabled?.let { backHandler.predictiveBackEnabled = it }
        (searchView as SemSearchView).let {
            it.searchModeOBPBehavior = searchModeOnBackBehavior
            it.collapseToHomeSearchView = homeSearchModeListener != null
            it.searchViewStyle = searchViewStyle
        }
    }

    private fun ensureSearchModeViews(): SearchView =
        searchView ?: floatingBottomLayoutSearch.findViewById<ViewStub>(R.id.viewstub_oui_des_view_searchview)
            .asInflated<SearchView>()
            .also {
                searchView = it
                updateSearchContentWidths()
            }

    /**
     * Updates the query text of the [SearchView] with the search query extracted from the provided [Intent].
     * This method is specifically designed to handle search intents with the action [Intent.ACTION_SEARCH],
     * which are typically received by a search activity.
     *
     * @param intent The [Intent] containing the search query. It is expected to have the action [Intent.ACTION_SEARCH].
     *               The search query should be accessible via [SearchManager.QUERY] in the intent's extras.
     *
     * @throws IllegalArgumentException if the intent does not contain a valid search query.
     *
     * Usage example:
     * ```
     * val searchIntent = intent
     * if (Intent.ACTION_SEARCH == searchIntent.action) {
     *     setSearchQueryFromIntent(searchIntent)
     * }
     * ```
     */
    fun setSearchQueryFromIntent(intent: Intent) {
        require(Intent.ACTION_SEARCH == intent.action) {
            "setSearchQueryFromIntent: Intent action is not ACTION_SEARCH."
        }
        if (isSearchMode) {
            searchView!!.setQuery(intent.getStringExtra(SearchManager.QUERY), true)
        }
    }


    /**
     * Shows the home search pill at the bottom of the screen. Tapping the pill
     * starts [search mode][startSearchMode] with the given parameters.
     *
     * The pill is hidden while search mode or action mode is active, and reappears
     * when they end (unless [hideHomeSearchView] was called).
     *
     * @param listener [SearchModeListener] used when search mode is started from the pill.
     * @param enableVoiceSearch (optional) to enable voice search. To make this work properly,
     * [set the searchable info][dev.oneuiproject.oneui.ktx.setSearchableInfoFrom] to SearchView
     * during the [SearchModeListener.onSearchModeToggle] callback. Defaults to true.
     *
     * @param searchModeOnBackBehavior (optional) [SearchModeOnBackBehavior] to apply.
     * Defaults to [CLEAR_DISMISS].
     *
     * @param predictiveBackEnabled (optional) to enable predictive back animation for
     * search mode started from the pill. Defaults to true.
     *
     * @param searchViewStyle (optional) [SearchViewStyle] of the search view shown
     * when search mode is started from the pill. Defaults to [SearchViewStyle.DEFAULT].
     *
     * @see [hideHomeSearchView]
     * @see [startSearchMode]
     * @see [dev.oneuiproject.oneui.ktx.setSearchableInfoFrom]
     */
    @JvmOverloads
    open fun showHomeSearchView(
        listener: SearchModeListener,
        enableVoiceSearch: Boolean = true,
        searchHint: CharSequence? = null,
        searchModeOnBackBehavior: SearchModeOnBackBehavior = CLEAR_DISMISS,
        predictiveBackEnabled: Boolean = true,
        searchViewStyle: SearchViewStyle = SearchViewStyle.DEFAULT
    ) {
        homeSearchModeListener = listener
        this.searchModeOnBackBehavior = searchModeOnBackBehavior
        homeSearchPredictiveBackEnabled = predictiveBackEnabled
        homeSearchViewStyle = searchViewStyle
        homeSearchViewVoiceButtonEnabled = enableVoiceSearch
        homeSearchViewHint = searchHint
        if (!isSearchMode) {
            showHomeSearchViewInternal(animate = false)
        }
    }

    /**
     * Hides the home search pill and unregisters its listener.
     *
     * @see [showHomeSearchView]
     */
    open fun hideHomeSearchView() {
        searchWidthAnimator.end()
        homeSearchModeListener = null
        homeSearchView?.apply {
            animate().cancel()
            alpha = 1f
            isVisible = false
        }
        floatingInsetController.onSearchContentVisibilityChanged()
    }

    // Concurrent action mode routes the pill to its own listener without replacing the home one.
    private val activeHomeSearchModeListener: SearchModeListener?
        get() = homeSearchModeListener?.let { home ->
            (searchOnActionMode as? Concurrent)?.searchModeListener ?: home
        }

    private fun showHomeSearchViewInternal(animate: Boolean) {
        // A running morph decides which of the pill and the SearchView stays visible.
        if (searchWidthAnimator.isRunning) return
        ensureHomeSearchModeView().apply {
            // A tab switch can interrupt the delayed SearchView -> HomeSearchView
            // fade. Never carry that partial alpha into the next initial show.
            animate().cancel()
            alpha = if (animate) 0f else 1f
            showViews(hintViews)
            isVisible = true
            floatingInsetController.onSearchContentVisibilityChanged()
            if (animate) {
                animate().setStartDelay(80).setDuration(120).alpha(1f).start()
            }
        }
    }

    // Blurs the pill like SESL blurs the bottom SearchView's plate (SearchView.generateBlurInfo),
    // so both look alike while they morph into each other.
    @SuppressLint("RestrictedApi")
    private fun applyHomeSearchViewBlur(homeSearchView: View) {
        if (Build.VERSION.SDK_INT < 36) return
        val background = homeSearchView.background ?: return
        BlurInfoState.generateFloatingComponentBlurInfoStateBuilder(context, SemBlurCompat.BLUR_MODE_CANVAS)
            .nonBlurBackground(background)
            .cornerRadius(resources.getDimension(appcompatR.dimen.sesl_search_plate_radius_size))
            .build()
            .applyBlurInfo(homeSearchView)
    }

    private fun ensureHomeSearchModeView(): LinearLayout =
        homeSearchView ?: floatingBottomLayoutSearch.findViewById<ViewStub>(
            R.id.view_stub_home_search_view_container
        ).asInflated<LinearLayout>().also { hsv ->
            homeSearchView = hsv
            homeSearchViewWidth = hsv.layoutParams.width
            updateSearchContentWidths()
            applyHomeSearchViewBlur(hsv)
            hsv.setOnClickListener {
                val listener = activeHomeSearchModeListener ?: return@setOnClickListener
                if (!isSearchMode) {
                    startSearchMode(
                        listener,
                        searchModeOnBackBehavior,
                        homeSearchPredictiveBackEnabled,
                        homeSearchViewStyle
                    )
                }
            }

            homeSearchViewHint?.let {
                hsv.findViewById<TextView>(R.id.oui_des_search_src_text).text = it
            }

            hsv.findViewById<ImageView>(R.id.oui_des_search_voice_btn).let { vb ->
                vb.isVisible = homeSearchViewVoiceButtonEnabled
                if (homeSearchViewVoiceButtonEnabled) {
                    vb.setOnClickListener {
                        val listener = activeHomeSearchModeListener ?: return@setOnClickListener
                        if (!isSearchMode) {
                            startSearchMode(
                                listener,
                                searchModeOnBackBehavior,
                                homeSearchPredictiveBackEnabled,
                                homeSearchViewStyle
                            )
                        }
                        (searchView as? SemSearchView)?.onVoiceClicked()
                    }
                }

            }
        }

    //
    // Action Mode methods
    //

    //We need to track the touch state for the action mode menu visibility
    private var isTouching = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> isTouching = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isTouching = false
                handlePendingActions()
            }
        }
        return super.dispatchTouchEvent(event)
    }

    /**
     * Starts an Action Mode session. This shows the Toolbar's ActionMode with a toggleable 'All' Checkbox
     * and a counter ('x selected') that temporarily replaces the Toolbar's title.
     *
     * @param listener The [ActionModeListener] to be invoked for this action mode.
     * @param searchOnActionMode (optional) The [SearchOnActionMode] option to set for this action mode.
     * It is set to [Dismiss] by default.
     * @param allSelectorStateFlow (optional) StateFlow of [AllSelectorState] that will be used to update
     * "All" selector state and count. If not set, "All" selector state must be updated by calling [updateAllSelector].
     * @param showCancel (optional) Show a Cancel button in the toolbar menu. Setting this to true
     * disables adaptive action mode menu (i.e. menu will always be shown as a bottom action menu.
     * This is false by default.
     * @param maxActionItems (optional) The maximum number of items to show as action items in the Toolbar.
     * By default, it's 4.
     * @see [endActionMode]
     */
    @JvmOverloads
    open fun startActionMode(
        listener: ActionModeListener,
        searchOnActionMode: SearchOnActionMode = Dismiss,
        allSelectorStateFlow: StateFlow<AllSelectorState>? = null,
        showCancel: Boolean = false,
        maxActionItems: Int = 4
    ) {
        // Settle a running search swap first; the code below hides what it shows.
        searchWidthAnimator.end()
        isActionMode = true
        updateAllSelectorJob?.cancel()
        updateAllSelectorJob = null
        actionModeListener = listener
        this.searchOnActionMode = searchOnActionMode

        // Force to recompute on the next layout
        floatingInsetController.unsetBottomWindowInset()

        when (searchOnActionMode) {
            Dismiss -> {
                homeSearchView?.apply {
                    animate().cancel()
                    alpha = 1f
                    isVisible = false
                }
                floatingInsetController.onSearchContentVisibilityChanged()
                if (isSearchMode) {
                    endSearchMode()
                }
                toolbar.isVisible = false
                ensureActionModeToolbar()
                showActionModeToolbar()
                setupActionModeMenu(showCancel, maxActionItems)
            }

            NoDismiss -> {
                homeSearchView?.apply {
                    animate().cancel()
                    alpha = 1f
                    isVisible = false
                }
                if (isSearchMode) {
                    searchToolbar?.isVisible = false
                    searchView?.apply {
                        animate().cancel()
                        alpha = 1f
                        isVisible = false
                    }
                }
                floatingInsetController.onSearchContentVisibilityChanged()
                toolbar.isVisible = false
                showActionModeToolbar()
                setupActionModeMenu(showCancel, maxActionItems)
            }

            is Concurrent -> {
                searchToolbar?.isVisible = false
                toolbar.isVisible = false
                showActionModeToolbar()
                setupActionModeMenu(showCancel, maxActionItems)

                if (!isSearchMode) {
                    setupSearchView()
                    if (homeSearchModeListener != null) {
                        showHomeSearchViewInternal(animate = false)
                    } else {
                        setupActionModeSearchMenu()
                        searchOnActionMode.searchModeListener?.let {
                            searchModeListener = it
                        }
                    }

                    post {
                        // Action mode may have ended before this ran.
                        if (!isActionMode) return@post
                        if (searchView?.isVisible == true) {
                            actionModeToolbar?.menu?.findItem(R.id.menu_item_am_search)?.isVisible =
                                false
                        } else {
                            if (isSearchMode || searchView?.query?.isNotEmpty() == true) {
                                if (isTouching) {
                                    showActionModeSearchPending = true
                                } else {
                                    showSearchView(invokeCb = true)
                                    updateOnBackCallbackState()
                                }
                            }
                        }
                    }
                }
            }
        }

        allSelectorStateFlow?.let { ass ->
            allSelectorItemsCount = 0
            // Prefer the hosting view tree's owner (e.g. a fragment's view lifecycle)
            // so collection doesn't outlive this layout.
            val owner = findViewTreeLifecycleOwner() ?: activity!!
            updateAllSelectorJob = owner.lifecycleScope.launch {
                ass.flowWithLifecycle(owner.lifecycle)
                    .collectLatest {
                        updateAllSelectorInternal(it.totalSelected, it.isEnabled, it.isChecked)
                    }
            }
        } ?: run {
            if (allSelectorItemsCount != SELECTED_ITEMS_UNSET) {
                applyAllSelectorCount(allSelectorItemsCount, true)
                applyAllSelectorState(allSelectorEnabled, allSelectorChecked)
            }
        }

        setupAllSelectorOnClickListener()
        activity?.hideSoftInput()
        updateOnBackCallbackState()

        if (isTouching) syncMenuPending = true else syncActionModeMenu()
    }

    /**
     * Ends the current ActionMode.
     *
     * @see startActionMode
     */
    open fun endActionMode() {
        if (!isActionMode) return
        updateAllSelectorJob?.cancel()
        isActionMode = false
        syncMenuPending = false

        // Force to recompute on the next layout
        floatingInsetController.unsetBottomWindowInset()
        floatingBottomLayout.apply {
            setEnableFloatingItemBackground(showBottomFloatingBackground)
            reapplyCustomFloatingAware()
        }

        actionModeToolbar?.apply {
            isVisible = false
            setSelectAllClickListener(null)
            setSelectAllChecked(false)
        }

        if (isSearchMode) {
            //restore search mode interface
            bottomActionModeBar?.isGone = true
            showSearchView(invokeCb = false, requestFocus = false)
            showSearchToolbar()
        } else {
            clearSearchView()
            bottomActionModeBar?.isGone = true
            setCustomFooterVisible(true)
            restoreMainToolbar()
        }

        if (homeSearchModeListener != null && !isSearchMode) {
            showHomeSearchViewInternal(animate = false)
        }

        actionModeListener?.onEndActionMode()
        //This clears menu including the common action mode menu
        //items - search and cancel
        menuSynchronizer?.clear()
        allSelectorItemsCount = SELECTED_ITEMS_UNSET
        menuSynchronizer = null
        updateAllSelectorJob = null
        searchOnActionMode = null
        updateOnBackCallbackState()
    }

    private fun showActionModeToolbar() {
        val actionModeToolbar = ensureActionModeToolbar()
        actionModeToolbar.isVisible = true
        collapsingToolbarLayout.seslSetSubtitle(null)

        floatingToolbarLayout.floatingAware = actionModeToolbar.floatingAware
        if ((appBarLayout.seslGetCurrentAppBarState() and APP_BAR_STATE_HIDE) != 0) {
            floatingToolbarLayout.showFloatingItemBackground(true)
        } else {
            actionModeToolbar.animateTitles()
        }
    }

    private fun setupActionModeSearchMenu() {
        actionModeToolbar?.apply {
            inflateMenu(R.menu.oui_des_tbl_am_common)
            searchMenuItem = menu.findItem(R.id.menu_item_am_search)?.also { searchMenuItem ->
                searchMenuItem.isVisible = searchView?.isVisible != true
                searchMenuItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                searchMenuItem.setOnMenuItemClickListener {
                    it.isVisible = false
                    showSearchView(invokeCb = true)
                    updateOnBackCallbackState()
                    true
                }
            }
        }
    }

    private fun setupAllSelectorOnClickListener() {
        actionModeToolbar?.apply {
            setSelectAllClickListener {
                val isChecked = !isSelectAllChecked()
                setSelectAllChecked(isChecked)
                actionModeListener?.onSelectAll(isChecked)
            }
        }
    }

    private fun setupActionModeMenu(showCancel: Boolean, maxActionItems: Int) {
        val actionModeToolbar = ensureActionModeToolbar()

        actionModeToolbar.apply {
            var cancelMenuItem: MenuItem? = menu.findItem(R.id.menu_item_am_cancel)
            if (showCancel && cancelMenuItem == null) {
                inflateMenu(R.menu.oui_des_tbl_am_common)
                cancelMenuItem = menu.findItem(R.id.menu_item_am_cancel)
            }
            cancelMenuItem?.let {
                it.isVisible = showCancel
                if (showCancel) {
                    it.setOnMenuItemClickListener {
                        endActionMode()
                        true
                    }
                }
            }
        }

        menuSynchronizer = MenuSynchronizer(
            bottomNavView = ensureActionModeBottomBar().also { actionModeBarFit?.reset() },
            toolbar = actionModeToolbar,
            onMenuItemClick = { actionModeListener?.onMenuItemClicked(it) ?: false },
            initialState = null,
            maxActionItems = maxActionItems,
            onStateChanged = {
                val shouldShowFblBg = it == State.PORTRAIT || showBottomFloatingBackground
                if (shouldShowFblBg && floatingBottomLayout.hasCustomFloatingAware()) {
                    floatingBottomLayout.floatingAware = FloatingGroupAware(floatingBottomLayout)
                }
                floatingBottomLayout.setEnableFloatingItemBackground(shouldShowFblBg)
            }
        ).also { actionModeListener?.onInflateActionMenu(it.menu, activity!!.menuInflater) }

        actionModeMenuBehavior = actionModeListener?.getActionModeMenuBehavior() ?: DYNAMIC
    }

    private fun handlePendingActions() {
        if (syncMenuPending) {
            syncMenuPending = false
            syncActionModeMenu()
        }
        if (showActionModeSearchPending) {
            showActionModeSearchPending = false
            showSearchView(invokeCb = true)
            updateOnBackCallbackState()
        }
    }

    private fun syncActionModeMenu() {
        if (!isActionMode) return
        if (isTouching) {
            syncMenuPending = true
            return
        }
        setCustomFooterVisible(false)
        syncActionModeMenuInternal()
    }

    private fun syncActionModeMenuInternal() {
        if (allSelectorItemsCount > 0) {
            if (!isTouching) {
                val isMenuModePortrait =
                    actionModeMenuBehavior == BOTTOM_BAR || actionModeMenuBehavior == DYNAMIC
                            && (DeviceLayoutUtil.isPortrait(resources.configuration) || DeviceLayoutUtil.isTabletLayoutOrDesktop(
                        context
                    ))

                menuSynchronizer!!.state = if (menuSynchronizer!!.menu.visibleItems.isNotEmpty()) {
                    if (isMenuModePortrait) State.PORTRAIT else State.LANDSCAPE
                } else State.HIDDEN
            }
        } else {
            menuSynchronizer!!.state = State.HIDDEN
        }
    }

    private fun ensureActionModeToolbar(): SemActionModeToolbar =
        actionModeToolbar ?: floatingToolbarLayout.findViewById<ViewStub>(R.id.viewstub_oui_view_toolbar_action_mode)
            .asInflated<SemActionModeToolbar>().also { actionModeToolbar = it }

    private fun ensureActionModeBottomBar(): BottomNavigationView =
        bottomActionModeBar ?: floatingBottomLayout.findViewById<ViewStub>(R.id.viewstub_oui_des_view_action_mode_bar_container)
            .asInflated<View>().findViewById<BottomNavigationView>(R.id.oui_des_view_action_mode_bar)
            .also {
                //Note: initially gone
                bottomActionModeBar = it
                actionModeBarFit = ActionModeBarFit(it, host = this)
            }

    /** Returns the currently bound [SeslScrollable] on this layout's floating container, if any. */
    val activeScrollable: SeslScrollable?
        get() = floatingBottomLayout.getFloatingScrollableManager().getFloatingScrollable()

    /**
     * Binds the given [scrollable] to this layout's floating containers
     * to enable floating views' scroll behaviors and effects including
     * background blur and scroll-driven show/hide animation.
     *
     * @param scrollable the scrolling view to bind.
     */
    fun bindScrollable(scrollable: SeslScrollable) {
        floatingInsetController.bindScrollable(scrollable)
        appBarContentStateController.onContentBound(scrollable)
    }

    private fun clearSearchView() {
        // We are clearing the listener first. We don't want to trigger
        // SearchModeListener.onQueryTextChange callback
        // when clearing the SearchView's input field
        val searchModeListener = searchModeListener
        this.searchModeListener = null
        backCallbackUpdaterJob?.cancel()
        queryState = null

        val searchView = searchView
        val homeSearchView = homeSearchView
        searchView?.apply {
            searchModeListener?.onSearchModeToggle(this, false)
            setOnQueryTextListener(null)
            setQuery("", false)
        }

        // Stay hidden for the duration of Dismiss/NoDismiss action mode;
        // Concurrent action mode keeps the pill as the home state once search closes.
        val showHomeSearchView = homeSearchModeListener != null &&
                (!isActionMode || searchOnActionMode is Concurrent)

        if (showHomeSearchView && searchView != null && homeSearchView != null &&
            (searchWidthAnimator.isRunning || searchWidthAnimator.canAnimate(searchView))
        ) {
            // Morph the SearchView back into the pill, continuing from a running morph.
            // Clearing focus hides the keyboard as the morph starts. The query hint fades
            // as the SearchView starts to shrink; once it has, the pill, hint included,
            // replaces the SearchView and finishes the shrink.
            searchView.clearFocus()
            searchView.setFocusBlocked(true)
            val semSearchView = searchView as SemSearchView
            fadeViews(semSearchView.queryContentViews, 0f)
            showViews(homeSearchView.hintViews)
            searchWidthAnimator.resizeThenSwap(
                searchView, homeSearchView, homeSearchViewWidth, swapDelay = SEARCH_HINT_FADE_DURATION
            ) {
                searchView.setFocusBlocked(false)
                showViews(semSearchView.queryContentViews)
            }
            floatingInsetController.onSearchContentVisibilityChanged()
            return
        }

        searchWidthAnimator.end()
        searchView?.apply {
            animate().cancel()
            alpha = 1f
            isGone = true
        }
        if (showHomeSearchView) {
            showHomeSearchViewInternal(animate = true)
        } else {
            floatingInsetController.onSearchContentVisibilityChanged()
        }
    }

    // The pill's search icon and hint.
    private val LinearLayout.hintViews: List<View>
        get() = listOf(
            findViewById(R.id.oui_des_search_mag_icon),
            findViewById(R.id.oui_des_search_src_text)
        )

    private fun fadeViews(views: List<View>, alpha: Float, duration: Long = SEARCH_HINT_FADE_DURATION) {
        for (view in views) {
            view.animate().cancel()
            if (duration == 0L) view.alpha = alpha
            else view.animate().setStartDelay(0).setDuration(duration).alpha(alpha).start()
        }
    }

    private fun showViews(views: List<View>) = fadeViews(views, 1f, 0L)

    // Keeps taps from focusing the SearchView while it morphs back into the pill.
    private fun SearchView.setFocusBlocked(blocked: Boolean) {
        if (blocked == (descendantFocusability == ViewGroup.FOCUS_BLOCK_DESCENDANTS)) return
        if (blocked) searchViewFocusability = descendantFocusability
        descendantFocusability = if (blocked) ViewGroup.FOCUS_BLOCK_DESCENDANTS else searchViewFocusability
    }

    private fun restoreMainToolbar() {
        toolbar.isVisible = true
        //Always set after toolbar is set visible
        floatingToolbarLayout.floatingAware = null
        applyCachedTitles()
        if (appBarLayout.seslGetCurrentAppBarState() == SESL_STATE_COLLAPSED) {
            (toolbar as SemToolbar).animateTitles()
        } else {
            floatingToolbarLayout.updateTitleAlphaForCurrentOffset(appBarLayout, layout = true)
        }
    }


    /**
     * Update action mode's 'All' selector state.
     *
     * **Note: Don't call this method if 'allSelectorStateFlow' is provided on [startActionMode].**
     *
     * @param count Number of selected items
     * @param enabled To enable/disable clicking the 'All' selector.
     * @param checked (Optional) check all selector toggle. When not provided or `null` is set,
     * it will keep the current checked state.
     */
    @JvmOverloads
    fun updateAllSelector(count: Int, enabled: Boolean, checked: Boolean? = null) {
        if (updateAllSelectorJob != null) {
            Log.w(
                TAG, "'updateAllSelector' ignored because param `allSelectorStateFlow` " +
                        " is already provided on startActionMode()."
            )
            return
        }
        updateAllSelectorInternal(count, enabled, checked)
    }

    /**
     * Updates the ActionMode's count and Select all checkBox's enabled state and check state
     *
     * @param count number of selected items in the list
     * @param enabled enable or disable click
     * @param checked check or uncheck the selector; `null` keeps the current state
     */
    private fun updateAllSelectorInternal(
        @IntRange(from = 0) count: Int,
        enabled: Boolean,
        checked: Boolean?
    ) {
        if (!isActionMode) {
            //Cache for later
            allSelectorItemsCount = count
            allSelectorEnabled = enabled
            allSelectorChecked = checked
            Log.w(TAG, "'updateAllSelector' called with action mode not started.")
            return
        }

        ensureActionModeToolbar()
        if (allSelectorItemsCount != count) {
            val updateMenu = count == 0 || allSelectorItemsCount == 0 ||
                    allSelectorItemsCount == SELECTED_ITEMS_UNSET
            allSelectorItemsCount = count
            applyAllSelectorCount(count, updateMenu)
        }
        applyAllSelectorState(enabled, checked)
    }

    private inline fun applyAllSelectorCount(count: Int, updateMenu: Boolean) {
        if (updateMenu) syncActionModeMenu()
        val title = if (count > 0) {
            resources.getString(R.string.oui_des_action_mode_n_selected, count)
        } else {
            resources.getString(R.string.oui_des_action_mode_select_items)
        }
        collapsingToolbarLayout.title = title
        actionModeToolbar?.updateCountInfo(count, title)
    }

    private inline fun applyAllSelectorState(isEnabled: Boolean, isChecked: Boolean?) {
        if (isChecked != null) {
            actionModeToolbar?.setSelectAllChecked(isChecked)
        }
        actionModeToolbar?.setSelectAllEnabled(isEnabled)
    }

    //
    // others
    //

    override fun onApplyWindowInsets( v: View, insetsCompat: WindowInsetsCompat): WindowInsetsCompat {
        insetsCompat.getInsets(navigationBars()).bottom.let {
            if (it != navBarInsetBottom) {
                navBarInsetBottom = it
                floatingInsetController.onBottomNavigationInsetChanged(it)
            }
        }

        if (isSofInputShowing != isSoftKeyboardShowing(true, insetsCompat)) {
            isSofInputShowing = !isSofInputShowing
            updateOnBackCallbackState()
        }

        if (!_handleInsets) return insetsCompat

        val windowInsets = insetsForThisWindow(insetsCompat)
        if (!isImeAnimationRunning) {
            applyWindowInsets(windowInsets)
        }

        // The IME is this layout's bottom padding; descendants (e.g. Snackbar) must not offset for it again.
        return windowInsets.inset(0, 0, 0, windowInsets.getInsets(ime()).bottom)
    }

    /**
     * Keeps [toolbarFloatingLayout] vertically centered on the toolbar row. Its anchor puts its top
     * on the floating toolbar's top at every app bar offset; this moves it down onto the row with
     * translationY, which only the status-bar inset in the toolbar's padding and the sizes change.
     * Margins can't do it: an anchored view's margins only clamp it, so a margin set for one app bar
     * offset holds the pill there as the bar expands or collapses. The bar's own padding is
     * asymmetric (shadow space), so center on the content container — what the projection capsule hugs.
     * The row's middle is the toolbar's padded content: SESL's Toolbar pads its top
     * (`sesl_action_bar_top_padding`) and centers the nav button and menu below it, and the row's
     * pills center on those.
     */
    private fun syncToolbarFloatingPill() {
        if (!::toolbarFloatingLayout.isInitialized || !::toolbar.isInitialized) return
        toolbarFloatingLayout.post {
            val bar = toolbarFloatingLayout
            val lp = bar.layoutParams as? CoordinatorLayout.LayoutParams ?: return@post
            if (bar.measuredHeight == 0 || toolbar.height == 0) return@post
            val container = bar.findViewById<View>(R.id.toolbar_floating_bar_container)
            // Gone content leaves only the shadow padding; centering that would put the content low once it
            // shows. The container's size listener syncs again when it does.
            if (container != null && container.height == 0) return@post
            val pillCenter = if (container != null) {
                container.top + container.height / 2
            } else bar.measuredHeight / 2
            val rowContentHeight = toolbar.height - toolbar.paddingTop - toolbar.paddingBottom
            val rowCenter = toolbar.top + toolbar.paddingTop + rowContentHeight / 2
            val offset = (rowCenter - pillCenter).toFloat()
            if (bar.translationY != offset) bar.translationY = offset
            if (lp.topMargin != 0) {
                lp.topMargin = 0
                bar.requestLayout()
            }
        }
    }

    open fun applyWindowInsets(insets: WindowInsetsCompat) {
        val activity = activity ?: return
        val imeInsetBottom = insets.getInsets(ime()).bottom
        appliedImeInsetBottom = imeInsetBottom
        val basePadding = insets.getInsets(systemBars() or displayCutout())

        if (activity.fitsSystemWindows) {
            setPadding(0, 0, 0, imeInsetBottom)
        } else {
            val topInset = basePadding.top + cornerTopInset
            // IME progress cannot move the top inset; SESL logs and resets its scroll range on every call.
            if (!isImeAnimationRunning || topInset != appliedTopInset) {
                appBarLayout.apply {
                    seslSetCollapsedHeight(seslGetDefaultCollapsedHeight() + topInset)
                    seslSetProportionExtraHeight(topInset)
                }
                // A new extra height re-collapses a bar SESL still reports collapsed, replacing an expand that a
                // configuration change asked for just before (landscape back to portrait), so ask again.
                configExpandedPending?.let { applyExpanded(it, appBarLayout.isLaidOut) }
            }
            appliedTopInset = topInset

            floatingToolbarLayout.updatePaddingRelative(top = topInset)

            // The toolbar row moves down by the status-bar inset, but the toolbar-level floating pill
            // keeps its stale offset. Re-derive it from real positions.
            syncToolbarFloatingPill()

            setPadding(
                basePadding.left, 0, basePadding.right,
                if (imeInsetBottom > 0) imeInsetBottom else 0
            )
            scheduleCornerTopInsetUpdate()
        }

        floatingInsetController.updateBottomFloatBaseline(imeInsetBottom)
    }

    // After the frame, so SESL's pre-draw has matched the pills to the row's buttons.
    private fun scheduleCornerTopInsetUpdate() {
        removeCallbacks(cornerTopInsetUpdate)
        post(cornerTopInsetUpdate)
    }

    private fun updateCornerTopInset() {
        val inset = if (_handleInsets && activity?.fitsSystemWindows == false &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) measureCornerTopInset() else 0
        if (inset == cornerTopInset) return
        cornerTopInset = inset
        requestApplyInsets()
    }

    /**
     * The extra top inset that keeps the floating toolbar's pills, shadow included, inside the
     * display's rounded top corners. The row rests at the top of the coordinator once the app bar
     * collapses, so the pills are placed there, without the corner inset they already have. A pill
     * counts while the shown app bar fades the pills out too (only one without buttons doesn't), so
     * the row doesn't move when they fade in.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun measureCornerTopInset(): Int {
        val insets = rootWindowInsets ?: return 0
        val corners = listOf(RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT).mapNotNull { position ->
            insets.getRoundedCorner(position)?.takeIf { it.radius > 0 }?.let {
                TopCorner(it.center.x.toFloat(), it.center.y.toFloat(), it.radius.toFloat(),
                    isLeft = position == RoundedCorner.POSITION_TOP_LEFT)
            }
        }
        if (corners.isEmpty()) return 0
        val bar = floatingToolbarLayout
        val coordinator = bar.parent as? View ?: return 0
        val origin = IntArray(2).also(coordinator::getLocationInWindow)
        val projection = bar.projectionView
        val left = origin[0] + bar.left + projection.left
        val top = origin[1] + projection.top - cornerTopInset
        val backgrounds = projection.prjBgViewList.filter { it.isVisible && it.alpha > 0f && !it.lastFinalRect.isEmpty }
        val pills = backgrounds.map {
            val rect = it.lastFinalRect
            Pill((left + rect.left).toFloat(), (top + rect.top).toFloat(), (left + rect.right).toFloat(), (top + rect.bottom).toFloat())
        }
        return topCornerClearance(pills, corners, margin = backgrounds.maxOfOrNull { it.elevation } ?: 0f)
    }

    /** Layout parameters for the children of a [ToolbarLayout]. */
    class ToolbarLayoutParams : LayoutParams {
        /**
         * Where the child is placed in this layout. See the `layout_location` attribute.
         * Defaults to [MAIN_CONTENT].
         */
        @JvmField
        var layoutLocation: Int = MAIN_CONTENT

        /**
         * Whether a floating bottom child follows the active scrolling view's floating behaviors.
         * See the `bindToScrollable` attribute.
         */
        @JvmField
        var bindToScrollable: Boolean = false

        /** See [R.attr.layout_fillFloatingWidth]. */
        @JvmField
        var fillFloatingWidth: Boolean = false

        constructor(context: Context, attrs: AttributeSet?) : super(context, attrs) {
            context.obtainStyledAttributes(attrs, R.styleable.ToolbarLayout_Layout).use {
                layoutLocation = it.getInteger(
                    R.styleable.ToolbarLayout_Layout_layout_location,
                    MAIN_CONTENT
                )
                bindToScrollable = it.getBoolean(
                    R.styleable.ToolbarLayout_Layout_bindToScrollable,
                    true
                )
                fillFloatingWidth = it.getBoolean(
                    R.styleable.ToolbarLayout_Layout_layout_fillFloatingWidth,
                    false
                )
            }
        }

        constructor(width: Int, height: Int) : super(width, height)
        constructor(width: Int, height: Int, gravity: Int) : super(width, height, gravity)
        constructor(source: LayoutParams) : super(source) {
            if (source is ToolbarLayoutParams) {
                layoutLocation = source.layoutLocation
                bindToScrollable = source.bindToScrollable
                fillFloatingWidth = source.fillFloatingWidth
            }
        }
    }

    /** Views added with `appbar_overlay`. */
    private val appBarOverlays = mutableListOf<View>()
    private val appBarOverlayClip = Rect()

    /** Overlays span the expanded app bar, which changes height with the window and the status bar. */
    private fun syncAppBarOverlayHeights() {
        appBarOverlays.removeAll { it.parent !== adpCoordinatorLayout }
        val height = appBarLayout.height
        for (overlay in appBarOverlays) {
            if (overlay.layoutParams.height != height) overlay.updateLayoutParams { this.height = height }
        }
    }

    /**
     * Overlays stay where they are while the app bar collapses: the content below covers them (clipped to the
     * app bar's visible part) and they fade with Samsung Tips' curve for its category header (opaque until 28%
     * of the collapse, then gone by about half). Hidden while the app bar can't expand.
     */
    private fun updateAppBarOverlays() {
        if (appBarOverlays.isEmpty()) return
        val range = appBarLayout.totalScrollRange
        val collapsed = if (range > 0) -appBarLayout.top.toFloat() / range else 1f
        val alpha = when {
            collapsed < 0.28f -> 1f
            collapsed < 0.4f -> 1f - collapsed * 1.3f
            collapsed <= 0.5f -> 1f - collapsed * 1.8f
            else -> 0f
        }.coerceIn(0f, 1f)
        for (overlay in appBarOverlays) {
            overlay.alpha = alpha
            if (!overlay.isGone) overlay.isInvisible = alpha == 0f
            appBarOverlayClip.set(0, 0, overlay.width, (appBarLayout.bottom - overlay.top).coerceAtLeast(0))
            overlay.clipBounds = appBarOverlayClip
        }
    }

    private fun cllpWrapper(oldLp: LayoutParams): CoordinatorLayout.LayoutParams {
        return CoordinatorLayout.LayoutParams(oldLp).apply {
            width = oldLp.width
            height = oldLp.height
            leftMargin = oldLp.leftMargin
            topMargin = oldLp.topMargin
            rightMargin = oldLp.rightMargin
            bottomMargin = oldLp.bottomMargin
            gravity = oldLp.gravity
        }
    }

    /**
     * Registers a callback to receive AppBarLayout offset updates of this ToolbarLayout.
     *
     * The listener is invoked immediately upon registration with the current offset.
     *
     * Duplicate registrations of the same instance are ignored.
     *
     * The listener is held strongly until [removeOnAppBarOffsetChangedListener] is called or,
     * when [lifeCycleOwner] is provided, until that owner is destroyed.
     *
     * @param lifeCycleOwner optional owner whose destruction removes the listener.
     * @param listener the [OnAppBarOffsetChangedListener] to be invoked.
     * @see removeOnAppBarOffsetChangedListener
     */
    @JvmOverloads
    fun addOnAppBarOffsetChangedListener(
        lifeCycleOwner: LifecycleOwner? = null,
        listener: OnAppBarOffsetChangedListener
    ) {
        if (!appBarOffsetListeners.add(lifeCycleOwner, listener)) return
        listener.onOffsetChanged(appBarLayout, ablVerticalOffset, computeScrollRatio())
    }

    /**
     * Unregisters a previously added bottom offset listener.
     *
     * @param listener the same instance that was passed to [addOnAppBarOffsetChangedListener].
     */
    fun removeOnAppBarOffsetChangedListener( listener: OnAppBarOffsetChangedListener) {
        appBarOffsetListeners.remove(listener)
    }

    private fun computeScrollRatio(): Float {
        // The bar slides on past its collapsed offset when it hides; it is still fully collapsed there.
        return appBarLayout.totalScrollRange.toFloat()
            .let { if (it == 0f) 0f else (1f + ablVerticalOffset / it).coerceIn(0f, 1f) }
    }

    private fun dispatchAppBarOffsetChanged() {
        val scrollRatio = computeScrollRatio()
        appBarOffsetListeners.forEach { listener ->
            try {
                listener.onOffsetChanged(appBarLayout, ablVerticalOffset, scrollRatio)
            } catch (t: IllegalStateException) {
                Log.w(TAG, "AppBarOffsetListener is in invalid state; removing it.")
                appBarOffsetListeners.remove(listener)
            }
        }
    }

    /**
     * Registers a callback to receive changes in [bottom occlusion][getBottomOcclusion].
     *
     * The listener is invoked immediately upon registration with the current overlap.
     *
     * Duplicate registrations of the same instance are ignored.
     *
     * The listener is held strongly until [removeOnBottomOcclusionChangedListener] is called or,
     * when [lifeCycleOwner] is provided, until that owner is destroyed.
     *
     * @param lifeCycleOwner optional owner whose destruction removes the listener.
     * @param listener the [OnBottomOcclusionChangedListener] to be invoked.
     * @see removeOnBottomOcclusionChangedListener
     */
    @JvmOverloads
    fun addOnBottomOcclusionChangedListener(
        lifeCycleOwner: LifecycleOwner? = null,
        listener: OnBottomOcclusionChangedListener
    ) {
        floatingInsetController.addOnBottomOcclusionChangedListener(lifeCycleOwner, listener)
    }

    /**
     * Unregisters a previously added bottom overlap listener.
     *
     * @param listener the same instance that was passed to [addOnBottomOcclusionChangedListener].
     */
    fun removeOnBottomOcclusionChangedListener(listener: OnBottomOcclusionChangedListener) {
        floatingInsetController.removeOnBottomOcclusionChangedListener(listener)
    }

    /**
     * Returns the bottom space (in pixels) occupied by built-in
     * occluding floating bottom layouts overlaying the main content area
     * or the system navigation bottom inset, whichever is higher.
     */
    fun getBottomOcclusion(): Int = floatingInsetController.bottomOcclusion

    internal companion object {
        private const val TAG = "ToolbarLayout"

        /**
         * The child will be added as the primary content of this layout located
         * right below the app bar and will have the adaptive margins applied,
         * which are managed by the layout.
         */
        internal const val MAIN_CONTENT = 0

        /**
         * Sets this view as the custom title view for the expanded AppBarLayout.
         * This is equivalent to invoking the `setCustomTitleView` method.
         */
        private const val APPBAR_HEADER = 1

        /** Adds the view to the top floating layout.*/
        internal const val TOP_FLOATING = 2

        /**
         * Same as [TOP_FLOATING] but also applies dynamic blur
         * on views implementing [BlurSupportable].
         * Behaves exactly the same as [TOP_FLOATING] for non-[BlurSupportable] views.
         */
        internal const val TOP_FLOATING_BLUR = 3

        /**Adds the view to the bottom floating layout*/
        private const val BOTTOM_FLOATING = 4

        /**
         * Same as [BOTTOM_FLOATING] but also applies dynamic blur
         * on views implementing [BlurSupportable].
         * Behaves exactly the same as [BOTTOM_FLOATING] for non-[BlurSupportable] views.
         */
        private const val BOTTOM_FLOATING_BLUR = 5

        /**
         * Adds the view as a direct child of the CoordinatorLayout.
         * Typically overlaps with the `main_content` view.
         */
        private const val ROOT = 6

        /** Similar to `root`, but constrained within same side margins applied to `main_content`.*/
        private const val ROOT_BOUNDED = 7

        /** Adds the view behind the entire internal content and drawer hierarchy. */
        private const val BACKDROP = 8

        /**
         * Adds the view over the expanded app bar, as tall as it, staying put while the app bar collapses.
         * See [updateAppBarOverlays].
         */
        private const val APPBAR_OVERLAY = 11

        /**
         * Adds the view to a floating layout centered at toolbar level, anchored to the
         * collapsed toolbar row itself. Unlike [TOP_FLOATING], which sits below the toolbar,
         * this projects its content into the toolbar row with a wrapping pill background.
         */
        internal const val TOOLBAR_FLOATING = 9

        /**
         * Same as [TOOLBAR_FLOATING] but also applies dynamic blur
         * on views implementing [BlurSupportable].
         * Behaves exactly the same as [TOOLBAR_FLOATING] for non-[BlurSupportable] views.
         */
        internal const val TOOLBAR_FLOATING_BLUR = 10

        /** For internal use only */
        internal const val DIRECT_CHILD = -99
        private const val SELECTED_ITEMS_UNSET = -1
        private const val SEARCH_HINT_FADE_DURATION = 0L
    }
}


/**
 * Badge represents a notification to the user shown as an orange dot or
 * a small text with orange background on the top right side of an anchor view.
 *
 * Select either [Badge.NUMERIC], [Badge.DOT] or [Badge.NONE]
 */
sealed class Badge {
    /**
     * @param count Set to any positive integer up to [BADGE_LIMIT_NUMBER].
     * Values <= 0 will be ignored.
     */
    data class NUMERIC(
        @field:IntRange(from = 1, to = BADGE_LIMIT_NUMBER.toLong())
        @JvmField val count: Int
    ) : Badge()

    /** A dot badge without text. */
    data object DOT : Badge()
    /** No badge. */
    data object NONE : Badge()

    /**
     * Returns the text to show for this badge: the formatted count for [NUMERIC],
     * an empty string for [DOT] or null for [NONE].
     */
    fun toBadgeText(): String? =
        when (this) {
            is NUMERIC -> count.badgeCountToText()
            DOT -> ""
            NONE -> null
        }
}


/**
 * Starts the search mode for this [ToolbarLayout].
 *
 * This method sets up the search mode with the specified behaviors and callbacks.
 * This handles dismissing the soft keyboard when the query is submitted.
 *
 * ## Example usage:
 * ```
 * toolbarLayout.startSearchMode(
 *     ToolbarLayout.SearchModeOnBackBehavior.CLEAR_DISMISS,
 *     { query, isSubmit ->
 *         // Handle query change or submission
 *         true // Return true to indicate the query is handled
 *     },
 *     onStart = { searchView ->
 *         // Perform actions when search mode starts
 *     },
 *     onEnd = { searchView ->
 *         // Perform actions when search mode ends
 *     }
 * )
 * ```
 * @param onBackBehavior Defines the [behavior][ToolbarLayout.SearchModeOnBackBehavior] when the back button is pressed during search mode.
 * @param onQuery Lambda function to be invoked when the query text changes or is submitted.
 *               Return true if the query has been handled, false otherwise.
 * @param onStart Lambda function to be invoked when search mode starts.
 * @param onEnd Lambda function to be invoked when search mode ends.
 *
 * @see ToolbarLayout.endSearchMode
 */
inline fun <T : ToolbarLayout> T.startSearchMode(
    onBackBehavior: ToolbarLayout.SearchModeOnBackBehavior,
    crossinline onQuery: (query: String, isSubmit: Boolean) -> Boolean,
    crossinline onStart: (searchView: SearchView) -> Unit = {},
    crossinline onEnd: (searchView: SearchView) -> Unit = {}
) = startSearchMode(
    onBackBehavior,
    ToolbarLayout.SearchViewStyle.DEFAULT,
    onQuery = onQuery,
    onStart = onStart,
    onEnd = onEnd
)

/**
 * Starts the search mode for this [ToolbarLayout] with the given [searchViewStyle].
 *
 * Same as the overload without [searchViewStyle], which uses [ToolbarLayout.SearchViewStyle.DEFAULT].
 *
 * ## Example usage:
 * ```
 * toolbarLayout.startSearchMode(
 *     ToolbarLayout.SearchModeOnBackBehavior.CLEAR_DISMISS,
 *     ToolbarLayout.SearchViewStyle.AI,
 *     onQuery = { query, isSubmit -> true }
 * )
 * ```
 * @param onBackBehavior Defines the [behavior][ToolbarLayout.SearchModeOnBackBehavior] when the back button is pressed during search mode.
 * @param searchViewStyle [Style][ToolbarLayout.SearchViewStyle] of the search view.
 * @param predictiveBackEnabled (optional) to enable predictive back animation for search mode.
 * Defaults to true.
 * @param onQuery Lambda function to be invoked when the query text changes or is submitted.
 *               Return true if the query has been handled, false otherwise.
 * @param onStart Lambda function to be invoked when search mode starts.
 * @param onEnd Lambda function to be invoked when search mode ends.
 *
 * @see ToolbarLayout.endSearchMode
 */
inline fun <T : ToolbarLayout> T.startSearchMode(
    onBackBehavior: ToolbarLayout.SearchModeOnBackBehavior,
    searchViewStyle: ToolbarLayout.SearchViewStyle,
    predictiveBackEnabled: Boolean = true,
    crossinline onQuery: (query: String, isSubmit: Boolean) -> Boolean,
    crossinline onStart: (searchView: SearchView) -> Unit = {},
    crossinline onEnd: (searchView: SearchView) -> Unit = {}
) {
    startSearchMode(
        object : ToolbarLayout.SearchModeListener {
            private var searchView: SearchView? = null

            override fun onQueryTextSubmit(query: String?) = onQuery(query ?: "", true)
                .also { if (!query.isNullOrEmpty()) searchView?.clearFocus() }

            override fun onQueryTextChange(newText: String?) = onQuery(newText ?: "", false)

            override fun onSearchModeToggle(searchView: SearchView, isActive: Boolean) {
                if (isActive) {
                    this.searchView = searchView
                    onStart.invoke(searchView)
                } else {
                    onEnd.invoke(searchView)
                }
            }
        },
        onBackBehavior,
        predictiveBackEnabled,
        searchViewStyle
    )
}

/**
 * Starts the action mode for this [ToolbarLayout].
 * This method sets up the action mode with the specified callbacks and options.
 *
 * ## Example usage:
 * ```
 * toolbarLayout.startActionMode(
 *     onInflateMenu = { menu, menuInflater ->
 *         // Inflate menu items here
 *         menuInflater.inflate(R.menu.action_menu, menu)
 *     },
 *     onEnd = {
 *         // Perform actions when action mode ends
 *     },
 *     onSelectMenuItem = { item ->
 *         // Handle action item click
 *         true // Return true to indicate the item click is handled
 *     },
 *     onSelectAll = { isChecked ->
 *         // Handle "All" selector click
 *     },
 *     allSelectorStateFlow = viewModel.allSelectorStateFlow
 * )
 * ```
 * @param onInflateMenu Lambda function called at the start of [startActionMode].
 * Inflate the menu items for this action mode session using this menu.
 * @param onEnd Lambda function to be invoked when action mode ends.
 * @param onSelectMenuItem Lambda function to be invoked when an action menu item is selected.
 * Return true if the item click is handled, false otherwise.
 * @param onSelectAll Lambda function to be invoked when the `All` selector is clicked.
 * This will not be triggered with [ToolbarLayout.updateAllSelector].
 * @param searchOnActionMode (optional) The [SearchOnActionMode] option to set for this action mode.
 * Defaults to [SearchOnActionMode.Dismiss].
 * @param allSelectorStateFlow (Optional) StateFlow of [ToolbarLayout.AllSelectorState] that updates the `All` selector state and count.
 * @param showCancel (optional) Show a Cancel button in the toolbar menu. Setting this to true
 * disables adaptive action mode menu (i.e. menu will always be shown as a bottom action menu.
 * This is false by default.
 * @param maxActionItems (optional) The maximum number of items to show as action items in the Toolbar.
 * By default, it's 4.
 * @see ToolbarLayout.endActionMode
 */
inline fun <T : ToolbarLayout> T.startActionMode(
    crossinline onInflateMenu: (menu: Menu, menuInflater: MenuInflater) -> Unit,
    crossinline onEnd: () -> Unit,
    crossinline onSelectMenuItem: (item: MenuItem) -> Boolean,
    crossinline onSelectAll: (Boolean) -> Unit,
    searchOnActionMode: SearchOnActionMode = Dismiss,
    allSelectorStateFlow: StateFlow<ToolbarLayout.AllSelectorState>? = null,
    showCancel: Boolean = false,
    maxActionItems: Int = 4
) {
    startActionMode(
        object : ActionModeListener {
            override fun onInflateActionMenu(menu: Menu, menuInflater: MenuInflater) =
                onInflateMenu(menu, menuInflater)

            override fun onEndActionMode() = onEnd()
            override fun onMenuItemClicked(item: MenuItem) = onSelectMenuItem(item)
            override fun onSelectAll(isChecked: Boolean) = onSelectAll.invoke(isChecked)
        },
        searchOnActionMode,
        allSelectorStateFlow,
        showCancel,
        maxActionItems
    )
}

/**
 * Sets the title of both the collapsed and expanded Toolbar from a string resource.
 * The expanded title might not be visible in landscape or on devices with small DPI.
 *
 * @param titleRes The string resource ID for the title.
 * @see setTitle
 * @see ToolbarLayout.expandedTitle
 * @see ToolbarLayout.collapsedTitle
 */
inline fun <T : ToolbarLayout> T.setTitle(@StringRes titleRes: Int) =
    context.getString(titleRes).let {
        expandedTitle = it
        collapsedTitle = it
    }

/**
 * Set the title of the collapsed and expanded Toolbar independently.
 * The expanded title might not be visible in landscape or on devices with small dpi.
 *
 * @param expandedTitleRes The string resource for the expanded title.
 * @param collapsedTitleRes The string resource for the collapsed title.
 *
 * @see ToolbarLayout.setTitle
 * @see ToolbarLayout.expandedTitle
 * @see ToolbarLayout.collapsedTitle
 */
inline fun <T : ToolbarLayout> T.setTitle(
    @StringRes expandedTitleRes: Int,
    @StringRes collapsedTitleRes: Int
) =
    with(context) {
        expandedTitle = getString(expandedTitleRes)
        collapsedTitle = getString(collapsedTitleRes)
    }

/**
 * Sets the subtitle of both the collapsed and expanded toolbar using a string resource.
 * The expanded subtitle may not be visible in landscape mode or on devices with small screens.
 *
 * @param titleRes The string resource ID for the subtitle.
 * @see ToolbarLayout.setSubtitle
 * @see ToolbarLayout.expandedSubtitle
 * @see ToolbarLayout.collapsedSubtitle
 */
inline fun <T : ToolbarLayout> T.setSubTitle(@StringRes titleRes: Int) =
    context.getString(titleRes).let {
        expandedSubtitle = it
        collapsedSubtitle = it
    }

/**
 * Sets the subtitle of both the collapsed and expanded toolbar using string resources.
 *
 * @param expandedTitleRes The string resource ID for the expanded subtitle.
 * @param collapsedTitleRes The string resource ID for the collapsed subtitle.
 *
 * @see ToolbarLayout.setSubtitle
 * @see ToolbarLayout.expandedSubtitle
 * @see ToolbarLayout.collapsedSubtitle
 */
inline fun <T : ToolbarLayout> T.setSubTitle(
    @StringRes expandedTitleRes: Int,
    @StringRes collapsedTitleRes: Int
) =
    with(context) {
        expandedSubtitle = getString(expandedTitleRes)
        collapsedSubtitle = getString(collapsedTitleRes)
    }

/**
 * Updates the action mode 'All' selector from [state].
 *
 * @see ToolbarLayout.updateAllSelector
 */
inline fun <T : ToolbarLayout> T.updateAllSelector(state: ToolbarLayout.AllSelectorState) =
    updateAllSelector(state.totalSelected, state.isEnabled, state.isChecked)


