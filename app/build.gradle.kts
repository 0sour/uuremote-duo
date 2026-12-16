import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val releaseStorePath = keystoreProperties.getProperty("storeFile")
    ?: System.getenv("DUOREMOTE_KEYSTORE")
val hasReleaseSigning = !releaseStorePath.isNullOrBlank()
// Optional staging overrides for test builds only; release builds keep the official manifest
// and version defaults below. Example:
//   -PduoUpdateManifestBase=https://duo-remote.sourden.xyz/test
//   -PduoVersionCode=4 -PduoVersionName=0.4.0-staging
val duoUpdateManifestBase = (project.findProperty("duoUpdateManifestBase") as String?)
    ?.trim()
    ?.trimEnd('/')
    ?.takeIf { it.startsWith("https://") }
    ?: "https://duo-remote.sourden.xyz"
val duoVersionCode = (project.findProperty("duoVersionCode") as String?)?.toIntOrNull()
val duoVersionName = (project.findProperty("duoVersionName") as String?)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
val signingStoreFile = releaseStorePath?.let { rootProject.file(it) }
val signingStorePassword = keystoreProperties.getProperty("storePassword")
    ?: System.getenv("DUOREMOTE_KEYSTORE_PASSWORD")
val signingKeyAlias = keystoreProperties.getProperty("keyAlias")
    ?: System.getenv("DUOREMOTE_KEY_ALIAS")
val signingKeyPassword = keystoreProperties.getProperty("keyPassword")
    ?: System.getenv("DUOREMOTE_KEY_PASSWORD")

android {
    namespace = "com.sour.duoremote"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.sour.duoremote"
        minSdk = 26
        targetSdk = 34
        versionCode = duoVersionCode ?: 5
        versionName = duoVersionName ?: "0.5.0"

        buildConfigField(
            "String",
            "UPDATE_MANIFEST_BASE",
            "\"" + duoUpdateManifestBase.replace("\\", "\\\\").replace("\"", "\\\"") + "\"",
        )
        buildConfigField(
            "String",
            "UU_KEY_FINGERPRINT",
            "\"40cb3a32f9f6f90d9962fb9736685bb881979e848b5956649b6dae3cc957528c\"",
        )
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = signingStoreFile
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
            // Keep debug and release on the same key so test builds upgrade in place and
            // beta packages share one stable signature.
            getByName("debug").apply {
                storeFile = signingStoreFile
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.11"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.04.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.savedstate:savedstate:1.2.1")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.activity:activity-ktx:1.8.2")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.navigation:navigation-compose:2.7.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")

    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    implementation("com.google.zxing:core:3.5.3")

    implementation("io.github.webrtc-sdk:android:125.6422.07")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
