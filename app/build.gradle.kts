import com.android.build.gradle.tasks.PackageApplication
import com.android.zipflinger.BytesSource
import com.android.zipflinger.ZipArchive
import com.android.zipflinger.ZipSource
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.gradle.api.GradleException
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile
import java.util.Properties
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.Deflater
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localSigningProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) {
        file.inputStream().use(::load)
    }
}

val releaseSigningPropertyNames = listOf(
    "CLASS_VIEWER_KEYSTORE_FILE",
    "CLASS_VIEWER_KEYSTORE_PASSWORD",
    "CLASS_VIEWER_KEY_ALIAS",
    "CLASS_VIEWER_KEY_PASSWORD",
)

fun optionalSigningValue(name: String): String? {
    return providers.environmentVariable(name).orNull?.takeIf { it.isNotBlank() }
        ?: localSigningProperties.getProperty(name)?.takeIf { it.isNotBlank() }
}

val releaseSigningValues = releaseSigningPropertyNames.associateWith(::optionalSigningValue)
val missingReleaseSigningValues = releaseSigningPropertyNames.filter {
    releaseSigningValues[it].isNullOrBlank()
}
val hasCompleteReleaseSigning = missingReleaseSigningValues.isEmpty()

fun releaseSigningValue(name: String): String {
    return releaseSigningValues[name]
        ?: throw GradleException(
            "缺少 Release 签名配置 `$name`。请使用环境变量或根目录 keystore.properties 配置签名（见 README_dev.md）。",
        )
}

fun validateReleaseSigning() {
    if (missingReleaseSigningValues.isNotEmpty()) {
        throw GradleException(
            "Release 打包需要完整签名配置，当前缺少：${missingReleaseSigningValues.joinToString()}。请使用环境变量或根目录 keystore.properties 配置签名（见 README_dev.md）。",
        )
    }

    val keystoreFile = rootProject.file(releaseSigningValue("CLASS_VIEWER_KEYSTORE_FILE"))
    if (!keystoreFile.isFile) {
        throw GradleException("Release 签名文件不存在：${keystoreFile.absolutePath}。")
    }
}

fun isReleasePackagingTaskName(name: String): Boolean {
    return name == "assembleRelease" ||
        name == "bundleRelease" ||
        name == "packageRelease" ||
        name == "installRelease" ||
        name.startsWith("signRelease")
}

val appVersionCode = providers.gradleProperty("app.versionCode")
    .orNull
    ?.toIntOrNull()
    ?: throw GradleException("缺少或无效的 app.versionCode，请在根目录 gradle.properties 配置。")
val appVersionName = providers.gradleProperty("app.versionName")
    .orNull
    ?.takeIf { it.isNotBlank() }
    ?: throw GradleException("缺少或无效的 app.versionName，请在根目录 gradle.properties 配置。")
val appReleaseChannel = providers.gradleProperty("app.releaseChannel").orNull
    ?: if ('-' in appVersionName) "beta" else "stable"
require(appReleaseChannel in setOf("beta", "stable")) { "app.releaseChannel 必须是 beta 或 stable" }

android {
    namespace = "com.x500x.cursimple"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.x500x.cursimple"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "RELEASE_CHANNEL", "\"$appReleaseChannel\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Public OAuth Client ID; an empty value enables token login only.
        val githubClientId = providers.gradleProperty("github.oauthClientId")
            .orElse(providers.environmentVariable("CURSIMPLE_GITHUB_OAUTH_CLIENT_ID"))
            .getOrElse("")
        require(githubClientId.matches(Regex("[A-Za-z0-9_]*"))) { "无效的 GitHub OAuth Client ID" }
        buildConfigField("String", "GITHUB_OAUTH_CLIENT_ID", "\"$githubClientId\"")
        resourceConfigurations += setOf("zh", "zh-rTW", "en")
    }

    signingConfigs {
        if (hasCompleteReleaseSigning) {
            create("classViewer") {
                storeFile = rootProject.file(releaseSigningValue("CLASS_VIEWER_KEYSTORE_FILE"))
                storePassword = releaseSigningValue("CLASS_VIEWER_KEYSTORE_PASSWORD")
                keyAlias = releaseSigningValue("CLASS_VIEWER_KEY_ALIAS")
                keyPassword = releaseSigningValue("CLASS_VIEWER_KEY_PASSWORD")
                // All supported devices (API 24+) verify APK Signature Scheme v2.
                enableV1Signing = false
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".ci"
            versionNameSuffix = "-ci"
            isMinifyEnabled = false
            isShrinkResources = false
        }
        release {
            if (hasCompleteReleaseSigning) {
                signingConfig = signingConfigs.getByName("classViewer")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // These two small JNI libraries otherwise cost extra 16 KiB alignment padding per ABI.
        // Android extracts only the device ABI on install.
        jniLibs.useLegacyPackaging = true
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/*.version",
                "/org/apache/poi/sl/draw/geom/**",
                "/org/apache/poi/ss/formula/function/**",
                "/org/apache/poi/hdgf/**",
                "/org/apache/poi/hslf/data/**",
                "/font_metrics.properties",
            )
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
}

composeCompiler {
    includeSourceInformation = false
}

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    // JVM tooling resources. The Android runtime uses generated serializers and no kotlin-reflect.
    variant.packaging.resources.excludes.addAll(
        "/kotlin/*.kotlin_builtins", "/kotlin/**/*.kotlin_builtins", "/DebugProbesKt.bin", "/META-INF/native-image/**",
    )
}

// Preserve each distinct license verbatim and list every module sharing that exact text.
fun compactJavaResources(input: File, output: File) {
    val source = ZipSource(input.toPath())
    val licenses = sortedMapOf<String, MutableList<String>>()
    ZipFile(input).use { jar ->
        for (name in source.entries().keys.sorted()) {
            if (name.startsWith("META-INF/androidx/") && name.endsWith("/LICENSE.txt")) {
                val text = jar.getInputStream(jar.getEntry(name)).bufferedReader().use { it.readText() }
                licenses.getOrPut(text) { mutableListOf() }.add(name)
            } else source.select(name, name)
        }
    }
    Files.deleteIfExists(output.toPath())
    ZipArchive(output.toPath()).use { archive ->
        archive.add(source)
        for ((text, names) in licenses) {
            if (names.size == 1) {
                archive.add(BytesSource(text.toByteArray(), names.single(), Deflater.BEST_COMPRESSION))
            } else {
                val modules = names.joinToString("\n") { it.removePrefix("META-INF/").removeSuffix("/LICENSE.txt") }
                val path = names.first().removeSuffix("LICENSE.txt") + "SHARED-LICENSE.txt"
                archive.add(BytesSource("$modules\n\n$text".toByteArray(), path, Deflater.BEST_COMPRESSION))
            }
        }
    }
}

// Compress the unsigned inputs once, then let AGP package and sign each ABI normally.
val toolsVersion = android.buildToolsVersion
val sdkTools = androidComponents.sdkComponents.sdkDirectory.map { it.dir("build-tools/$toolsVersion") }
fun sdkTool(name: String) = sdkTools.map { it.file(if (File.separatorChar == '\\') "$name.exe" else name) }
val releaseDexZip = tasks.register<Zip>("archiveReleaseDex") {
    from(tasks.named("minifyReleaseWithR8"), tasks.named("l8DexDesugarLibRelease"))
    include("**/*.dex")
    includeEmptyDirs = false
    eachFile { path = name }
    duplicatesStrategy = DuplicatesStrategy.FAIL
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    destinationDirectory.set(layout.buildDirectory.dir("intermediates/releaseDex"))
    archiveFileName.set("original.zip")
}
val compressedDex = layout.buildDirectory.file("intermediates/releaseDex/compressed.zip")
val compressReleaseDex = tasks.register<Exec>("compressReleaseDex") {
    val original = releaseDexZip.flatMap { it.archiveFile }
    val zipalign = sdkTool("zipalign")
    inputs.files(original, zipalign)
    outputs.file(compressedDex)
    doFirst {
        commandLine(zipalign.get().asFile, "-f", "-z", "4", original.get().asFile, compressedDex.get().asFile)
    }
}

// AGP 8.13 copies deflated entries from its unsigned resource archives without recompressing them.
// A ZIP supplied as a dex folder would itself become classes.dex, so merge its entries here.
afterEvaluate {
    // Process R8's output, leaving the incremental Java resource merger's state intact.
    tasks.named("minifyReleaseWithR8") {
        doLast {
            val jar = outputs.files.files.single { it.name == "base.jar" }
            val compact = temporaryDir.resolve("compact.jar")
            compactJavaResources(jar, compact)
            Files.move(compact.toPath(), jar.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
    tasks.named("optimizeReleaseResources") {
        val aapt = sdkTool("aapt2")
        inputs.file(aapt)
        inputs.files(compressReleaseDex)
        doLast {
            val tool = aapt.get().asFile.absolutePath
            val rules = temporaryDir.resolve("keep-names.cfg")
            val compact = temporaryDir.resolve("compact.ap_")
            val entries = outputs.files.asFileTree.matching { include("**/*.ap_") }.files
            check(entries.isNotEmpty()) { "No optimized release resource tables found" }
            val dexPath = compressedDex.get().asFile.toPath()
            val dexFiles = ZipArchive.listEntries(dexPath).keys.sortedBy(::dexIndex)
            check(dexFiles.first() == "classes.dex") { "Missing main DEX" }
            val textTypes = setOf("string", "array", "plurals")
            val resource = Regex("""\s*resource 0x\w+ (\w+/\S+).*""")
            for (archive in entries) {
                // Preserve names used by launchers, widgets, notifications and platform lookups.
                val dump = ProcessBuilder(tool, "dump", "resources", "--no-values", archive.path)
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start()
                val names = dump.inputStream.bufferedReader().useLines { lines ->
                    lines.mapNotNull { resource.matchEntire(it)?.groupValues?.get(1) }.toList()
                }
                check(dump.waitFor() == 0 && "string/app_name" in names) { "Unexpected AAPT2 listing for $archive" }
                rules.printWriter().use { out ->
                    for (name in names) {
                        if (name.substringBefore('/') !in textTypes || name == "string/app_name" || name.startsWith("string/androidx_")) {
                            out.println("$name#no_collapse")
                        }
                    }
                }
                val optimize = ProcessBuilder(tool, "optimize", "--collapse-resource-names", "--deduplicate-entry-values",
                    "--resources-config-path", rules.path, "-o", compact.path, archive.path)
                check(optimize.inheritIO().start().waitFor() == 0) { "AAPT2 failed to optimize $archive" }
                // L8 reserves high numbers for desugared libraries. Android requires consecutive names.
                val source = ZipSource(dexPath)
                dexFiles.forEachIndexed { index, name -> source.select(name, dexEntryName(index)) }
                ZipArchive(compact.toPath()).use { it.add(source) }
                Files.move(compact.toPath(), archive.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
    tasks.named<PackageApplication>("packageRelease") {
        val originals = files(dexFolders.from.toList()).asFileTree.matching { include("**/*.dex") }
        inputs.files(originals)
        dexFolders.setFrom(emptyList<File>())
        doLast {
            val expected = originals.files.sortedBy { dexIndex(it.name) }.map { file ->
                CheckedInputStream(file.inputStream(), CRC32()).use {
                    it.transferTo(OutputStream.nullOutputStream())
                    it.checksum.value.toInt()
                }
            }
            val packages = outputDirectory.get().asFileTree.matching { include("**/*.apk") }.files
            check(packages.isNotEmpty() && expected.isNotEmpty())
            for (apk in packages) {
                val contents = ZipArchive.listEntries(apk.toPath()).filterKeys { it.endsWith(".dex") }
                check(contents.size == expected.size && expected.indices.all { i ->
                    contents[dexEntryName(i)]?.crc == expected[i]
                }) { "Packaged DEX files differ from the compiler outputs in $apk" }
            }
        }
    }
}

fun dexIndex(name: String) = name.removePrefix("classes").removeSuffix(".dex").ifEmpty { "1" }.toInt()
fun dexEntryName(index: Int) = if (index == 0) "classes.dex" else "classes${index + 1}.dex"

gradle.taskGraph.whenReady {
    val releasePackagingTasks = allTasks.filter {
        it.project == project && isReleasePackagingTaskName(it.name)
    }
    if (releasePackagingTasks.isNotEmpty()) {
        validateReleaseSigning()
    }
}

tasks.withType<KotlinJvmCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("vivo:intentionkit-donate-external:1.1.0.1")
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(project(":core-kernel"))
    implementation(project(":core-data"))
    implementation(project(":core-plugin"))
    implementation(project(":core-reminder"))
    implementation(project(":feature-schedule"))
    implementation(project(":feature-plugin"))
    implementation(project(":feature-widget"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation("org.commonmark:commonmark:0.24.0")
    implementation("org.commonmark:commonmark-ext-gfm-tables:0.24.0")
    implementation("org.commonmark:commonmark-ext-gfm-strikethrough:0.24.0")

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.glide.gif.decoder)

    testImplementation(libs.junit4)
    testImplementation(libs.zxing.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.webkit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
