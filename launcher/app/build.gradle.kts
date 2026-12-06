import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing key lives outside the repository.
val keyPropsFile = file(
    System.getenv("TWILIGHT_KEY_PROPERTIES")
        ?: "${System.getProperty("user.home")}/.android/twilight-keystore.properties"
)
val keyProps = Properties()
val haveReleaseKey = keyPropsFile.isFile
if (haveReleaseKey) {
    keyPropsFile.inputStream().use { keyProps.load(it) }
} else {
    logger.warn("WARNING: ${keyPropsFile.path} not found; release is signed with the debug key")
}

android {
    namespace = "dev.sakwala.twilight"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.sakwala.twilight"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        if (haveReleaseKey) {
            create("release") {
                storeFile = file(keyProps.getProperty("storeFile"))
                storePassword = keyProps.getProperty("storePassword")
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (haveReleaseKey) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = true
    }
}

// -PtvConfig=<path to a config.json> (examples/<tv>/config.json) puts that file into the APK as the asset tv.json,
// read once by tv/TvOptions.kt. Generated under build/, never into src/; without the property there is no asset.
abstract class TvConfigAsset : DefaultTask() {
    @get:InputFile
    abstract val source: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        source.get().asFile.copyTo(File(out, "tv.json"), overwrite = true)
    }
}

val tvConfig: String? = providers.gradleProperty("tvConfig").orNull?.takeIf { it.isNotBlank() }
if (tvConfig != null) {
    val tvConfigFile = file(tvConfig)
    require(tvConfigFile.isFile && tvConfigFile.canRead()) { "tvConfig=$tvConfig is not a readable file" }
    val tvConfigAsset = tasks.register<TvConfigAsset>("tvConfigAsset") {
        source.set(tvConfigFile)
        outputDir.set(layout.buildDirectory.dir("generated/tvConfig/assets"))
    }
    androidComponents {
        onVariants { variant ->
            variant.sources.assets?.addGeneratedSourceDirectory(tvConfigAsset, TvConfigAsset::outputDir)
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    testImplementation("junit:junit:4.13.2")
}
