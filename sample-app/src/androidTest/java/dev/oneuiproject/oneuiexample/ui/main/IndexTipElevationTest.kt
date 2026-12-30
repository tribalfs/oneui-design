package dev.oneuiproject.oneuiexample.ui.main

import android.content.Intent
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Covers how the index tip is lifted off the list. A blurred tip keeps the medium elevation token
 * its background provider reports; every route without blur - API below 36, and API 36 up where
 * the Samsung blur API is absent - has only a drop shadow to separate it, since in light theme the
 * pill fill is exactly the window background. Those ask for the large token instead.
 */
@RunWith(AndroidJUnit4::class)
class IndexTipElevationTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    @Test
    fun indexTipElevationMatchesBlurAvailability() {
        val activity = instrumentation.startActivitySync(Intent(instrumentation.targetContext,
            FastScrollerTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as FastScrollerTestActivity
        val recycler = activity.recycler
        try {
            lateinit var tip: View
            var blurred = false
            main {
                recycler.seslSetIndexTipEnabled(true, 0)
                val controller = field(recycler, "mIndexTipController")
                checkNotNull(controller) { "Enabling the index tip did not create a controller" }
                tip = field(controller, "mView") as View
                val blurController = checkNotNull(field(tip, "mBlurController"))
                blurred = blurController.javaClass.getMethod("isBlurEnabled")
                    .invoke(blurController) as Boolean
            }
            val res = activity.resources
            val expected = if (blurred) res.getDimension(androidx.appcompat.R.dimen.sesl_go_to_top_elevation)
                else res.getDimension(androidx.appcompat.R.dimen.sesl_figma_elevation_lg)
            val why = if (blurred) "blur keeps the medium token" else "no blur, so the shadow carries it"
            assertEquals(why, expected, tip.elevation, 0f)
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun field(owner: Any, name: String): Any? =
        owner.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(owner)
}
