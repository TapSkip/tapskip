import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val versionMajor = 0
val versionMinor = 1
val versionPatch = 0

android {
    namespace = "io.github.tapskip"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    // Must match the build tools installed in the Docker image, so that nothing is downloaded at
    // build time.
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.tapskip"
        minSdk = 33
        targetSdk = 37
        versionCode = versionMajor * 10_000 + versionMinor * 100 + versionPatch
        versionName = "$versionMajor.$versionMinor.$versionPatch"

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

/** Copies `markers/markers.json`, the single source of the marker file, into the APK's assets. */
abstract class CopyMarkers : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val markers: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun copy() {
        val directory = outputDirectory.get().asFile
        directory.deleteRecursively()
        directory.mkdirs()
        markers.get().asFile.copyTo(directory.resolve("markers.json"))
    }
}

val copyMarkers =
    tasks.register<CopyMarkers>("copyMarkers") {
        markers.set(rootProject.layout.projectDirectory.file("markers/markers.json"))
    }

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            copyMarkers,
            CopyMarkers::outputDirectory,
        )
    }
}

dependencies {
    implementation(project(":core"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.work.runtime.ktx)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
