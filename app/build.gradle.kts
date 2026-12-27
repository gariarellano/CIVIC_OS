import java.util.Properties

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// La firma fija vive fuera del repositorio: en esta PC la señala local.properties (civicos.firma)
// y en GitHub llega por los secretos. Sin ella el APK de release sale sin firmar.
val signingDir: File? = System.getenv("CIVICOS_FIRMA")?.let(::File)
    ?: rootProject.file("local.properties").takeIf { it.exists() }?.let { f ->
        Properties().apply { f.inputStream().use(::load) }.getProperty("civicos.firma")?.let(::File)
    }

android {
    namespace = "com.civicos"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.civicos.app"
        minSdk = 26 // Android 8.0; ajustar según las capacidades reales del estéreo.
        targetSdk = 35
        versionCode = 21
        versionName = "0.14.0"
    }

    signingConfigs {
        if (signingDir != null) {
            create("civicos") {
                val password = File(signingDir, "contrasena.txt").readText().trim()
                storeFile = File(signingDir, "civic-os.p12")
                storePassword = password
                keyAlias = "civicos"
                keyPassword = password
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("civicos")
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
        buildConfig = true
    }

    androidResources {
        // El mapa se lee por partes: comprimido habría que abrirlo completo.
        noCompress += "civmap"
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":vehicle:obd"))
    implementation(project(":vehicle:simulator"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.usb.serial.android)

    testImplementation(libs.junit)
}
