import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsPlugin
import com.google.gms.googleservices.GoogleServicesPlugin
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Properties
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(androidx.plugins.application)
    alias(kotlinx.plugins.android)
    alias(kotlinx.plugins.compose.compiler)
    alias(kotlinx.plugins.serialization)
    alias(kotlinx.plugins.parcelize)
    alias(libs.plugins.aboutlibraries.android)
    alias(libs.plugins.firebase.crashlytics) apply false
    alias(libs.plugins.google.services) apply false
}

// AboutLibraries fetches SPDX license texts over plain HTTP with no timeout,
// which can hang the build indefinitely on a bad network. License texts are
// optional metadata for the in-app "Open source licenses" screen.
aboutLibraries {
    offlineMode = true
}

// Crashlytics/Google Services are tied to the upstream project's own Firebase
// project (see app/src/standard/google-services.json — it only lists upstream's
// own eu.kanade.tachiyomi.* package names). Since this build uses a different
// applicationId (eu.kanade.tachiyomi.mod.*), those package names never match and
// processStandardDebugGoogleServices fails the build. Disabled for personal builds;
// re-enable and supply your own google-services.json if you want crash reporting.
// if (gradle.startParameter.taskRequests.toString().contains("standard", true)) {
//     apply<CrashlyticsPlugin>()
//     apply<GoogleServicesPlugin>()
// }

fun runCommand(command: String): String {
    // Tolerant runner: if the command fails (e.g. git is not installed, or this
    // is not a git checkout) we fall back to an empty string instead of failing
    // the whole build. This keeps the project buildable from a plain source zip.
    // ProcessBuilder is used directly because Gradle 9 removed Project.exec.
    return try {
        val process = ProcessBuilder(*command.split(" ").toTypedArray())
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor()
        output.trim()
    } catch (_: Exception) {
        ""
    }
}

// YomU 1.15: проход производительности — 5 патчей (см. AUDIT.md в корне комплекта).
// versionCode инкрементируется вместе с каждым выпуском, чтобы обновление ставилось поверх 1.14.
val _versionName = "1.0.2"
val betaCount by lazy {
    val betaTags = runCommand("git tag -l --sort=refname v${_versionName}-b*")

    if (betaTags.isNotEmpty()) {
        val betaTag = betaTags.split("\n").last().substringAfter("-b").toIntOrNull()
        ((betaTag ?: 0) + 1)
    } else {
        1
    }.toString()
}
val commitCount by lazy { runCommand("git rev-list --count HEAD").ifEmpty { "1" } }
val commitHash by lazy { runCommand("git rev-parse --short HEAD").ifEmpty { "release" } }
val buildTime: String by lazy {
    val df = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
    LocalDateTime.now(ZoneOffset.UTC).format(df)
}

val supportedAbis = setOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")

// YomU release signing.
// The shared signing folder is `X:\opencode\signing\yomu` (outside version control):
//     yomu.jks
//     keystore.properties (storeFile=yomu.jks, storePassword=..., keyAlias=yomu, keyPassword=...)
// Lookup order: `-PyomuSigningDir=...` / `YOMU_SIGNING_DIR`, then the project root and parent
// directories (`keystore.properties` or `signing/yomu/keystore.properties`).
// If absent, the release build falls back to the debug key so `assembleStandardRelease`
// still produces an installable APK.
fun findKeystoreProperties(): File? {
    val explicit = providers.gradleProperty("yomuSigningDir").orNull?.takeIf { it.isNotBlank() }
        ?: System.getenv("YOMU_SIGNING_DIR")?.takeIf { it.isNotBlank() }
    if (explicit != null) {
        val path = file(explicit)
        val candidate = if (path.isDirectory) File(path, "keystore.properties") else path
        if (candidate.exists()) return candidate
    }
    var dir: File? = rootProject.projectDir
    repeat(5) {
        val current = dir ?: return null
        val direct = File(current, "keystore.properties")
        if (direct.exists()) return direct
        val shared = File(current, "signing/yomu/keystore.properties")
        if (shared.exists()) return shared
        dir = current.parentFile
    }
    return null
}

val keystorePropsFile = findKeystoreProperties()
val keystoreProps = Properties().apply {
    if (keystorePropsFile != null) keystorePropsFile.inputStream().use { load(it) }
}
val keystoreFile = keystorePropsFile?.let { propsFile ->
    val raw = keystoreProps.getProperty("storeFile").orEmpty()
    val path = File(raw)
    if (path.isAbsolute) path else File(propsFile.parentFile, raw)
}

android {
    signingConfigs {
        create("yomu") {
            if (keystorePropsFile != null && keystoreFile != null && keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        // YomU: personal fork. `applicationId` is the install identity on the device and is
        // independent of `namespace` below (which stays eu.kanade.tachiyomi because it is the
        // R-class / source package — changing it would break the whole build).
        // Keep this value constant forever so future YomU builds update in place.
        applicationId = "app.yomu"
        versionCode = 3
        versionName = _versionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        multiDexEnabled = true

        buildConfigField("String", "COMMIT_COUNT", "\"${commitCount}\"")
        buildConfigField("String", "BETA_COUNT", "\"${betaCount}\"")
        buildConfigField("String", "COMMIT_SHA", "\"${commitHash}\"")
        buildConfigField("String", "BUILD_TIME", "\"${buildTime}\"")
        buildConfigField("Boolean", "INCLUDE_UPDATER", "true")
        buildConfigField("Boolean", "BETA", "false")
        buildConfigField("Boolean", "NIGHTLY", "false")

        ndk {
            abiFilters += supportedAbis
        }
        externalNativeBuild {
            cmake {
                this.arguments("-DHAVE_LIBJXL=FALSE")
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include(*supportedAbis.toTypedArray())
            isUniversalApk = true
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-d${commitCount}"
        }
        getByName("release") {
            signingConfig = if (keystorePropsFile != null && keystoreFile?.exists() == true) {
                signingConfigs.getByName("yomu")
            } else {
                signingConfigs.getByName("debug")
            }
            isShrinkResources = true
            isMinifyEnabled = true
            proguardFiles("proguard-android-optimize.txt", "proguard-rules.pro")
        }
        create("beta") {
            initWith(getByName("release"))
            buildConfigField("boolean", "BETA", "true")

            matchingFallbacks.add("release")
            versionNameSuffix = "-b${betaCount}"
        }
        create("nightly") {
            initWith(getByName("release"))
            buildConfigField("boolean", "BETA", "true")
            buildConfigField("boolean", "NIGHTLY", "true")

            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks.add("release")
            versionNameSuffix = "-r${commitCount}"
            applicationIdSuffix = ".nightly"
        }
    }

    buildFeatures {
        viewBinding = true
        compose = true
        // If you're here because there's not BuildConfig, build the app first, it'll generate it for you
        buildConfig = true

        // Disable some unused things
        aidl = false
        renderScript = false
        shaders = false
    }

    flavorDimensions.add("default")

    productFlavors {
        create("standard") {
            dimension = "default"
        }
        create("dev") {
            resourceConfigurations.clear()
            resourceConfigurations.add("en")
            dimension = "default"
        }
    }

    lint {
        disable.addAll(listOf("MissingTranslation", "ExtraTranslation"))
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            // okhttp 5.4.0 ships its side artifacts (logging-interceptor, okhttp-dnsoverhttps,
            // okhttp-brotli, okhttp-zstd) as multi-release jars, and every one of them carries the
            // same META-INF/versions/9/OSGI-INF/MANIFEST.MF. The merger refuses to pick a winner and
            // fails mergeStandardReleaseJavaResource. It is OSGi bundle metadata, which Android has
            // no use for, so dropping it is safe.
            excludes += "META-INF/versions/9/OSGI-INF/**"
        }
    }

    // Removes the Google-signed dependency-metadata blob from the APK/bundle.
    // Purely a size reduction; has no effect on runtime behavior.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    namespace = "eu.kanade.tachiyomi"
}

dependencies {
    implementation(projects.core)
    implementation(projects.data)
    implementation(projects.domain)
    implementation(projects.i18n)
    implementation(projects.presentation.core)
    implementation(projects.source.api)

    // Compose
    implementation(platform(compose.bom))
    implementation(compose.bundles.compose)
    debugImplementation(compose.ui.tooling)
    implementation(libs.material.kolor)
    implementation(compose.webview)

    implementation(libs.flexbox)

    implementation(libs.material)
    implementation(libs.konfetti.xml)

    // Android X libraries
    implementation(androidx.bundles.androidx)

    implementation(platform(libs.firebase))

    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)

    // ReactiveX
    implementation(libs.rxandroid)
    implementation(libs.rxjava)
    implementation(libs.rxrelay)

    // Chucker
    debugImplementation(libs.chucker.library)
    releaseImplementation(libs.chucker.library.no.op)
    "nightlyImplementation"(libs.chucker.library.no.op)
    "betaImplementation"(libs.chucker.library.no.op)

    implementation(kotlin("reflect", version = kotlinx.versions.kotlin.get()))

    // JSON
    implementation(kotlinx.bundles.serialization)

    // JavaScript engine
    implementation(libs.quickjs.android)

    // Disk
    implementation(libs.disklrucache)

    // HTML parser
    implementation(libs.jsoup)

    implementation(libs.play.services.gcm)

    // Database
    implementation(libs.sqlite.android)
    implementation(libs.bundles.sqlite)

    // Model View Presenter
    implementation(libs.conductor)
    implementation(libs.conductor.support.preference)

    // Image library
    implementation(platform(libs.coil3.bom))
    implementation(libs.bundles.coil)
    implementation(libs.subsamplingscaleimageview) {  // modified
        exclude(module = "image-decoder")
    }
    implementation(libs.image.decoder)

    // Sort
    implementation(libs.java.nat.sort)

    implementation(libs.aboutlibraries)

    // UI
    implementation(libs.fastadapter)
    implementation(libs.fastadapter.extensions.binding)
    implementation(libs.flexible.adapter)
    implementation(libs.flexible.adapter.ui)
    implementation(libs.viewstatepageradapter)
    implementation(libs.slice)
    implementation(libs.markwon)

    implementation(libs.photoview)
    implementation(libs.directionalviewpager)
    implementation(libs.viewtooltip)
    implementation(libs.taptargetview)

    // Navigation
    implementation(libs.bundles.voyager)

    // Shizuku
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    implementation(kotlin("stdlib"))

    implementation(platform(kotlinx.coroutines.bom))
    implementation(kotlinx.bundles.coroutines)

    // TLS 1.3 support for Android < 10
    implementation(libs.conscrypt)

    // Android Chart
    implementation(libs.mpandroidchart)

    implementation(kotlinx.immutable)

    // Tests
    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.bundles.test.runtime)
    androidTestImplementation(libs.bundles.test.android)
    testImplementation(kotlinx.coroutines.test)

    // For detecting memory leaks
    // REF: https://square.github.io/leakcanary/
    debugImplementation(libs.leakcanary.android)
    implementation(libs.leakcanary.plumber)
}

tasks {
    // See https://kotlinlang.org/docs/reference/experimental.html#experimental-status-of-experimental-api(-markers)
    withType<KotlinCompile> {
        compilerOptions.freeCompilerArgs.addAll(
            // context receivers were removed in Kotlin 2.4; the code now uses context parameters
            "-opt-in=kotlin.RequiresOptIn",
            "-opt-in=kotlin.ExperimentalStdlibApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            // "-opt-in=androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi",
            "-opt-in=coil3.annotation.ExperimentalCoilApi",
            // "-opt-in=com.google.accompanist.permissions.ExperimentalPermissionsApi",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.coroutines.FlowPreview",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.coroutines.InternalCoroutinesApi",
            "-opt-in=kotlinx.serialization.ExperimentalSerializationApi",
        )

        if (project.findProperty("tachiyomi.enableComposeCompilerMetrics") == "true") {
            compilerOptions.freeCompilerArgs.addAll(
                "-P",
                "plugin:androidx.compose.compiler.plugins.kotlin:reportsDestination=" +
                    (project.layout.buildDirectory.asFile.orNull?.absolutePath ?: "/tmp/yomu") + "/compose_metrics",
            )
            compilerOptions.freeCompilerArgs.addAll(
                "-P",
                "plugin:androidx.compose.compiler.plugins.kotlin:metricsDestination=" +
                        (project.layout.buildDirectory.asFile.orNull?.absolutePath ?: "/tmp/yomu") + "/compose_metrics",
            )
        }
    }

    // Duplicating Hebrew string assets due to some locale code issues on different devices
    val copyHebrewStrings = task("copyHebrewStrings", type = Copy::class) {
        from("./src/main/res/values-he")
        into("./src/main/res/values-iw")
        include("**/*")
    }

    preBuild {
        dependsOn(
            // formatKotlin,
            copyHebrewStrings,
        )
    }
}
