package dev.oneuiproject.oneui.layout

import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.LintFix
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiMember
import com.intellij.psi.PsiMethod
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UExpression
import org.jetbrains.uast.UQualifiedReferenceExpression
import org.jetbrains.uast.UResolvable
import org.jetbrains.uast.UVariable
import org.jetbrains.uast.getParentOfType
import org.jetbrains.uast.skipParenthesizedExprDown
import org.jetbrains.uast.toUElement

/**
 * Flags `setExpanded` called on a [ToolbarLayout]'s `appBarLayout`. ToolbarLayout keeps its own
 * expanded flag (only updated by `ToolbarLayout.setExpanded` / `isExpanded`) and re-applies it when
 * it attaches or the configuration changes, so a raw AppBarLayout call is undone after a fold,
 * resize or rotation recreates the activity.
 */
class ToolbarAppBarExpandedDetector : Detector(), SourceCodeScanner {

    companion object {
        private const val APP_BAR_LAYOUT = "com.google.android.material.appbar.AppBarLayout"
        private const val TOOLBAR_LAYOUT = "dev.oneuiproject.oneui.layout.ToolbarLayout"
        private val APP_BAR_ACCESSORS = setOf("appBarLayout", "getAppBarLayout")

        val ISSUE: Issue = Issue.create(
            id = "UseToolbarLayoutSetExpanded",
            briefDescription = "Expand or collapse through `ToolbarLayout`, not its `appBarLayout`",
            explanation = """
                `ToolbarLayout` keeps its own expanded state and re-applies it when it is attached \
                to a window or the configuration changes. Only `ToolbarLayout.setExpanded` and \
                `isExpanded` update that state, so calling `setExpanded` on its `appBarLayout` is \
                silently undone after a fold, unfold, resize or rotation recreates the activity, and \
                the app bar comes back expanded.

                Call `setExpanded(expanded, animate)` or set `isExpanded` on the `ToolbarLayout` \
                (or its `DrawerLayout`/`NavDrawerLayout` subclass) instead.
            """,
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.WARNING,
            implementation = Implementation(ToolbarAppBarExpandedDetector::class.java, Scope.JAVA_FILE_SCOPE)
        )
    }

    override fun getApplicableMethodNames(): List<String> = listOf("setExpanded")

    override fun visitMethodCall(context: JavaContext, node: UCallExpression, method: PsiMethod) {
        if (!context.evaluator.extendsClass(method.containingClass, APP_BAR_LAYOUT, false)) return
        // The layout's own controllers legitimately drive the AppBarLayout directly.
        val pkg = context.uastFile?.packageName.orEmpty()
        if (pkg == "dev.oneuiproject.oneui" || pkg.startsWith("dev.oneuiproject.oneui.")) return

        val receiver = node.receiver?.skipParenthesizedExprDown() ?: return
        val direct = isToolbarAppBar(context, receiver)
        val viaLocal = !direct && (receiver as? UResolvable)?.resolve().toUElement()
            .let { it as? UVariable }?.uastInitializer?.skipParenthesizedExprDown()
            ?.let { isToolbarAppBar(context, it) } == true
        if (!direct && !viaLocal) return

        context.report(
            ISSUE,
            node,
            context.getLocation(node),
            "`setExpanded` on the `ToolbarLayout`'s `appBarLayout` is undone when the activity is recreated " +
                "(fold, resize, rotation); call it on the `ToolbarLayout` instead",
            if (direct) fix(context, node, receiver) else null
        )
    }

    /** True if [expression] reads `appBarLayout` / `getAppBarLayout()` declared by a ToolbarLayout. */
    private fun isToolbarAppBar(context: JavaContext, expression: UExpression): Boolean {
        val resolved: PsiElement = (expression as? UResolvable)?.resolve() ?: return false
        val owner = when (resolved) {
            is PsiMember -> resolved.takeIf { it.name in APP_BAR_ACCESSORS }?.containingClass
            is KtProperty -> resolved.takeIf { it.name == "appBarLayout" }
                ?.toUElement()?.getParentOfType<org.jetbrains.uast.UClass>()?.javaPsi
            else -> null
        } ?: return false
        return context.evaluator.extendsClass(owner, TOOLBAR_LAYOUT, false)
    }

    /** `x.appBarLayout.setExpanded(a, b)` → `x.setExpanded(a, b)`; Kotlin `x.appBarLayout.setExpanded(a)` → `x.isExpanded = a`. */
    private fun fix(context: JavaContext, node: UCallExpression, receiver: UExpression): LintFix? {
        val args = node.valueArguments.map { it.sourcePsi?.text ?: return null }
        if (args.size !in 1..2) return null
        val toolbar = (receiver as? UQualifiedReferenceExpression)?.receiver?.sourcePsi?.text
        val prefix = toolbar?.let { "$it." }.orEmpty()
        val replacement = if (args.size == 1 && context.psiFile is KtFile) "${prefix}isExpanded = ${args[0]}"
            else "${prefix}setExpanded(${args.joinToString(", ")})"
        val whole = node.uastParent as? UQualifiedReferenceExpression ?: node
        return LintFix.create()
            .name("Call setExpanded on the ToolbarLayout")
            .replace()
            .range(context.getLocation(whole))
            .all()
            .with(replacement)
            .autoFix()
            .build()
    }
}
