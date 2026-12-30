package dev.oneuiproject.oneui.preference

import com.android.ide.common.rendering.api.ResourceNamespace
import com.android.resources.ResourceType
import com.android.tools.lint.detector.api.*
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiType
import com.intellij.psi.PsiVariable
import dev.oneuiproject.oneui.util.getClassTypeForClassName
import dev.oneuiproject.oneui.util.findResourceXmlFile
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.uast.*
import org.jetbrains.uast.visitor.AbstractUastVisitor
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class PreferenceKeyDetector : Detector(), SourceCodeScanner {

    private data class PreferenceXml(val types: Map<String, String>, val complete: Boolean)
    private val xmlCache = mutableMapOf<Pair<File, File>, PreferenceXml>()

    companion object {
        private const val FRAGMENT = "androidx.preference.PreferenceFragmentCompat"
        private const val UNSPECIFIED_PREFERENCE = "T"
        private const val MAX_KEY_ARG_RESOLUTION_DEPTH = 5

        private val PREFERENCE_TAG_TO_CLASS_MAP = mapOf(
            "CheckBoxPreference" to "androidx.preference.CheckBoxPreference",
            "ColorPickerPreference" to "dev.oneuiproject.oneui.preference.ColorPickerPreference",
            "DropDownPreference" to "androidx.preference.DropDownPreference",
            "EditTextPreference" to "androidx.preference.EditTextPreference",
            "HorizontalRadioPreference" to "dev.oneuiproject.oneui.preference.HorizontalRadioPreference",
            "InsetPreferenceCategory" to "dev.oneuiproject.oneui.preference.InsetPreferenceCategory",
            "LayoutPreference" to "dev.oneuiproject.oneui.preference.LayoutPreference",
            "ListPreference" to "androidx.preference.ListPreference",
            "MultiSelectListPreference" to "androidx.preference.MultiSelectListPreference",
            "Preference" to "androidx.preference.Preference",
            "PreferenceCategory" to "androidx.preference.PreferenceCategory",
            "PreferenceScreen" to "androidx.preference.PreferenceScreen",
            "SeekBarPreference" to "androidx.preference.SeekBarPreference",
            "SeslSwitchPreferenceScreen" to "androidx.preference.SeslSwitchPreferenceScreen",
            "SuggestionCardPreference" to "dev.oneuiproject.oneui.preference.SuggestionCardPreference",
            "SwitchBarPreference" to "dev.oneuiproject.oneui.preference.SwitchBarPreference",
            "SwitchPreference" to "androidx.preference.SwitchPreference", // Older one
            "SwitchPreferenceCompat" to "androidx.preference.SwitchPreferenceCompat",
            "SeekBarPreferencePro" to "dev.oneuiproject.oneui.preference.SeekBarPreferencePro",
            "TipsCardPreference" to "dev.oneuiproject.oneui.preference.TipsCardPreference",
            "UpdatableWidgetPreference" to "dev.oneuiproject.oneui.preference.UpdatableWidgetPreference",
        )

        val ISSUE_KEY_NOT_FOUND: Issue = Issue.create(
            id = "FindPreferenceKeyNotFound", // New ID
            briefDescription = "findPreference key does not exist in preference XML",
            explanation = """
            Ensures that every key passed to findPreference() exists in the associated preference XML file.
        """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                PreferenceKeyDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_TYPE_MISMATCH: Issue = Issue.create(
            id = "FindPreferenceTypeMismatch",
            briefDescription = "findPreference type does not match the type in preference XML",
            explanation = """
            Ensures that the type of Preference retrieved using findPreference() is compatible
            with the type defined for that key in the preference XML file.
            For example, if the XML defines a key as an <EditTextPreference>, the code
            should expect an EditTextPreference or a superclass like Preference.
        """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 7,
            severity = Severity.ERROR,
            implementation = Implementation(
                PreferenceKeyDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }

    override fun getApplicableMethodNames(): List<String> = listOf("findPreference")

    override fun visitMethodCall(context: JavaContext, node: UCallExpression, method: PsiMethod) {
        if (!context.evaluator.isMemberInSubClassOf(method, FRAGMENT, false)) return
        val containingClass = node.getContainingUClass() ?: return
        if (!context.evaluator.extendsClass(containingClass.javaPsi, FRAGMENT, false)) return
        // A lookup on another fragment cannot be checked against this fragment's XML.
        if (node.receiver != null && node.receiver !is UThisExpression && node.receiver !is USuperExpression) return
        val names = linkedSetOf<String>()
        var allResourcesResolved = true
        containingClass.accept(object : AbstractUastVisitor() {
            override fun visitClass(node: UClass): Boolean = node != containingClass
            override fun visitCallExpression(node: UCallExpression): Boolean {
                val call = node
                if (call.methodName in setOf("setPreferencesFromResource", "addPreferencesFromResource") &&
                    call.resolve()?.let { context.evaluator.isMemberInSubClassOf(it, FRAGMENT, false) } == true &&
                    (call.receiver == null || call.receiver is UThisExpression || call.receiver is USuperExpression)
                ) {
                    val resource = call.valueArguments.firstOrNull()?.let {
                        ResourceEvaluator.getResource(context.evaluator, unwrap(it))
                    }
                    if (resource?.type == ResourceType.XML) names += resource.name
                    else allResourcesResolved = false
                }
                return super.visitCallExpression(call)
            }
        })
        if (names.isEmpty()) return
        val files = names.map { context.findResourceXmlFile("xml", "$it.xml") }
        if (files.any { it == null }) allResourcesResolved = false
        val parsed = files.filterNotNull().map { file ->
            xmlCache.getOrPut(context.project.dir to file) { extractPreferences(context, file) }
        }
        if (parsed.any { !it.complete }) allResourcesResolved = false
        val keyArgExpression = node.valueArguments.firstOrNull() ?: return
        val preferenceKeyString = resolveKeyArgument(keyArgExpression) ?: return
        val expectedClasses = parsed.mapNotNull { it.types[preferenceKeyString] }.distinct()
        if (expectedClasses.isEmpty()) {
            if (allResourcesResolved) context.report(
                ISSUE_KEY_NOT_FOUND, node, context.getLocation(keyArgExpression),
                "Key \"$preferenceKeyString\" passed to findPreference does not exist in " +
                    files.filterNotNull().joinToString { it.name } + "."
            )
            return
        }
        // Different definitions across loaded resources do not identify one certain runtime type.
        val expectedPreferenceClass = expectedClasses.singleOrNull()?.takeIf { it.isNotEmpty() } ?: return
        val xmlTagName = expectedPreferenceClass.substringAfterLast('.')

        // --- Perform Type Check ---

        var actualPreferenceType: PsiType? = null
        val uastParent = node.uastParent

        // 1. Explicit type arguments to findPreference (e.g., findPreference<EditTextPreference>("..."))
        if (node.typeArguments.isNotEmpty()) {
            actualPreferenceType = node.typeArguments.firstOrNull() // typeArguments is List<PsiType>
        }

        // 2. Assignment to a typed variable OR part of a Kotlin 'as' cast assigned to a variable
        // Covers:
        //   val pref: EditTextPreference = findPreference("key")
        //   val pref = findPreference("key") as EditTextPreference
        //   val pref = (EditTextPreference) findPreference("key") // If Java cast results in UVariable
        if (actualPreferenceType == null && uastParent is UVariable) {
            actualPreferenceType = uastParent.type
        }

        // 3. Kotlin 'as' cast where findPreference is the direct operand
        // Covers: someFun(findPreference("key") as EditTextPreference)
        // Or if the UVariable case above didn't capture it (e.g. complex initializer)
        if (actualPreferenceType == null && uastParent is UBinaryExpressionWithType && uastParent.operand == node) {
            actualPreferenceType = uastParent.typeReference?.type
        }

        // 4. If part of a qualified expression (e.g. someObj.findPreference("key").someMethod() )
        //    or assigned after a chain: val pref: SomeType = someObj.findPreference("key")
        if (actualPreferenceType == null && uastParent is UQualifiedReferenceExpression && uastParent.selector == node) {
            var currentNestingLevel = 0 // To prevent overly deep searches
            var current: UElement? = uastParent.uastParent
            while (current != null && currentNestingLevel < 5) { // Limit search depth
                if (current is UVariable) { // val pref = someObj.findPreference("key")
                    actualPreferenceType = current.type
                    break
                }
                // (someObj.findPreference("key") as EditTextPreference).title = "..."
                if (current is UBinaryExpressionWithType && current.operand == uastParent) { // Kotlin 'as' on the chained expression
                    actualPreferenceType = current.typeReference?.type
                    break
                }
                current = current.uastParent
                currentNestingLevel++
            }
        }

        // 5. Fallback to the method's return type if still unknown.
        if (actualPreferenceType == null) {
            node.resolve().let { resolvedMethod ->
                if (resolvedMethod is PsiMethod) {
                    actualPreferenceType = resolvedMethod.returnType
                }
            }
        }

        if (actualPreferenceType != null) {
            val expectedPreferenceType = node.getClassTypeForClassName(expectedPreferenceClass) ?: return
            val actualTypeName = actualPreferenceType.canonicalText.substringBefore('<')

            if (actualTypeName != UNSPECIFIED_PREFERENCE && !actualPreferenceType.isAssignableFrom(expectedPreferenceType)) {
                context.report(
                    ISSUE_TYPE_MISMATCH,
                    node,
                    context.getLocation(node),
                    "Type mismatch for key \"$preferenceKeyString\". " +
                            "XML defines it as $xmlTagName (expecting compatible with $expectedPreferenceClass), " +
                            "but code uses an incompatible type ${actualTypeName}."
                )
            }
        }
    }


    /** Unknown keys or parse failures suppress missing-key errors rather than inventing certainty. */
    private fun extractPreferences(context: JavaContext, xmlFile: File): PreferenceXml {
        val types = mutableMapOf<String, String>()
        var complete = true
        try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
            val doc = factory.newDocumentBuilder().parse(xmlFile)
            val elements = doc.getElementsByTagName("*")
            for (i in 0 until elements.length) {
                val element = elements.item(i) as? Element ?: continue
                val rawKey = element.getAttributeNS("http://schemas.android.com/apk/res-auto", "key")
                    .ifEmpty { element.getAttributeNS("http://schemas.android.com/apk/res/android", "key") }
                if (rawKey.isEmpty()) continue
                val key = resolveXmlKey(context, rawKey)
                if (key == null) { complete = false; continue }
                val tag = element.tagName
                val type = if ('.' in tag) tag else PREFERENCE_TAG_TO_CLASS_MAP[tag]
                // Preserve key existence even when a short custom tag cannot be resolved.
                types[key] = type ?: ""
            }
        } catch (_: Exception) {
            complete = false
        }
        return PreferenceXml(types, complete)
    }

    @Suppress("DEPRECATION")
    private fun resolveXmlKey(context: JavaContext, value: String, depth: Int = 0): String? {
        if (!value.startsWith("@") && !value.startsWith("?")) return value
        if (depth >= MAX_KEY_ARG_RESOLUTION_DEPTH || !value.startsWith("@string/")) return null
        val resources = context.client.getResourceRepository(context.project, true, true)
        val values = resources.getResources(ResourceNamespace.RES_AUTO, ResourceType.STRING, value.removePrefix("@string/"))
            .mapNotNull { it.resourceValue?.value }.distinct()
        return values.singleOrNull()?.let { resolveXmlKey(context, it, depth + 1) }
    }

    private fun unwrap(expression: UExpression): UExpression =
        if (expression is UParenthesizedExpression) unwrap(expression.expression) else expression

    private fun resolveKeyArgument(expression: UExpression, depth: Int = 0): String? {
        if (depth >= MAX_KEY_ARG_RESOLUTION_DEPTH) return null
        val arg = unwrap(expression)
        arg.evaluateString()?.let { return it }
        if (arg is UQualifiedReferenceExpression &&
            (arg.selector as? USimpleNameReferenceExpression)?.identifier == "name"
        ) {
            val receiver = unwrap(arg.receiver)
            val resolved = (receiver as? UResolvable)?.resolve() ?: return null
            val initializer = (resolved.navigationElement as? KtProperty)?.initializer?.toUElementOfType<UExpression>()
                ?: (resolved as? PsiVariable)?.initializer?.toUElementOfType<UExpression>()
                ?: return null
            val unwrapped = unwrap(initializer)
            val call = (unwrapped as? UCallExpression)
                ?: ((unwrapped as? UQualifiedReferenceExpression)?.selector as? UCallExpression)
                ?: return null
            if (call.methodName?.endsWith("PreferencesKey") != true) return null
            return call.valueArguments.firstOrNull()?.let { resolveKeyArgument(it, depth + 1) }
        }
        return null
    }

}
