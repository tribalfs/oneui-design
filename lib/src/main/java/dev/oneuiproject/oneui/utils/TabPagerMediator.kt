package dev.oneuiproject.oneui.utils

import android.view.View
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.SavedStateHandle
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout
import com.google.android.material.tabs.TabLayoutMediator
import com.google.android.material.tabs.TabLayoutMediator.TabConfigurationStrategy
import dev.oneuiproject.oneui.ktx.setTabsEnabled
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.internal.controller.PagerAppBarBinding
import dev.oneuiproject.oneui.utils.TabPagerMediator.Companion.NO_POSITION

/**
 * A utility class that extends the functionality of [TabLayoutMediator]
 * that synchronizes the interaction between a [TabLayout] and a [ViewPager2].
 * - Customize the scrolling behavior when selecting tabs versus swiping
 * between pages
 * - Enable or disable user interaction with both the [TabLayout] and [ViewPager2].
 * - Automatically attached and detached the [[TabLayoutMediator]] as needed based on the [LifecycleOwner]'s state.
 *
 * ## Example usage:
 * ```
 * class TabPagerFragment: Fragment() {
 *     fun initTabbedViewPager(){
 *          val titles = listOf("Icons", "Contacts", "Apps")
 *          val tabPagerMediator = TabPagerMediator(
 *              lifecycleOwner = this,
 *              tabLayout = binding.tabs,
 *              viewPager2 = binding.vp2
 *          ) { tab, pos ->  tab.text = titles[pos] }
 *      }
 *  }
 * ```
 *
 * @param lifecycleOwner The [LifecycleOwner] whose lifecycle will be observed to manage the
 * attachment and detachment of the mediator.
 * @param tabLayout The [TabLayout] instance to be synchronized with the [ViewPager2].
 * @param viewPager2 The [ViewPager2] instance to be synchronized with the [TabLayout].
 * @param autoRefresh Indicates whether the mediator should automatically refresh when the
 * [ViewPager2]'s adapter changes. Defaults to `true`.
 * @param smoothScrollSwipe Determines if the [ViewPager2] should use smooth scrolling when
 * swiping between pages. Defaults to `true`.
 * @param smoothScrollSelect Determines if the [ViewPager2] should use smooth scrolling when
 * a tab is selected. Defaults to `false`, disabling smooth scrolling for tab selection.
 * @param tabConfigurationCallback The [TabConfigurationStrategy] in which you set the text of the tab,
 * and/or perform any styling of the tabs that you require.
 *
 */
class TabPagerMediator(
    private val lifecycleOwner: LifecycleOwner,
    private var tabLayout: TabLayout,
    private var viewPager2: ViewPager2,
    autoRefresh: Boolean = true,
    smoothScrollSwipe: Boolean = true,
    private var smoothScrollSelect: Boolean = false,
    private val onSelected: (TabLayout.Tab?) -> Unit = {},
    tabConfigurationCallback: TabConfigurationStrategy
) {
    companion object {
        /** Position reported when no tab is selected. */
        const val NO_POSITION = -1
    }

    private var tabLayoutMediator = TabLayoutMediator(
        tabLayout, viewPager2, autoRefresh,
        smoothScrollSwipe, tabConfigurationCallback
    )

    private var isCustomTabSelectedListenerAdded = false
    private var externalPageChangeCallback: ViewPager2.OnPageChangeCallback? = null
    private var appBarBinding: PagerAppBarBinding? = null

    /**
     * Sets a callback that receives the [ViewPager2] page change events observed by this mediator.
     * Replaces any previously set callback.
     */
    fun registerOnPageChangeCallback(onPageChangeCallback: ViewPager2.OnPageChangeCallback) {
        this.externalPageChangeCallback = onPageChangeCallback
    }

    /**
     * Saves and restores the selected fragment page's native app-bar state.
     *
     * Pass the page adapter's FragmentManager and a parent ViewModel's SavedStateHandle.
     * State is keyed by the adapter's stable item IDs. Use a viewLifecycleOwner for
     * fragment-hosted mediators; page fragments should bind their scrolling views when resumed
     * (for example through AbsFloatingScrollFragment).
     *
     * @param stateKey Namespace for this pager. Defaults to its view ID; supply a stable key
     * if the pager has no stable view ID or several pagers share the same SavedStateHandle.
     */
    @JvmOverloads
    fun synchronizeAppBar(
        toolbarLayout: ToolbarLayout,
        fragmentManager: FragmentManager,
        savedStateHandle: SavedStateHandle,
        stateKey: String? = null
    ): TabPagerMediator {
        require(stateKey != null || viewPager2.id != View.NO_ID) {
            "Provide a stable stateKey for a pager without a view ID"
        }
        val key = stateKey ?: "dev.oneuiproject.oneui.pager:${viewPager2.id}"
        appBarBinding?.dispose()
        appBarBinding = PagerAppBarBinding(lifecycleOwner, viewPager2, toolbarLayout,
            fragmentManager, savedStateHandle, key)
        return this
    }

    init {
        val onTabSelectedListener = object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                if (!smoothScrollSelect) {
                    viewPager2.setCurrentItem(tab.position, false)
                }
                onSelected(tab)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) {}
        }

        val onPageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(
                position: Int,
                positionOffset: Float,
                positionOffsetPixels: Int
            ) {
                externalPageChangeCallback?.onPageScrolled(position, positionOffset, positionOffsetPixels)
            }

            override fun onPageSelected(position: Int) {
                appBarBinding?.onPageSelected()
                externalPageChangeCallback?.onPageSelected(position)
            }

            override fun onPageScrollStateChanged(state: Int) {
                if (state == ViewPager2.SCROLL_STATE_IDLE) appBarBinding?.onPageSelected()
                externalPageChangeCallback?.onPageScrollStateChanged(state)
                when (state) {
                    ViewPager2.SCROLL_STATE_IDLE -> {
                        if (!isCustomTabSelectedListenerAdded) {
                            tabLayout.addOnTabSelectedListener(onTabSelectedListener)
                            isCustomTabSelectedListenerAdded = true
                        }
                        onSelected(tabLayout.getTabAt(tabLayout.selectedTabPosition))
                    }

                    else -> { // SCROLL_STATE_DRAGGING or SCROLL_STATE_SETTLING
                        if (isCustomTabSelectedListenerAdded) {
                            tabLayout.removeOnTabSelectedListener(onTabSelectedListener)
                            isCustomTabSelectedListenerAdded = false
                        }
                    }
                }
            }
        }

        val lifeCycleObserver = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                if (tabLayoutMediator.isAttached) tabLayoutMediator.detach()

                viewPager2.unregisterOnPageChangeCallback(onPageChangeCallback)
                appBarBinding?.dispose()
                appBarBinding = null
                externalPageChangeCallback = null

                if (isCustomTabSelectedListenerAdded) {
                    tabLayout.removeOnTabSelectedListener(onTabSelectedListener)
                    isCustomTabSelectedListenerAdded = false
                }

                owner.lifecycle.removeObserver(this)
            }

            override fun onCreate(owner: LifecycleOwner) {
                super.onCreate(owner)
                if (!tabLayoutMediator.isAttached && viewPager2.adapter != null) {
                    tabLayoutMediator.attach()
                }

                viewPager2.registerOnPageChangeCallback(onPageChangeCallback)
                if (viewPager2.scrollState == ViewPager2.SCROLL_STATE_IDLE) {
                    tabLayout.addOnTabSelectedListener(onTabSelectedListener)
                    isCustomTabSelectedListenerAdded = true
                }
            }
        }

        lifecycleOwner.lifecycle.addObserver(lifeCycleObserver)
    }

    /**
     * @return The position of the current selected tab or [NO_POSITION] when nothing is selected
     *
     * @see TabLayout.getSelectedTabPosition
     */
    val selectedPosition
        get() = tabLayout.selectedTabPosition

    /** Sets [vpAdapter] on the [ViewPager2] and re-attaches the tabs to it if they were attached. */
    fun replaceAdapter(vpAdapter: RecyclerView.Adapter<*>) {
        if (viewPager2.adapter === vpAdapter && tabLayoutMediator.isAttached) {
            return
        }
        val wasAttached = tabLayoutMediator.isAttached
        appBarBinding?.onPageSelected()
        if (wasAttached) tabLayoutMediator.detach()
        viewPager2.adapter = vpAdapter
        if (wasAttached) tabLayoutMediator.attach()
        appBarBinding?.onPageSelected()
    }

    /**
     * Enables or disables the interaction with the [TabLayout] and [ViewPager2].
     *
     * @param enabled If `true`, enables interaction; if `false`, disables interaction.
     */
    @JvmOverloads
    fun setInteractionEnabled(enabled: Boolean, applyToViewPager: Boolean = true) {
        tabLayout.setTabsEnabled(enabled)
        if (applyToViewPager) viewPager2.isUserInputEnabled = enabled
    }
}
