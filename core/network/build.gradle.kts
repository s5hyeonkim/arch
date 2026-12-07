import java.util.Properties

plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.arch.sns.core.network"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        // 저장소 선택: memory(기본, 예시 데이터, 끄면 사라짐) | local(기기 안 Room에 저장, 서버 없음)
        //            | firebase(실제 프로젝트) | emulator(로컬 에뮬레이터)
        // 읽는 순서(12-07): 실행 때 -Parch.backend=… > local.properties(기기마다, git 제외) > ~/.gradle/gradle.properties > memory
        val localProps = Properties().apply {
            val file = rootProject.file("local.properties")
            if (file.exists()) file.inputStream().use { load(it) }
        }
        val backend = providers.gradleProperty("arch.backend").orNull
            ?.takeIf { gradle.startParameter.projectProperties.containsKey("arch.backend") }
            ?: localProps.getProperty("arch.backend")?.trim()
            ?: providers.gradleProperty("arch.backend").orNull
            ?: "memory"
        require(backend in setOf("memory", "local", "firebase", "emulator")) { "arch.backend=$backend 는 지원하지 않습니다" }
        buildConfigField("String", "BACKEND", "\"$backend\"")
        buildConfigField("String", "EMULATOR_HOST", "\"10.0.2.2\"")
        // 장소 검색 개발용 카카오 REST 키(local 모드만 앱이 직접 부름). local.properties의 kakao.restKey.
        // 서버 모드에서는 쓰지 않는다(함수 비밀값 KAKAO_REST_KEY). 배포 빌드에 넣지 않는다.
        val kakaoKey = if (backend == "local") localProps.getProperty("kakao.restKey").orEmpty() else ""
        buildConfigField("String", "KAKAO_REST_KEY", "\"$kakaoKey\"")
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
    implementation(libs.firebase.functions)
    implementation(libs.firebase.storage)
    // App Check(2026-11-12): 출시 빌드는 Play Integrity, 디버그 빌드는 디버그 토큰(로그캣에 찍힘 → 콘솔에 등록).
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
}
