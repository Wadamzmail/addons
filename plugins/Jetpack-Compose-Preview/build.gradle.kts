import com.android.build.api.variant.BuildConfigField
import java.util.zip.ZipFile
import javax.inject.Inject

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("dev.mutwakil.androidide.plugins.build")
}

pluginBuilder {
    pluginName = "jetpack-compose-preview"
}

// Equal to KotlinToolchain.KOTLIN_VERSION, the compiler the plugin downloads. A unit test checks it.
val kotlinVersion = "2.3.21"

android {
    namespace = "dev.mutwakil.androidide.composepreview"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.mutwakil.androidide.composepreview"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "3.1.1"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        viewBinding = true
        buildConfig = true
    }

    // Keep the bundled on-device Compose toolchain archive uncompressed inside the .aip.
    androidResources {
        noCompress += "zip"
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/INDEX.LIST",
                "META-INF/*.kotlin_module"
            )
        }
    }
}

// The on-device toolchain: the jars previews compile against and the dex they run with.
// Keep the versions equal to the ones AndroidIDE ships (its gradle/libs.versions.toml): the plugin
// loads classes parent-first, so previews run against AndroidIDE's own Compose. The compiler plugin
// must match the Kotlin compiler the plugin downloads.
val composeVersion = "1.11.2"
val material3Version = "1.4.0"
val activityVersion = "1.12.4"
val lifecycleVersion = "2.10.0"
val composeCompilerJars: Configuration by configurations.creating { isTransitive = false }
val composeAarsForPreview: Configuration by configurations.creating { isTransitive = false }

dependencies {
    composeCompilerJars("org.jetbrains.kotlin:kotlin-compose-compiler-plugin-embeddable:$kotlinVersion")

    // Name the -android artifacts: these configurations have no attributes, so a bare
    // multiplatform coordinate resolves to the desktop jar.
    composeAarsForPreview("androidx.compose.runtime:runtime-android:$composeVersion")
    composeAarsForPreview("androidx.compose.ui:ui-android:$composeVersion")
    composeAarsForPreview("androidx.compose.ui:ui-graphics-android:$composeVersion")
    composeAarsForPreview("androidx.compose.ui:ui-text-android:$composeVersion")
    composeAarsForPreview("androidx.compose.ui:ui-unit-android:$composeVersion")
    composeAarsForPreview("androidx.compose.ui:ui-geometry-android:$composeVersion")
    composeAarsForPreview("androidx.compose.ui:ui-tooling-preview-android:$composeVersion")
    composeAarsForPreview("androidx.compose.animation:animation-android:$composeVersion")
    composeAarsForPreview("androidx.compose.animation:animation-core-android:$composeVersion")
    composeAarsForPreview("androidx.compose.foundation:foundation-android:$composeVersion")
    composeAarsForPreview("androidx.compose.foundation:foundation-layout-android:$composeVersion")
    composeAarsForPreview("androidx.compose.material3:material3-android:$material3Version")
    composeAarsForPreview("androidx.activity:activity-compose:$activityVersion")
    composeAarsForPreview("androidx.activity:activity-ktx:$activityVersion")
    composeAarsForPreview("androidx.activity:activity:$activityVersion")
    composeAarsForPreview("androidx.lifecycle:lifecycle-common-jvm:$lifecycleVersion")
    composeAarsForPreview("androidx.lifecycle:lifecycle-runtime-android:$lifecycleVersion")
    composeAarsForPreview("androidx.lifecycle:lifecycle-viewmodel-android:$lifecycleVersion")
    composeAarsForPreview("androidx.lifecycle:lifecycle-viewmodel-savedstate-android:$lifecycleVersion")
    composeAarsForPreview("androidx.savedstate:savedstate-android:1.5.0")
    composeAarsForPreview("androidx.core:core:1.18.0")
    composeAarsForPreview("androidx.core:core-ktx:1.18.0")
    composeAarsForPreview("org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.11.0")
    composeAarsForPreview("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
}

val extractComposeClasses by tasks.registering {
    val artifacts: FileCollection = composeAarsForPreview
    val outputDir = layout.buildDirectory.dir("compose-jars")
    inputs.files(artifacts)
    outputs.dir(outputDir)

    doLast {
        val outDir = outputDir.get().asFile
        outDir.deleteRecursively()
        outDir.mkdirs()
        artifacts.files.forEach { file ->
            if (file.extension == "aar") {
                ZipFile(file).use { aar ->
                    val classes = aar.getEntry("classes.jar") ?: error("${file.name} has no classes.jar")
                    aar.getInputStream(classes).use { input ->
                        File(outDir, "${file.nameWithoutExtension}.jar").outputStream().use { input.copyTo(it) }
                    }
                }
            } else {
                file.copyTo(File(outDir, file.name), overwrite = true)
            }
        }
    }
}

abstract class CompileRuntimeDex : DefaultTask() {
    @get:Inject
    abstract val exec: ExecOperations

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val jarsDir: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val androidJar: ListProperty<RegularFile>

    @get:Internal
    abstract val sdkDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun compile() {
        val d8Jar = sdkDir.get().dir("build-tools").asFile.listFiles().orEmpty()
            .sortedByDescending { it.name }
            .map { File(it, "lib/d8.jar") }
            .firstOrNull { it.exists() }
            ?: throw GradleException("d8.jar not found. Install the Android SDK build-tools.")
        val jars = jarsDir.get().asFile.listFiles().orEmpty().filter { it.extension == "jar" }.sorted()
        val outDir = outputDir.get().asFile
        outDir.deleteRecursively()
        outDir.mkdirs()

        exec.javaexec {
            classpath(d8Jar)
            mainClass.set("com.android.tools.r8.D8")
            maxHeapSize = "1g"
            args("--release", "--min-api", "21")
            androidJar.get().forEach { args("--lib", it.asFile.absolutePath) }
            args("--output", outDir.absolutePath)
            args(jars.map { it.absolutePath })
        }
    }
}

val compileRuntimeDex by tasks.registering(CompileRuntimeDex::class) {
    jarsDir.fileProvider(extractComposeClasses.map { it.outputs.files.singleFile })
    androidJar.set(androidComponents.sdkComponents.bootClasspath)
    sdkDir.set(androidComponents.sdkComponents.sdkDirectory)
    outputDir.set(layout.buildDirectory.dir("compose-dex"))
}

// AGP finds the task that makes a generated asset through its @OutputDirectory. Zip's own
// destinationDirectory is not one: wiring that instead ships an .aip without the archive.
abstract class PackageComposeJars : Zip() {
    @get:OutputDirectory
    abstract val assetsDir: DirectoryProperty
}

// compose/compose-jars.zip, which ComposeClasspathManager unpacks on the device. Compose no longer
// fits in one dex file, so dex/ holds every classesN.dex D8 wrote.
val packageComposeJars by tasks.registering(PackageComposeJars::class) {
    archiveFileName.set("compose-jars.zip")
    destinationDirectory.set(assetsDir.dir("compose"))
    from(composeCompilerJars) { rename { "compose-compiler-plugin.jar" } }
    from(extractComposeClasses)
    from(compileRuntimeDex) { into("dex") }
}

// Changes with any library in the archive, so that the device unpacks the new one.
val toolchainId = provider {
    (composeCompilerJars.dependencies + composeAarsForPreview.dependencies)
        .map { "${it.group}:${it.name}:${it.version}" }
        .sorted()
        .joinToString(",")
}

androidComponents.onVariants { variant ->
    variant.buildConfigFields?.put("KOTLIN_VERSION", BuildConfigField("String", "\"$kotlinVersion\"", null))
    variant.buildConfigFields?.put("TOOLCHAIN_ID", toolchainId.map { BuildConfigField("String", "\"$it\"", null) })
    variant.sources.assets?.addGeneratedSourceDirectory(packageComposeJars, PackageComposeJars::assetsDir)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Host provides plugin-api implementations at runtime; the plugin links only against
    // the stable plugin-api contract — never host-internal modules.
    compileOnly(files("../../libs/plugin-api.jar"))

    // Bundled, at the versions AndroidIDE itself uses.
    val composeBom = platform("androidx.compose:compose-bom:2026.05.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.activity:activity-compose:$activityVersion")

    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:$lifecycleVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("org.slf4j:slf4j-nop:1.7.36")

    testImplementation("junit:junit:4.13.2")

    debugImplementation(composeBom)
    debugImplementation("androidx.compose.ui:ui-tooling")
}

apply(from = "../../signing/signing.gradle")
