import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "com.odyssey.tv"
    compileSdk = 36

    defaultConfig {
        // The installed app ID never changes (updates depend on it); it lives in local.properties.
        applicationId = localProps.getProperty("odyssey.appId") ?: error("Set odyssey.appId in local.properties")
        minSdk = 23
        targetSdk = 36
        versionCode = 443
        versionName = "2.24.3"
        // Phones and TVs are ARM; leaving out the x86 copies of WebRTC keeps the download small.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        // When odyssey.gatewayBase is set, the app talks to the gateway and skips
        // login entirely (the gateway injects the one shared account). Otherwise it
        // talks to Nova directly and shows the sign-in screen.
        val gatewayBase = localProps.getProperty("odyssey.gatewayBase", "").trim().trimEnd('/')
        val noLogin = gatewayBase.isNotEmpty()
        val apiBase = if (noLogin) "$gatewayBase/mobile/v2/" else "${localProps.getProperty("odyssey.novaBase", "")}mobile/v2/"
        val contentBase = if (noLogin) "$gatewayBase/stb/v2/" else "${localProps.getProperty("odyssey.novaBase", "")}stb/v2/"
        buildConfigField("String", "API_BASE", "\"$apiBase\"")
        buildConfigField("String", "CONTENT_BASE", "\"$contentBase\"")
        buildConfigField("String", "API_TOKEN", "\"${localProps.getProperty("odyssey.apiToken", "")}\"")
        buildConfigField("boolean", "NO_LOGIN", "$noLogin")
        // Gateway root built into the APK; ServerConfig may swap it at runtime from config.json.
        buildConfigField("String", "GATEWAY_ROOT", "\"${if (noLogin) "$gatewayBase/" else ""}\"")
    }

    // Every build is signed with the Odyssey key, so in-app updates install over each other.
    // Paths and passwords live in local.properties (not committed).
    val releaseKey = localProps.getProperty("odyssey.storeFile")?.let { path ->
        signingConfigs.create("release") {
            storeFile = file(path)
            storePassword = localProps.getProperty("odyssey.storePassword")
            keyAlias = localProps.getProperty("odyssey.keyAlias")
            keyPassword = localProps.getProperty("odyssey.keyPassword")
        }
    }

    buildTypes {
        debug {
            releaseKey?.let { signingConfig = it }
            // Demo account pre-filled on the sign-in screen, read from local.properties (not committed).
            buildConfigField("String", "DEMO_EMAIL", "\"${localProps.getProperty("odyssey.demoEmail", "")}\"")
            buildConfigField("String", "DEMO_PASSWORD", "\"${localProps.getProperty("odyssey.demoPassword", "")}\"")
        }
        release {
            buildConfigField("String", "DEMO_EMAIL", "\"\"")
            buildConfigField("String", "DEMO_PASSWORD", "\"\"")
            releaseKey?.let { signingConfig = it }
            // Scramble and shrink the code so a decompiled copy is hard to read (rules in proguard-rules.pro).
            isMinifyEnabled = true
            isShrinkResources = true

            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.tv:tv-material:1.0.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt.coil3:coil-compose:3.2.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.2.0")
    implementation("androidx.media3:media3-exoplayer:1.7.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.7.1")
    implementation("androidx.media3:media3-ui:1.7.1")
    implementation("androidx.media3:media3-session:1.7.1")
    implementation("com.google.android.gms:play-services-cast-framework:22.1.0")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    implementation("io.getstream:stream-webrtc-android:1.3.8")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")
}
