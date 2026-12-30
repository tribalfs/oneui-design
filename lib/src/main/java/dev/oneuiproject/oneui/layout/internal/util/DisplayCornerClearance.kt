package dev.oneuiproject.oneui.layout.internal.util

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A rounded top corner of the display, in window coordinates. */
internal class TopCorner(val centerX: Float, val centerY: Float, val radius: Float, val isLeft: Boolean)

/** A floating pill, a capsule, in window coordinates. */
internal class Pill(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * How far [pills], each grown by [margin] for its shadow, must move down to sit inside the
 * display's rounded top [corners]. Only a pill's round ends can reach into a corner. A point
 * beside a corner rather than below it (off the display's side) is left to the side insets.
 */
internal fun topCornerClearance(pills: List<Pill>, corners: List<TopCorner>, margin: Float): Int {
    var shift = 0f
    for (pill in pills) {
        val radius = min(pill.right - pill.left, pill.bottom - pill.top) / 2f
        if (radius <= 0f) continue
        val outline = radius + margin
        val centerY = (pill.top + pill.bottom) / 2f
        for (centerX in floatArrayOf(pill.left + radius, pill.right - radius)) {
            // The upper half of the end's outline.
            for (step in 0..ARC_STEPS) {
                val angle = PI * step / ARC_STEPS
                val x = centerX - outline * cos(angle).toFloat()
                val y = centerY - outline * sin(angle).toFloat()
                for (corner in corners) {
                    val dx = if (corner.isLeft) corner.centerX - x else x - corner.centerX
                    if (dx <= 0f || dx > corner.radius || y >= corner.centerY) continue
                    val arcY = corner.centerY - sqrt(corner.radius * corner.radius - dx * dx)
                    shift = max(shift, arcY - y)
                }
            }
        }
    }
    return ceil(shift).toInt()
}

private const val ARC_STEPS = 64
