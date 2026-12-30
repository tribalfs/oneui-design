@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.ktx

import androidx.core.widget.NestedScrollView

/** Sets the same top and bottom padding, in pixels, for the vertical scrollbar. */
inline fun NestedScrollView.seslSetScrollbarVerticalPadding(verticalPadding: Int) =
    seslSetScrollbarVerticalPadding(verticalPadding, verticalPadding)

/** Enables or disables filling the horizontal padding.
 * @param fill Whether to fill the horizontal padding.
 * @param fillColor The color to fill the horizontal padding with.
 * Defaults to the color of the theme's `roundedCornerColor`.
 **/
inline fun NestedScrollView.seslSetFillHorizontalPaddingEnabled(
    fill: Boolean,
    fillColor: Int = context.getThemeAttributeValue(androidx.appcompat.R.attr.roundedCornerColor)!!.data
) = seslSetFillHorizontalPaddingEnabled(fill, fillColor)
