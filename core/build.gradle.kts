import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    explicitApi()
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    // The fixtures are scanned with the marker file of the repository, the one bundled in the APK.
    val markers = rootProject.layout.projectDirectory.file("markers/markers.json")
    inputs.file(markers).withPropertyName("markers")
    systemProperty("tapskip.markers", markers.asFile.absolutePath)
}

kover {
    reports {
        verify {
            rule {
                minBound(70)
            }
        }
    }
}
