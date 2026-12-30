import java.util.Base64
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.huvana.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.huvana.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 12
        versionName = "0.9.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        // Keystore stabil yang di-commit di repo (signing/huvana-release.keystore).
        // WAJIB: semua build CI memakai kunci yang sama supaya APK baru bisa
        // menggantikan APK lama di perangkat (update di tempat). Tanpa ini,
        // setiap runner CI men-generate debug keystore acak dan Android menolak
        // pembaruan dengan error "bentrok dengan aplikasi yang sudah ada".
        create("huvana") {
            storeFile = rootProject.file("signing/huvana-release.keystore")
            storePassword = "huvana-release"
            keyAlias = "huvana"
            keyPassword = "huvana-release"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Signature konsisten antar rilis (lihat signingConfigs di atas).
            // Aplikasi ini di-side-load dari GitHub Releases, bukan Play Store.
            signingConfig = if (rootProject.file("signing/huvana-release.keystore").exists()) {
                signingConfigs.getByName("huvana")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}


// Ikon launcher & artwork disimpan sebagai base64 teks di icons-b64/ agar bisa
// dikelola sebagai teks; tugas ini men-decodenya ke res/ sebelum setiap build.
val decodeIconAssets by tasks.registering {
    val srcDir = layout.projectDirectory.dir("icons-b64")
    val resDir = layout.projectDirectory.dir("src/main/res")
    doLast {
        val src = srcDir.asFile
        if (!src.isDirectory) return@doLast
        src.listFiles()?.filter { it.extension == "b64" }?.forEach { f ->
            val name = f.name.removeSuffix(".b64")
            val resFolder = name.substringBefore("__")
            val fileName = name.substringAfter("__")
            val out = resDir.file("$resFolder/$fileName").asFile
            out.parentFile.mkdirs()
            out.writeBytes(Base64.getDecoder().decode(f.readText().trim()))
        }
    }
}
tasks.named("preBuild") { dependsOn(decodeIconAssets) }
