@file:Suppress("unused", "MemberVisibilityCanBePrivate")

package dev.oneuiproject.oneui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.AttributeSet
import android.util.SparseArray
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewStub
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.getSystemService
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.os.BundleCompat
import androidx.core.view.isVisible
import androidx.core.view.marginStart
import androidx.core.view.updateLayoutParams
import dev.oneuiproject.oneui.design.R
import dev.oneuiproject.oneui.ktx.asInflated
import dev.oneuiproject.oneui.ktx.getListPreferredItemPaddingStart
import dev.oneuiproject.oneui.ktx.userUpdatableSummaryColor
import dev.oneuiproject.oneui.utils.SemTouchFeedbackAnimator

/**
 * A card item view that displays a small [title] above a larger [input] value, e.g. a setting
 * label and its current value. It is designed to be used as a row item in a list or similar
 * container.
 *
 * While [input] is empty, the title is hidden and the input line shows [hint], or the [title]
 * when no hint is set. Once an input is set, the title is shown above it.
 *
 * By default the input is display-only and is set with [input], e.g. from a dialog opened on click.
 * Set [isInputEditable] to edit it inline instead.
 *
 * The InputCardItemView supports the following custom attributes among others:
 * - `app:title`: The small label displayed above the input.
 * - `app:input`: The value displayed below the title.
 * - `app:hint`: The optional text displayed while the input is empty. Defaults to the title.
 * - `app:inputEditable`: Whether the input can be edited inline. False by default.
 * - `android:inputType`, `android:imeOptions`: Editor options applied when the input is editable.
 * - `app:userUpdatableInput`: Whether the title is themed with the active color to indicate
 *   the input is user-updatable.
 * - `app:showTopDivider`: Whether to display a divider line above the view.
 * - `app:showBottomDivider`: Whether to display a divider line below the view.
 * - `app:fullWidthDivider`: Whether the top and bottom divider lines span across the icon view.
 * - `app:icon`: The optional drawable displayed at the start of the view. It is centred on the title and
 *   the input's first line, so an input that wraps grows the row below the icon instead of moving it.
 * - `app:iconTint`: The tint color to be applied to icon.
 * - `app:iconSize`: The size of the icon.
 * - `app:drawableEnd`: The optional drawable displayed at the end of the view.
 *
 * ## Example usage:
 * ```xml
 * <dev.oneuiproject.oneui.widget.InputCardItemView
 *     android:id="@+id/device_name"
 *     android:layout_width="match_parent"
 *     android:layout_height="wrap_content"
 *     app:title="Device name"
 *     app:hint="Enter a device name"
 *     app:inputEditable="true" />
 * ```
 *
 * When editable, give this view an id so the typed input survives configuration changes.
 *
 * @param context The Context the view is running in, through which it can access the
 * current theme, resources, etc.
 * @param attrs (Optional) The attributes of the XML tag that is inflating the view.
 *
 * @see CardItemView
 */
class InputCardItemView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    private var containerView: FrameLayout
    private var titleTextView: TextView
    private var displayInputView: TextView
    private var editInputView: EditText? = null
    private var dividerViewTop: View? = null
    private var dividerViewBottom: View? = null
    private var iconImageView: ImageView? = null
    private var endImageView: ImageView? = null
    private var badgeFrame: LinearLayout? = null

    private var containerLeftPaddingWithIcon: Int = 0
    private var containerLeftPaddingNoIcon: Int = 0
    private var dividerMarginStart: Int = 0

    private var editInputType = InputType.TYPE_CLASS_TEXT
    private var editImeOptions = EditorInfo.IME_ACTION_DONE
    private var inputMaxLines = 5

    private var defaultTitleTextColors: ColorStateList
    private var userClickListener: OnClickListener? = null
    private var suspendLayoutUpdates = false

    @RequiresApi(29)
    private lateinit var semTouchFeedbackAnimator: SemTouchFeedbackAnimator

    private val inputTextView: TextView get() = editInputView ?: displayInputView

    private val inputWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            updateTextState()
            onInputChangedListener?.invoke(s)
        }
    }

    /**
     *  Show divider on top. True by default
     */
    var showTopDivider: Boolean
        get() = dividerViewTop?.isVisible == true
        set(value) {
            if (value) ensureTopDivider()
            dividerViewTop?.isVisible = value
        }

    /**
     *  Show divider at the bottom. False by default
     */
    var showBottomDivider: Boolean
        get() = dividerViewBottom?.isVisible == true
        set(value) {
            if (value) ensureBottomDivider()
            dividerViewBottom?.isVisible = value
        }

    private fun ensureTopDivider(){
        if (dividerViewTop == null){
            dividerViewTop = LayoutInflater.from(context)
                .inflate(R.layout.oui_des_widget_card_item_divider, this, false)
            addView(dividerViewTop, 0)
            updateLayoutParams()
        }
    }

    private fun ensureBottomDivider(){
        if (dividerViewBottom == null){
            dividerViewBottom = LayoutInflater.from(context)
                .inflate(R.layout.oui_des_widget_card_item_divider, this, false)
            addView(dividerViewBottom, childCount)
            updateLayoutParams()
        }
    }

    /**
     * Show full divider width even when there's an icon.
     */
    var fullWidthDivider: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            updateLayoutParams()
        }

    /**
     * The small label shown above the [input].
     * While the input is empty, this is hidden and shown as the hint instead,
     * unless a [hint] is set.
     */
    var title: CharSequence?
        get() = titleTextView.text
        set(value) {
            if (TextUtils.equals(titleTextView.text, value ?: "")) return
            titleTextView.text = value
            updateTextState()
        }

    /**
     * The value shown below the [title].
     */
    var input: CharSequence?
        get() = inputTextView.text
        set(value) {
            if (TextUtils.equals(inputTextView.text, value ?: "")) return
            inputTextView.text = value
            editInputView?.let { it.setSelection(it.length()) }
        }

    /**
     * The text shown in place of the [input] while it is empty.
     * When null or empty, the [title] is shown instead.
     */
    var hint: CharSequence? = null
        set(value) {
            if (TextUtils.equals(field, value)) return
            field = value
            updateTextState()
        }

    /**
     * Invoked with the new value whenever the [input] changes,
     * either by the user when [isInputEditable] or by setting [input].
     */
    var onInputChangedListener: ((CharSequence?) -> Unit)? = null

    /**
     * Whether the [input] can be edited inline. False by default.
     *
     * When true, clicking this view focuses the input and shows the soft keyboard.
     * Use [getInputView] to further configure the editor, e.g. its input type.
     *
     * @see R.attr.inputEditable
     */
    var isInputEditable: Boolean
        get() = editInputView != null
        set(value) {
            if (isInputEditable == value) return
            swapInputView(value)
        }

    /**
     * Set whether the input can be updated by the user.
     * When set to true, the title text color will change to indicate it's user-updatable.
     * The default value is false.
     *
     * @see R.attr.userUpdatableInput
     */
    var isInputUserUpdatable: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            applyTitleTextColor(titleTextView)
        }

    /** The size of the icon in pixels. */
    var iconSize: Int = resources.getDimensionPixelSize(R.dimen.oui_des_cardview_icon_size)
        set(value) {
            if (field == value) return
            field = value
            iconImageView?.updateLayoutParams {
                width = value
                height = value
            }
            updateLayoutParams()
        }

    /** The icon to be displayed in the card item view. */
    var icon: Drawable?
        get() = iconImageView?.drawable
        set(value) {
            if (value != null) ensureInflatedIconView()
            if (iconImageView?.drawable == value) return
            iconImageView!!.setImageDrawable(value)
            updateLayoutParams()
        }

    /** Whether to show a badge on this card item. */
    var showBadge: Boolean
        get() = badgeFrame?.isVisible == true
        set(value) {
            if (value) {
                (badgeFrame
                    ?: findViewById<ViewStub>(R.id.viewstub_badge_frame).asInflated<LinearLayout>().also { badgeFrame = it }
                ).isVisible = true
            } else {
                badgeFrame?.isVisible = false
            }
        }

    init {
        orientation = VERTICAL
        context.getListPreferredItemPaddingStart().let {
            containerLeftPaddingNoIcon = it
            containerLeftPaddingWithIcon = it - 4
        }

        dividerMarginStart = containerLeftPaddingNoIcon

        inflate(context, R.layout.oui_des_widget_input_card_item, this)
        containerView = findViewById(R.id.inputcard_container)
        titleTextView = findViewById(R.id.inputcard_title)
        displayInputView = findViewById(R.id.inputcard_input)
        defaultTitleTextColors = titleTextView.textColors
        displayInputView.addTextChangedListener(inputWatcher)
        containerView.setOnClickListener { onContainerClick() }

        suspendLayoutUpdates = true
        attrs?.let { parseAttributes(it) }
        suspendLayoutUpdates = false
        updateLayoutParams()
        updateTextState()

        if (Build.VERSION.SDK_INT >= 29) {
            semTouchFeedbackAnimator = SemTouchFeedbackAnimator(containerView)
        }
    }

    private fun parseAttributes(attrs: AttributeSet) {
        context.withStyledAttributes(attrs, R.styleable.InputCardItemView) {
            title = getString(R.styleable.InputCardItemView_title)
            hint = getString(R.styleable.InputCardItemView_hint)
            titleTextView.maxLines = getInteger(R.styleable.InputCardItemView_titleMaxLines, 5)
            inputMaxLines = getInteger(R.styleable.InputCardItemView_inputMaxLines, inputMaxLines)
            displayInputView.maxLines = inputMaxLines
            editInputType = getInt(R.styleable.InputCardItemView_android_inputType, editInputType)
            editImeOptions = getInt(R.styleable.InputCardItemView_android_imeOptions, editImeOptions)
            isInputUserUpdatable = getBoolean(R.styleable.InputCardItemView_userUpdatableInput, false)
            input = getString(R.styleable.InputCardItemView_input)
            isInputEditable = getBoolean(R.styleable.InputCardItemView_inputEditable, false)

            iconSize = getDimensionPixelSize(R.styleable.InputCardItemView_iconSize, iconSize)
            val iconDrawable = getDrawable(R.styleable.InputCardItemView_icon)
            if (iconDrawable != null) {
                icon = iconDrawable
                val iconTint = getColor(R.styleable.InputCardItemView_iconTint, -1)
                if (iconTint != -1) {
                    DrawableCompat.setTint(iconImageView!!.drawable, iconTint)
                }
            }
            showTopDivider = getBoolean(R.styleable.InputCardItemView_showTopDivider, true)
            showBottomDivider = getBoolean(R.styleable.InputCardItemView_showBottomDivider, false)
            isEnabled = getBoolean(R.styleable.InputCardItemView_android_enabled, true)
            isClickable = getBoolean(R.styleable.InputCardItemView_android_clickable, true)
            isFocusable = getBoolean(R.styleable.InputCardItemView_android_focusable, true)
            fullWidthDivider = getBoolean(R.styleable.InputCardItemView_fullWidthDivider, false)

            if (hasValue(R.styleable.InputCardItemView_drawableEnd)) {
                ensureInflatedEndView()
                endImageView!!.setImageDrawable(getDrawable(R.styleable.InputCardItemView_drawableEnd))
            }
        }
    }

    private fun updateTextState() {
        val hasInput = !inputTextView.text.isNullOrEmpty()
        titleTextView.isVisible = hasInput
        // Only while empty: a TextView is as tall as its hint too, so a title that wraps at the input's size
        // would leave a short input a line too tall.
        inputTextView.hint = if (hasInput) null else hint?.takeIf { it.isNotEmpty() } ?: titleTextView.text
    }

    private fun applyTitleTextColor(view: TextView) {
        view.setTextColor(
            if (isInputUserUpdatable) context.userUpdatableSummaryColor else defaultTitleTextColors
        )
    }

    /**
     * Replaces the input view in the same ConstraintLayout slot with an [EditText] or
     * back to the display [TextView], keeping its id, constraints and text.
     */
    private fun swapInputView(editable: Boolean) {
        val current = inputTextView
        val text: CharSequence? = current.text
        val newView: TextView = if (editable) {
            (LayoutInflater.from(context).inflate(
                R.layout.oui_des_widget_input_card_item_edit_text, current.parent as ViewGroup, false
            ) as EditText).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_PX, displayInputView.textSize)
                typeface = displayInputView.typeface
                setHintTextColor(displayInputView.hintTextColors)
                inputType = editInputType
                imeOptions = editImeOptions
                if (inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0) maxLines = inputMaxLines
                isEnabled = this@InputCardItemView.isEnabled
            }
        } else {
            displayInputView
        }

        current.removeTextChangedListener(inputWatcher)
        newView.id = current.id
        newView.layoutParams = ConstraintLayout.LayoutParams(
            current.layoutParams as ConstraintLayout.LayoutParams
        ).apply {
            width = if (editable) 0 else ViewGroup.LayoutParams.WRAP_CONTENT
        }
        newView.text = text
        newView.addTextChangedListener(inputWatcher)

        val parent = current.parent as ViewGroup
        val index = parent.indexOfChild(current)
        parent.removeViewAt(index)
        parent.addView(newView, index)

        editInputView = newView as? EditText
        updateTextState()
    }

    private fun onContainerClick() {
        if (!isEnabled) return
        editInputView?.let { focusInput(it) }
        userClickListener?.onClick(this)
    }

    private fun focusInput(editText: EditText) {
        editText.requestFocus()
        editText.setSelection(editText.length())
        context.getSystemService<InputMethodManager>()
            ?.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun ensureInflatedIconView(){
        if (iconImageView == null) {
            val iconFrame = findViewById<ViewStub>(R.id.viewstub_icon_frame).asInflated<FrameLayout>()
            titleTextView.updateLayoutParams<ConstraintLayout.LayoutParams> {
                startToEnd = iconFrame.id
            }
            inputTextView.updateLayoutParams<ConstraintLayout.LayoutParams> {
                startToEnd = iconFrame.id
            }
            iconImageView = iconFrame.findViewById(R.id.cardview_icon)
            iconImageView!!.updateLayoutParams {
                width = iconSize
                height = iconSize
            }
        }
    }

    private fun ensureInflatedEndView(){
        if (endImageView == null) {
            endImageView = findViewById<ViewStub>(R.id.viewstub_end_view).asInflated<ImageView>()
            titleTextView.updateLayoutParams<ConstraintLayout.LayoutParams> {
                endToStart = endImageView!!.id
            }
            inputTextView.updateLayoutParams<ConstraintLayout.LayoutParams> {
                endToStart = endImageView!!.id
            }
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        anchorIconToFirstLine()
    }

    /**
     * The icon frame is centred on the whole row. Lifts it by half of what the input's lines after the first add,
     * so it stays where a one-line input puts it: on the title and the input's first line.
     */
    private fun anchorIconToFirstLine() {
        val frame = iconImageView?.parent as? View ?: return
        val shift = if (frame.isVisible) -inputExtraLinesHeight() / 2f else 0f
        if (frame.translationY != shift) frame.translationY = shift
    }

    /** How much taller the input is than one line of it: its text's or, while empty, its hint's later lines. */
    private fun inputExtraLinesHeight(): Int {
        val input = inputTextView
        val layout = input.layout ?: return 0
        // A one-line layout's line carries the font's bottom padding; a longer one gives it to its last line only.
        val firstLine = if (layout.lineCount > 1) layout.getLineTop(1) + layout.bottomPadding else layout.height
        return (input.height - input.compoundPaddingTop - input.compoundPaddingBottom - firstLine).coerceAtLeast(0)
    }

    private fun updateLayoutParams(){
        if (suspendLayoutUpdates) return

        val hasIcon = iconImageView?.drawable != null
        (iconImageView?.parent as? FrameLayout)?.isVisible = hasIcon

        val desiredDividerStartMargin = if (!hasIcon || fullWidthDivider) {
            dividerMarginStart
        } else {
            containerLeftPaddingWithIcon + iconSize +
                    context.resources.getDimensionPixelSize(R.dimen.oui_des_cardview_icon_margin_end)
        }

        dividerViewTop?.apply {
            if (desiredDividerStartMargin == marginStart) return@apply
            updateLayoutParams<LayoutParams> { marginStart = desiredDividerStartMargin }
        }

        dividerViewBottom?.apply {
            if (desiredDividerStartMargin == marginStart) return@apply
            updateLayoutParams<LayoutParams> { marginStart = desiredDividerStartMargin }
        }
    }

    /**
     * Retrieves the [ImageView] positioned at the start of this view.
     *
     * The first invocation to this function inflates and adds the corresponding [ImageView]
     * that will be returned by this function. This image view is intended for setting an icon
     * to this view.
     *
     * @return The [ImageView] designated for the start icon of this view.
     */
    fun getIconImageView(): ImageView {
        ensureInflatedIconView()
        return iconImageView!!
    }

    /**
     * Retrieves the [ImageView] positioned at the end of this view.
     *
     * The first invocation of this function will inflate and add the corresponding [ImageView]
     * if it hasn't been already. This ImageView is intended for displaying a drawable
     * at the end of the view, such as a forward arrow or other indicator.
     *
     * @return The [ImageView] designated for the end drawable of this view.
     */
    fun getEndImageView(): ImageView {
        ensureInflatedEndView()
        return endImageView!!
    }

    /**
     * Returns the [TextView] used to display the small title.
     *
     * @return The [TextView] for the title.
     */
    fun getTitleView(): TextView = titleTextView

    /**
     * Returns the [TextView] that displays the input. This is an [EditText]
     * while [isInputEditable] is true. The returned view changes when
     * [isInputEditable] is toggled.
     *
     * @return The [TextView] for the input.
     */
    fun getInputView(): TextView = inputTextView

    override fun setEnabled(enabled: Boolean) {
        if (isEnabled == enabled) return
        super.setEnabled(enabled)
        editInputView?.isEnabled = enabled
        containerView.apply {
            isEnabled = enabled
            alpha = when {
                enabled -> 1.0f
                else -> 0.4f
            }
        }
    }

    override fun setClickable(clickable: Boolean) {
        super.setClickable(clickable)
        containerView.isClickable = clickable
    }

    override fun setFocusable(focusable: Boolean) {
        super.setFocusable(focusable)
        containerView.isFocusable = focusable
    }

    override fun setOnClickListener(l: OnClickListener?) {
        userClickListener = l
    }

    override fun dispatchTouchEvent(motionEvent: MotionEvent): Boolean {
        if (Build.VERSION.SDK_INT >= 29 && isEnabled && (isClickable || isFocusable)) {
            semTouchFeedbackAnimator.animate(motionEvent)
        }
        return super.dispatchTouchEvent(motionEvent)
    }

    // Child views share ids across instances, so this view saves the input itself
    // instead of letting the EditText save its own state.
    override fun dispatchSaveInstanceState(container: SparseArray<Parcelable>) {
        dispatchFreezeSelfOnly(container)
    }

    override fun dispatchRestoreInstanceState(container: SparseArray<Parcelable>) {
        dispatchThawSelfOnly(container)
    }

    override fun onSaveInstanceState(): Parcelable = Bundle().apply {
        putParcelable(KEY_SUPER_STATE, super.onSaveInstanceState())
        if (isInputEditable) putCharSequence(KEY_INPUT, input?.toString())
    }

    override fun onRestoreInstanceState(state: Parcelable?) {
        if (state !is Bundle) {
            super.onRestoreInstanceState(state)
            return
        }
        super.onRestoreInstanceState(
            BundleCompat.getParcelable(state, KEY_SUPER_STATE, Parcelable::class.java)
        )
        if (isInputEditable && state.containsKey(KEY_INPUT)) {
            input = state.getCharSequence(KEY_INPUT)
        }
    }

    private companion object {
        const val KEY_SUPER_STATE = "super_state"
        const val KEY_INPUT = "input"
    }
}
