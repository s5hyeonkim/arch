import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// 저장소 선택(12-07): -Parch.backend=… > local.properties > ~/.gradle/gradle.properties > memory. core/network와 같은 순서.
val archBackend: String = run {
    val local = Properties().apply {
        val f = rootProject.file("local.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    providers.gradleProperty("arch.backend").orNull?.takeIf { gradle.startParameter.projectProperties.containsKey("arch.backend") }
        ?: local.getProperty("arch.backend")?.trim()
        ?: providers.gradleProperty("arch.backend").orNull
        ?: "memory"
}

// google-services.json이 있을 때만 적용한다. 없으면 이 플러그인이 빌드를 막기 때문.
// 실제 서버(arch.backend=firebase)인데 파일이 없으면 서버 없이 조용히 돌지 않게 빌드를 멈춘다(2026-11-12).
// memory·local·emulator는 이 파일 없이 돈다.
val hasGoogleServices = file("google-services.json").exists()
if (archBackend == "firebase" && !hasGoogleServices) {
    throw GradleException(
        "arch.backend=firebase 인데 app/google-services.json 이 없습니다. " +
            "Firebase 콘솔 > 프로젝트 설정 > 내 앱(com.arch.sns)에서 받아 app/ 에 넣어 주세요."
    )
}
if (hasGoogleServices) {
    apply(plugin = "com.google.gms.google-services")
}

// 출시 서명(2026-12-03): 저장소 맨 위 keystore.properties(git에 안 올림)에 업로드 키 정보.
// storeFile=…/arch-upload.jks, storePassword=…, keyAlias=upload, keyPassword=…
// 파일이 없으면 서명 없이 빌드된다(Play에 못 올림). 키 파일과 비밀번호는 잃어버리지 않게 따로 보관.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.arch.sns"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.arch.sns"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("upload") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8로 줄이고 감춘다(2026-12-03). 규칙은 proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfigs.findByName("upload")?.let { signingConfig = it }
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

// 출시 빌드는 실제 서버(arch.backend=firebase)로만(2026-12-03). 기기 저장·메모리 모드가 Play에 올라가지 않게.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    val backend = archBackend
    doFirst {
        if (backend != "firebase") {
            throw GradleException("출시 빌드는 arch.backend=firebase 여야 합니다. 지금: $backend (local.properties 또는 -Parch.backend=firebase)")
        }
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
