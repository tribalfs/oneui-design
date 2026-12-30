package dev.oneuiproject.oneui.layout.internal.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

// Geometry measured on a Pixel 9 emulator (API 35): 2424x1080 in landscape, 132px display corners.
class DisplayCornerClearanceTest {
    private val corners = listOf(
        TopCorner(132f, 132f, 132f, isLeft = true),
        TopCorner(2292f, 132f, 132f, isLeft = false),
    )
    private val shadow = 10.5f

    // Landscape, status bar hidden: the menu pill at the right edge, the back pill beside the cutout.
    private val menuPill = Pill(2161f, 16f, 2392f, 130f)
    private val backPillBesideCutout = Pill(176f, 16f, 300f, 130f)

    // Reverse landscape: the cutout is on the right, so the back pill takes the left corner.
    private val backPillInCorner = Pill(32f, 16f, 146f, 130f)

    /** Whether [pill], grown by [margin] and moved down by [shift], is inside the rounded display. */
    private fun fits(pill: Pill, shift: Int, margin: Float): Boolean {
        val radius = min(pill.right - pill.left, pill.bottom - pill.top) / 2f
        val outline = radius + margin
        val centerY = (pill.top + pill.bottom) / 2f + shift
        return listOf(pill.left + radius, pill.right - radius).all { centerX ->
            (0 until 720).all { step ->
                val angle = 2 * PI * step / 720
                val x = centerX + outline * cos(angle).toFloat()
                val y = centerY + outline * sin(angle).toFloat()
                corners.all { corner ->
                    val inQuadrant = (if (corner.isLeft) x < corner.centerX else x > corner.centerX) && y < corner.centerY
                    !inQuadrant || hypot(x - corner.centerX, y - corner.centerY) <= corner.radius + 0.01f
                }
            }
        }
    }

    @Test fun pillsBelowTheCornersStayPut() {
        // Portrait: the status bar already keeps the row below the corners.
        val portrait = listOf(Pill(32f, 163f, 158f, 289f), Pill(838f, 163f, 1048f, 289f))
        assertEquals(0, topCornerClearance(portrait, corners, shadow))
    }

    @Test fun aPillReachingIntoACornerMovesJustFarEnough() {
        val shift = topCornerClearance(listOf(menuPill), corners, shadow)
        assertTrue("shift $shift", shift > 0)
        assertTrue(fits(menuPill, shift, shadow))
        assertFalse(fits(menuPill, shift - 1, shadow))
    }

    @Test fun theShadowCounts() {
        // The pill's body alone just fits; its shadow is what the corner cuts off.
        assertEquals(0, topCornerClearance(listOf(menuPill), corners, margin = 0f))
        assertTrue(topCornerClearance(listOf(menuPill), corners, shadow) > 0)
    }

    @Test fun aPillBesideTheCornerStaysPut() {
        assertEquals(0, topCornerClearance(listOf(backPillBesideCutout), corners, shadow))
    }

    @Test fun theDeeperCornerDecides() {
        val menuPillBesideCutout = Pill(2161f - 176f, 16f, 2392f - 176f, 130f)
        assertEquals(0, topCornerClearance(listOf(menuPillBesideCutout), corners, shadow))
        val both = topCornerClearance(listOf(backPillInCorner, menuPillBesideCutout), corners, shadow)
        assertEquals(topCornerClearance(listOf(backPillInCorner), corners, shadow), both)
        assertTrue(fits(backPillInCorner, both, shadow))
    }

    @Test fun noCornersNoClearance() {
        assertEquals(0, topCornerClearance(listOf(menuPill, backPillInCorner), emptyList(), shadow))
    }
}
