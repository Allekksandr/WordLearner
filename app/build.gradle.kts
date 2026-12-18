plugins {
    alias(libs.plugins.android.application)
    id("com.google.devtools.ksp") version "2.3.4"
}

android {
    namespace = "com.example.wordlearner"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.wordlearner"
        minSdk = 24
        targetSdk = 37
        versionCode = providers.gradleProperty("wlVersionCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("wlVersionName").orNull ?: "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        val keyPath = System.getenv("WL_KEYSTORE")
        if (!keyPath.isNullOrBlank()) {
            getByName("debug") {
                storeFile = file(keyPath)
                storePassword = System.getenv("WL_STORE_PASSWORD")
                keyAlias = System.getenv("WL_KEY_ALIAS")
                keyPassword = System.getenv("WL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation("androidx.room:room-runtime:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}