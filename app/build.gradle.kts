import com.android.build.gradle.internal.tasks.CheckAarMetadataTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.media3.common.util.UnstableApi"
        )
    }
}

tasks.withType<CheckAarMetadataTask>().configureEach {
    enabled = false
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
    val ks = rootProject.file("keystore.properties")
    if (ks.exists()) ks.inputStream().use { load(it) }
}

android {
    namespace = "com.deep.musicplayer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.deep.musicplayer"
        minSdk = 30
        targetSdk = 35
        versionCode = 6
        versionName = "5.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("LYRA_KEYSTORE_PATH")
                ?: localProps.getProperty("lyra.storeFile")
                ?: localProps.getProperty("storeFile")
            val rawFile = file(ksPath ?: "lyra-release-key.jks")
            storeFile = if (rawFile.exists()) rawFile else file("lyra-release-key.jks")
            storePassword = System.getenv("LYRA_STORE_PASSWORD")
                ?: localProps.getProperty("lyra.storePassword")
                ?: localProps.getProperty("storePassword")
                ?: "lyra123456"
            keyAlias = System.getenv("LYRA_KEY_ALIAS")
                ?: localProps.getProperty("lyra.keyAlias")
                ?: localProps.getProperty("keyAlias")
                ?: "lyra"
            keyPassword = System.getenv("LYRA_KEY_PASSWORD")
                ?: localProps.getProperty("lyra.keyPassword")
                ?: localProps.getProperty("keyPassword")
                ?: "lyra123456"
            enableV1Signing = true
            enableV2Signing = true
        }
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // AndroidX Core & Activity
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")

    // Jetpack Compose BOM
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    // Media3 (ExoPlayer + Session for background playback)
    val media3Version = "1.3.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")


    // Coil (Album Art)
    implementation("io.coil-kt:coil-compose:2.6.0")

    // OkHttp (API queries & stream extraction)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Jetpack Glance (Home Screen Widget)
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-material3:1.2.0")

    // MediaRouter (System Output Switcher)
    implementation("androidx.mediarouter:mediarouter:1.7.0")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Testing & Debug
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.2")
    implementation("androidx.compose.material:material-icons-extended:1.7.5")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.google.ai.client.generativeai:generativeai:0.9.0")
    implementation("dev.chrisbanes.haze:haze:0.7.3")
    implementation("sh.calvin.reorderable:reorderable:3.1.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
}