package dev.oneuiproject.oneui.layout

import android.content.Intent
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.core.widget.NestedScrollView
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NestedGoToTopLifecycleTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun field(instance: Any, owner: String, name: String): Any? =
        Class.forName(owner).getDeclaredField(name).apply { isAccessible = true }.get(instance)
    private val controllerType get() = Class.forName("androidx.core.widget.SeslGoToTopController")
    private fun controller(scroll: NestedScrollView) =
        field(scroll, "androidx.core.widget.NestedScrollView", "mGoToTopController")!!
    private fun button(controller: Any) =
        field(controller, controllerType.name, "mGoToTopView") as View
    private fun await(condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            var ready = false
            main { ready = condition() }
            if (ready) return
            SystemClock.sleep(10)
        }
        fail("Timed out waiting for GoToTop")
    }

    private fun withScroll(test: (NestedScrollView) -> Unit) {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.context, ToolbarLayoutTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ) as ToolbarLayoutTestActivity
        lateinit var scroll: NestedScrollView
        try {
            main {
                scroll = NestedScrollView(activity).apply {
                    // NSV measures its child with an unspecified height. Give the
                    // bare test view intrinsic height, like real screen content.
                    addView(View(activity).apply { minimumHeight = 12_000 },
                        FrameLayout.LayoutParams(-1, -2))
                    seslSetGoToTopEnabled(true)
                }
                activity.toolbarLayout.addView(scroll, FrameLayout.LayoutParams(-1, -1))
                activity.toolbarLayout.bindScrollable(scroll)
            }
            await { scroll.isLaidOut && scroll.isAttachedToWindow && scroll.canScrollVertically(1) }
            try {
                test(scroll)
            } catch (failure: AssertionError) {
                main {
                    val controller = controller(scroll)
                    android.util.Log.e("GttLifecycleTest", "scroll=${scroll.scrollY}, height=${scroll.height}, " +
                        "child=${scroll.getChildAt(0).height}, canUp=${scroll.canScrollVertically(-1)}, " +
                        "alpha=${button(controller).alpha}, " +
                        "available=${controller.javaClass.getMethod("isAvailable").invoke(controller)}, " +
                        "supported=${controller.javaClass.getMethod("isSupportGoToTop").invoke(controller)}, " +
                        "suppressed=${field(controller, controllerType.name, "mGoToTopSuppressed")}")
                }
                throw failure
            }
        } finally {
            main { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    @Test fun reenabledButtonUsesActualBlurStateForItsAnimation() = withScroll { scroll ->
        repeat(3) {
            main {
                scroll.seslSetGoToTopEnabled(false)
                val controller = controller(scroll)
                assertEquals(false, controllerType.getMethod("isBlurEnabled").invoke(controller))
                scroll.seslSetGoToTopEnabled(true)
                val actualBlur = controllerType.getMethod("isBlurEnabled").invoke(controller)
                val helper = field(controller, controllerType.name, "mHelper")!!
                assertEquals(actualBlur, field(helper,
                    "androidx.core.widget.SeslGoToTopAnimationHelper", "mIsBlueEnabled"))
                scroll.scrollTo(0, 800)
                scroll.seslShowGoToTop()
            }
            await {
                val controller = controller(scroll)
                val blurred = controllerType.getMethod("isBlurEnabled").invoke(controller) == true
                button(controller).alpha >= if (blurred) 0.99f else 0.89f
            }
            main {
                val controller = controller(scroll)
                if (controllerType.getMethod("isBlurEnabled").invoke(controller) == true) {
                    assertEquals(1f, button(controller).alpha, 0.01f)
                }
            }
        }
    }

    @Test fun paddingMovesStillVisibleButtonBeforeFadeOutRunnableStarts() = withScroll { scroll ->
        main { scroll.scrollTo(0, 800); scroll.seslShowGoToTop() }
        await { button(controller(scroll)).alpha >= 0.89f }
        main {
            val controller = controller(scroll)
            val button = button(controller)
            val oldTop = button.top
            val oldPadding = scroll.seslGetGoToTopBottomPadding()
            // NONE queues fade-out; it cannot start until this main-thread block ends.
            controllerType.getMethod("applyState", Int::class.javaPrimitiveType).invoke(controller, 0)
            assertTrue(button.alpha > 0f)
            scroll.seslSetGoToTopBottomPadding(oldPadding + 17)
            assertEquals(oldTop - 17, button.top)
        }
    }

    @Test fun clickingButtonAnimatesNestedScrollViewBackToTop() = withScroll { scroll ->
        val layout = (scroll.context as ToolbarLayoutTestActivity).toolbarLayout
        main {
            layout.appBarLayout.setExpanded(false, false)
            scroll.scrollTo(0, 4_000)
        }
        await { layout.appBarLayout.seslIsCollapsed() }
        main { scroll.seslShowGoToTop() }
        await { button(controller(scroll)).alpha >= 0.89f }
        main {
            val controller = controller(scroll)
            val rect = field(controller, controllerType.name, "mGoToTopRect") as android.graphics.Rect
            val now = SystemClock.uptimeMillis()
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(now, now, action,
                    rect.exactCenterX(), rect.exactCenterY(), 0)
                try {
                    assertEquals(true, controller.javaClass.getMethod("onTouchEvent", MotionEvent::class.java)
                        .invoke(controller, event))
                } finally { event.recycle() }
            }
        }
        await { scroll.scrollY == 0 }
    }
}
