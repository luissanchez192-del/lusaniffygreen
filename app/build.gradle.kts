import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// La clave de YouTube se lee del entorno (GitHub Actions) o de local.properties (Android Studio).
// Nunca se escribe en el código.
val youtubeApiKey: String = System.getenv("YOUTUBE_API_KEY")?.takeIf { it.isNotBlank() }
    ?: rootProject.file("local.properties").takeIf { it.exists() }?.let { propsFile ->
        Properties().apply { propsFile.inputStream().use { load(it) } }
            .getProperty("YOUTUBE_API_KEY")
    }
    ?: ""

// Clave gratuita de Jamendo (developer.jamendo.com). Sin ella solo se usa Audius.
val jamendoClientId: String = System.getenv("JAMENDO_CLIENT_ID")?.takeIf { it.isNotBlank() }
    ?: rootProject.file("local.properties").takeIf { it.exists() }?.let { propsFile ->
        Properties().apply { propsFile.inputStream().use { load(it) } }
            .getProperty("JAMENDO_CLIENT_ID")
    }
    ?: ""

// Clave de la API de Audius (api.audius.co/plans). Opcional: si falta, se intenta sin clave.
val audiusApiKey: String = System.getenv("AUDIUS_API_KEY")?.takeIf { it.isNotBlank() }
    ?: rootProject.file("local.properties").takeIf { it.exists() }?.let { propsFile ->
        Properties().apply { propsFile.inputStream().use { load(it) } }
            .getProperty("AUDIUS_API_KEY")
    }
    ?: ""

android {
    namespace = "com.lusanify.music"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.lusanify.music"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "YOUTUBE_API_KEY", "\"$youtubeApiKey\"")
        buildConfigField("String", "JAMENDO_CLIENT_ID", "\"$jamendoClientId\"")
        buildConfigField("String", "AUDIUS_API_KEY", "\"$audiusApiKey\"")
        // Datos públicos de Supabase (la clave publishable está pensada para ir en la app).
        buildConfigField("String", "SUPABASE_URL", "\"https://ibrlwhyrialnhbhpzdra.supabase.co\"")
        buildConfigField("String", "SUPABASE_KEY", "\"sb_publishable_AJDpbVXLh65T7hWi4id96w_l2g_bLWa\"")
    }
    // Llave fija para el APK de pruebas: así cada versión nueva se instala encima de la anterior
    // sin desinstalar (se conservan permisos, historial y sesión).
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // NewPipeExtractor usa APIs de Java 8+ (java.time, etc.) que en Android 7 hay que "desazucarar".
        isCoreLibraryDesugaringEnabled = true
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*",
                "META-INF/INDEX.LIST", "META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/**"
            )
        }
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.4" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2024.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.pierfrancescosoffritti.androidyoutubeplayer:core:12.1.0")
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("io.coil-kt:coil-compose:2.5.0")
    // Reproducción en segundo plano y Cast (Google Home / Chromecast) para "Mi música".
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.media3:media3-exoplayer:1.2.1")
    implementation("androidx.media3:media3-session:1.2.1")
    implementation("androidx.media3:media3-cast:1.2.1")
    implementation("androidx.mediarouter:mediarouter:1.6.0")
    implementation("com.google.guava:guava:32.1.3-android")
    // Extractor de YouTube que usa NewPipe: busca y saca el audio directo desde el teléfono,
    // sin depender de servidores públicos (Piped/Invidious quedan solo como respaldo).
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.5")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
