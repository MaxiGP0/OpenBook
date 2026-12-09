import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.isFile) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val hasReleaseKeystore = keystorePropertiesFile.isFile

android {
    namespace = "io.github.maxigp0.openbook"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.maxigp0.openbook"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("boolean", "FEATURE_LASSO_ROTATION", "true")
        buildConfigField("boolean", "FEATURE_TEXT_ROTATION", "true")
        buildConfigField("boolean", "FEATURE_EXTRA_LAYERS", "true")
        buildConfigField("float", "FEATURE_MAX_ZOOM", "2.0f")
        buildConfigField("float", "FEATURE_RENDER_SCALE", "0.75f")
        buildConfigField("int", "FEATURE_PAGE_CAP", "0")
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(
                    keystoreProperties.getProperty("storeFile")
                        ?: error("keystore.properties: storeFile missing")
                )
                storePassword = keystoreProperties.getProperty("storePassword")
                    ?: error("keystore.properties: storePassword missing")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                    ?: error("keystore.properties: keyAlias missing")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                    ?: error("keystore.properties: keyPassword missing")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("cutRelease") {
            initWith(getByName("release"))
            isDebuggable = false
            versionNameSuffix = "-cut"
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            buildConfigField("boolean", "FEATURE_LASSO_ROTATION", "false")
            buildConfigField("boolean", "FEATURE_TEXT_ROTATION", "false")
            buildConfigField("boolean", "FEATURE_EXTRA_LAYERS", "false")
            buildConfigField("float", "FEATURE_MAX_ZOOM", "1.5f")
            buildConfigField("float", "FEATURE_RENDER_SCALE", "0.75f")
            buildConfigField("int", "FEATURE_PAGE_CAP", "0")
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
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

    lint {
        abortOnError = true
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.mupdf.fitz)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
