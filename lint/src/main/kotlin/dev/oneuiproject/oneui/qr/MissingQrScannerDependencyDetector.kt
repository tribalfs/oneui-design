package dev.oneuiproject.oneui.qr

import com.android.SdkConstants.ANDROID_URI
import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.*
import com.intellij.psi.PsiClass
import com.intellij.psi.PsiMethod
import org.jetbrains.uast.*
import org.w3c.dom.Element
import java.util.EnumSet

/** Validates optional scanner dependencies against the final app's packaged graph. */
class MissingQrScannerDependencyDetector : Detector(), SourceCodeScanner, XmlScanner {
    override fun getApplicableUastTypes() = listOf(
        UClass::class.java, UCallExpression::class.java,
        USimpleNameReferenceExpression::class.java, UTypeReferenceExpression::class.java
    )

    override fun createUastHandler(context: JavaContext) = object : UElementHandler() {
        private fun isScanner(type: PsiClass?): Boolean = type != null &&
            (type.qualifiedName in SCANNER_TYPES || SCANNER_TYPES.any {
                context.evaluator.extendsClass(type, it, false)
            })

        private fun report(node: UElement, type: PsiClass?) {
            if (!isScanner(type)) return
            if (node !is UCallExpression) {
                val callType = node.getParentOfType<UCallExpression>()?.classReference?.sourcePsi?.textRange
                val range = node.sourcePsi?.textRange
                if (range != null && callType?.contains(range) == true) return
            }
            // These references implement the optional feature, rather than opt an app into it.
            val owner = node.getContainingUClass()?.qualifiedName
            if (owner in SCANNER_TYPES || owner?.startsWith("dev.oneuiproject.oneui.qr.app.internal.") == true) return
            if (node.getParentOfType<UImportStatement>() != null) return
            reportUsage(context, node, context.getLocation(node))
        }

        override fun visitClass(node: UClass) {
            if (node.qualifiedName in SCANNER_TYPES) return
            node.uastSuperTypes.forEach { report(it, context.evaluator.getTypeClass(it.type)) }
        }

        override fun visitCallExpression(node: UCallExpression) {
            if (node.sourcePsi is org.jetbrains.kotlin.psi.KtSuperTypeCallEntry ||
                node.sourcePsi?.parent is org.jetbrains.kotlin.psi.KtSuperTypeCallEntry) return
            report(node, node.resolve()?.containingClass ?: node.classReference?.resolve() as? PsiClass)
        }

        override fun visitSimpleNameReferenceExpression(node: USimpleNameReferenceExpression) {
            val resolved = node.resolve()
            // Calls and type references are handled above.
            if (node.uastParent is UCallExpression || node.getParentOfType<UTypeReferenceExpression>() != null) return
            var parent = node.uastParent
            while (parent is UQualifiedReferenceExpression) {
                if (parent.selector is UCallExpression) return
                parent = parent.uastParent
            }
            report(node, when (resolved) {
                is PsiClass -> resolved
                is PsiMethod -> resolved.containingClass
                else -> null
            })
        }

        override fun visitTypeReferenceExpression(node: UTypeReferenceExpression) {
            // Super types are handled with the class so subclass use has one diagnostic.
            if (node.uastParent is UClass) return
            report(node, context.evaluator.getTypeClass(node.type))
        }
    }

    override fun getApplicableElements() = listOf("activity", "view") + SCANNER_TYPES

    override fun visitElement(context: XmlContext, element: Element) {
        val name = when (element.tagName) {
            "activity" -> element.getAttributeNS(ANDROID_URI, "name")
            "view" -> element.getAttribute("class")
            else -> element.tagName
        }
        val qualifiedName = if (name.startsWith(".")) context.project.`package` + name else name
        if (qualifiedName !in SCANNER_TYPES) return
        reportUsage(context, element, context.getLocation(element))
    }

    private fun reportUsage(context: Context, scope: Any, location: Location) {
        context.report(
            Incident(ISSUE, scope, location,
                "QR scanning requires ML Kit and CameraX runtime dependencies."),
            LintMap()
        )
    }

    override fun filterIncident(context: Context, incident: Incident, map: LintMap): Boolean {
        // Library modules may intentionally leave dependency selection to their consuming app.
        if (context.mainProject.isLibrary) return false
        val dependencies = context.mainProject.buildVariant?.artifact?.dependencies?.packageDependencies
            ?: return false // IDE/non-Gradle analysis has no reliable runtime dependency graph.
        val missing = CAMERA_DEPENDENCIES.filter { dependencies.findLibrary(it, direct = false) == null }
            .toMutableList()
        if (RUNTIME_IMPLEMENTATIONS.none { dependencies.findLibrary(it, direct = false) != null }) {
            missing.add(0, "com.google.mlkit:barcode-scanning")
        }
        if (missing.isEmpty()) return false
        incident.message = "QR scanning is missing runtime dependencies: ${missing.joinToString()}. " +
            "Declare them with implementation using compatible versions. compileOnly and " +
            "barcode-scanning-common do not supply the scanner runtime."
        return true
    }

    companion object {
        private val SCANNER_TYPES = listOf(
            "dev.oneuiproject.oneui.qr.app.QrScanActivity",
            "dev.oneuiproject.oneui.qr.app.QrScanContract",
            "dev.oneuiproject.oneui.qr.app.QrScanResultContract",
            "dev.oneuiproject.oneui.qr.widget.QrCodeScannerView"
        )
        private val RUNTIME_IMPLEMENTATIONS = listOf(
            "com.google.mlkit:barcode-scanning",
            "com.google.android.gms:play-services-mlkit-barcode-scanning"
        )
        private val CAMERA_DEPENDENCIES = listOf(
            "androidx.camera:camera-core",
            "androidx.camera:camera-camera2",
            "androidx.camera:camera-lifecycle",
            "androidx.camera:camera-view"
        )
        val ISSUE = Issue.create(
            id = "MissingQrScannerDependency",
            briefDescription = "QR scanner runtime dependency is missing",
            explanation = """
                OneUI Design compiles against ML Kit and CameraX but does not bundle their runtimes.
                Apps using QrScanActivity, QrScanContract, QrScanResultContract, or
                QrCodeScannerView must include
                com.google.mlkit:barcode-scanning at runtime, normally through implementation.
                They also need androidx.camera:camera-core, camera-camera2, camera-lifecycle,
                and camera-view at runtime. Transitive dependencies satisfy these requirements.
                Use compatible versions and keep CameraX modules on the same version.
                compileOnly dependencies and barcode-scanning-common do not provide the scanner.
                A runtime Play Services scanning implementation also satisfies this check, but
                requires Google Play Services and handling model availability. Use only one
                scanning implementation. Apps which only generate QR images need neither.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.FATAL,
            implementation = Implementation(
                MissingQrScannerDependencyDetector::class.java,
                EnumSet.of(Scope.JAVA_FILE, Scope.RESOURCE_FILE, Scope.MANIFEST),
                Scope.JAVA_FILE_SCOPE, Scope.RESOURCE_FILE_SCOPE, Scope.MANIFEST_SCOPE
            )
        )
    }
}
