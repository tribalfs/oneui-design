package dev.oneuiproject.oneui.widget

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.util.AttributeSet
import android.util.Log
import android.view.Gravity
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.Px
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.toColorInt
import androidx.core.view.isGone
import androidx.core.view.isVisible
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.widget.internal.SelectableAnimatedDrawable

/**
 * A custom [LinearLayout] designed to be used as a selectable item of a
 * [recyclerview][androidx.recyclerview.widget.RecyclerView]. This layout provides
 * functionality to display OneUI-styled action mode and check mode (for selected state) indicators
 * on recyclerview items. The check mode can be either a [CheckBox] or an animated check overlay drawable.
 *
 * The check mode can be set using the `app:checkMode` attribute.
 * - `app:checkMode:"checkBox"`: When this is set, `app:checkableButtonSpacing` attribute
 * can also be set to adjust the spacing (in pixels) between the [CheckBox] and the content.
 * - `app:checkMode:"overlayCircle"`: When this is set, `app:cornerRadius` attribute
 * can also be set to adjust the corner radius of the check drawable overlay. This
 * can also be set dynamically using [setOverlayCornerRadius].
 *
 *  This view also supports highlighting when selected for additional visual distinction.
 *  A custom highlight color can be set using the `app:selectedHighlightColor` attribute.
 *  This color is set to `#08000000` by default.
 *
 * ## Example usage:
 * ```xml
 * <dev.oneuiproject.oneui.widget.SelectableLinearLayout
 *     android:layout_width="match_parent"
 *     android:layout_height="?android:listPreferredItemHeight"
 *     android:animateLayoutChanges="true"
 *     android:gravity="center_vertical"
 *     android:orientation="horizontal"
 *     android:paddingStart="?android:listPreferredItemPaddingStart"
 *     android:paddingEnd="?android:listPreferredItemPaddingEnd"
 *     app:checkMode="checkBox">
 *
 *     <!-- Child views -->
 *
 * </dev.oneuiproject.oneui.widget.SelectableLinearLayout>
 * ```
 * @param context The Context the view is running in, through which it can access the
 * current theme, resources, etc.
 * @param attrs (Optional) The attributes of the XML tag that is inflating the view.
 * @param defStyleAttr (Optional) An attribute in the current theme that contains a
 * reference to a style resource that supplies default values for the view.
 * @param defStyleRes (Optional) A resource identifier of a style resource that
 * supplies default values for the view, used only if defStyleAttr is not provided
 * or cannot be found in the theme.
 */
class SelectableLinearLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr:Int = 0,
    defStyleRes: Int = 0
) : LinearLayout(context, attrs, defStyleAttr, defStyleRes) {

    private lateinit var selectedHighlightColor: ColorDrawable
    private var checkMode: Int = CHECK_MODE_CHECKBOX

    //For CHECK_MODE_CHECKBOX
    //Created on first selection mode; constructing it loads the animated check drawable
    private var checkBox: CheckBox? = null
    private var checkBoxSpacing = 14
    private var checkBoxChecked = false

    //For CHECK_MODE_OVERLAY
    private var checkDrawable: SelectableAnimatedDrawable? = null
    private var imageTargetId: Int? = null
    private var imageTarget: ImageView? = null

    private var originalBackground: Drawable? = background
    private var isSettingInternalBackground = false

    init {
        context.withStyledAttributes(attrs, R.styleable.SelectableLinearLayout) {
            val color = getColor(R.styleable.SelectableLinearLayout_selectedHighlightColor, "#08000000".toColorInt())
            selectedHighlightColor = color.toDrawable()

            checkMode = getInt(R.styleable.SelectableLinearLayout_checkMode, CHECK_MODE_CHECKBOX)

            when (checkMode){
                0 ->{
                    checkBoxSpacing = getDimensionPixelSize(
                        R.styleable.SelectableLinearLayout_checkableButtonSpacing, checkBoxSpacing)
                }
                1 -> {
                    checkDrawable = SelectableAnimatedDrawable.create(context, R.drawable.oui_des_list_item_selection_anim_selector, context.theme)
                    if (hasValue(R.styleable.SelectableLinearLayout_cornerRadius)){
                        checkDrawable!!.setCornerRadius(
                            getDimension(R.styleable.SelectableLinearLayout_cornerRadius, 0f)
                        )
                    }
                    imageTargetId = getResourceId(R.styleable.SelectableLinearLayout_targetImage, 0)
                }
            }
        }
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun setBackgroundDrawable(drawable: Drawable?) {
        if (!isSettingInternalBackground) {
            originalBackground = drawable
        }
        super.setBackgroundDrawable(drawable)
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        if (checkMode == CHECK_MODE_OVERLAY) {
            imageTarget = findViewById(imageTargetId!!)!!
            imageTargetId = null
            imageTarget!!.foreground = checkDrawable
        }
    }

    /**
     * Activate or deactivate selection mode on this view
     */
    var isSelectionMode: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            when (checkMode){
                0 -> if (value) ensureCheckBox().isVisible = true else checkBox?.isGone = true
                else -> Unit
            }
        }

    private fun ensureCheckBox(): CheckBox = checkBox ?: AppCompatCheckBox(context).apply {
        layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
            marginEnd = checkBoxSpacing
            marginStart = -4
        }
        isClickable = false
        isLongClickable = false
        background = null //to remove ripple
        isChecked = checkBoxChecked
    }.also {
        checkBox = it
        addView(it, 0)
    }

    /**
     * Use to toggle selected state indicators on this view
     * @see setSelectedAnimate
     */
    override fun setSelected(isSelected: Boolean) {
        setSelectedAnimate(isSelected)
        checkDrawable?.jumpToCurrentState()
     }

    /**
     * Same as [setSelected] but
     * will animate the check drawable when `checkMode` is set to `overlayCircle`.
     */
    fun setSelectedAnimate(isSelected: Boolean){
        when (checkMode){
            0 -> {
                checkBoxChecked = isSelected
                checkBox?.isChecked = isSelected
            }
            1 -> {
                imageTarget!!.isSelected = isSelected
            }
        }
        applyHighlightBackground(isSelected)
    }

    @Suppress("DEPRECATION")
    private fun applyHighlightBackground(isSelected: Boolean) {
        isSettingInternalBackground = true
        if (isSelected) {
            val orig = originalBackground
            if (orig != null) {
                val origCopy = orig.constantState?.newDrawable()?.mutate() ?: orig
                val highlightCopy = selectedHighlightColor.constantState?.newDrawable()?.mutate() ?: selectedHighlightColor
                super.setBackgroundDrawable(LayerDrawable(arrayOf(origCopy, highlightCopy)))
            } else {
                super.setBackgroundDrawable(selectedHighlightColor)
            }
        } else {
            super.setBackgroundDrawable(originalBackground)
        }
        isSettingInternalBackground = false
    }

    /**
     * Sets the corner radius of the check drawable overlay
     * when `app:checkMode:overlayCircle` is set
     *
     * By default, this is set to 50% of the height of the target view
     */
    fun setOverlayCornerRadius(@Px radius: Float){
        when (checkMode){
            1 -> checkDrawable!!.setCornerRadius(radius)
            else -> Log.w(TAG, "setOverlayCornerRadius only applies to overlayCircle mode.")
        }
    }

    private companion object{
        const val TAG = "SelectableLinearLayout"
        const val CHECK_MODE_CHECKBOX = 0
        const val CHECK_MODE_OVERLAY = 1
    }
}
