import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("dev.mutwakil.androidide.plugins.build")
}

pluginBuilder {
    pluginName = "build-animation"
}

android {
    namespace = "dev.mutwakil.androidide.buildanimation"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.mutwakil.androidide.buildanimation"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "3.0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt"
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // Provided by the IDE at runtime.
    compileOnly(files("../../libs/plugin-api.jar"))

    implementation("androidx.annotation:annotation:1.8.2")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.3.21")

    testImplementation("junit:junit:4.13.2")
}

// Disable AAR metadata checks that fail under the plugin-builder pipeline.
tasks.matching {
    it.name.contains("checkDebugAarMetadata") ||
    it.name.contains("checkReleaseAarMetadata")
}.configureEach {
    enabled = false
}

apply(from = "../../signing/signing.gradle")
