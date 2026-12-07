plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "br.com.gavision.afericao.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "br.com.gavision.afericao.lab"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    // Modelos .task ficam fora do git (./tools/fetch_models.sh) e entram como assets.
    sourceSets["main"].assets.srcDir(rootProject.file("models"))
}

tasks.register("checkModels") {
    val dir = rootProject.file("models")
    doFirst {
        val missing = listOf("face_landmarker.task", "pose_landmarker_full.task").filterNot { File(dir, it).exists() }
        check(missing.isEmpty()) { "Modelos ausentes: $missing. Rode ./tools/fetch_models.sh" }
    }
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach { dependsOn("checkModels") }

dependencies {
    implementation(project(":vision"))
    implementation(project(":diagnostics"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.kotlinx.coroutines.android)
}
