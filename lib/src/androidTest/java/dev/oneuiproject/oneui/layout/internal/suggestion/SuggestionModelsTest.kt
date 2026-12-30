package dev.oneuiproject.oneui.layout.internal.suggestion

import android.view.ContextThemeWrapper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.google.android.material.appbar.model.AppBarModel
import com.google.android.material.appbar.model.view.SuggestAppBarItemView
import dev.oneuiproject.oneui.design.R
import kotlin.jvm.internal.ClassReference
import kotlin.reflect.KClass
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * App bar suggestion models build their views without Kotlin reflection, which apps may leave out
 * (KotlinReflectionNotSupportedError otherwise, the first time a suggestion shows).
 */
@RunWith(AndroidJUnit4::class)
class SuggestionModelsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = ContextThemeWrapper(instrumentation.targetContext, R.style.OneUITheme)

    @Test
    fun theLibrarysModelsBuildTheirViews() {
        instrumentation.runOnMainSync {
            assertTrue(ViewPagerAppBarWhiteCaseModel(context, emptyList()).create() is ToolbarViewPagerAppBarView)
            assertTrue(ViewPagerAppBarStandardModel(context, emptyList()).create() is ToolbarStandardViewPagerAppBarView)
        }
    }

    @Test
    fun anAppsOwnModelBuildsItsViewFromAPlainClass() {
        // ClassReference is the KClass an app gets without kotlin-reflect: its constructors throw.
        @Suppress("UNCHECKED_CAST")
        val plain = ClassReference(SuggestAppBarItemView::class.java) as KClass<SuggestAppBarItemView>
        instrumentation.runOnMainSync {
            assertTrue(AppBarModel(plain, context).create() is SuggestAppBarItemView)
        }
    }
}
