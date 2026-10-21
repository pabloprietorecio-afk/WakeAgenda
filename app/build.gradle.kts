plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.wakeagenda.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.wakeagenda.app"
        minSdk = 31 // Android 12
        targetSdk = 36 // Requisito de Google Play desde el 31/08/2026
        // En GitHub Actions el versionCode sube en cada ejecución (GITHUB_RUN_NUMBER).
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "0.1.0"

        // Clave de Google Places (opcional): variable de entorno PLACES_API_KEY o propiedad de Gradle.
        // Sin clave, «Sugerir» usa OpenStreetMap (sin valoraciones).
        val placesKey = (System.getenv("PLACES_API_KEY") ?: (project.findProperty("PLACES_API_KEY") as String?) ?: "")
            .replace("\"", "")
        buildConfigField("String", "PLACES_API_KEY", "\"$placesKey\"")
    }

    // Firma fija para las compilaciones debug: así cada APK nuevo se instala
    // encima del anterior sin desinstalar. Solo para debug; la clave de
    // publicación en Google Play debe ser otra y mantenerse secreta.
    signingConfigs {
        getByName("debug") {
            storeFile = file("wakeagenda-debug.keystore")
            storePassword = "android"
            keyAlias = "wakeagenda-debug"
            keyPassword = "android"
        }
        // Clave de publicación: solo se define si existen las variables de entorno
        // (las rellena el workflow build-aab.yml desde los Secrets de GitHub).
        val releaseStore = System.getenv("RELEASE_KEYSTORE_PATH")
        if (!releaseStore.isNullOrBlank()) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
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
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    testImplementation(libs.kotlinx.coroutines.test)
}
