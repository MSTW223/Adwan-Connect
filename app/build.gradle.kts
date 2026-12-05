import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.adwan.connect"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.adwan.connect"
        minSdk = 26
        targetSdk = 35
        versionCode = 101
        versionName = "1.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        buildConfigField(
            "String",
            "UPDATE_MANIFEST_URL",
            "\"${System.getenv("ADWAN_UPDATE_MANIFEST_URL") ?: "https://github.com/MSTW223/Adwan-Connect/releases/latest/download/update.json"}\""
        )
        buildConfigField(
            "String",
            "UPDATE_FALLBACK_URL",
            "\"https://raw.githubusercontent.com/MSTW223/Adwan-Connect/main/update.json\""
        )
        buildConfigField(
            "String",
            "REMOTE_SIGNALING_URL",
            "\"wss://signal.adwanconnect.example/ws\""
        )
        buildConfigField(
            "String",
            "FIREBASE_RTDB_URL",
            "\"${System.getenv("ADWAN_FIREBASE_RTDB_URL") ?: "https://adwan-connect-default-rtdb.firebaseio.com"}\""
        )
        buildConfigField(
            "String",
            "FIREBASE_API_KEY",
            "\"${System.getenv("ADWAN_FIREBASE_API_KEY") ?: ""}\""
        )
        buildConfigField(
            "String",
            "FIREBASE_APP_ID",
            "\"${System.getenv("ADWAN_FIREBASE_APP_ID") ?: ""}\""
        )
        buildConfigField(
            "String",
            "FIREBASE_PROJECT_ID",
            "\"${System.getenv("ADWAN_FIREBASE_PROJECT_ID") ?: "adwan-connect"}\""
        )
        buildConfigField(
            "String",
            "FIREBASE_SENDER_ID",
            "\"${System.getenv("ADWAN_FIREBASE_SENDER_ID") ?: ""}\""
        )
    }

    signingConfigs {
        create("release") {
            storeFile = file(keystoreProperties.getProperty("storeFile", "release-keystore.jks"))
            storePassword = keystoreProperties.getProperty("storePassword", System.getenv("ADWAN_KEYSTORE_PASS") ?: "")
            keyAlias = keystoreProperties.getProperty("keyAlias", System.getenv("ADWAN_KEY_ALIAS") ?: "adwan_release_key")
            keyPassword = keystoreProperties.getProperty("keyPassword", System.getenv("ADWAN_KEY_PASS") ?: "")
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
            enableV4Signing = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val hasSigning = file(keystoreProperties.getProperty("storeFile", "app/release-keystore.jks")).exists() ||
                file("release-keystore.jks").exists()
            if (hasSigning) {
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
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi"
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/INDEX.LIST",
                "META-INF/io.netty.versions.properties"
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite.ktx)
    implementation(libs.androidx.security.crypto)

    implementation(libs.stream.webrtc.android)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.database)

    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.websockets)
    implementation(libs.okhttp)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.zxing.core)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.json)
}
