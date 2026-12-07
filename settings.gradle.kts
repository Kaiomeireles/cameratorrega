pluginManagement {
    repositories { gradlePluginPortal(); google(); mavenCentral() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "cameratorrega"

// Motor de afericao e diagnostico: JVM puro, sem Android, reutilizavel no GA Vision.
include(":core", ":calibration", ":optical", ":tracking", ":framing", ":measurement", ":testing", ":lab", ":diagnostics")

// Android: adaptadores de visao (MediaPipe) e laboratorio independente.
include(":vision", ":app")
