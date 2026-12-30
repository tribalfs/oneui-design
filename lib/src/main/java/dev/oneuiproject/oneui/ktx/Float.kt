@file:Suppress("NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.ktx

import android.content.res.Resources
import androidx.annotation.Dimension
import androidx.annotation.Px
import kotlin.math.roundToInt

/** Converts this dp value to pixels using the given display [densityScale], rounding the result. */
@Px
@JvmOverloads
inline fun Float.dpToPx(densityScale: Float, roundToInt: Boolean = false): Int =
    if (roundToInt) (this * densityScale).roundToInt() else (this * densityScale).toInt()

/** Converts this dp value to pixels using the display density of [resources], rounding the result. */
@Px
@JvmOverloads
inline fun Float.dpToPx(resources: Resources, roundToInt: Boolean = false): Int =
    dpToPx(resources.displayMetrics.density, roundToInt)

/**
 * Converts this pixel value to dp using the display density of [resources].
 *
 * The fractional part of this value is dropped before converting.
 */
@Dimension(unit = Dimension.DP)
inline fun Float.pxToDp(resources: Resources): Float = toInt().pxToDp (resources)