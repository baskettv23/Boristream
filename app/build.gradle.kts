plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val numero = (System.getenv("VERSION_CODE") ?: "1").toInt()
val llave = System.getenv("KEYSTORE_FILE")

android {
    namespace = "com.boristream.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.boristream.app"
        minSdk = 24
        targetSdk = 34
        versionCode = numero
        versionName = "1.0.$numero"
        val emulador = project.hasProperty("emulador")
        buildConfigField("String", "REPO", if (emulador) "\"http://10.0.2.2:8099/repo/\"" else "\"https://raw.githubusercontent.com/baskettv23/Boristream/main/\"")
        buildConfigField("String", "TMDB", if (emulador) "\"http://10.0.2.2:8099/tmdb/\"" else "\"https://api.themoviedb.org/3/\"")
        buildConfigField("String", "YOUTUBE", if (emulador) "\"http://10.0.2.2:8099\"" else "\"https://www.youtube.com\"")
        // En el emulador un "minuto" del temporizador dura un segundo.
        buildConfigField("long", "MINUTO", if (emulador) "1000L" else "60000L")
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            // Solo para probar en el emulador de GitHub Actions.
            if (emulador) abiFilters += "x86_64"
        }
    }
    signingConfigs {
        if (llave != null) create("propia") {
            storeFile = file(llave)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "boristream"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("propia") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    // Comprime las librerías nativas (VLC pesa mucho) para que la descarga sea menor.
    packaging { jniLibs.useLegacyPackaging = true }
    lint { checkReleaseBuilds = false }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    implementation("androidx.room:room-paging:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.paging:paging-compose:3.3.5")

    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("org.videolan.android:libvlc-all:3.6.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("io.coil-kt:coil-compose:2.7.0")

    testImplementation("junit:junit:4.13.2")
}
