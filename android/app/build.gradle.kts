plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "it.corradoignoti.mypb"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "it.corradoignoti.mypb"
        minSdk = 26
        targetSdk = 37
        // versionName follows iOS; bump versionCode for every Play upload
        versionCode = 1
        versionName = "1.2"
    }

    // Upload key for Google Play (Play App Signing re-signs with the app key).
    // Kept outside the repo, in ~/.gradle/gradle.properties:
    //   mypbUploadStoreFile=/Users/<me>/keys/mypb-upload.jks
    //   mypbUploadStorePassword=…   mypbUploadKeyAlias=upload   mypbUploadKeyPassword=…
    // Without them release builds are unsigned (fine for CI and local checks).
    val uploadStore = providers.gradleProperty("mypbUploadStoreFile").orNull
    signingConfigs {
        if (uploadStore != null) {
            create("upload") {
                storeFile = file(uploadStore)
                storePassword = providers.gradleProperty("mypbUploadStorePassword").get()
                keyAlias = providers.gradleProperty("mypbUploadKeyAlias").get()
                keyPassword = providers.gradleProperty("mypbUploadKeyPassword").get()
            }
        }
    }

    buildTypes {
        release {
            if (uploadStore != null) signingConfig = signingConfigs.getByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.maplibre)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
