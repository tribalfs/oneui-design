@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.util.Pools
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.TextViewCompat
import androidx.reflect.SeslBaseReflector
import com.google.android.material.tabs.TabLayout
import dev.oneuiproject.oneui.design.R
import androidx.appcompat.R as appcompatR

/**
 * A custom [TabLayout] that applies a pill/capsule container background and rounded capsule indicator tabs,
 * matching the OneUI Pillar Tab design introduced in apps like Samsung Health.
 *
 * Key features:
 * - Predefined rounded capsule layout background (`R.drawable.oui_des_pillar_tab_layout_background`).
 * - Configures tab gravity to [GRAVITY_FILL] and tab mode to [MODE_FIXED] for even pill distribution.
 * - Tab height preset to 44dp (`R.dimen.oui_des_pillar_tab_height`) while the layout params ask for
 *   `wrap_content` or `match_parent`; a set height is kept.
 * - Uses a custom item layout for tab items with state selector for capsule selection background
 *   and icon/text tinting.
 *
 * @param context The Context the view is running in.
 * @param attrs The attributes of the XML tag that is inflating the view.
 * @param defStyleAttr An attribute in the current theme that contains a reference to a style resource.
 */
open class PillarTabLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = R.attr.pillarTabStyle
) : TabLayout(context, attrs, defStyleAttr) {

    private val layoutInflater: LayoutInflater = LayoutInflater.from(context)
    private var customTabViewPool: Pools.Pool<View> = Pools.SimplePool(12)
    // Resolve tints from the tab's selection state directly: ImageView src-drawable tint is
    // not reliably re-resolved from a stateful ColorStateList when selection changes via pager swipe.
    private val selectedIconTint = ContextCompat.getColor(context, R.color.oui_des_pillar_tab_selected_icon_tint)
    private val defaultIconTint = ContextCompat.getColor(context, R.color.oui_des_pillar_tab_icon_tint)

    private fun iconTintFor(selected: Boolean): ColorStateList =
        ColorStateList.valueOf(if (selected) selectedIconTint else defaultIconTint)

    init {
        background = ContextCompat.getDrawable(context, R.drawable.oui_des_pillar_tab_layout_background)
        setSelectedTabIndicator(null)
        tabMode = MODE_FIXED
        tabGravity = GRAVITY_FILL
        tabRippleColor = ContextCompat.getColorStateList(context, R.color.oui_des_pillar_tab_ripple)
        clipToOutline = true
        // TabView.update() re-tints custom-view icons with tabIconTint (falling back to
        // tabTextColors, i.e. the theme's text colors) after onTabSelected listeners run;
        // without this, a pager swipe overwrites the icon tint applied in updateAllTabs.
        tabIconTint = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_selected), IntArray(0)),
            intArrayOf(selectedIconTint, defaultIconTint),
        )

        addOnTabSelectedListener(object : OnTabSelectedListener {
            override fun onTabSelected(tab: Tab?) {
                updateAllTabs()
            }

            override fun onTabUnselected(tab: Tab?) {
                updateAllTabs()
            }

            override fun onTabReselected(tab: Tab?) {
                updateAllTabs()
            }
        })
    }

    override fun setTabGravity(gravity: Int) {
        super.setTabGravity(gravity)
        syncFirstTabGravity(gravity)
    }

    @SuppressLint("RestrictedApi")
    private fun syncFirstTabGravity(gravity: Int) {
        SeslBaseReflector.getDeclaredField(TabLayout::class.java, "mFirstTabGravity")?.let { field ->
            SeslBaseReflector.set(this, field, gravity)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // A preset, not an override: a height the app set before the view was attached (an activity's first
        // attach comes after its fragments start) is kept.
        if (layoutParams.height < 0) {
            updateLayoutParams<ViewGroup.LayoutParams> {
                height = resources.getDimensionPixelSize(R.dimen.oui_des_pillar_tab_height)
            }
        }
        updateAllTabs()
    }

    override fun newTab(): Tab {
        val tab = super.newTab()
        tab.parent = this
        tab.customView = getOrCreateCustomTabView(tab)
        if (tab.id != NO_ID) {
            tab.view.id = tab.id
        }
        return tab
    }

    override fun selectTab(tab: Tab?, updateIndicator: Boolean) {
        super.selectTab(tab, updateIndicator)
        updateAllTabs()
    }

    override fun removeTabAt(position: Int) {
        val tabToRemove = getTabAt(position)
        super.removeTabAt(position)
        tabToRemove?.customView?.let { customView ->
            customView.isSelected = false
            customTabViewPool.release(customView)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        isClickable = enabled
        isFocusable = enabled
        isFocusableInTouchMode = enabled
        setOnTouchListener(if (enabled) null else OnTouchListener { v, event ->
            v.performClick()
            true
        })
        alpha = if (enabled) 1.0f else 0.4f

        val childGroup = getChildAt(0) as? ViewGroup ?: return
        for (i in 0 until childGroup.childCount) {
            val child = childGroup.getChildAt(i)
            child.isEnabled = enabled
            child.isClickable = enabled
            child.isFocusable = enabled
        }
    }

    private fun updateAllTabs() {
        for (i in 0 until tabCount) {
            val t = getTabAt(i) ?: continue
            val customView = t.customView ?: continue
            val isSelected = t.isSelected
            customView.isSelected = isSelected

            val iconView = customView.findViewById<ImageView>(android.R.id.icon)
            val textView = customView.findViewById<TextView>(android.R.id.text1)

            if (t.icon != null) {
                iconView?.setImageDrawable(t.icon)
                iconView?.isVisible = true
                ImageViewCompat.setImageTintList(iconView, iconTintFor(isSelected))
            } else {
                iconView?.isVisible = false
            }
            if (!t.text.isNullOrEmpty()) {
                textView?.text = t.text
                textView?.isVisible = true
                updateTextStyle(textView, isSelected)
            } else {
                textView?.isVisible = false
            }
        }
    }

    private fun updateTextStyle(textView: TextView, isSelected: Boolean) {
        @SuppressLint("PrivateResource")
        val styleResId = if (isSelected) appcompatR.style.RobotoMedium else appcompatR.style.RobotoRegular
        TextViewCompat.setTextAppearance(textView, styleResId)
    }

    @Deprecated("No effect in the view")
    override fun seslSetSubTabStyle() {
        // no-op
    }

    private fun getOrCreateCustomTabView(tab: Tab): View {
        var tabView = customTabViewPool.acquire()
        if (tabView == null) {
            tabView = layoutInflater.inflate(R.layout.oui_des_pillar_tab_item_layout, this, false)
        }
        tabView.isFocusable = true
        tabView.isSelected = tab.isSelected

        val iconView = tabView.findViewById<ImageView>(android.R.id.icon)
        val textView = tabView.findViewById<TextView>(android.R.id.text1)

        if (tab.icon != null) {
            iconView?.setImageDrawable(tab.icon)
            iconView?.isVisible = true
            ImageViewCompat.setImageTintList(iconView, iconTintFor(tab.isSelected))
        } else {
            iconView?.isVisible = false
        }

        if (!tab.text.isNullOrEmpty()) {
            textView?.text = tab.text
            textView?.isVisible = true
            updateTextStyle(textView, tab.isSelected)
        } else {
            textView?.isVisible = false
        }

        tabView.contentDescription = if (tab.contentDescription.isNullOrEmpty()) tab.text else tab.contentDescription
        return tabView
    }
}
