plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.richomeless.lull"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.richomeless.lull"
        minSdk = 31
        targetSdk = 35
        versionCode = 3
        versionName = "0.1.2"
    }

    signingConfigs {
        // Stable release signing: same key for every release so updates
        // install over the previous version. The keystore itself is never
        // committed; CI/local builds point at it via environment variables.
        create("release") {
            val keystorePath = System.getenv("LULL_KEYSTORE")
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("LULL_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LULL_KEY_ALIAS") ?: "lull"
                keyPassword = System.getenv("LULL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Optimized build: a debuggable, unminified APK scrolls badly
            // in Compose; R8 + resource shrinking is the real fix.
            isMinifyEnabled = true
            isShrinkResources = true
            // Only sign in-build when a keystore is configured; otherwise
            // produce an unsigned APK that gets signed with the stable
            // release key afterwards.
            if (System.getenv("LULL_KEYSTORE") != null) {
                signingConfig = signingConfigs.getByName("release")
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
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
