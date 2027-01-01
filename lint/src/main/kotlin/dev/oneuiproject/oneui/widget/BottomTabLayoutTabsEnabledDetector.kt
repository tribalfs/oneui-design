package dev.oneuiproject.oneui.widget

import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import com.android.tools.lint.detector.api.isJava
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiType
import dev.oneuiproject.oneui.util.isSubclassOf
import org.jetbrains.uast.UCallExpression

/**
 * Flags the `setTabsEnabled` extension called on a `BottomTabLayout`. Its tabs take their enabled
 * state from the menu items, which is applied again whenever an item changes or the tabs are rebuilt.
 */
class BottomTabLayoutTabsEnabledDetector : Detector(), SourceCodeScanner {

    companion object {
        private const val TAB_LAYOUT_KTX = "dev.oneuiproject.oneui.ktx.TabLayoutKt"
        private const val BOTTOM_TAB_LAYOUT = "dev.oneuiproject.oneui.widget.BottomTabLayout"

        val ISSUE: Issue = Issue.create(
            id = "BottomTabLayoutSetTabsEnabled",
            briefDescription = "`setTabsEnabled` does not last on a `BottomTabLayout`",
            explanation = """
                The tabs that a `BottomTabLayout` creates from its menu take their enabled state \
                from the menu items. `setTabsEnabled` changes only the tab views, so the next change \
                of any item, such as a badge update, or the next rebuild of the tabs silently undoes it.

                Call `setItemEnabled(itemId, enabled)` for each item instead.

                Suppress this check if the tabs are not created from a menu. The "More" tab is not a \
                menu item, so `setItemEnabled` cannot disable it.
            """,
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(BottomTabLayoutTabsEnabledDetector::class.java, Scope.JAVA_FILE_SCOPE)
        )
    }

    override fun getApplicableMethodNames(): List<String> = listOf("setTabsEnabled")

    override fun visitMethodCall(context: JavaContext, node: UCallExpression, method: PsiMethod) {
        if (method.containingClass?.qualifiedName != TAB_LAYOUT_KTX) return
        if (tabLayoutType(node)?.isSubclassOf(BOTTOM_TAB_LAYOUT, context) != true) return

        context.report(
            ISSUE,
            node,
            context.getLocation(node),
            "`setTabsEnabled` on a `BottomTabLayout` is undone when a menu item changes or the tabs " +
                "are rebuilt; use `setItemEnabled` for each item instead"
        )
    }

    /** Java passes the extension receiver as the first argument. */
    private fun tabLayoutType(node: UCallExpression): PsiType? =
        if (isJava(node.lang)) node.valueArguments.firstOrNull()?.getExpressionType()
        else node.receiverType ?: node.receiver?.getExpressionType()
}
