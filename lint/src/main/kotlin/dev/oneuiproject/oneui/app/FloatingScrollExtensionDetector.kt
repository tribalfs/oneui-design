package dev.oneuiproject.oneui.app

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.*
import com.intellij.psi.PsiModifier
import org.jetbrains.uast.UClass
import org.jetbrains.uast.UElement

class FloatingScrollExtensionDetector : Detector(), SourceCodeScanner {

    companion object {
        const val APPCOMPAT_ACTIVITY = "androidx.appcompat.app.AppCompatActivity"
        const val FRAGMENT = "androidx.fragment.app.Fragment"

        const val ONEUI_ABS_FLOATING_SCROLL_ACTIVITY =
            "dev.oneuiproject.oneui.app.AbsFloatingScrollActivity"
        const val ONEUI_ABS_FLOATING_SCROLL_FRAGMENT =
            "dev.oneuiproject.oneui.app.AbsFloatingScrollFragment"

        val ISSUE_EXTEND_ABS_FLOATING_SCROLL_ACTIVITY: Issue = Issue.create(
            id = "ExtendAbsFloatingScrollActivity",
            briefDescription = "Extend AbsFloatingScrollActivity for One UI floating toolbar",
            explanation = """
        For a consistent One UI appearance with the floating toolbar and header, \
        activities should extend `dev.oneuiproject.oneui.app.AbsFloatingScrollActivity` \
        instead of directly extending `androidx.appcompat.app.AppCompatActivity`.
    """,
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.INFORMATIONAL,
            implementation = Implementation(
                FloatingScrollExtensionDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_EXTEND_ABS_FLOATING_SCROLL_FRAGMENT: Issue = Issue.create(
            id = "ExtendAbsFloatingScrollFragment",
            briefDescription = "Extend AbsFloatingScrollFragment for One UI floating toolbar",
            explanation = """
        For a consistent One UI appearance with the floating toolbar and header, \
        fragments should extend `dev.oneuiproject.oneui.app.AbsFloatingScrollFragment` \
        instead of directly extending `androidx.fragment.app.Fragment`.
    """,
            category = Category.CORRECTNESS,
            priority = 6,
            severity = Severity.INFORMATIONAL,
            implementation = Implementation(
                FloatingScrollExtensionDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }

    override fun getApplicableUastTypes(): List<Class<out UElement>>? {
        return listOf(UClass::class.java)
    }

    override fun createUastHandler(context: JavaContext): UElementHandler? {
        return object : UElementHandler() {
            override fun visitClass(node: UClass) {
                if (node.javaPsi?.hasModifierProperty(PsiModifier.ABSTRACT) == true ||
                    node.qualifiedName?.startsWith("dev.oneuiproject.oneui") == true
                ) {
                    return
                }

                val activitySuper = node.uastSuperTypes.find {
                    it.getQualifiedName() == APPCOMPAT_ACTIVITY
                }
                if (activitySuper != null) {
                    report(
                        context, node, activitySuper,
                        ISSUE_EXTEND_ABS_FLOATING_SCROLL_ACTIVITY,
                        ONEUI_ABS_FLOATING_SCROLL_ACTIVITY, APPCOMPAT_ACTIVITY
                    )
                }

                val fragmentSuper = node.uastSuperTypes.find {
                    it.getQualifiedName() == FRAGMENT
                }
                if (fragmentSuper != null) {
                    report(
                        context, node, fragmentSuper,
                        ISSUE_EXTEND_ABS_FLOATING_SCROLL_FRAGMENT,
                        ONEUI_ABS_FLOATING_SCROLL_FRAGMENT, FRAGMENT
                    )
                }
            }
        }
    }

    private fun report(
        context: JavaContext,
        node: UClass,
        superTypeReference: UElement,
        issue: Issue,
        replacement: String,
        original: String
    ) {
        val fix = LintFix.create()
            .name("Extend ${replacement.split(".").last()} instead")
            .replace()
            .range(context.getLocation(superTypeReference))
            .shortenNames()
            .reformat(true)
            .with(replacement.split(".").last())
            .imports(replacement)
            .build()

        context.report(
            issue,
            superTypeReference,
            context.getLocation(superTypeReference),
            "Consider extending `$replacement` instead of `$original` for One UI floating toolbar support.",
            fix
        )
    }
}
