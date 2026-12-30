package dev.oneuiproject.oneui.ktx

import com.android.SdkConstants.ANDROID_URI
import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.*
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiClassType
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiField
import com.intellij.psi.PsiVariable
import dev.oneuiproject.oneui.util.findResourceXmlFile
import dev.oneuiproject.oneui.util.iSSubclassOf
import dev.oneuiproject.oneui.util.resolveLayoutNameIfBindingClass
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.uast.*
import java.io.File

/**
 * Verifies that `viewStub.asInflated<T>()` casts to a type compatible with the root view of
 * the layout referenced by the ViewStub's `android:layout` attribute. A mismatch throws a
 * ClassCastException at runtime, so it is reported as an error and fails the build.
 */
class ViewStubCastDetector : Detector(), SourceCodeScanner {

    companion object {
        private const val EXTENSION_OWNER = "dev.oneuiproject.oneui.ktx.ViewStubKt"
        private const val VIEW_STUB = "android.view.ViewStub"

        private val SIMPLE_TAG_TO_CLASS = mapOf(
            "View" to "android.view.View",
            "TextView" to "android.widget.TextView",
            "Button" to "android.widget.Button",
            "ImageButton" to "android.widget.ImageButton",
            "ImageView" to "android.widget.ImageView",
            "EditText" to "android.widget.EditText",
            "CheckBox" to "android.widget.CheckBox",
            "RadioButton" to "android.widget.RadioButton",
            "SeekBar" to "android.widget.SeekBar",
            "ProgressBar" to "android.widget.ProgressBar",
            "FrameLayout" to "android.widget.FrameLayout",
            "LinearLayout" to "android.widget.LinearLayout",
            "RelativeLayout" to "android.widget.RelativeLayout",
            "ScrollView" to "android.widget.ScrollView",
            "HorizontalScrollView" to "android.widget.HorizontalScrollView",
            "Space" to "android.widget.Space",
        )

        val ISSUE: Issue = Issue.create(
            id = "ViewStubCastTypeMismatch",
            briefDescription = "asInflated cast type does not match the ViewStub layout root view",
            explanation = """
                `ViewStub.asInflated<T>()` returns the root view of the layout set via
                `android:layout`, cast to `T`. If `T` is not a supertype of that root view,
                the cast throws a ClassCastException at runtime. Set `T` to the inflated
                layout's root view type (or a supertype such as `View`), or point
                `android:layout` at the correct layout.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                ViewStubCastDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )

        val ISSUE_USE_AS_INFLATED: Issue = Issue.create(
            id = "UseAsInflatedKtx",
            briefDescription = "Replace `ViewStub.inflate()` with the `asInflated` KTX",
            explanation = """
                `ViewStub.inflate()` returns an untyped `View`, forcing a manual cast or a
                follow-up `findViewById`. The OneUI Design KTX extension `asInflated<T>()`
                inflates and casts in one typed call, which this library's lint also verifies
                against the stub's `android:layout` root view.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 5,
            severity = Severity.WARNING,
            implementation = Implementation(
                ViewStubCastDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }

    override fun getApplicableUastTypes() = listOf(UCallExpression::class.java)

    override fun createUastHandler(context: JavaContext) = object : UElementHandler() {
        override fun visitCallExpression(node: UCallExpression) = check(context, node)
    }

    private fun check(context: JavaContext, node: UCallExpression) {
        if (node.methodName == "inflate") return checkInflate(context, node)
        if (!isAsInflatedExtension(context, node)) return

        // Kotlin leaves the call's own type as unsubstituted T; prefer explicit type arguments.
        val castClass = node.typeArguments.firstNotNullOfOrNull { context.evaluator.getTypeClass(it) }
            ?: (node.getExpressionType() as? PsiClassType)?.let { context.evaluator.getTypeClass(it) }
        val castName = castClass?.qualifiedName ?: return

        // For Java static interop (ViewStubKt.asInflated(stub)) the stub is the first value
        // argument; `receiver` holds the class qualifier. For Kotlin extension syntax it is empty.
        val stub = node.valueArguments.getOrNull(0) ?: node.receiver ?: return
        val rootClass = resolveInflatedRoot(stub, context) ?: return

        if (context.evaluator.extendsClass(rootClass, castName, false)) return

        val rootSource = rootClass.qualifiedName ?: return
        context.report(
            ISSUE,
            node,
            context.getLocation(node.methodIdentifier ?: node),
            "`asInflated<${castClass.name}>` will throw ClassCastException: the ViewStub " +
                    "inflates a `$rootSource`, which is not a subtype of `$castName`.",
            createFix(context, node, rootClass)
        )
    }

    private fun checkInflate(context: JavaContext, node: UCallExpression) {
        if (node.valueArgumentCount != 0) return
        // The KTX extension itself calls inflate().
        if (node.getContainingUMethod()?.name == "asInflated") return

        val isStub = node.receiver?.getExpressionType()?.let {
            context.evaluator.getTypeClass(it)?.iSSubclassOf(VIEW_STUB, context)
        } ?: node.getContainingUClass()?.iSSubclassOf(VIEW_STUB, context)
        if (isStub != true) return

        context.report(
            ISSUE_USE_AS_INFLATED,
            node,
            context.getLocation(node.methodIdentifier ?: node),
            "Replace `inflate()` with the type-safe `asInflated<T>()` KTX extension.",
            createUseAsInflatedFix(context, node)
        )
    }

    private fun createUseAsInflatedFix(context: JavaContext, node: UCallExpression): LintFix? {
        val callPsi = node.sourcePsi as? KtCallExpression ?: return null

        val rootSimple = node.receiver
            ?.let { resolveInflatedRoot(it, context)?.qualifiedName?.substringAfterLast('.') }
            ?: "View"

        val callFix = LintFix.create()
            .name("Use asInflated<$rootSimple>")
            .replace()
            .range(context.getLocation(callPsi))
            .with("asInflated<$rootSimple>()")
            .build()

        val contents = context.getContents()?.toString() ?: return callFix
        if (contents.contains("import dev.oneuiproject.oneui.ktx.asInflated")) {
            return callFix
        }
        val insertOffset = Regex("(?m)^package\\s+.*$").find(contents)?.range?.last?.plus(1) ?: 0
        val importFix = LintFix.create()
            .name("Add asInflated import")
            .replace()
            .range(Location.create(context.file, contents, insertOffset, insertOffset))
            .with("\nimport dev.oneuiproject.oneui.ktx.asInflated")
            .build()
        return LintFix.create().name("Use asInflated<$rootSimple>").composite(callFix, importFix)
    }

    private fun isAsInflatedExtension(context: JavaContext, node: UCallExpression): Boolean {
        if (node.methodName != "asInflated") return false
        val resolved = node.resolve() ?: return true
        if (resolved.containingClass?.qualifiedName == EXTENSION_OWNER) return true
        // Fallback for unresolvable library metadata: name match plus a ViewStub receiver.
        val receiverType = (node.receiver ?: node.valueArguments.getOrNull(0))?.getExpressionType()
            ?: return false
        return context.evaluator.getTypeClass(receiverType)?.iSSubclassOf(VIEW_STUB, context) == true
    }

    private fun resolveInflatedRoot(stub: UExpression, context: JavaContext): PsiClass? {
        val (idName, layoutName) = resolveStubSource(stub, context) ?: return null

        val stubLayoutRefs: List<LayoutRef> = if (layoutName != null) {
            listOfNotNull(findViewStubLayout(context, layoutName, idName))
        } else {
            // findViewById receiver: the declaring layout is unknown, scan all layouts.
            context.allLayoutFiles().mapNotNull { findViewStubLayoutInFile(it, idName) }.distinct()
        }

        val rootTags = stubLayoutRefs.mapNotNull { layoutRef ->
            val layoutFile = context.findResourceXmlFile("layout", "${layoutRef.layoutName}.xml")
                ?: return@mapNotNull null
            rootTagOf(layoutFile)
        }.distinct()

        // Ambiguous (same stub id in several layouts with different roots): stay quiet.
        if (rootTags.size != 1) return null
        val rootTag = rootTags.single()

        val rootFqcn = if ('.' in rootTag) {
            rootTag
        } else {
            SIMPLE_TAG_TO_CLASS[rootTag] ?: return null
        }
        return context.evaluator.findClass(rootFqcn)
    }

    /** Returns the stub's resource id name and, when known, the layout declaring it. */
    private fun resolveStubSource(stub: UExpression, context: JavaContext): Pair<String, String?>? {
        var expr = stub
        while (true) {
            expr = when (expr) {
                is UParenthesizedExpression -> expr.expression
                is UPostfixExpression if expr.operator.text == "!!" -> expr.operand
                // Qualified call (e.g. `someView.findViewById(...)`) wraps the call in a selector;
                // plain field access (e.g. `binding.stub`) must stay as-is for the binding branch.
                is UQualifiedReferenceExpression if expr.selector is UCallExpression -> expr.selector
                is USimpleNameReferenceExpression ->
                    (expr.resolve() as? PsiElement)?.toUElement()?.let { findInitializer(it) }
                        ?: (expr.resolve() as? PsiVariable)?.initializer?.toUElement() as? UExpression
                        ?: break
                else -> break
            }
        }

        if (expr is UQualifiedReferenceExpression) {
            val fieldName = expr.selector.sourcePsi?.text ?: return null
            val bindingClass = context.evaluator.getTypeClass(expr.receiver.getExpressionType())
                ?: return null
            val layoutName = bindingClass.resolveLayoutNameIfBindingClass(context) ?: return null
            return fieldName to layoutName
        }

        if (expr is UCallExpression && expr.methodName == "findViewById" && expr.valueArgumentCount == 1) {
            val idName = resolveIdResName(expr.valueArguments[0]) ?: return null
            return idName to null
        }
        return null
    }

    private fun findInitializer(resolvedElement: UElement): UExpression? =
        (resolvedElement as? UVariable)?.uastInitializer

    private fun resolveIdResName(arg: UExpression): String? {
        if (arg is USimpleNameReferenceExpression) {
            val field = arg.resolve() as? PsiField ?: return null
            if (field.containingClass?.name == "id") return field.name
        }
        if (arg is UQualifiedReferenceExpression) {
            val receiver = arg.receiver.sourcePsi?.text?.filterNot { it.isWhitespace() } ?: return null
            if (receiver.endsWith(".id")) {
                return arg.selector.sourcePsi?.text?.trim()
            }
        }
        return null
    }

    private fun findViewStubLayout(context: JavaContext, layoutName: String, idName: String): LayoutRef? {
        val file = context.findResourceXmlFile("layout", "$layoutName.xml") ?: return null
        return findViewStubLayoutInFile(file, idName)
    }

    private fun findViewStubLayoutInFile(file: File, idName: String): LayoutRef? {
        val document = try {
            parseXml(file)
        } catch (_: Exception) {
            return null
        } ?: return null
        val elements = document.getElementsByTagName("*")
        for (i in 0 until elements.length) {
            val element = elements.item(i) as? org.w3c.dom.Element ?: continue
            if (!isViewStubTag(element.tagName)) continue
            val id = element.getAttributeNS(ANDROID_URI, "id") ?: continue
            if (!id.startsWith("@")) continue
            val normalized = id.substringAfter('/').normalizeId()
            if (normalized != idName.normalizeId()) continue
            val layout = element.getAttributeNS(ANDROID_URI, "layout")
            if (!layout.startsWith("@layout/")) return null // setLayoutResource at runtime
            return LayoutRef(layout.removePrefix("@layout/"))
        }
        return null
    }

    private fun isViewStubTag(tag: String) = tag == "ViewStub" || tag.endsWith(".ViewStub")

    private fun rootTagOf(file: File): String? {
        val document = try {
            parseXml(file)
        } catch (_: Exception) {
            return null
        } ?: return null
        val elements = document.getElementsByTagName("*")
        if (elements.length == 0) return null
        val root = elements.item(0) as? org.w3c.dom.Element ?: return null
        val tag = root.tagName
        if (tag == "merge" || tag == "include") return null
        return tag
    }

    private fun parseXml(file: File): org.w3c.dom.Document? {
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        return file.inputStream().use { factory.newDocumentBuilder().parse(it) }
    }

    private fun JavaContext.allLayoutFiles(): List<File> = project.resourceFolders
        .flatMap { folder ->
            folder.listFiles()?.filter {
                it.isDirectory && (it.name == "layout" || it.name.startsWith("layout-"))
            }.orEmpty()
        }
        .flatMap { dir -> dir.listFiles()?.filter { it.isFile && it.extension == "xml" }.orEmpty() }

    private fun createFix(
        context: JavaContext,
        node: UCallExpression,
        rootClass: PsiClass
    ): LintFix? {
        val simpleName = rootClass.qualifiedName?.substringAfterLast('.') ?: return null
        val typeArg = (node.sourcePsi as? KtCallExpression)?.typeArguments?.firstOrNull()
            ?: return null
        return LintFix.create()
            .name("Change cast to <$simpleName>")
            .replace()
            .range(context.getLocation(typeArg))
            .with(simpleName)
            .build()
    }

    private fun String.normalizeId(): String = replace("_", "").lowercase()

    private data class LayoutRef(val layoutName: String)
}
