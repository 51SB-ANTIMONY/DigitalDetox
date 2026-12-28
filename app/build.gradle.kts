plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val versionPrefix = "0.1" // 단계가 바뀔 때 직접 올린다.
val releaseCode = providers.gradleProperty("releaseVersionCode").orNull?.let { value ->
    value.toIntOrNull()?.takeIf { it > 0 }
        ?: error("releaseVersionCode는 양의 정수여야 합니다.")
}

android {
    namespace = "com.digitaldetox.app"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.digitaldetox.app"
        minSdk = 34
        targetSdk = 36
        versionCode = releaseCode ?: 1
        versionName = "$versionPrefix.${releaseCode ?: "0-dev"}"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.datastore)
    implementation(libs.kotlinx.serialization.json)
    // coroutines-test와 버전이 다르면 에뮬레이터 테스트가 NoSuchMethodError로 실패한다.
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.coroutines.test)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.espresso.core)
    debugImplementation(libs.compose.ui.test.manifest)
}
