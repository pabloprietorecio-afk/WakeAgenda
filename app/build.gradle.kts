plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Firebase Analytics: el plugin solo se aplica si existe app/google-services.json (descargado de la
// consola de Firebase al registrar la app com.wakeagenda.app; ver docs/ANALYTICS.md). Sin el archivo
// la app compila igual y Analytics queda inactivo (no se inventa ninguna configuración).
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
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
        versionName = "0.1.1"

        // Clave de Google Places (opcional): variable de entorno PLACES_API_KEY o propiedad de Gradle.
        // Sin clave, «Sugerir» usa OpenStreetMap (sin valoraciones).
        val placesKey = (System.getenv("PLACES_API_KEY") ?: (project.findProperty("PLACES_API_KEY") as String?) ?: "")
            .replace("\"", "")
        buildConfigField("String", "PLACES_API_KEY", "\"$placesKey\"")
        // Respaldo del tiempo (WeatherAPI.com, plan gratuito). Sin clave solo se usa MET Norway.
        val weatherApiKey = (System.getenv("WEATHERAPI_KEY") ?: (project.findProperty("WEATHERAPI_KEY") as String?) ?: "")
            .replace("\"", "").trim()
        buildConfigField("String", "WEATHERAPI_KEY", "\"$weatherApiKey\"")
        // Asistente IA: URL del Worker de Cloudflare que habla con Claude (worker/, docs/ASISTENTE_IA.md).
        // Sin ella el asistente solo funciona en debug pegando una clave de prueba. NUNCA va aquí una clave de la API.
        val aiEndpoint = (System.getenv("AI_ENDPOINT") ?: (project.findProperty("AI_ENDPOINT") as String?) ?: "")
            .replace("\"", "").trim().trimEnd('/')
        buildConfigField("String", "AI_ENDPOINT", "\"$aiEndpoint\"")
        // Contacto que MET Norway exige en el User-Agent (correo o web de la app).
        val metContact = (System.getenv("MET_CONTACT") ?: (project.findProperty("MET_CONTACT") as String?) ?: "")
            .replace("\"", "").trim().ifEmpty { "github.com/pabloprietorecio-afk/wakeagenda" }
        buildConfigField("String", "MET_CONTACT", "\"$metContact\"")

        // AdMob. Sin variables de entorno / propiedades se usan los IDs de PRUEBA oficiales de Google
        // (nunca generan ingresos pero tampoco infringen la política). Los IDs reales se pasan
        // en el workflow build-aab.yml desde los Secrets de GitHub.
        fun adId(name: String, test: String): String =
            (System.getenv(name) ?: (project.findProperty(name) as String?) ?: "")
                .replace("\"", "").trim().ifEmpty { test }
        val admobAppId = adId("ADMOB_APP_ID", "ca-app-pub-3940256099942544~3347511713")
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField("String", "ADMOB_BANNER_ID", "\"" + adId("ADMOB_BANNER_ID", "ca-app-pub-3940256099942544/6300978111") + "\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"" + adId("ADMOB_INTERSTITIAL_ID", "ca-app-pub-3940256099942544/1033173712") + "\"")
        buildConfigField("String", "ADMOB_NATIVE_ID", "\"" + adId("ADMOB_NATIVE_ID", "ca-app-pub-3940256099942544/2247696110") + "\"")
        buildConfigField("String", "ADMOB_APP_OPEN_ID", "\"" + adId("ADMOB_APP_OPEN_ID", "ca-app-pub-3940256099942544/9257395921") + "\"")
        // true si se usan IDs reales (para avisar si una release sale con IDs de prueba).
        buildConfigField("boolean", "ADMOB_REAL_IDS", (admobAppId != "ca-app-pub-3940256099942544~3347511713").toString())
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

    // El idioma se elige dentro de la app (ES/EN): el AAB debe llevar ambos idiomas en el APK base
    // y no dividirlos por idioma del móvil; si no, Google Play podría no entregar el inglés a un móvil en español.
    bundle {
        language {
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        // play-services-ads 25.x (y los adaptadores de mediación) traen módulos internos compilados con un Kotlin más
        // nuevo que el del proyecto. Su API pública es Java, así que no se usan esos metadatos: se omite la comprobación.
        freeCompilerArgs += listOf("-Xskip-metadata-version-check")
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

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.hls)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)

    implementation(libs.play.services.ads)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    // Mediación de AdMob: otras redes pujan por cada espacio. Se activan en la consola de AdMob (grupos de mediación).
    implementation(libs.mediation.meta)
    implementation(libs.mediation.applovin)
    implementation(libs.mediation.mintegral)
    implementation(libs.unity.ads)
    implementation(libs.mediation.unity)
    implementation(libs.play.billing)
    // Widgets de la pantalla de inicio (Próxima alarma, Mi día, Pregunta del día).
    implementation(libs.androidx.glance.appwidget)

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    testImplementation(libs.kotlinx.coroutines.test)
}

// Mantener Google Mobile Ads clásico y evitar clases duplicadas con el SDK de nueva generación.
configurations.configureEach {
    exclude(group = "com.google.android.libraries.ads.mobile.sdk", module = "ads-mobile-sdk")
}
