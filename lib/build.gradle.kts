import org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.rikka.refine)
    alias(libs.plugins.maven.publish)
    alias(libs.plugins.dokka)
    alias(libs.plugins.dokka.javadoc)
}

android {
    namespace = "dev.oneuiproject.oneui.design"

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }
    buildTypes.all { consumerProguardFiles("consumer-rules.pro") }
    lint { baseline = file("lint-baseline.xml") }
    // Clear soft references on every collection so GC-dependent tests are deterministic.
    testOptions.unitTests.all { it.jvmArgs("-XX:SoftRefLRUPolicyMSPerMB=0") }
}

dependencies {
    api(libs.bundles.sesl.androidx) {
        isChanging = true
    }
    api(libs.sesl.material){
        isChanging = true
    }

    implementation(libs.androidx.annotation)

    implementation(libs.zxing.core)
    implementation(libs.lottie)
    implementation(libs.rikka.refineRuntime)
    implementation(libs.androidx.datastore.preferences.core)
    implementation(libs.androidx.preference.ktx)
    implementation(libs.androidx.activityKtx)
    implementation(libs.androidx.transition)

    compileOnly(project(":stub"))

    api(libs.bundles.androidx.navigation)
    lintChecks(project(":lint"))
    lintPublish(project(":lint"))

    // Scanner consumers provide ML Kit and CameraX explicitly.
    compileOnly(libs.bundles.mlkitBarcodeScanning)
    androidTestImplementation(libs.bundles.mlkitBarcodeScanning)
    compileOnly(libs.bundles.androidx.camera)
    androidTestImplementation(libs.bundles.androidx.camera)

    androidTestImplementation(libs.androidx.runner)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}


tasks.register("releaseJavadocJar", Jar::class.java) {
    dependsOn(tasks.dokkaGeneratePublicationJavadoc)
    archiveClassifier.set("javadoc")
    from(layout.buildDirectory.dir("dokka/javadoc"))
}

val dokkaHtmlJar by tasks.registering(Jar::class) {
    dependsOn(tasks.dokkaGeneratePublicationHtml)
    archiveClassifier.set("html-docs")
    from(layout.buildDirectory.dir("dokka/html"))
}

dokka {
    moduleName.set(rootProject.name)
    dokkaPublications.html {
        suppressObviousFunctions.set(true)
        failOnWarning.set(false)
        suppressInheritedMembers.set(true)
    }

    dokkaSourceSets {
        // Dokka registers the Android variant source set (src/main/java) itself;
        // registering another set with the same root fails its validity check.
        configureEach {
            skipDeprecated.set(true)
            displayName.set("main")
            reportUndocumented.set(true)
            documentedVisibilities.set(setOf(VisibilityModifier.Public))

            sourceLink {
                localDirectory.set(projectDir.resolve("src"))
                remoteUrl("https://github.com/tribalfs/oneui-design/blob/main/lib/src")
                remoteLineSuffix.set("#L")
            }

            externalDocumentationLinks {
                register("sesl.androidx") {
                    url("https://tribalfs.github.io/sesl-androidx/")
                    packageListUrl("https://tribalfs.github.io/sesl-androidx/package-list")
                }
                register("sesl.material") {
                    url("https://tribalfs.github.io/sesl-material-components-android/")
                    packageListUrl("https://tribalfs.github.io/sesl-material-components-android/-s-e-s-l%20-material/package-list")
                }
            }
        }
    }
}
