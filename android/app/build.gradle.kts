import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val repositoryRoot: File = rootDir.parentFile
val nativeAbis = listOf("arm64-v8a", "armeabi-v7a")
val ndk = "28.2.13676358"
val minimumSdk = 26

/** The definitive key stays outside the repository: whoever has it can sign updates in our name. */
val signingFile: File = File(System.getProperty("user.home"), ".bedrockbridge/signing.properties")

android {
    namespace = "dev.skryx.bedrockbridge"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"
    ndkVersion = ndk

    defaultConfig {
        applicationId = "dev.skryx.bedrockbridge"
        minSdk = minimumSdk
        targetSdk = 37
        versionCode = 4
        versionName = "0.3.0"
        ndk { abiFilters += nativeAbis }
    }

    signingConfigs {
        if (signingFile.exists()) {
            val key = Properties().apply { signingFile.inputStream().use(::load) }
            create("release") {
                storeFile = file(key.getProperty("storeFile"))
                storePassword = key.getProperty("storePassword")
                keyAlias = key.getProperty("keyAlias")
                keyPassword = key.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            // Without the definitive key the computer's debug key is enough to try the app.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.core.ktx)
    implementation(libs.jna) { artifact { type = "aar" } }
    testImplementation(libs.junit)
    // On the computer Android's own JSON classes are empty shells.
    testImplementation(libs.json)
}

/** Compiles the Rust core for phones. Cargo already knows what changed, so it is always asked. */
abstract class BuildCore : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Internal abstract val repository: DirectoryProperty
    @get:Input abstract val abis: ListProperty<String>
    @get:Input abstract val platform: Property<Int>
    @get:Internal abstract val ndkDirectory: DirectoryProperty
    @get:OutputDirectory abstract val output: DirectoryProperty

    init {
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun build() {
        val targets = abis.get().flatMap { listOf("-t", it) }
        exec.exec {
            workingDir = repository.get().asFile
            environment("ANDROID_NDK_HOME", ndkDirectory.get().asFile.path)
            commandLine(
                listOf("cargo", "ndk") + targets +
                    listOf("-P", platform.get().toString(), "-o", output.get().asFile.path) +
                    listOf("build", "--release", "--locked", "-p", "bridge-ffi", "--lib"),
            )
        }
    }
}

/** Generates the Kotlin code that calls the core. */
abstract class GenerateBindings : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations
    @get:Internal abstract val repository: DirectoryProperty
    @get:InputFiles abstract val sources: ConfigurableFileCollection
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction
    fun generate() {
        val library = "target/debug/" + System.mapLibraryName("bridge_ffi")
        exec.exec {
            workingDir = repository.get().asFile
            commandLine("cargo", "build", "--locked", "-p", "bridge-ffi", "--lib")
        }
        exec.exec {
            workingDir = repository.get().asFile
            commandLine(
                "cargo", "run", "--locked", "-p", "bridge-ffi", "--features", "bindgen",
                "--bin", "uniffi-bindgen", "--", "generate", "--library", library,
                "--language", "kotlin", "--no-format", "--out-dir", output.get().asFile.path,
            )
        }
    }
}

val buildCore = tasks.register<BuildCore>("buildCore") {
    repository = repositoryRoot
    abis = nativeAbis
    platform = minimumSdk
    ndkDirectory = androidComponents.sdkComponents.ndkDirectory
    output = layout.buildDirectory.dir("generated/core/jniLibs")
}

val generateBindings = tasks.register<GenerateBindings>("generateBindings") {
    repository = repositoryRoot
    sources.from(fileTree(repositoryRoot.resolve("crates/bridge-ffi")) { include("**/*.rs", "Cargo.toml") })
    output = layout.buildDirectory.dir("generated/core/kotlin")
}

androidComponents.onVariants { variant ->
    variant.sources.jniLibs?.addGeneratedSourceDirectory(buildCore, BuildCore::output)
    variant.sources.kotlin?.addGeneratedSourceDirectory(generateBindings, GenerateBindings::output)
}
