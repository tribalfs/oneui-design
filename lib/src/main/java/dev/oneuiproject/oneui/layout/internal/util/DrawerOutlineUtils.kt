package dev.oneuiproject.oneui.layout.internal.util

import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import androidx.annotation.Px
import androidx.annotation.RestrictTo

/** Rounded clipping bounds with optional drawable-derived shadow opacity. */
@RestrictTo(RestrictTo.Scope.LIBRARY_GROUP)
internal class DrawerOutlineProvider(
    @param:Px var cornerRadius: Int,
    @param:Px var insetStart: Int = 0,
    @param:Px var insetEnd: Int = 0
) : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        val width = view.width
        val height = view.height
        // Ensure width and height are positive
        if (width > insetStart + insetEnd && height > 0) {
            // Preserve the drawable's shadow opacity, like ViewOutlineProvider.BACKGROUND.
            view.background?.getOutline(outline)

            outline.setRoundRect(
                if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL) insetEnd else insetStart,
                0,
                width - if (view.layoutDirection == View.LAYOUT_DIRECTION_RTL) insetStart else insetEnd,
                height,
                cornerRadius.toFloat()
            )
        } else {
            outline.setEmpty()
        }
    }

    fun update(@Px cornerRadius: Int, @Px insetStart: Int, @Px insetEnd: Int): Boolean {
        if (this.cornerRadius != cornerRadius || this.insetStart != insetStart || this.insetEnd != insetEnd) {
            this.cornerRadius = cornerRadius
            this.insetStart = insetStart
            this.insetEnd = insetEnd
            return true
        }
        return false
    }
}

internal fun View.updateOrCreateOutline(@Px cornerRadius: Int, @Px insetStart: Int, @Px insetEnd: Int) {
    (outlineProvider as? DrawerOutlineProvider)?.let {
        if (it.cornerRadius != cornerRadius || it.insetStart != insetStart || it.insetEnd != insetEnd) {
            it.cornerRadius = cornerRadius
            it.insetStart = insetStart
            it.insetEnd = insetEnd
            invalidateOutline()
        }
    } ?: run {
        outlineProvider = DrawerOutlineProvider(cornerRadius, insetStart = insetStart, insetEnd = insetEnd)
        clipToOutline = true
    }
}

internal fun View.updateOrCreateOutline(@Px cornerRadius: Int) {
    (outlineProvider as? DrawerOutlineProvider)?.let {
        if (it.cornerRadius != cornerRadius) {
            it.cornerRadius = cornerRadius
            invalidateOutline()
        }
    } ?: run {
        outlineProvider = DrawerOutlineProvider(cornerRadius)
        clipToOutline = true
    }
}
