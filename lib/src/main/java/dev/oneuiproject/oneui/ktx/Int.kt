@file:Suppress("unused", "NOTHING_TO_INLINE")

package dev.oneuiproject.oneui.ktx

import android.content.res.Resources
import android.util.DisplayMetrics
import androidx.annotation.ColorInt
import androidx.annotation.Dimension
import androidx.annotation.FloatRange
import androidx.annotation.IntRange
import androidx.annotation.Px
import androidx.core.graphics.ColorUtils
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.math.roundToInt

/** Converts this dp value to pixels using the given display [densityScale], truncating the result. */
@Px
@JvmOverloads
inline fun Int.dpToPx(densityScale: Float, roundToInt: Boolean = false): Int =
    if (roundToInt) (this * densityScale).roundToInt() else (this * densityScale).toInt()

/** Converts this dp value to pixels using [displayMetrics], truncating the result. */
@Px
@JvmOverloads
inline fun Float.dpToPx(displayMetrics: DisplayMetrics, roundToInt: Boolean = false): Int =
    if (roundToInt) (this * displayMetrics.density).roundToInt() else (this * displayMetrics.density).toInt()

/** Converts this dp value to pixels using [displayMetrics], truncating the result. */
@Px
@JvmOverloads
inline fun Int.dpToPx(displayMetrics: DisplayMetrics, roundToInt: Boolean = false): Int =
    if (roundToInt) (this * displayMetrics.density).roundToInt() else (this * displayMetrics.density).toInt()

/** Converts this dp value to pixels using the display density of [resources], truncating the result. */
@Px
@JvmOverloads
inline fun Int.dpToPx(resources: Resources, roundToInt: Boolean = false): Int =
    dpToPx(resources.displayMetrics, roundToInt)

/** Converts this pixel value to dp using the display density of [resources]. */
@Dimension(unit = Dimension.DP)
inline fun Int.pxToDp(resources: Resources): Float = (this / resources.displayMetrics.density)

/** Returns this value, or the result of [block] if this value is zero or negative. */
@OptIn(ExperimentalContracts::class)
inline fun Int.ifNegativeOrZero(block: () -> Int): Int {
    contract {
        callsInPlace(block, InvocationKind.AT_MOST_ONCE)
    }
    return if (this <= 0) block() else this
}

/** Returns this value, or the result of [block] if this value is negative. */
@OptIn(ExperimentalContracts::class)
inline fun Int.ifNegative(block: () -> Int): Int {
    contract {
        callsInPlace(block, InvocationKind.AT_MOST_ONCE)
    }
    return if (this < 0) block() else this
}

/**
 * Returns a copy of this ARGB color with the given alpha in [0f, 1f].
 *
 * @param alpha fractional alpha where 0f is fully transparent and
 * 1f is fully opaque. Values outside the range are clamped.
 *
 * @return a new color int with the updated alpha channel.
 */
@ColorInt
inline fun Int.withAlpha(@FloatRange(from = 0.00, 1.0) alpha: Float): Int =
    withAlpha((alpha * 255).roundToInt ())

/**
 * Returns a copy of this ARGB color with the given alpha component in [0, 255].
 *
 * @param alpha alpha channel value (0 = fully transparent, 255 = fully opaque).
 * Values outside the range are clamped.
 * @return a new color int with the updated alpha channel.
 */
@ColorInt
inline fun Int.withAlpha(@IntRange(from = 0, 255) alpha: Int): Int =
    ColorUtils.setAlphaComponent(this,alpha)