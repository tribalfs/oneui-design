package dev.oneuiproject.oneui.graphics

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import dev.oneuiproject.oneui.ktx.dpToPx
import dev.oneuiproject.oneui.layout.ToolbarLayout
import dev.oneuiproject.oneui.layout.internal.widget.AiGlowBackground

/**
 * The glowing pastel plate of One UI's AI search ([ToolbarLayout.SearchViewStyle.AI]), as a background
 * for other inputs, such as a chat field.
 *
 * It draws a plate rounded like the home search's. On One UI devices running API 33 or later the glow comes
 * from the same guiding light shader as One UI apps; elsewhere it is a gradient look-alike. On a plate shorter
 * than the AI search's, such as a chip, the halo narrows in proportion.
 *
 * The plate's halo lights the pixels around it, and a view drops whatever its background draws outside the
 * view (`clipChildren` doesn't bring it back). So the plate is inset by [haloInset] on every side, and
 * [getPadding] reports that inset: as a view's background, it pads the view's content onto the plate.
 * To keep the plate where the view would otherwise be, give the view negative margins of [haloInset]; where
 * they reach into the parent's padding, set `android:clipToPadding="false"` on the parent.
 *
 * @param context A themed context. The glow follows its light or dark mode.
 */
class AiGlowDrawable(context: Context) : Drawable() {

    private val glow = AiGlowBackground(context)
    private var alpha = 255

    /** The room, in pixels, kept around the plate for its halo: on each side, between the bounds and the plate. */
    val haloInset: Int = HALO_INSET_DP.dpToPx(context.resources, true)

    /** Brightens the glow, as the AI search does while it holds a query. Set it while the input has text. */
    var isActive = false
        set(value) {
            if (field == value) return
            field = value
            glow.setActive(value)
            invalidateSelf()
        }

    /** Switches between the light and dark glow after a configuration change that didn't recreate the view. */
    fun onConfigurationChanged() {
        glow.onConfigurationChanged()
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        glow.setBounds(
            bounds.left + haloInset, bounds.top + haloInset, bounds.right - haloInset, bounds.bottom - haloInset
        )
    }

    /** The [haloInset] on every side, so a view's content lands on the plate. */
    override fun getPadding(padding: Rect): Boolean {
        padding.set(haloInset, haloInset, haloInset, haloInset)
        return true
    }

    override fun draw(canvas: Canvas) {
        when (alpha) {
            0 -> Unit
            255 -> glow.draw(canvas)
            else -> {
                val count = canvas.saveLayerAlpha(null, alpha)
                glow.draw(canvas)
                canvas.restoreToCount(count)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        if (this.alpha == alpha) return
        this.alpha = alpha
        invalidateSelf()
    }

    override fun getAlpha(): Int = alpha

    /** Ignored: the glow keeps One UI's colors. */
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        // The look-alike's light halo (a 7dp blur) fades below 2% about 8dp out.
        const val HALO_INSET_DP = 8f
    }
}
