import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.x500x.cursimple.feature.plugin"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    testOptions {
        // Raise test APK targetSdk only to avoid compatibility dialogs covering Compose.
        targetSdk = 36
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

// Extract the official paths on the build JVM. Keep the extended library off both APK classpaths.
abstract class GenerateMaterialIcons : JavaExec() {
    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty
}

androidComponents.onVariants { variant ->
    val variantName = variant.name.replaceFirstChar { it.uppercaseChar() }
    val generate = tasks.register<GenerateMaterialIcons>("generate${variantName}MaterialIcons") {
        val generator = rootProject.file("scripts/GenerateMaterialIcons.java")
        val sources = listOf("app", "feature-plugin", "feature-schedule").map { rootProject.file("$it/src") }
        val groups = setOf("androidx.compose.material", "androidx.compose.ui", "androidx.compose.runtime",
            "androidx.collection", "org.jetbrains.kotlin")
        val libraries = configurations.getByName("${variant.name}UnitTestRuntimeClasspath").incoming.artifactView {
            attributes.attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar")
            componentFilter { it is ModuleComponentIdentifier && it.group in groups }
        }.files
        inputs.file(generator)
        inputs.files(sources.map { fileTree(it) { include("**/*.kt") } }).withPathSensitivity(PathSensitivity.RELATIVE)
        classpath(libraries)
        mainClass.set(generator.absolutePath)
        argumentProviders.add(CommandLineArgumentProvider { listOf(outputDirectory.get().asFile.path) + sources.map { it.path } })
    }
    variant.sources.java?.addGeneratedSourceDirectory(generate, GenerateMaterialIcons::outputDirectory)
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(project(":core-plugin"))
    implementation(project(":core-data"))
    implementation(project(":core-kernel"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.zxing.core)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    api(libs.androidx.compose.material.icons.core)
    testRuntimeOnly(libs.androidx.compose.material.icons.extended)

    testImplementation(libs.junit4)
    testImplementation("com.squareup.okhttp3:mockwebserver:${libs.versions.okhttp.get()}")
    testImplementation("com.squareup.okhttp3:okhttp-tls:${libs.versions.okhttp.get()}")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
