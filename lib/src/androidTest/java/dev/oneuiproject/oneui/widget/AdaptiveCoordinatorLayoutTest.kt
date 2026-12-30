package dev.oneuiproject.oneui.widget

import android.view.View
import android.view.ViewGroup
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptiveCoordinatorLayoutTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)

    private fun measureAndLayout(parent: AdaptiveCoordinatorLayout, width: Int) {
        parent.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
        )
        parent.layout(0, 0, width, 600)
    }

    @Test fun resizedChildrenUseNewWidthInTheFirstMeasurePass() = main {
        val parent = AdaptiveCoordinatorLayout(instrumentation.targetContext)
        val content = View(parent.context)
        val behaviorChild = View(parent.context)
        val excluded = View(parent.context)
        parent.addView(content, CoordinatorLayout.LayoutParams(-1, 50))
        parent.addView(behaviorChild, CoordinatorLayout.LayoutParams(-1, 50).apply {
            behavior = object : CoordinatorLayout.Behavior<View>() {
                override fun onMeasureChild(parent: CoordinatorLayout, child: View,
                    parentWidthMeasureSpec: Int, widthUsed: Int,
                    parentHeightMeasureSpec: Int, heightUsed: Int): Boolean {
                    // A behavior can measure without calling the parent's onMeasureChild.
                    child.measure(
                        ViewGroup.getChildMeasureSpec(parentWidthMeasureSpec, widthUsed, child.layoutParams.width),
                        ViewGroup.getChildMeasureSpec(parentHeightMeasureSpec, heightUsed, child.layoutParams.height)
                    )
                    return true
                }
            }
        })
        parent.addView(excluded, CoordinatorLayout.LayoutParams(75, 50))
        parent.setSideInsetStrategy({ _, width -> if (width >= 800) 100 else 0 },
            setOf(content, behaviorChild))

        // Both rotation directions, plus a resize with an unchanged inset.
        for (width in listOf(400, 1000, 1200, 400)) {
            measureAndLayout(parent, width)
            val expectedWidth = if (width >= 800) width - 200 else width
            for (child in listOf(content, behaviorChild)) {
                assertEquals("Measured child width at parent width $width", expectedWidth, child.measuredWidth)
                assertEquals(expectedWidth, child.width)
                assertEquals(expectedWidth, child.layoutParams.width)
            }
            assertEquals(75, excluded.width)
            assertFalse(parent.isLayoutRequested)
        }
    }

    @Test fun changingTrackedViewsRestoresOriginalWidthsWithTheSameInset() = main {
        val parent = AdaptiveCoordinatorLayout(instrumentation.targetContext)
        val first = View(parent.context)
        val second = View(parent.context)
        parent.addView(first, CoordinatorLayout.LayoutParams(75, 50))
        parent.addView(second, CoordinatorLayout.LayoutParams(-1, 50))
        val strategy = AdaptiveCoordinatorLayout.SideInsetStrategy { _, _ -> 20 }
        parent.setSideInsetStrategy(strategy, first)
        measureAndLayout(parent, 400)
        assertEquals(360, first.width)

        parent.setSideInsetStrategy(strategy, second)
        assertTrue(parent.isLayoutRequested)
        measureAndLayout(parent, 400)
        assertEquals(75, first.width)
        assertEquals(360, second.width)

        parent.setSideInsetStrategy(strategy, null)
        measureAndLayout(parent, 400)
        assertEquals(-1, second.layoutParams.width)
        assertEquals(400, second.width)
    }
}
