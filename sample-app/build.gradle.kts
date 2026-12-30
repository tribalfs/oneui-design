import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.rikka.refine)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
    id ("kotlin-parcelize")
}

val githubAccessToken = runCatching {
    val props = Properties()
    val file = rootProject.file("github.properties")
    if (file.exists()) {
        file.inputStream().use { stream -> props.load(stream) }
    }
    props.getProperty("ghAccessToken")
        ?: project.findProperty("ghAccessToken")?.toString()
        ?: System.getenv("GH_ACCESS_TOKEN")
        ?: System.getenv("GITHUB_ACCESS_TOKEN")
        ?: ""
}.getOrDefault("")

android {
    namespace = "com.sec.sesl.tester"

    defaultConfig {
        applicationId = "com.tribalfs.oneuisample9"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        create("androiddebug") {
            val keystorePath = System.getProperty("user.home") + "/.android/debug.keystore"
            storeFile = file(keystorePath)
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }

    buildTypes {
        debug {
            buildConfigField("String", "GITHUB_ACCESS_TOKEN", "\"$githubAccessToken\"")
        }
        release {
            // Never embed the token in distributable builds.
            buildConfigField("String", "GITHUB_ACCESS_TOKEN", "\"\"")
            optimization { enable = true }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("androiddebug")
        }
    }

    lint { baseline = file("lint-baseline.xml") }
}

dependencies {
    implementation(project(":oneui-design"))
    //implementation(libs.oneuiDesign)
    implementation(libs.bundles.mlkitBarcodeScanning)
    implementation(libs.bundles.androidx.camera)

    // Since v0.7.6+oneui7, it's not anymore required to explicitly declare
    // sesl-androidx, sesl-material, or androidx navigation dependencies,
    // unless you need versions newer than those bundled with this design library.
    // However, GitHub authentication is still required to resolve the sesl* modules.
    implementation(libs.bundles.sesl.androidx) {
        isChanging = true
    }
    implementation(libs.sesl.material) {
        isChanging = true
    }
    implementation(libs.bundles.androidx.navigation)

    implementation(libs.oneuiIcons)

    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.activityKtx)

    implementation(libs.bundles.androidx.datastore)
    implementation(libs.bundles.hilt)
    implementation(libs.bundles.androidx.room) {
        exclude(group = "com.intellij", module = "annotations")
    }
    implementation(libs.bundles.retrofit2)
    implementation(libs.bundles.moshi)
    implementation(libs.glide)
    ksp(libs.androidx.room.compiler)
    ksp(libs.bundles.hilt.compilers)
    implementation(libs.lottie)
    testImplementation(kotlin("test"))
    androidTestImplementation(libs.androidx.runner)
}

tasks.register("generateReleaseApk", Copy::class.java) {
    dependsOn(tasks.assemble)
    from(layout.buildDirectory.dir("outputs/apk/release"))
    into("$rootDir/sample-app/release/")
}

tasks.matching { it.name == "assembleDebug" }.configureEach {
    dependsOn("lintDebug")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
