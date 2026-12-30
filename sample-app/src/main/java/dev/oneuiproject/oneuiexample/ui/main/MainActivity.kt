package dev.oneuiproject.oneuiexample.ui.main

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.SeslScrollable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.NavHostFragment
import com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout
import com.sec.sesl.tester.R
import com.sec.sesl.tester.databinding.ActivityMainBinding
import dagger.hilt.android.AndroidEntryPoint
import dev.oneuiproject.oneui.app.AbsFloatingScrollActivity
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.ktx.setBadge
import dev.oneuiproject.oneui.ktx.startPopOverActivity
import dev.oneuiproject.oneui.ktx.updateMarginsRelative
import dev.oneuiproject.oneui.layout.Badge
import dev.oneuiproject.oneui.navigation.setupNavigation
import dev.oneuiproject.oneui.popover.PopOverOptions
import dev.oneuiproject.oneui.widget.AdaptiveCoordinatorLayout.Companion.ZERO_SIDE_INSET_STRATEGY
import dev.oneuiproject.oneui.widget.BottomTabLayout
import dev.oneuiproject.oneui.widget.RoundedTabLayout
import dev.oneuiproject.oneuiexample.ui.main.core.base.OneUiAppMainLayoutHost
import dev.oneuiproject.oneuiexample.ui.main.core.util.semToast
import dev.oneuiproject.oneuiexample.ui.preference.PreferenceActivity
import kotlinx.coroutines.launch
import dev.oneuiproject.oneui.R as iconsLibR

@AndroidEntryPoint
open class MainActivity : AbsFloatingScrollActivity(), OneUiAppMainLayoutHost {
    private lateinit var binding: ActivityMainBinding
    private val viewModel by viewModels<MainViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        initDrawer()
        observeNavigationMode()
    }

    private fun observeNavigationMode() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED){
                viewModel.isDrawerMode.collect {
                    updateNavigationMode(it)
                }
            }
        }
    }

    private fun updateNavigationMode(isDrawerMode: Boolean) {
        if (binding.drawerLayout.isLargeScreenMode || isDrawerMode) {
            binding.drawerLayout.setDrawerEnabled(true)
            binding.bottomTab.hide(false)
        } else {
            binding.bottomTab.show(false)
            binding.drawerLayout.post{
                binding.drawerLayout.close()
                binding.drawerLayout.setDrawerEnabled(false)
            }
        }
    }

    private fun initDrawer() {
        binding.drawerLayout.apply {
            setupHeaderButton(
                icon = ContextCompat.getDrawable(context, iconsLibR.drawable.ic_oui_settings_outline)!!,
                tooltipText = "Preferences",
                listener = {
                    startPopOverActivity(
                        Intent(this@MainActivity, PreferenceActivity::class.java),
                        PopOverOptions.bottomStartAnchored(this@MainActivity)
                    )
                }
            )
            lockNavRailOnActionMode = true
            lockNavRailOnSearchMode = true
            setDrawerLockListener { binding.navigationView.updateLock(it) }
            setSideInsetStrategy(ZERO_SIDE_INSET_STRATEGY)

            val navHostFragment = binding.navHostMain.getFragment<NavHostFragment>()
            setupNavigation(binding.navigationView, navHostFragment)
            setupNavigation(binding.bottomTab, navHostFragment)

            // Dots on the icons while the rail is collapsed; a numeric badge or a dot after the title when expanded.
            binding.navigationView.findMenuItem(R.id.tabs_dest)?.setBadge(Badge.NUMERIC(5))
            binding.navigationView.findMenuItem(R.id.popup_menu)?.setBadge(Badge.DOT)

            binding.navigationView.findMenuItem(R.id.popup_menu)?.apply {
                setOnMenuItemClickListener {
                    if (binding.drawerLayout.drawerOffset == 0f) {
                        binding.drawerLayout.setDrawerOpen(true)
                    } else {
                        val anchor = binding.navigationView.findViewById<View>(R.id.popup_menu)
                        PopupMenu(context, anchor).apply {
                            seslSetOverlapAnchor(false)
                            seslSetOffset(140, 0)
                            inflate(R.menu.menu_popup)
                            menu.findItem(R.id.menu2).isCheckable = true
                            menu.findItem(R.id.menu2).isChecked = true
                            setOnMenuItemClickListener { menuItem ->
                                title = menuItem.title
                                semToast("${menuItem.title} clicked")
                                true
                            }
                            show()
                        }
                    }

                    true
                }
            }

            navHostFragment.navController.addOnDestinationChangedListener { _, destination, _ ->
                binding.drawerLayout.floatingTopLayout.isVisible =
                    destination.id == R.id.recyclerview_dest || destination.id == R.id.widgets_dest
            }

          //  binding.drawerLayout.floatingToolbarLayout.isFastScrollAppBarHideEnabled = true
        }
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_SEARCH) {
            binding.drawerLayout.setSearchQueryFromIntent(intent)
        }
    }

    override fun dispatchKeyEvent(keyEvent: KeyEvent): Boolean {
        val keyCode = keyEvent.keyCode
        val action = keyEvent.action
        if (keyCode == KeyEvent.KEYCODE_CTRL_RIGHT || keyCode == KeyEvent.KEYCODE_CTRL_LEFT) {
            viewModel.isCtrlKeyPressed.value = action == KeyEvent.ACTION_DOWN
        }
        return super.dispatchKeyEvent(keyEvent)
    }

    override fun getLayout() = binding.drawerLayout
    override fun getRoundedTabs(): RoundedTabLayout = binding.roundedTabs
    override fun getBottomTab(): BottomTabLayout = binding.bottomTab
    override fun getFabContainer(): FloatingBottomLayout = binding.fabFloatingContainer
    override fun getScrollingView(): SeslScrollable? = null

    private val minInset get()= 8.dpToPx(resources)
    private val visualGap get() = 8.dpToPx(resources)

    override fun onBottomOcclusionChanged(
        bottomOcclusion: Int,
        navBarInset: Int,
        ablCurrentHeight: Int,
    ) {
        if (resources.configuration.screenWidthDp >= 500) {
            binding.fabFloatingContainer.updateMarginsRelative(
                bottom = maxOf(navBarInset, minInset) + visualGap - binding.fabFloatingContainer.paddingBottom)
        } else {
            binding.fabFloatingContainer.updateMarginsRelative(bottom = bottomOcclusion + visualGap - binding.fabFloatingContainer.paddingBottom)
        }
    }
}
