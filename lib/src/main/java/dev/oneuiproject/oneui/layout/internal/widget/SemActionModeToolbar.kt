package dev.oneuiproject.oneui.layout.internal.widget

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewTreeObserver
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isEmpty
import androidx.core.view.isVisible
import com.google.android.material.oneui.floatingactioncontainer.FloatingAware.PositionType
import com.google.android.material.oneui.floatingactioncontainer.FloatingToolbarLayout
import com.google.android.material.oneui.floatingactioncontainer.FloatingToolbarLayout.FloatingToolbarAware
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.utils.internal.CachedInterpolatorFactory
import dev.oneuiproject.oneui.utils.internal.CachedInterpolatorFactory.Type
import androidx.appcompat.R as appcompatR

/**
 * Important: This view must be a direct child of [FloatingToolbarLayout].
 */
internal class SemActionModeToolbar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = appcompatR.attr.toolbarStyle
) : SemToolbar(context, attrs, defStyleAttr) {
    private var actionModeSelectAll: LinearLayout
    private var actionModeCheckBox: CheckBox
    private var actionModeCheckAllText: TextView
    private var actionModeCheckInfo: TextView
    private var actionModeSideText: TextView
    private var labelRemeasureListener: ViewTreeObserver.OnPreDrawListener? = null
    private val isRTLayout get() = layoutDirection == LAYOUT_DIRECTION_RTL

    init {
        LayoutInflater.from(context).inflate(R.layout.oui_des_view_toolbar_action_mode_custom, this, true)
        actionModeSelectAll = findViewById(R.id.tbl_action_mode_selectall)
        actionModeCheckAllText = findViewById(R.id.tbl_action_mode_selectall_text)
        actionModeCheckInfo = findViewById(R.id.tbl_action_mode_check_info)
        actionModeSideText = findViewById(R.id.tbl_action_mode_side_text)
        actionModeCheckBox = actionModeSelectAll.findViewById(R.id.tbl_selectall_checkbox)
    }

    private fun showFloatingLabels(floating: Boolean) {
        actionModeCheckAllText.isVisible = !floating
        actionModeCheckInfo.isVisible = !floating
        actionModeSideText.isVisible = floating
        // SESL sends the floating background callbacks from inside a layout pass, between
        // measure and layout. ViewRootImpl drops the relayout request of a view that just
        // went GONE, so the select-all column would keep the height it measured with the
        // "All" label and leave the checkbox above the count.
        if (isInLayout) remeasureLabelsBeforeDraw()
    }

    private fun remeasureLabelsBeforeDraw() {
        if (labelRemeasureListener != null) return
        labelRemeasureListener = ViewTreeObserver.OnPreDrawListener {
            removeLabelRemeasureListener()
            actionModeSelectAll.requestLayout()
            (actionModeCheckInfo.parent as View).requestLayout()
            // Skip the frame laid out with stale label measurements.
            false
        }.also { viewTreeObserver.addOnPreDrawListener(it) }
    }

    private fun removeLabelRemeasureListener() {
        labelRemeasureListener?.let {
            if (viewTreeObserver.isAlive) viewTreeObserver.removeOnPreDrawListener(it)
        }
        labelRemeasureListener = null
    }

    override fun onDetachedFromWindow() {
        removeLabelRemeasureListener()
        super.onDetachedFromWindow()
    }

    val floatingAware by lazy(LazyThreadSafetyMode.NONE) {
        require(parent is FloatingToolbarLayout) {
            "This view must be a direct child of [FloatingToolbarLayout]."
        }
        object : FloatingToolbarAware(parent as FloatingToolbarLayout) {
            override fun getReferenceView(type: PositionType): View? {
                return null
            }

            override fun getReferenceViewInset(type: PositionType): Rect {
                return when (type) {
                    PositionType.START_FIRST -> {
                        val startEnd = (-8).dpToPx(resources)
                        val topBottom = (-6).dpToPx(resources)
                        Rect(startEnd, topBottom, startEnd, topBottom)
                    }

                    PositionType.START_SECOND,
                    PositionType.END_FIRST -> super.getReferenceViewInset(type)
                }
            }

            override fun getReferenceViews(type: PositionType): List<View>? {
                val actionModeToolbar = this@SemActionModeToolbar

                val menuView = actionModeToolbar.seslGetMenuView()?.let {
                    if (it.isEmpty()) null else it
                }

                return when (type) {
                    PositionType.START_FIRST -> listOf(actionModeCheckBox, actionModeSideText)
                    PositionType.START_SECOND -> null
                    PositionType.END_FIRST -> menuView?.let { listOf(it) }
                }
            }

            override fun onStartHideFloatingBackground() = showFloatingLabels(false)

            override fun onStartShowFloatingBackground() = showFloatingLabels(true)
        }
    }

    fun updateCountInfo(count: Int, title: String) {
        actionModeCheckInfo.text = title
        actionModeSideText.text = "$count"
    }

    fun setSelectAllClickListener(listener: OnClickListener?) {
        actionModeSelectAll.setOnClickListener(listener)
    }

    fun setSelectAllChecked(checked: Boolean) {
        actionModeCheckBox.isChecked = checked
    }

    fun isSelectAllChecked(): Boolean {
        return actionModeCheckBox.isChecked
    }

    fun setSelectAllEnabled(enabled: Boolean) {
        actionModeSelectAll.isEnabled = enabled
    }

    fun setTitleAlpha(alpha: Float) {
        actionModeCheckInfo.alpha = alpha
    }

    override fun animateTitles() {
        val overshoot = CachedInterpolatorFactory.getOrCreate(Type.OVERSHOOT)

        actionModeCheckBox.apply {
            scaleX = 0f
            scaleY = 0f
            alpha = 0f
            animate()
                .withLayer()
                .scaleX(1f)
                .scaleY(1f)
                .setInterpolator(overshoot)
                .alpha(1f)
                .setDuration(260)
        }

        actionModeCheckInfo.apply {
            translationX = if (isRTLayout) 80f else -80f
            animate()
                .withLayer()
                .translationX(0f)
                .setInterpolator(overshoot)
                .setDuration(260)
        }
    }
}
