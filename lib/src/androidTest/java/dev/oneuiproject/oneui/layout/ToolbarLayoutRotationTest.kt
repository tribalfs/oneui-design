package dev.oneuiproject.oneui.layout

import android.app.UiAutomation
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.SystemClock
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.widget.NestedScrollView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Handles its own orientation changes, as an app's detail screens often do. */
class ToolbarLayoutRotationTestActivity : AppCompatActivity() {
    lateinit var toolbarLayout: ToolbarLayout
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        toolbarLayout = ToolbarLayout(this)
        toolbarLayout.setTitle("Rotation")
        toolbarLayout.addView(NestedScrollView(this).apply {
            addView(LinearLayout(context), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 6000))
        })
        setContentView(toolbarLayout)
    }
}

@RunWith(AndroidJUnit4::class)
class ToolbarLayoutRotationTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    /**
     * Back in portrait the status bar returns, and its inset makes the app bar taller. SESL re-collapses a bar it
     * still reports collapsed when its extra height changes, which replaced the expand that the configuration
     * change had just asked for, so the bar stayed collapsed after landscape.
     */
    @Test
    fun portraitAfterLandscapeIsExpandedAgain() {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, ToolbarLayoutRotationTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as ToolbarLayoutRotationTestActivity
        val automation = instrumentation.uiAutomation
        try {
            automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
            awaitSettled(activity, Configuration.ORIENTATION_PORTRAIT)
            assertTrue("expanded at start", expanded(activity))

            automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            awaitSettled(activity, Configuration.ORIENTATION_LANDSCAPE)
            assertTrue("collapsed in landscape", !expanded(activity))

            automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
            awaitSettled(activity, Configuration.ORIENTATION_PORTRAIT)
            assertTrue("expanded again in portrait", expanded(activity))
        } finally {
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun expanded(activity: ToolbarLayoutRotationTestActivity): Boolean {
        var expanded = false
        main {
            val bar = activity.toolbarLayout.appBarLayout
            expanded = activity.toolbarLayout.isExpanded && bar.top == 0
        }
        return expanded
    }

    /** Waits for the orientation, then for the app bar's animations to finish. */
    private fun awaitSettled(activity: ToolbarLayoutRotationTestActivity, orientation: Int) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        var ready = false
        while (!ready && SystemClock.uptimeMillis() < deadline) {
            main {
                ready = activity.resources.configuration.orientation == orientation &&
                    activity.toolbarLayout.isLaidOut && !activity.toolbarLayout.isLayoutRequested
            }
            if (!ready) SystemClock.sleep(20)
        }
        assertTrue("orientation $orientation not reached", ready)
        SystemClock.sleep(1_500)
        instrumentation.waitForIdleSync()
    }
}
