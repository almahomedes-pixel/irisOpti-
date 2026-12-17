import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    // Namespace igual al del APK original (io.irioptic.app). El código vive en io.sphynix.client
    // porque libSphynix.so enlaza sus métodos JNI por ese nombre de paquete: NO lo renombres.
    namespace = "io.irioptic.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.irioptic.app"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    buildTypes {
        debug { isMinifyEnabled = false }
        release {
            isMinifyEnabled = false   // R8 rompería los nombres JNI y las clases del juego
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = false
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        jniLibs { useLegacyPackaging = true }   // equivale a extractNativeLibs=true
        resources {
            excludes += setOf("META-INF/LICENSE*", "META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/DEPENDENCIES", "META-INF/INDEX.LIST")
        }
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}


// Optional Rust build. Requires Rust Android target + cargo-ndk installed locally.
// If cargo-ndk is not installed, build the .so manually and place it in jniLibs/arm64-v8a.
tasks.register<Exec>("buildRustArm64") {
    workingDir(rootProject.file("rust/iri_core"))
    commandLine("cargo", "ndk", "-t", "arm64-v8a", "-o", "${projectDir}/src/main/jniLibs", "build", "--release")
}
tasks.named("preBuild") { dependsOn("buildRustArm64") }

dependencies {
    // Clases Java del juego (com.mojang, com.microsoft.xal, com.xbox, GameActivity, FMOD...).
    // Se generan con tools/extract-game-classes.sh a partir de TU APK (ver README).
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))

    // Versiones EXACTAS que usaba el APK original (leídas de su META-INF), para que todas existan en Maven.
    implementation("androidx.compose.ui:ui:1.10.4")
    implementation("androidx.compose.ui:ui-graphics:1.10.4")
    implementation("androidx.compose.foundation:foundation:1.10.4")
    implementation("androidx.compose.animation:animation:1.10.4")
    implementation("androidx.compose.runtime:runtime:1.10.4")
    implementation("androidx.compose.material3:material3:1.3.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("androidx.documentfile:documentfile:1.0.0")
    implementation("com.google.android.material:material:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Dependencias que usan en ejecución las clases del juego
    implementation("org.conscrypt:conscrypt-android:2.5.3")
    implementation("com.squareup.okhttp3:okhttp:5.1.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("com.android.billingclient:billing:8.0.0")
    implementation("com.google.android.gms:play-services-base:18.5.0")
    implementation("com.google.android.gms:play-services-games-v2:22.0.0")
    implementation("com.google.android.gms:play-services-location:19.0.0")
    implementation("com.google.firebase:firebase-messaging:24.1.0")
}
