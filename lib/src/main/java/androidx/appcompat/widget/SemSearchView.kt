package androidx.appcompat.widget

import android.animation.ObjectAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.util.Property
import android.view.View
import android.view.animation.Interpolator
import android.widget.TextView
import androidx.activity.BackEventCompat
import androidx.annotation.ColorInt
import androidx.annotation.RestrictTo
import androidx.core.content.withStyledAttributes
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.animation.PathInterpolatorCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.oneui.floatingactioncontainer.FloatingBottomLayout
import dev.oneuiproject.oneui.ktx.findAncestorOfType
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchViewStyle
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.CLEAR_CLOSE
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.CLEAR_DISMISS
import dev.oneuiproject.oneui.layout.ToolbarLayout.SearchModeOnBackBehavior.DISMISS
import dev.oneuiproject.oneui.layout.internal.backapi.BackHandler
import dev.oneuiproject.oneui.graphics.AI_HINT_GRADIENT_STOPS
import dev.oneuiproject.oneui.graphics.aiHintGradientColors
import dev.oneuiproject.oneui.layout.internal.widget.AiGlowBackground
import androidx.appcompat.R as appcompatR

//We are placing this here to avoid using reflection
internal class SemSearchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.searchViewStyle
) : SearchView(context, attrs, defStyleAttr), BackHandler {

    init {
        seslSetNotCallShowSoftInput(true)
        // SESL's bottom style shows the search icon while the empty query field is unfocused;
        // keep it hidden so the hint stays put, e.g. as focus clears when search ends.
        seslSetSearchMagIconVisibility(GONE)
        applyThemeColors()
    }

    @JvmField
    var onCloseClickListener: ((View) -> Unit)? = null
    internal var searchModeOBPBehavior = CLEAR_DISMISS
    internal var collapseToHomeSearchView = true

    internal var searchViewStyle = SearchViewStyle.DEFAULT
        set(value) {
            if (field == value) return
            field = value
            applySearchViewStyle()
        }

    /** The query field, faded while the SearchView morphs back into the HomeSearchView. */
    internal val queryContentViews: List<View> get() = listOf(mSearchSrcTextView)

    private val aiBackground by lazy(LazyThreadSafetyMode.NONE) { AiGlowBackground(context) }
    private var defaultPlateBackground: Drawable? = null
    private val plateRect = Rect()

    init {
        mSearchSrcTextView.doAfterTextChanged { onQueryChanged() }
    }

    private var backAnimator: ObjectAnimator? = null
    private var backInterpolator: Interpolator? = null

    private val backProgress by lazy(LazyThreadSafetyMode.NONE) {
        object : Property<View, Float>(
            Float::class.java, "backProgress"
        ) {
            private var currentBackProgress: Float = 0f
            override fun get(view: View): Float = currentBackProgress
            override fun set(view: View, value: Float) {
                currentBackProgress = value
                if (view == mSearchSrcTextView) {
                    val alpha = 1f - (value * 0.80f)
                    view.alpha = alpha
                } else {
                    val scale = 1f - (value * 0.03f)
                    val ty = height * .5f * (value * 0.25f)
                    if (!collapseToHomeSearchView) {
                        view.translationY = ty
                        view.scaleY = scale
                    }
                    view.setPredictiveBackScaleX(scale)
                }
            }
        }
    }

    private fun View.setPredictiveBackScaleX(scale: Float) {
        if (this is FloatingBottomLayout) {
            // Scale the content (the SearchView and the pill draw their own
            // backgrounds) rather than the group, so the group's own
            // transitions are not disturbed.
            scaleX = 1f
            getChildAt(1)?.scaleX = scale
        } else {
            scaleX = scale
        }
    }

    private fun applySearchViewStyle() {
        val plate = getBlurTargetView()
        when (searchViewStyle) {
            SearchViewStyle.AI -> {
                // The glow is drawn behind a transparent plate.
                clearBlurInfo(context)
                if (defaultPlateBackground == null) defaultPlateBackground = plate?.background
                setBackground(Color.TRANSPARENT.toDrawable())
                updatePlateBounds()
                aiBackground.setActive(!mSearchSrcTextView.text.isNullOrEmpty())
            }

            SearchViewStyle.DEFAULT -> {
                defaultPlateBackground?.let { setBackground(it) }
                applyBlurInfo(context)
            }
        }
        updateHintShader()
        invalidate()
    }

    private fun onQueryChanged() {
        if (searchViewStyle != SearchViewStyle.AI) return
        aiBackground.setActive(!mSearchSrcTextView.text.isNullOrEmpty())
        updateHintShader()
        invalidate()
    }

    private fun updatePlateBounds() {
        val plate = getBlurTargetView() ?: return
        plateRect.set(0, 0, plate.width, plate.height)
        offsetDescendantRectToMyCoords(plate, plateRect)
        aiBackground.setBounds(plateRect.left, plateRect.top, plateRect.right, plateRect.bottom)
    }

    // Colors the hint with a gradient while the query is empty, as One UI's AI search does.
    private fun updateHintShader() {
        val textView: TextView = mSearchSrcTextView
        val paint = textView.paint
        val hint = textView.hint?.toString()
        if (searchViewStyle != SearchViewStyle.AI || !textView.text.isNullOrEmpty() || hint.isNullOrEmpty()) {
            if (paint.shader != null) {
                paint.shader = null
                textView.invalidate()
            }
            return
        }
        val width = paint.measureText(hint)
        val rtl = textView.layoutDirection == LAYOUT_DIRECTION_RTL
        paint.shader = LinearGradient(
            if (rtl) width else 0f, 0f, if (rtl) 0f else width, 0f,
            aiHintGradientColors(context), AI_HINT_GRADIENT_STOPS, Shader.TileMode.CLAMP
        )
        textView.invalidate()
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (searchViewStyle != SearchViewStyle.AI) return
        updatePlateBounds()
        updateHintShader()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (searchViewStyle == SearchViewStyle.AI) aiBackground.draw(canvas)
        super.dispatchDraw(canvas)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (searchViewStyle != SearchViewStyle.AI) return
        aiBackground.onConfigurationChanged()
        updateHintShader()
        invalidate()
    }

    @Suppress("RedundantVisibilityModifier")
    public override fun onVoiceClicked() {
        clearFocus()
        super.onVoiceClicked()
    }


    override fun onCloseClicked() {
        onCloseClickListener?.let {
            clearFocus()
            it.invoke(this)
        } ?: super.onCloseClicked()
    }

    override fun startBackProgress(backEvent: BackEventCompat) {
        val hasQuery = query?.isNotEmpty() == true
        if (hasQuery || searchModeOBPBehavior != CLEAR_CLOSE) {
            backAnimator?.cancel()
            backAnimator = createBackAnimator(hasQuery)
        }
    }

    private fun createBackAnimator(hasQuery: Boolean): ObjectAnimator {
        val clearMode = hasQuery && searchModeOBPBehavior != DISMISS
        val targetView =
            if (clearMode) mSearchSrcTextView else (this.findAncestorOfType<FloatingBottomLayout>())
                ?: this
        backInterpolator = if (clearMode) {
            PathInterpolatorCompat.create(0f, 0.45f, 0.85f, 0.6f)
        } else {
            PathInterpolatorCompat.create(0.5f, 0.5f, 0.2f, 1.1f)
        }

        return ObjectAnimator.ofFloat(targetView, backProgress, 0.0f, 1.0f)
    }

    override fun updateBackProgress(backEvent: BackEventCompat) {
        backAnimator?.currentPlayTime =
            ((backInterpolator?.getInterpolation(backEvent.progress) ?: 0f)
                    * backAnimator!!.duration).toLong()
    }

    override fun handleBackInvoked() = resetView()

    override fun cancelBackProgress() = resetView()

    private fun resetView() {
        val animator = backAnimator ?: return
        val target = animator.target as View
        val currentProgress = backProgress.get(target)

        animator.cancel()
        backAnimator = null
        backInterpolator = null

        ObjectAnimator.ofFloat(
            target,
            backProgress,
            currentProgress,
            0f
        ).apply {
            duration = 200
            start()
        }
    }
}

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun SearchView.applyThemeColors(){
    with (context!!) {
        withStyledAttributes(null, intArrayOf(
            appcompatR.attr.searchViewHintTextColor,
            appcompatR.attr.searchViewIconColor,
            appcompatR.attr.searchViewTextColor
        )) {
            val hintColor = getColor(0, 0)
            val iconColor = getColor(@Suppress("ResourceType") 1, 0)
            val textColor = getColor(@Suppress("ResourceType") 2, 0)
            setSearchViewColors(iconColor, textColor, hintColor)
        }
    }
}

@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal fun SearchView.setSearchViewColors(@ColorInt iconColor: Int, @ColorInt textColor: Int, @ColorInt hintColor: Int){
    mSearchSrcTextView.setTextColor(textColor)
    mSearchSrcTextView.setHintTextColor(hintColor)
    mVoiceButton.setColorFilter(iconColor, PorterDuff.Mode.SRC_ATOP)
    mCloseButton.setColorFilter(iconColor, PorterDuff.Mode.SRC_ATOP)
    mGoButton.setColorFilter(iconColor, PorterDuff.Mode.SRC_ATOP)
    mSearchButton.setColorFilter(iconColor, PorterDuff.Mode.SRC_ATOP)
}
