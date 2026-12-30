package dev.oneuiproject.oneui.navigation.delegates

import androidx.activity.BackEventCompat
import androidx.annotation.FloatRange
import androidx.annotation.RestrictTo
import androidx.core.view.animation.PathInterpolatorCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.ui.AppBarConfiguration
import dev.oneuiproject.oneui.layout.NavDrawerLayout
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.navigation.navArgExpandable
import dev.oneuiproject.oneui.navigation.navArgSubTitle
import dev.oneuiproject.oneui.navigation.navArgTitle

/**
 * Delegate for updating the toolbar titles and navigation icon
 * on destination changes and during predictive back animation progress.
 */
@RestrictTo(RestrictTo.Scope.LIBRARY)
internal class OnBackAppBarHandler<T: ToolbarLayout>(
    private val toolbarLayout: T,
    private val navController: NavController,
    private val configuration: AppBarConfiguration,
    @field:FloatRange(0.0, 1.0)
    private val toolbarThreshold: Float
) : FragmentManager.OnBackStackChangedListener {

    private var isBackFragmentLabelSet = false
    //https://developer.android.com/design/ui/mobile/guides/patterns/predictive-back#interpolation
    private val progressInterpolator = PathInterpolatorCompat.create(0.1f, 0.1f, 0f, 1f)

    private var updateTitleOnBackProgress = false
    private var backFragmentLabel: CharSequence? = null
    private var backFragmentSubtitle: CharSequence? = null
    private var backFragmentIsTop = false
    private var _showNavButtonAsBack = true

    private val context = toolbarLayout.context

    @JvmField
    var startDestination: NavDestination? = null

    override fun onBackStackChanged() { isBackFragmentLabelSet = false }

    override fun onBackStackChangeProgressed(backEventCompat: BackEventCompat) {
        if (updateTitleOnBackProgress) {
            val interpolatedProgress =
                progressInterpolator.getInterpolation(backEventCompat.progress)
            if (isBackFragmentLabelSet != interpolatedProgress > toolbarThreshold) {
                isBackFragmentLabelSet = !isBackFragmentLabelSet
                if (isBackFragmentLabelSet) {
                    toolbarLayout.apply {
                        showNavigationButtonAsBack = !backFragmentIsTop
                        setTitlesNoCache(
                            backFragmentLabel ?: expandedTitle,
                            backFragmentLabel ?: collapsedTitle,
                            backFragmentSubtitle ?: expandedSubtitle,
                            backFragmentSubtitle ?: collapsedSubtitle
                        )
                    }

                } else {
                    toolbarLayout.apply {
                        showNavigationButtonAsBack = _showNavButtonAsBack
                        applyCachedTitles()
                    }
                }
            }
        }
    }

    override fun onBackStackChangeCancelled() {
        if (isBackFragmentLabelSet){
            toolbarLayout.applyCachedTitles()
            isBackFragmentLabelSet = false
        }
        toolbarLayout.showNavigationButtonAsBack = _showNavButtonAsBack
    }

    override fun onBackStackChangeCommitted(fragment: Fragment, pop: Boolean) {
        isBackFragmentLabelSet = false
    }

    fun onDestinationChanged(
        destination: NavDestination
    ) {
        val isChildDestination = startDestination?.id != destination.id
        val popupDestination = navController.previousBackStackEntry?.destination

        updateTitleOnBackProgress = isChildDestination
        if (isChildDestination && popupDestination != null) {
            val navArgTitleValue = popupDestination.arguments[navArgTitle]?.defaultValue
            backFragmentLabel = when (navArgTitleValue) {
                is String -> navArgTitleValue
                is CharSequence -> navArgTitleValue.toString()
                is Int -> context.getString(navArgTitleValue)
                else ->  popupDestination.label
            }
            val rawSubtitleValue = popupDestination.arguments[navArgSubTitle]?.defaultValue
            val subTitleResolved = when (rawSubtitleValue) {
                is String -> rawSubtitleValue
                is CharSequence -> rawSubtitleValue.toString()
                is Int -> context.getString(rawSubtitleValue)
                else -> null
            }
            subTitleResolved?.let { backFragmentSubtitle = it }
        } else {
            backFragmentLabel = null
            backFragmentSubtitle = null
        }

        backFragmentIsTop = popupDestination?.run { configuration.isTopLevelDestination(this) } ?: true
        // Not shown, and a drawer selection overrides it right after navigating, so it isn't deferred.
        (toolbarLayout as? NavDrawerLayout)?.closeNavRailOnBack = configuration.isTopLevelDestination(destination)
    }

    /**
     * Shows [destination]'s title, subtitle, expandability and navigation button. Called with the
     * destination's first frame, not with [onDestinationChanged], so a destination that takes a while
     * to build doesn't show its title over the previous destination's content.
     */
    fun applyToolbar(destination: NavDestination) {
        toolbarLayout.apply {
            destination.label?.let { setTitle(it) }
            val rawSubtitleValue = destination.arguments[navArgSubTitle]?.defaultValue
            val subTitleResolved = when (rawSubtitleValue) {
                is String -> rawSubtitleValue
                is CharSequence -> rawSubtitleValue.toString()
                is Int -> context.getString(rawSubtitleValue)
                else -> null
            }
            subTitleResolved?.let { setSubtitle(it) }

            (destination.arguments[navArgExpandable]?.defaultValue as? Boolean)?. let {
                isExpandable = it
            }

            configuration.isTopLevelDestination(destination).let {
                showNavigationButtonAsBack = !it
                _showNavButtonAsBack = !it
            }
        }
    }

    companion object{
        private const val PREDICTIVE_BACK_TOOLBAR_TITLE_THRESHOLD = 0.8f
            private const val TAG = "OnBackAppBarHandler"
    }
}



