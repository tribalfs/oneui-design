package dev.oneuiproject.oneui.widget

import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import com.intellij.psi.PsiMethod
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UClass
import org.jetbrains.uast.UElement

class TabPagerMediatorDetector : Detector(), SourceCodeScanner {
    override fun getApplicableConstructorTypes() = listOf(MATERIAL_MEDIATOR)

    override fun visitConstructor(context: JavaContext, node: UCallExpression, constructor: PsiMethod) {
        // TabPagerMediator delegates to the Material mediator internally.
        if (generateSequence<UElement>(node) { it.uastParent }
                .filterIsInstance<UClass>().any { it.qualifiedName == ONEUI_MEDIATOR }) return

        context.report(
            ISSUE,
            node,
            context.getNameLocation(node),
            "Use OneUI Design's TabPagerMediator instead of TabLayoutMediator for lifecycle-aware tab and pager integration."
        )
    }

    companion object {
        private const val MATERIAL_MEDIATOR = "com.google.android.material.tabs.TabLayoutMediator"
        private const val ONEUI_MEDIATOR = "dev.oneuiproject.oneui.utils.TabPagerMediator"

        val ISSUE = Issue.create(
            id = "UseTabPagerMediator",
            briefDescription = "Use OneUI Design's TabPagerMediator",
            explanation = """
                OneUI Design provides dev.oneuiproject.oneui.utils.TabPagerMediator for
                lifecycle-aware TabLayout and ViewPager2 integration, configurable tab-selection
                behavior, and optional per-page app-bar state synchronization through synchronizeAppBar.
                Prefer it to constructing com.google.android.material.tabs.TabLayoutMediator directly.
                Supply a LifecycleOwner (normally viewLifecycleOwner in a fragment) and let the
                mediator manage attachment and cleanup. The constructors and attachment APIs differ,
                so migration requires more than replacing the class name.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(TabPagerMediatorDetector::class.java, Scope.JAVA_FILE_SCOPE)
        )
    }
}
