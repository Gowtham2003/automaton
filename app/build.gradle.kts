import com.android.build.api.artifact.SingleArtifact
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.gowthamg.automaton"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.gowthamg.automaton"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The release key stays outside the repository: these properties go in ~/.gradle/gradle.properties.
    // Without them, as on F-Droid's servers, the release APK is left unsigned
    val releaseKeystore = providers.gradleProperty("automaton.keystore").orNull
    if (releaseKeystore != null) {
        signingConfigs.create("release") {
            storeFile = file(releaseKeystore)
            storePassword = providers.gradleProperty("automaton.keystorePassword").get()
            keyAlias = "automaton"
            keyPassword = storePassword
        }
    }

    // AGP would put a list of the dependencies in the APK's signature block, encrypted for Google Play.
    // It differs on every build, so F-Droid couldn't reproduce the release. Bundles for Play keep it
    dependenciesInfo {
        includeInApk = false
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

/** Zips each folder in plugins/ into an .automaton file, bundled in the app's assets as an official plugin. */
abstract class PackPlugins : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val source: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun pack() {
        val target = output.get().asFile.resolve("plugins")
        target.deleteRecursively()
        target.mkdirs()
        source.get().asFile.listFiles { file -> file.isDirectory }!!.forEach { plugin ->
            ZipOutputStream(target.resolve("${plugin.name}.automaton").outputStream()).use { zip ->
                plugin.listFiles { file -> file.isFile }!!.sortedBy { it.name }.forEach { file ->
                    // A fixed time keeps builds reproducible
                    zip.putNextEntry(ZipEntry(file.name).apply { time = 0 })
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }
}

val packPlugins = tasks.register<PackPlugins>("packPlugins") {
    source = rootProject.layout.projectDirectory.dir("plugins")
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(packPlugins, PackPlugins::output)
}

// Crash reports from a release can only be read with its own mapping, which the next build overwrites,
// so each release build leaves a copy named by version, to attach to the release
androidComponents.onVariants(androidComponents.selector().withName("release")) { variant ->
    val zipMapping = tasks.register<Zip>("zipReleaseMapping") {
        from(variant.artifacts.get(SingleArtifact.OBFUSCATION_MAPPING_FILE))
        archiveFileName = "automaton-${android.defaultConfig.versionName}-mapping.zip"
        destinationDirectory = layout.buildDirectory.dir("outputs/release")
    }
    tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy(zipMapping) }
}

// OfficialPluginsTest reads the plugins and FunctionsTest the format doc
tasks.withType<Test>().configureEach {
    inputs.dir(rootProject.layout.projectDirectory.dir("plugins")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(rootProject.layout.projectDirectory.file("docs/automation-format.md"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.javascriptengine)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    testImplementation(libs.junit)
    testImplementation(libs.json)  // android.jar only has throwing stubs for org.json
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}