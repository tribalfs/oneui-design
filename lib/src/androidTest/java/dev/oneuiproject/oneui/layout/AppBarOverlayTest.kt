package dev.oneuiproject.oneui.layout

import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import androidx.core.view.isGone
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** `appbar_overlay`: a header over the expanded app bar that stays put while the bar collapses, as in Samsung Tips. */
@RunWith(AndroidJUnit4::class)
class AppBarOverlayTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test
    fun overlaySpansTheExpandedBarAndStaysPutWhileItCollapses() = withOverlay { layout, overlay ->
        var barHeight = 0
        val expandedTop = IntArray(2)
        main {
            barHeight = layout.appBarLayout.height
            overlay.getLocationInWindow(expandedTop)
        }
        main {
            assertEquals(barHeight, overlay.height)
            assertEquals(1f, overlay.alpha)
            assertEquals(View.VISIBLE, overlay.visibility)
        }

        main { layout.setExpanded(false, false) }
        awaitIdle()

        val collapsedTop = IntArray(2)
        main {
            overlay.getLocationInWindow(collapsedTop)
            assertEquals("overlay moved with the app bar", expandedTop[1], collapsedTop[1])
            assertEquals(0f, overlay.alpha)
            assertEquals(View.INVISIBLE, overlay.visibility)
            val clip = overlay.clipBounds ?: Rect()
            assertEquals(layout.appBarLayout.bottom - overlay.top, clip.bottom)
        }

        main { layout.setExpanded(true, false) }
        awaitIdle()
        main {
            assertEquals(1f, overlay.alpha)
            assertEquals(View.VISIBLE, overlay.visibility)
        }
    }

    @Test
    fun anOverlayTheAppHidesStaysHidden() = withOverlay { layout, overlay ->
        main { overlay.isGone = true }
        main { layout.setExpanded(false, false) }
        awaitIdle()
        main { layout.setExpanded(true, false) }
        awaitIdle()
        main { assertTrue(overlay.isGone) }
    }

    private fun withOverlay(block: (ToolbarLayout, View) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, ToolbarLayoutRotationTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as ToolbarLayoutRotationTestActivity
        try {
            lateinit var overlay: View
            main {
                overlay = View(activity)
                activity.toolbarLayout.addView(overlay, ToolbarLayout.ToolbarLayoutParams(-1, -1).apply {
                    layoutLocation = 11 // appbar_overlay
                })
            }
            awaitIdle()
            var ready = false
            main { ready = activity.toolbarLayout.isExpanded && overlay.isLaidOut && overlay.height > 0 }
            assertTrue("overlay not laid out over the expanded app bar", ready)
            assertFalse(activity.isFinishing)
            block(activity.toolbarLayout, overlay)
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun awaitIdle() {
        SystemClock.sleep(600)
        instrumentation.waitForIdleSync()
    }
}
