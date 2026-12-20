plugins { id("com.android.application") }
android {
    namespace = "com.fsda.doomsdayclock"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.fsda.doomsdayclock"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
    buildTypes {
        release { isMinifyEnabled = false }
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
