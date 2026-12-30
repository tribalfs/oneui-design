package dev.oneuiproject.oneui.navigation.widget

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewStub
import android.view.accessibility.AccessibilityEvent
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.Dimension
import androidx.appcompat.view.menu.MenuItemImpl
import androidx.appcompat.view.menu.MenuView
import androidx.appcompat.widget.TooltipCompat
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.marginStart
import androidx.core.widget.TextViewCompat
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.asInflated
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.layout.Badge
import dev.oneuiproject.oneui.layout.internal.util.DrawerLayoutUtils.updateBadgeView
import dev.oneuiproject.oneui.utils.getRegularFont
import dev.oneuiproject.oneui.utils.getSemiBoldFont
import dev.oneuiproject.oneui.utils.internal.toBadge
import kotlin.math.roundToInt

@SuppressLint("RestrictedApi")
internal class DrawerMenuItemView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ConstraintLayout(context, attrs, defStyleAttr), MenuView.ItemView {

    private var iconSize = context.resources.getDimensionPixelSize(R.dimen.oui_des_drawer_menu_item_icon_size)
    private var needsEmptyIcon = true
    private var offset: Float = -1f

    @JvmField
    var checkable: Boolean = false
    @JvmField
    var isBold: Boolean = true

    private lateinit var titleView: TextView
    private lateinit var iconView: ImageView
    private lateinit var rippleBackgroundView: View
    private lateinit var badgeView: TextView
    private lateinit var titleBadgeView: View
    private lateinit var iconBadgeView: View
    private lateinit var tooltipAnchor: View
    private var iconBackgroundView: View? = null
    private var actionArea: DrawerActionViewContainer? = null
    private var toggle: ImageView? = null

    @SuppressLint("RestrictedApi")
    private var itemData: MenuItemImpl? = null

    private var iconTintList: ColorStateList? = null
    private var hasIconTintList = false
    private var emptyDrawable: Drawable? = null

    private var menuItemType: Int = -1
    private var isViewInited = false

    private val collapsedHighlightWidth = context.resources
        .getDimensionPixelSize(R.dimen.oui_des_drawer_menu_item_selected_layout_width_collapsed)
    private val highlightCornerRadius =
        context.resources.getDimension(R.dimen.oui_des_drawer_menu_item_bg_corner_radius)

    /**
     * Narrows the row highlight with the rail instead of fading it, ending as the collapsed
     * icon square. Its end then follows the drawer's width spring until it settles.
     * Clipping keeps the rounded end without relayouts on every frame.
     */
    private val highlightOutlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            val fraction = offset.coerceIn(0f, 1f)
            val width = (collapsedHighlightWidth + (view.width - collapsedHighlightWidth) * fraction)
                .roundToInt().coerceIn(0, view.width)
            val left = if (view.layoutDirection == LAYOUT_DIRECTION_RTL) view.width - width else 0
            outline.setRoundRect(left, 0, left + width, view.height, highlightCornerRadius)
        }
    }

    private val accessibilityDelegate: AccessibilityDelegateCompat =
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View, info: AccessibilityNodeInfoCompat
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.isCheckable = checkable
            }
        }

    /**
     * Numeric badges show as a pill at the end of the expanded row, dots right after the title.
     * Either one shows as a dot on the icon while the rail is collapsed (see [updateBadges]).
     *
     * Badge visibility is set only here, at bind time. [updateBadges] can run from a layout
     * listener, where a GONE switch leaves the row's content layout stuck un-laid-out.
     */
    private fun setBadge(badge: Badge) {
        badgeView.updateBadgeView(if (badge is Badge.NUMERIC) badge else Badge.NONE, applyMargins = false)
        titleBadgeView.isVisible = badge == Badge.DOT
        iconBadgeView.isVisible = badge != Badge.NONE && menuItemType != MENU_TYPE_SUBMENU
    }

    private fun inflateToggle(){
        if (toggle == null){
            toggle = findViewById<ViewStub>(R.id.drawer_menu_expand_button_stub).asInflated<ImageView>()
        }
    }

    override fun initialize(itemData: MenuItemImpl, menuType: Int) {
        this.menuItemType = menuType

        if (!isViewInited) {
            titleView = findViewById(R.id.drawer_menu_item_title)
            iconView = findViewById(R.id.drawer_menu_item_icon)
            rippleBackgroundView = findViewById(R.id.ripple_background)
            iconBackgroundView = findViewById(R.id.icon_background)
            badgeView = findViewById(R.id.drawer_menu_item_badge)
            titleBadgeView = findViewById(R.id.drawer_menu_item_title_badge)
            iconBadgeView = findViewById(R.id.drawer_menu_item_icon_badge)
            tooltipAnchor = findViewById(R.id.drawer_menu_item_tooltip_anchor)
            // The anchor holds the tooltip but leaves touches to the row.
            setOnLongClickListener { tooltipAnchor.performLongClick() }

            if (!isInEditMode) {
                ViewCompat.setAccessibilityDelegate(titleView, accessibilityDelegate)
            }

            if (menuType != MENU_TYPE_CATEGORY) {
                rippleBackgroundView.outlineProvider = highlightOutlineProvider
                rippleBackgroundView.clipToOutline = true
            }

            isViewInited = true
        }

        this.itemData = itemData
        if (itemData.itemId > 0) {
            id = itemData.itemId
        }

        isEnabled = itemData.isEnabled
        setTitle(itemData.title)
        setIcon(itemData.icon)
        if (menuType != MENU_TYPE_SUBHEADER) {
            setBadge(itemData.badgeText.toBadge())
            setCheckable(itemData.isCheckable)
            setChecked(itemData.isChecked)

            val actionView = itemData.actionView
            if (actionView != null && actionView !is DrawerCategoryItemView) {
                setActionView(actionView)
            }
            if (menuType == MENU_TYPE_SUBMENU){
                iconView.scaleX = .7f
                iconView.scaleY = .7f
            }
        }else{
            inflateToggle()
        }
        contentDescription = itemData.contentDescription
        TooltipCompat.setTooltipText(
            tooltipAnchor,
            itemData.tooltipText ?: itemData.contentDescription ?: itemData.title
        )
        updateOffset()
    }

    fun initialize(itemData: MenuItemImpl, isBold: Boolean) {
        this.isBold = isBold
        initialize(itemData, MENU_TYPE_NORMAL)
    }

    fun recycle() = actionArea?.removeAllViews()

    private fun setActionView(actionView: View) {
        if (actionArea == null) {
            actionArea = findViewById<ViewStub>(R.id.nav_drawer_menu_item_action_area_stub).asInflated<DrawerActionViewContainer>()
        }

        // Make sure to remove the existing parent if the View is reused
        (actionView.parent as? ViewGroup)?.removeView(actionView)

        actionArea!!.apply {
            removeAllViews()
            addView(actionView)
        }
    }

    override fun getItemData(): MenuItemImpl = itemData!!

    override fun setTitle(title: CharSequence?) {
        titleView.apply {
            isVisible = title != null
            text = title
        }
    }

    override fun setCheckable(checkable: Boolean) {
        refreshDrawableState()
        if (this.checkable != checkable) {
            this.checkable = checkable
            accessibilityDelegate.sendAccessibilityEvent(titleView,
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            )
        }
    }

    override fun setChecked(checked: Boolean) {
        if (isSelected == checked) return
        refreshDrawableState()
        isSelected = checked
        iconBackgroundView?.let {
            it.isSelected = checked
        }
        titleView.typeface = if (checked && isBold) getSemiBoldFont() else getRegularFont()
    }

    override fun setShortcut(showShortcut: Boolean, shortcutKey: Char) {}

    override fun setIcon(icon: Drawable?) {
        var mIcon = icon
        if (mIcon != null) {
            if (hasIconTintList) {
                val state = mIcon.constantState
                mIcon = DrawableCompat.wrap(state?.newDrawable() ?: mIcon).mutate()
                DrawableCompat.setTintList(mIcon, iconTintList)
            }
            mIcon.setBounds(0, 0, iconSize, iconSize)
        } else if (needsEmptyIcon) {
            if (emptyDrawable == null) {
                emptyDrawable = ResourcesCompat.getDrawable(
                    resources,
                    com.google.android.material.R.drawable.navigation_empty_icon,
                    context.theme
                )
                emptyDrawable?.setBounds(0, 0, iconSize, iconSize)
            }
            mIcon = emptyDrawable
        }
        iconView.setImageDrawable(mIcon)
    }

    fun setIconSize(@Dimension iconSize: Int) { this.iconSize = iconSize }

    override fun prefersCondensedTitle() = false

    override fun showsIcon() = true

    override fun onCreateDrawableState(extraSpace: Int): IntArray {
        val drawableState = super.onCreateDrawableState(extraSpace + 1)
        if (itemData != null && itemData!!.isCheckable && itemData!!.isChecked) {
            mergeDrawableStates(drawableState, CHECKED_STATE_SET)
        }
        return drawableState
    }

    fun setIconTintList(tintList: ColorStateList?) {
        iconTintList = tintList
        hasIconTintList = iconTintList != null
        if (itemData != null) {
            setIcon(itemData!!.icon)
        }
    }

    fun setTextAppearance(textAppearance: Int) =
        TextViewCompat.setTextAppearance(titleView, textAppearance)

    fun setTextColor(colors: ColorStateList?) = titleView.setTextColor(colors)

    fun setNeedsEmptyIcon(needsEmptyIcon: Boolean) { this.needsEmptyIcon = needsEmptyIcon }

    fun setHorizontalPadding(padding: Int) =
        setPadding(padding, paddingTop, padding, paddingBottom)

    fun setMaxLines(maxLines: Int) { titleView.maxLines = maxLines }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        if (isAttachedToWindow) updateOffset()
    }

    fun applyOffset(offset: Float) {
        if (this@DrawerMenuItemView.offset == offset) return
        this@DrawerMenuItemView.offset = offset
        if (isAttachedToWindow) updateOffset()
    }

    override fun onRtlPropertiesChanged(layoutDirection: Int) {
        super.onRtlPropertiesChanged(layoutDirection)
        // Nested ConstraintLayouts can keep their old start/end resolution when
        // RecyclerView reuses an item whose measurement specs have not changed.
        fun requestDirectionLayout(view: View) {
            view.requestLayout()
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) requestDirectionLayout(view.getChildAt(index))
            }
        }
        requestDirectionLayout(this)
        if (isViewInited) updateOffset()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateOffset()
    }

    fun animateToggle(isExpanded: Boolean){
        if (MENU_TYPE_SUBHEADER == menuItemType){
            toggle!!.animate()
                .rotation(if (isExpanded) -180f else 0f)
                .setDuration(140)
                .setInterpolator(AccelerateDecelerateInterpolator())
        }
    }

    private fun updateOffset(skipIcon: Boolean = false) = doOnLayout{
        when(menuItemType){
            MENU_TYPE_NORMAL, MENU_TYPE_SUBHEADER -> {
                if (!skipIcon) {
                    iconView.alpha = if (isEnabled) 0.7f else 0.4f
                }
                titleView.alpha = interpolatedAlpha(0.95f)
                // The highlight stays opaque while it narrows; only the expanded tone is lighter.
                val fraction = offset.coerceIn(0f, 1f)
                rippleBackgroundView.alpha = 1f - (1f - if (isEnabled) 0.95f else 0.5f) * fraction
                rippleBackgroundView.invalidateOutline()
                actionArea?.setOffset(offset)
                updateBadges()
            }
            MENU_TYPE_CATEGORY -> {
                if (!skipIcon) {
                    iconView.alpha = if (isEnabled) 1f else 0.5f
                }

                val interpolatedAlpha = interpolatedAlpha().also{
                    titleView.alpha = it
                    rippleBackgroundView.alpha = it
                }

                iconBackgroundView?.apply {
                    isInvisible = offset != 0f
                    val offsetX = iconView.marginStart - ((width - iconView.width) / 2f) - marginStart
                    iconView.translationX =  (offsetX * (1f - interpolatedAlpha).coerceIn(0f, 1f) * (if (isRtl) 1f else -1f))
                }
                if (isInEditMode) {
                    iconView.translationX = -10f.dpToPx(resources).toFloat()
                }
                updateBadges()
            }
            MENU_TYPE_SUBMENU -> {
                val interpolatedAlpha = interpolatedAlpha(0.65f)
                iconView.alpha = interpolatedAlpha
                titleView.alpha = interpolatedAlpha
                rippleBackgroundView.invalidateOutline()
                isVisible = interpolatedAlpha > 0.05f
                updateBadges()
            }
        }
    }

    /**
     * Fades the expanded-row badges in with the title and shrinks the icon dot away as the rail
     * expands, like the rail drawer button's badge.
     */
    private fun updateBadges() {
        val expandedAlpha = interpolatedAlpha()
        badgeView.alpha = expandedAlpha
        titleBadgeView.alpha = expandedAlpha
        if (iconBadgeView.isVisible) {
            // offset is -1 until the first applyOffset(); keep the icon dot hidden until then.
            val scale = if (offset < 0f || offset >= 1f) 0f else 1f - offset
            iconBadgeView.scaleX = scale
            iconBadgeView.scaleY = scale
            iconBadgeView.alpha = if (isEnabled) 1f else 0.5f
            // Category icons slide while the rail collapses.
            iconBadgeView.translationX = iconView.translationX
        }
    }

    private fun interpolatedAlpha(maxAlpha: Float = 1f): Float =
        ((offset - (1 - .95F)) / .95F).coerceIn(0f, 1f).run {
            if (isEnabled) minOf(this, maxAlpha) else minOf(0.5f, this)
        }

    companion object {
        private const val TAG = "NavDrawerMenuItemView"

        private val CHECKED_STATE_SET = intArrayOf(android.R.attr.state_checked)
        const val MENU_TYPE_NORMAL = 0
        const val MENU_TYPE_CATEGORY = 1
        const val MENU_TYPE_SUBHEADER = 2
        const val MENU_TYPE_SUBMENU = 3
    }
}