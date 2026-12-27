import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("dev.mutwakil.androidide.plugins.build")
}

pluginBuilder {
    pluginName = "favorite-snippets"
}

android {
    namespace = "dev.mutwakil.androidide.favoritesnippets"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.mutwakil.androidide.favoritesnippets"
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
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    compileOnly(files("../../libs/plugin-api.jar"))

    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.10.0")
    implementation("androidx.fragment:fragment-ktx:1.8.8")
    implementation("androidx.fragment:fragment:1.8.8")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.3.21")
    implementation("com.google.code.gson:gson:2.10.1")
}

apply(from = "../../signing/signing.gradle")
