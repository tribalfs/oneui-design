package dev.oneuiproject.oneui.qr

import com.android.tools.lint.checks.infrastructure.LintDetectorTest
import com.android.tools.lint.checks.infrastructure.ProjectDescription

class MissingQrScannerDependencyDetectorTest : LintDetectorTest() {
    override fun getDetector() = MissingQrScannerDependencyDetector()
    override fun getIssues() = listOf(MissingQrScannerDependencyDetector.ISSUE)

    private val activity = java("""
        package dev.oneuiproject.oneui.qr.app;
        public class QrScanActivity {
            public static Object createIntent() { return null; }
        }
    """).indented()
    private val contract = java("""
        package dev.oneuiproject.oneui.qr.app;
        public class QrScanContract {}
    """).indented()
    private val scanner = java("""
        package dev.oneuiproject.oneui.qr.widget;
        public class QrCodeScannerView {}
    """).indented()
    private val source = kotlin("""
        package test
        import dev.oneuiproject.oneui.qr.app.QrScanContract
        fun launchScanner() = QrScanContract()
    """).indented()

    private val cameraDependencies = listOf("camera-core", "camera-camera2", "camera-lifecycle", "camera-view")
        .joinToString("\n") { "implementation 'androidx.camera:$it:1.6.2'" }

    private fun build(dependency: String = "", camera: String = cameraDependencies) = gradle("""
        apply plugin: 'com.android.application'
        android {
            compileSdkVersion 35
            defaultConfig { minSdkVersion 23 }
        }
        dependencies {
            $dependency
            $camera
        }
    """).indented()

    fun testContractWithoutRuntimeIsFatal() {
        assertEquals(com.android.tools.lint.detector.api.Severity.FATAL,
            MissingQrScannerDependencyDetector.ISSUE.defaultSeverity)
        lint().files(build(), contract, source).allowMissingSdk().run().expectErrorCount(1)
    }

    fun testResultContractWithoutRuntimeIsReported() {
        lint().files(build(), java("""
            package dev.oneuiproject.oneui.qr.app;
            public class QrScanResultContract {}
        """).indented(), kotlin("""
            package test
            import dev.oneuiproject.oneui.qr.app.QrScanResultContract
            fun launchScanner() = QrScanResultContract()
        """).indented()).allowMissingSdk().run().expectErrorCount(1)
    }

    fun testBundledRuntimeIsAccepted() {
        lint().files(build("implementation 'com.google.mlkit:barcode-scanning:17.3.0'"), contract, source)
            .allowMissingSdk().run().expectClean()
    }

    fun testMlKitWithoutCameraXIsRejected() {
        lint().files(build("implementation 'com.google.mlkit:barcode-scanning:17.3.0'", camera = ""), contract, source)
            .allowMissingSdk().run().expectErrorCount(1)
            .expectContains("androidx.camera:camera-camera2")
            .expectContains("androidx.camera:camera-lifecycle")
            .expectContains("androidx.camera:camera-view")
    }

    fun testCompileOnlyCameraXIsRejected() {
        val provided = cameraDependencies.replace("implementation", "provided")
        lint().files(build("implementation 'com.google.mlkit:barcode-scanning:17.3.0'", provided), contract, source)
            .allowMissingSdk().run().expectErrorCount(1)
            .expectContains("androidx.camera:camera-core")
    }

    fun testMissingCameraBackendIsRejected() {
        val withoutBackend = cameraDependencies.lineSequence().filterNot { "camera-camera2" in it }.joinToString("\n")
        lint().files(build("implementation 'com.google.mlkit:barcode-scanning:17.3.0'", withoutBackend), contract, source)
            .allowMissingSdk().run().expectErrorCount(1)
            .expectContains("missing runtime dependencies: androidx.camera:camera-camera2.")
    }

    fun testNoScannerNeedsNeitherMlKitNorCameraX() {
        lint().files(build(camera = ""), contract, kotlin("""
            package test
            fun ordinaryUi() = "No scanning"
        """).indented()).allowMissingSdk().run().expectClean()
    }

    fun testPlayServicesRuntimeIsAccepted() {
        lint().files(build("implementation 'com.google.android.gms:play-services-mlkit-barcode-scanning:18.3.1'"), contract, source)
            .allowMissingSdk().run().expectClean()
    }

    fun testCommonApiAloneIsInsufficient() {
        lint().files(build("implementation 'com.google.mlkit:barcode-scanning-common:17.0.0'"), contract, source)
            .allowMissingSdk().run().expectErrorCount(1)
    }

    fun testCompileOnlyRuntimeIsInsufficient() {
        // The lint test Gradle model uses the legacy 'provided' spelling for compileOnly.
        lint().files(build("provided 'com.google.mlkit:barcode-scanning:17.3.0'"), contract, source)
            .allowMissingSdk().run().expectErrorCount(1)
    }

    fun testActivityFactoryAndSubclass() {
        lint().files(build(), activity, kotlin("""
            package test
            import dev.oneuiproject.oneui.qr.app.QrScanActivity
            class CustomScanner : QrScanActivity()
            fun launch() = QrScanActivity.createIntent()
        """).indented()).allowMissingSdk().run().expectErrorCount(2)
    }

    fun testAliasedContractImport() {
        lint().files(build(), contract, kotlin("""
            package test
            import dev.oneuiproject.oneui.qr.app.QrScanContract as Scan
            fun launch() = Scan()
        """).indented()).allowMissingSdk().run().expectErrorCount(1)
    }

    fun testActivityClassLiteral() {
        lint().files(build(), activity, kotlin("""
            package test
            import dev.oneuiproject.oneui.qr.app.QrScanActivity
            val scannerClass = QrScanActivity::class.java
        """).indented()).allowMissingSdk().run().expectErrorCount(1)
    }

    fun testJavaQualifiedConstructorHasOneDiagnostic() {
        lint().files(build(), contract, java("""
            package test;
            public class Launch {
                public Object scanner() {
                    return new dev.oneuiproject.oneui.qr.app.QrScanContract();
                }
            }
        """).indented()).allowMissingSdk().run().expectErrorCount(1)
    }

    fun testViewTagWithClassAttribute() {
        lint().files(build(), scanner, xml("src/main/res/layout/scanner.xml", """
            <view xmlns:android="http://schemas.android.com/apk/res/android"
                class="dev.oneuiproject.oneui.qr.widget.QrCodeScannerView"
                android:layout_width="match_parent" android:layout_height="match_parent" />
        """).indented()).allowMissingSdk().run().expectErrorCount(1)
    }

    fun testQrImageGenerationDoesNotRequireScannerRuntime() {
        lint().files(build(), java("""
            package dev.oneuiproject.oneui.qr.widget;
            public class QrImageView {}
        """).indented(), kotlin("""
            package test
            import dev.oneuiproject.oneui.qr.widget.QrImageView
            fun generate() = QrImageView()
        """).indented()).allowMissingSdk().run().expectClean()
    }

    fun testXmlScannerAndManifestActivity() {
        lint().files(build(), scanner, activity,
            xml("src/main/res/layout/scanner.xml", """
                <dev.oneuiproject.oneui.qr.widget.QrCodeScannerView
                    xmlns:android="http://schemas.android.com/apk/res/android"
                    android:layout_width="match_parent" android:layout_height="match_parent" />
            """).indented(), manifest("""
                <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="test">
                    <application>
                        <activity android:name="dev.oneuiproject.oneui.qr.app.QrScanActivity" />
                    </application>
                </manifest>
            """).indented()).allowMissingSdk().run().expectErrorCount(2)
    }

    fun testUnusedScannerAndImportsDoNotRequireRuntime() {
        lint().files(build(), activity, contract, scanner, kotlin("""
            package test
            import dev.oneuiproject.oneui.qr.app.QrScanActivity
            fun ordinaryUi() = "No scanning"
        """).indented()).allowMissingSdk().run().expectClean()
    }

    fun testSuppressionIsRespected() {
        lint().files(build(), contract, kotlin("""
            package test
            import dev.oneuiproject.oneui.qr.app.QrScanContract
            @Suppress("MissingQrScannerDependency")
            fun launch() = QrScanContract()
        """).indented()).allowMissingSdk().run().expectClean()
    }

    fun testLibraryMayDeferRuntimeToConsumingApp() {
        val library = ProjectDescription().type(ProjectDescription.Type.LIBRARY)
            .files(contract, source, gradle("apply plugin: 'com.android.library'"))
        lint().projects(library).allowMissingSdk().run().expectClean()
    }

    fun testAppMustSupplyRuntimeForScannerUseInLibrary() {
        val library = ProjectDescription().name("feature").type(ProjectDescription.Type.LIBRARY)
            .files(contract, source, gradle("apply plugin: 'com.android.library'"))
        val app = ProjectDescription().name("app").files(build()).dependsOn(library)
        lint().projects(app, library).allowMissingSdk().run().expectErrorCount(1)
    }

    fun testAppRuntimeSatisfiesScannerUseInLibrary() {
        val library = ProjectDescription().name("feature").type(ProjectDescription.Type.LIBRARY)
            .files(contract, source, gradle("apply plugin: 'com.android.library'"))
        val app = ProjectDescription().name("app")
            .files(build("implementation 'com.google.mlkit:barcode-scanning:17.3.0'"))
            .dependsOn(library)
        lint().projects(app, library).allowMissingSdk().run().expectClean()
    }
}
