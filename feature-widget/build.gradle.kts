plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.x500x.cursimple.feature.widget"
    compileSdk = 37

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(project(":core-kernel"))
    implementation(project(":core-plugin"))
    implementation(project(":core-data"))
    implementation(project(":core-reminder"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit4)
}
