plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.arch.sns.core.network"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        // 저장소 선택: memory(기본, 예시 데이터) | firebase(실제 프로젝트) | emulator(로컬 에뮬레이터)
        // 예) gradle.properties 또는 ~/.gradle/gradle.properties 에 arch.backend=firebase
        val backend = providers.gradleProperty("arch.backend").orNull ?: "memory"
        require(backend in setOf("memory", "firebase", "emulator")) { "arch.backend=$backend 는 지원하지 않습니다" }
        buildConfigField("String", "BACKEND", "\"$backend\"")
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
