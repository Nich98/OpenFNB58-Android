plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// Avoid macOS AppleDouble (._*) files in Gradle intermediates when workspace is on an external exFAT volume
if (rootDir.absolutePath.startsWith("/Volumes/")) {
    allprojects {
        layout.buildDirectory.set(
            file("${System.getProperty("user.home")}/.gradle/builds/${rootProject.name}/${project.name}")
        )
    }
}

