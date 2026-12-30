package dev.oneuiproject.oneui.preference

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.*
import com.intellij.psi.PsiMethod
import org.jetbrains.uast.*
import org.jetbrains.uast.visitor.AbstractUastVisitor

/** Checks setup that cannot safely run before the first DataStore snapshot arrives. */
class DataStorePreferenceMigrationDetector : Detector(), SourceCodeScanner {
    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(UClass::class.java)

    override fun createUastHandler(context: JavaContext): UElementHandler = object : UElementHandler() {
        override fun visitClass(node: UClass) {
            if (!context.evaluator.extendsClass(node.javaPsi, FRAGMENT, true)) return
            for (method in node.methods) {
                if (method.name == "onCreatePreferences" && method.uastBody != null) {
                    context.report(
                        ISSUE, method, context.getNameLocation(method),
                        "Move preference setup to onCreatePreferencesLoaded() and remove the " +
                            "super.onCreatePreferences() call; onCreatePreferences() is now final."
                    )
                }
                if (method.name in EARLY_CALLBACKS) {
                    checkSetup(context, node, method, mutableSetOf(), mutableSetOf())
                }
            }
        }
    }

    private fun checkSetup(
        context: JavaContext,
        owner: UClass,
        method: UMethod,
        visited: MutableSet<PsiMethod>,
        reported: MutableSet<UCallExpression>
    ) {
        if (!visited.add(method.javaPsi)) return
        method.uastBody?.accept(object : AbstractUastVisitor() {
            // Deferred callbacks are not executed as part of lifecycle setup.
            override fun visitLambdaExpression(node: ULambdaExpression): Boolean = true
            override fun visitClass(node: UClass): Boolean = true

            override fun visitCallExpression(node: UCallExpression): Boolean {
                val receiver = node.receiver
                if (receiver != null && receiver !is UThisExpression && receiver !is USuperExpression) {
                    return super.visitCallExpression(node)
                }
                val resolved = node.resolve() ?: return super.visitCallExpression(node)
                if (resolved.name in PREFERENCE_METHODS &&
                    context.evaluator.isMemberInSubClassOf(resolved, "androidx.preference.PreferenceFragmentCompat", false)
                ) {
                    if (reported.add(node)) {
                        context.report(
                            ISSUE, node, context.getLocation(node),
                            "Preferences may not be loaded during lifecycle setup. Move this " +
                                "initialization to onCreatePreferencesLoaded()."
                        )
                    }
                } else if (resolved.containingClass == owner.javaPsi &&
                    resolved.name != "onCreatePreferencesLoaded"
                ) {
                    resolved.toUElementOfType<UMethod>()?.let {
                        checkSetup(context, owner, it, visited, reported)
                    }
                }
                return super.visitCallExpression(node)
            }
        })
    }

    companion object {
        private const val FRAGMENT = "dev.oneuiproject.oneui.preference.app.DataStorePreferenceFragment"
        private val EARLY_CALLBACKS = setOf("onCreate", "onViewCreated")
        private val PREFERENCE_METHODS = setOf(
            "setPreferencesFromResource", "addPreferencesFromResource", "findPreference",
            "getPreferenceScreen", "setPreferenceScreen"
        )
        val ISSUE: Issue = Issue.create(
            id = "DataStorePreferenceMigration",
            briefDescription = "Create DataStore preferences after loading",
            explanation = """
                DataStorePreferenceFragment loads its initial snapshot asynchronously. Override
                onCreatePreferencesLoaded() to inflate preferences and configure their widgets.
                onCreatePreferences() is now final. Preference setup in onCreate(), onViewCreated(),
                or helpers called by those callbacks can run before the preference screen exists.
                Move that setup into onCreatePreferencesLoaded().
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(DataStorePreferenceMigrationDetector::class.java, Scope.JAVA_FILE_SCOPE)
        )
    }
}
