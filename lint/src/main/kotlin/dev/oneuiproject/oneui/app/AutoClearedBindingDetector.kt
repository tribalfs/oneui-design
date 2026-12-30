package dev.oneuiproject.oneui.app

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.*
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.uast.*

class AutoClearedBindingDetector : Detector(), SourceCodeScanner {
    override fun getApplicableUastTypes() = listOf(USimpleNameReferenceExpression::class.java)

    override fun createUastHandler(context: JavaContext) = object : UElementHandler() {
        override fun visitSimpleNameReferenceExpression(node: USimpleNameReferenceExpression) {
            val method = node.getParentOfType<UMethod>() ?: return
            if (method.name != "onDestroyView" || method.uastParameters.isNotEmpty()) return
            val owner = method.getContainingUClass() ?: return
            if (!context.evaluator.extendsClass(owner.javaPsi, "androidx.fragment.app.Fragment", false)) return

            val property = node.resolve()?.navigationElement as? KtProperty ?: return
            val expression = property.delegateExpression?.toUElementOfType<UExpression>() ?: return
            val delegate = expression.skipParenthesizedExprDown().let {
                if (it is UQualifiedReferenceExpression) it.selector else it
            } as? UCallExpression ?: return
            val factory = delegate.resolve() ?: return
            if (factory.name != "autoCleared" ||
                context.evaluator.getPackage(factory)?.qualifiedName != "dev.oneuiproject.oneui.ktx") return

            context.report(
                ISSUE, node, context.getLocation(node),
                "Do not access autoCleared property `${property.name}` in onDestroyView; " +
                    "the view lifecycle has already been destroyed. Move cleanup to a view lifecycle observer."
            )
        }
    }

    companion object {
        val ISSUE = Issue.create(
            id = "AutoClearedBindingOnDestroyView",
            briefDescription = "Accessing an autoCleared binding in onDestroyView",
            explanation = """
                The Fragment view lifecycle is destroyed before onDestroyView is called, so
                autoCleared has already cleared its value. Accessing the property at this point
                can reinitialize the binding after its cleanup. Perform binding cleanup in a
                viewLifecycleOwner lifecycle observer instead, while the binding is available.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.ERROR,
            implementation = Implementation(AutoClearedBindingDetector::class.java, Scope.JAVA_FILE_SCOPE)
        )
    }
}
