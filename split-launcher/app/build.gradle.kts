plugins {
    id("com.android.application")
}

android {
    namespace = "com.aerodrive.splitlauncher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.aerodrive.splitlauncher"
        minSdk = 26
        targetSdk = 28
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
