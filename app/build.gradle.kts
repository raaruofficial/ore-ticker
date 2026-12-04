plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.raaru.oreticker"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.raaru.oreticker"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        vectorDrawables { useSupportLibrary = true }

        // The ticker feed base URL. Default is the emulator's view of the
        // developer machine, where the feed runs during integration; the
        // production value is set once the owner rules the feed hosting
        // (scope T1) — override with -PFEED_URL=... or the FEED_URL env.
        val feedUrl = (project.findProperty("FEED_URL") as String?)
            ?: System.getenv("FEED_URL")
            ?: "http://10.0.2.2:8791"
        buildConfigField("String", "FEED_URL", "\"$feedUrl\"")

        // The Ore Kingdom dApp Store listing URL. Empty until the listing
        // exists (scope S4): the funnel card renders only when this is
        // non-empty — no dead links, no fake surfaces.
        val okListingUrl = (project.findProperty("OK_LISTING_URL") as String?)
            ?: System.getenv("OK_LISTING_URL")
            ?: ""
        buildConfigField("String", "OK_LISTING_URL", "\"$okListingUrl\"")
    }

    // Release signing comes ONLY from the environment (CI secrets),
    // the estate discipline shared with Ore Kingdom. No keystore is
    // committed or wired locally.
    val keystoreFile: java.io.File? =
        System.getenv("KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    if (keystoreFile != null) {
        signingConfigs {
            create("release") {
                storeFile = keystoreFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            } else if (gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }) {
                // Estate standard (B-4): a release task without signing
                // env fails closed instead of producing an unsigned APK.
                throw GradleException(
                    "Release signing requires KEYSTORE_FILE (plus " +
                        "KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD). " +
                        "Refusing to produce an unsigned release build."
                )
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }

    lint {
        // Same carve-out as Ore Kingdom: the lifecycle lint detector
        // crashes inside lint itself on this lineage. That one check only.
        disable += "NullSafeMutableLiveData"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.06.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")

    // Solana Mobile Wallet Adapter (official) — the estate-pinned
    // clientlib, same version as Ore Kingdom. Connect (authorize) only:
    // the ticker never signs anything beyond the connect itself.
    implementation("com.solanamobile:mobile-wallet-adapter-clientlib-ktx:2.0.8")

    testImplementation("junit:junit:4.13.2")
    // Real org.json on the JVM so the feed decoders are unit-testable
    // (the android.jar copy is a stub) — same choice as Ore Kingdom.
    testImplementation("org.json:json:20240303")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
