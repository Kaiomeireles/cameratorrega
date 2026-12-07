plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
}

val androidModules = setOf("vision", "app")

subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")
    apply(plugin = "org.jlleitschuh.gradle.ktlint")

    group = "br.com.gavision.afericao"
    version = "0.1.0-SNAPSHOT"

    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        val labProfile = if (name == "app") listOf(rootProject.file("config/detekt/detekt-lab.yml")) else emptyList()
        config.setFrom(listOf(rootProject.file("config/detekt/detekt.yml")) + labProfile)
        buildUponDefaultConfig = true
    }

    if (name !in androidModules) {
        apply(plugin = "org.jetbrains.kotlin.jvm")
        extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
            jvmToolchain(21)
            compilerOptions {
                allWarningsAsErrors.set(true)
                // bytecode 17: consumivel por Android (app lab e GA Vision) sem reescrever
                jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            }
        }
        tasks.withType<JavaCompile>().configureEach { options.release.set(17) }
        dependencies {
            "testImplementation"(rootProject.libs.junit)
            "testImplementation"(rootProject.libs.kotlin.test)
        }
    }
}
