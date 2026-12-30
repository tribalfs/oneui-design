import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("kotlin")
}

// Lint checks are published with the library and run inside the consumer's
// Gradle JVM, so target the minimum JDK supported by AGP instead of the
// project-wide JVM target.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.androidLintApi)
    testImplementation("com.android.tools.lint:lint-tests:" + libs.versions.androidLint.get())
    testImplementation(libs.junit)
    compileOnly(libs.androidLintApi)
    compileOnly(libs.kotlinStdlib)
}

