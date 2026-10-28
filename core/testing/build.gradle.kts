plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

// 가짜 저장소와 공통 테스트 사례(spec-cases/)를 읽는 도우미. 테스트에서만 쓴다.
dependencies {
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.junit)
    implementation(libs.kotlinx.coroutines.test)
}
