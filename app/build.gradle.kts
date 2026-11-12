plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// google-services.json이 있을 때만 적용한다. 없으면 이 플러그인이 빌드를 막기 때문.
// 실제 서버(arch.backend=firebase)인데 파일이 없으면 서버 없이 조용히 돌지 않게 빌드를 멈춘다(2026-11-12).
// memory·local·emulator는 이 파일 없이 돈다.
val hasGoogleServices = file("google-services.json").exists()
if (providers.gradleProperty("arch.backend").orNull == "firebase" && !hasGoogleServices) {
    throw GradleException(
        "arch.backend=firebase 인데 app/google-services.json 이 없습니다. " +
            "Firebase 콘솔 > 프로젝트 설정 > 내 앱(com.arch.sns)에서 받아 app/ 에 넣어 주세요."
    )
}
if (hasGoogleServices) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.arch.sns"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.arch.sns"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:domain"))
    implementation(project(":feature:feed"))
    implementation(project(":feature:post"))
    implementation(project(":feature:profile"))
    implementation(project(":feature:search"))
    implementation(project(":feature:graph"))
    implementation(project(":feature:notifications"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    // 회원가입 화면(2026-11-12): 프로필 저장 ViewModel과 뒤로 화살표.
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
