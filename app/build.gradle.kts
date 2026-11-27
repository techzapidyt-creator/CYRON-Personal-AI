import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
}

// Optional signing material supplied by CI (GitHub Actions) or a local
// keystore.properties file. When absent, release builds use the debug key so
// `assembleRelease` still produces an installable, signed APK.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun signingValue(key: String, env: String, gradleProperty: String): String? =
    keystoreProperties.getProperty(key)
        ?: System.getenv(env)
        ?: (project.findProperty(gradleProperty) as String?)

val cyronStoreFile = signingValue("storeFile", "CYRON_STORE_FILE", "cyron.storeFile")
val cyronStorePassword = signingValue("storePassword", "CYRON_STORE_PASSWORD", "cyron.storePassword")
val cyronKeyAlias = signingValue("keyAlias", "CYRON_KEY_ALIAS", "cyron.keyAlias")
val cyronKeyPassword = signingValue("keyPassword", "CYRON_KEY_PASSWORD", "cyron.keyPassword")

android {
    namespace = "com.cyron"
    compileSdk = 34
    ndkVersion = "26.1.10909125"

    defaultConfig {
        applicationId = "com.cyron"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "4.0.0-step4"
        vectorDrawables { useSupportLibrary = true }

        // Sherpa-ONNX ships prebuilt JNI libraries; the target device
        // (OPPO Reno 8 5G) is 64-bit only, so only bundle arm64-v8a.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        // Step 4: vendored llama.cpp compiled from source for arm64-v8a.
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        if (cyronStoreFile != null && cyronStorePassword != null && cyronKeyAlias != null) {
            create("cyronRelease") {
                storeFile = file(cyronStoreFile)
                storePassword = cyronStorePassword
                keyAlias = cyronKeyAlias
                keyPassword = cyronKeyPassword ?: cyronStorePassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("cyronRelease")
                ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.biometric:biometric:1.1.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Step 3 — encrypted local memory (Room over SQLCipher)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    implementation("androidx.sqlite:sqlite-ktx:2.4.0")
    implementation("net.zetetic:android-database-sqlcipher:4.5.4")
}

kapt {
    correctErrorTypes = true
}
