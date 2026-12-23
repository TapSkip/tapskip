import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

/**
 * Checks markers/markers.json before it is published (docs/TECHNICAL.md §8.2): the file is valid
 * and, if it differs from the reference version, its markersVersion is higher. CI extracts the
 * reference file and passes its path in MARKERS_REFERENCE; without it, only validity is checked.
 */
val validateMarkers =
    tasks.register<JavaExec>("validateMarkers") {
        group = "verification"
        description = "Checks markers/markers.json."
        classpath = sourceSets.main.get().runtimeClasspath
        mainClass.set("io.github.tapskip.tools.ValidateMarkersKt")
        val markers = rootProject.layout.projectDirectory.file("markers/markers.json")
        val reference = providers.environmentVariable("MARKERS_REFERENCE").orNull
        inputs.file(markers).withPropertyName("markers")
        args(markers.asFile.absolutePath)
        if (reference != null) args(reference)
    }

tasks.named("check") { dependsOn(validateMarkers) }
