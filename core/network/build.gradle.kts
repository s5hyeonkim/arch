plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.arch.sns.core.network"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        // ./gradlew installDebug -Parch.useEmulator=true 로 켠다. 기본은 꺼짐(메모리 저장소).
        val useEmulator = providers.gradleProperty("arch.useEmulator").orNull ?: "false"
        buildConfigField("boolean", "USE_EMULATOR", useEmulator)
        buildConfigField("String", "EMULATOR_HOST", "\"10.0.2.2\"")
    }
    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
}
