import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.x500x.cursimple.feature.schedule"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

}

tasks.withType<KotlinJvmCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// WordExtractor reads an InputStream. POI's desktop memory-map cleaner uses invokeExact,
// which D8 cannot package for Android 24–25. Keep the read-only Word reader and its runtime.
val desktopPoi = configurations.dependencyScope("desktopPoi")
val desktopPoiJar = configurations.resolvable("desktopPoiJar") {
    extendsFrom(desktopPoi.get())
    isTransitive = false
}
val desktopOnlyPoiClasses = listOf(
    "module-info.class",
    "org/apache/poi/poifs/nio/CleanerUtil*.class",
    "org/apache/poi/util/GenericRecordJsonWriter*.class",
)
val poiNoticePath = "META-INF/cursimple-poi"
val androidPoiJar = tasks.register<Jar>("androidPoiJar") {
    archiveFileName.set("poi-android-core.jar")
    inputs.property("desktopOnlyPoiClasses", desktopOnlyPoiClasses)
    inputs.property("poiNoticePath", poiNoticePath)
    from({ desktopPoiJar.get().map { zipTree(it) } })
    exclude(desktopOnlyPoiClasses)
    eachFile {
        if (path == "META-INF/LICENSE" || path == "META-INF/NOTICE") {
            path = "$poiNoticePath/$name"
        }
    }
}

configurations.configureEach {
    if (name != desktopPoi.name && name != desktopPoiJar.name) {
        exclude(group = "org.apache.poi", module = "poi")
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(project(":core-kernel"))
    implementation(project(":core-data"))
    implementation(project(":core-plugin"))
    implementation(project(":core-reminder"))
    implementation(project(":feature-plugin"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.zxing.core)
    implementation(libs.apache.poi.scratchpad) {
        exclude(group = "org.apache.commons", module = "commons-math3")
        exclude(group = "commons-codec", module = "commons-codec")
    }
    add(desktopPoi.name, libs.apache.poi.core)
    implementation(files(androidPoiJar))
    implementation(libs.apache.commons.collections)
    implementation(libs.sparse.bitset)

    testImplementation(libs.junit4)
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
