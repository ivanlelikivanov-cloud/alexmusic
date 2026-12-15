import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Токен только на чтение для GitHub API (приватный репозиторий).
// Файл лежит в android/update-token.txt рядом с keystore.
val updateToken = rootProject.file("update-token.txt").takeIf { it.exists() }?.readText()?.trim() ?: ""

android {
    namespace = "com.alexmusic.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.alexmusic.app"
        minSdk = 28
        targetSdk = 34
        versionCode = (findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 108
        versionName = (findProperty("appVersionName") as String?) ?: "1.0.8"

        testInstrumentationRunner = "com.alexmusic.app.HiltTestRunner"
        vectorDrawables { useSupportLibrary = true }

        // Platform client credentials. Keep these in local.properties / BuildConfig for distribution.
        buildConfigField("String", "JAMENDO_CLIENT_ID", "\"${localProps("JAMENDO_CLIENT_ID", "")}\"")
        buildConfigField("String", "SOUNDCLOUD_CLIENT_ID", "\"${localProps("SOUNDCLOUD_CLIENT_ID", "")}\"")
        buildConfigField("String", "DEEZER_API_KEY", "\"${localProps("DEEZER_API_KEY", "")}\"")
        buildConfigField("String", "UPDATE_TOKEN", "\"$updateToken\"")
    }

    signingConfigs {
        create("release") {
            // Keystore лежит в репозитории: приложение публичное, подпись нужна
            // стабильной, чтобы новый APK ставился поверх и обновлялся онлайн.
            storeFile = rootProject.file("alexmusic-release.jks")
            storePassword = localProps("ALEXMUSIC_STORE_PASSWORD", "alexmusic")
            keyAlias = localProps("ALEXMUSIC_KEY_ALIAS", "alexmusic")
            keyPassword = localProps("ALEXMUSIC_KEY_PASSWORD", "alexmusic")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            isMinifyEnabled = false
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
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
    // Lint не нужен для релизного APK (и тянет лишние зависимости в офлайн-сборке).
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

/** Read an optional property from local.properties (never committed). */
fun localProps(key: String, default: String): String {
    val file = rootProject.file("local.properties")
    if (!file.exists()) return default
    val props = Properties()
    file.inputStream().use { props.load(it) }
    return props.getProperty(key) ?: default
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.navigation.compose)

    // Media3
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.rtsp)
    implementation(libs.media3.session)
    implementation(libs.media3.common)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.datasource)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Network
    implementation(libs.retrofit)
    implementation(libs.converter.kotlinx)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    // Coroutines + Serialization
    implementation(libs.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Images
    implementation(libs.coil.compose)

    // Tests
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(libs.androidx.test.ext)
}
