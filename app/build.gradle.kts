import com.android.build.api.artifact.SingleArtifact
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import javax.xml.parsers.DocumentBuilderFactory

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

/**
 * Fails if the permissions of the merged release manifest differ from the list of
 * docs/TECHNICAL.md §6.5: a library update cannot add a permission unnoticed.
 */
abstract class CheckPermissions : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @get:Input
    abstract val expected: SetProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val document =
            DocumentBuilderFactory
                .newInstance()
                .apply { isNamespaceAware = true }
                .newDocumentBuilder()
                .parse(manifest.get().asFile)

        fun names(tag: String): Set<String> {
            val nodes = document.getElementsByTagName(tag)
            return (0 until nodes.length)
                .map { index ->
                    (nodes.item(index) as org.w3c.dom.Element)
                        .getAttributeNS("http://schemas.android.com/apk/res/android", "name")
                }.toSortedSet()
        }
        val used = names("uses-permission")
        val declared = names("permission")
        val wanted = expected.get().toSortedSet()
        val problems =
            buildList {
                (used - wanted).forEach { add("unexpected permission: $it") }
                (wanted - used).forEach { add("missing permission: $it") }
                declared.forEach { add("unexpected permission declaration: $it") }
            }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "The release manifest does not match docs/TECHNICAL.md §6.5:\n" +
                    problems.joinToString("\n"),
            )
        }
        report.get().asFile.writeText(used.joinToString("\n", postfix = "\n"))
    }
}

val checkPermissions =
    tasks.register<CheckPermissions>("checkPermissions") {
        // docs/TECHNICAL.md §6.5, without INTERNET until a feature that needs it exists.
        expected.set(
            setOf(
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.RECEIVE_BOOT_COMPLETED",
                "android.permission.WAKE_LOCK",
            ),
        )
        report.set(layout.buildDirectory.file("reports/permissions/release.txt"))
    }

tasks.named("check") { dependsOn(checkPermissions) }

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            copyMarkers,
            CopyMarkers::outputDirectory,
        )
        if (variant.buildType == "release") {
            checkPermissions.configure {
                manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            }
        }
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
