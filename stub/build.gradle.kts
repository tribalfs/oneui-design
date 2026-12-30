plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.rikka.refine)
}

android {
    namespace = "io.github.tribalfs.stub"
}

dependencies {
    annotationProcessor(libs.rikka.refineAnnotationProcessor)
    compileOnly(libs.rikka.refineAnnotation)
}
