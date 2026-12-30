import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Optional shared secret, kept in local.properties (git-ignored), never in source:
//   voicetasker.token=some-long-random-string
// Leave it out and the app sends no token. See docs/BUILDING.md.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val taskerToken: String = localProps.getProperty("voicetasker.token", "")

android {
    namespace = "io.github.cwaynedavis.voicetasker"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.cwaynedavis.voicetasker"
        minSdk = 24
        targetSdk = 34
        versionCode = 19
        versionName = "1.12.6"
        buildConfigField("String", "TASKER_TOKEN", "\"$taskerToken\"")
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
