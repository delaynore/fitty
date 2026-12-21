import javax.inject.Inject
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.licensee)
}

apply(from = rootProject.file("gradle/third-party-licenses.gradle"))

abstract class GenerateLegalAssets @Inject constructor(
    private val execOperations: ExecOperations,
) : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val generator: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val legalSources: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        execOperations.exec {
            commandLine("node", generator.get().asFile, "apk", outputDirectory.get().asFile)
        }
    }
}

val legalRoot = rootProject.layout.projectDirectory
androidComponents.onVariants { variant ->
    val variantName = variant.name.replaceFirstChar { it.uppercaseChar() }
    val generateLegalAssets = tasks.register<GenerateLegalAssets>("generate${variantName}LegalAssets") {
        generator.set(legalRoot.file("scripts/legal.mjs"))
        legalSources.set(legalRoot.dir("legal"))
    }
    variant.sources.assets?.addGeneratedSourceDirectory(generateLegalAssets, GenerateLegalAssets::outputDirectory)
}

val fittyVersionCode = providers.gradleProperty("fittyVersionCode").map { value ->
    requireNotNull(value.toIntOrNull()?.takeIf { it > 0 }) {
        "fittyVersionCode must be a positive integer"
    }
}.getOrElse(8)

val fittyVersionName = providers.gradleProperty("fittyVersionName").map { value ->
    require(value.isNotBlank() && value == value.trim()) {
        "fittyVersionName must be non-blank and have no surrounding whitespace"
    }
    value
}.getOrElse("1.2.0")

android {
    namespace = "com.delaynore.fitty"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        resValue("string", "app_name", "Fitty")
        applicationId = "com.delaynore.fitty"
        minSdk = 26
        targetSdk = 37
        versionCode = fittyVersionCode
        versionName = fittyVersionName
        testInstrumentationRunner = "com.delaynore.fitty.FittyTestRunner"
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "PRERELEASE_UPDATES", "false")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            buildConfigField("boolean", "PRERELEASE_UPDATES", "false")
        }
        create("prerelease") {
            initWith(getByName("release"))
            applicationIdSuffix = ".prerelease"
            matchingFallbacks += listOf("release")
            resValue("string", "app_name", "Fitty Test")
            buildConfigField("boolean", "PRERELEASE_UPDATES", "true")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    if (providers.gradleProperty("fittyAbiSplits").orNull == "true") {
        splits {
            abi {
                isEnable = true
                reset()
                include("arm64-v8a", "armeabi-v7a")
                isUniversalApk = true
            }
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            if (System.getProperty("os.name").lowercase().contains("win")) {
                it.maxParallelForks = 1
            }
        }
    }

    if (providers.gradleProperty("fittyReleaseHistory").orNull == "true") {
        val historyDir = layout.buildDirectory.dir("generated/release-history").get().asFile
        require(historyDir.resolve("stable.json").isFile) { "Generate stable release history before building the APK" }
        sourceSets["release"].assets.directories.add(historyDir.path)
    }

    if (providers.gradleProperty("fittyPrereleaseHistory").orNull == "true") {
        val historyDir = layout.buildDirectory.dir("generated/prerelease-history").get().asFile
        require(historyDir.resolve("prerelease.json").isFile) { "Generate Fitty Test history before building the APK" }
        sourceSets["prerelease"].assets.directories.add(historyDir.path)
    }

    sourceSets["androidTest"].assets.directories.add(layout.projectDirectory.dir("schemas").asFile.path)

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

ksp {
    arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.path)
}

dependencies {
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.sceneview)
    implementation(platform(libs.kotlinx.serialization.bom))
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    testImplementation(composeBom)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.json)

    androidTestImplementation(composeBom)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation(libs.compose.ui.test.manifest)
}

tasks.withType<Test>().configureEach {
    javaLauncher = javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) }
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    if (System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) {
        // Keep Robolectric SQLite temp paths well below Windows MAX_PATH even in nested worktrees.
        val rootPath = rootProject.projectDir.toPath().toAbsolutePath().normalize()
        val pathHash = Integer.toHexString(rootPath.toString().lowercase().hashCode())
        val candidateTmp = rootPath.root?.toFile()?.resolve(".ft")?.resolve(pathHash)
        val shortTmpDir = if (candidateTmp != null && (candidateTmp.isDirectory || candidateTmp.mkdirs())) {
            candidateTmp
        } else {
            rootProject.layout.buildDirectory.dir("t").get().asFile
        }
        doFirst { shortTmpDir.mkdirs() }
        systemProperty("java.io.tmpdir", shortTmpDir.absolutePath)
        environment("TEMP", shortTmpDir.absolutePath)
        environment("TMP", shortTmpDir.absolutePath)
    }
}
