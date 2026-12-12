import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.aboutlibraries.android)
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

val discordApplicationId =
    (
        localProperties.getProperty("DISCORD_APPLICATION_ID")
            ?: System.getenv("DISCORD_APPLICATION_ID")
            ?: "1165706613961789445"
        ).trim()
val discordApplicationIdLong = discordApplicationId.toLongOrNull() ?: 1165706613961789445L
val discordRedirectScheme = "discord-$discordApplicationId"
val releaseKeystoreFile = file("keystore/release.keystore")
val releaseStorePassword =
    localProperties.getProperty("STORE_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: System.getenv("STORE_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKeyAlias =
    localProperties.getProperty("KEY_ALIAS")?.takeIf { it.isNotBlank() }
        ?: System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
val releaseKeyPassword =
    localProperties.getProperty("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
val hasReleaseSigningConfig =
    releaseKeystoreFile.isFile &&
        releaseStorePassword != null &&
        releaseKeyAlias != null &&
        releaseKeyPassword != null

// Settings search index is derived from the settings screens at build time, so a newly
// added preference becomes searchable without touching a second list.
val generateSettingsSearchIndex =
    tasks.register<SettingsSearchIndexTask>("generateSettingsSearchIndex") {
        settingsSourceDirectory.set(
            rootProject.layout.projectDirectory.dir(
                "app/src/main/kotlin/moe/rukamori/archivetune/ui/screens/settings",
            ),
        )
        navigationSourceFile.set(
            rootProject.layout.projectDirectory.file(
                "app/src/main/kotlin/moe/rukamori/archivetune/ui/screens/NavigationBuilder.kt",
            ),
        )
        // The hub builds its own conditional list (BuildConfig, permissions, Android version).
        excludedScreenFunctions.set(listOf("SettingsScreen"))
        outputDirectory.set(layout.buildDirectory.dir("generated/settingsSearchIndex/kotlin"))
    }

android {
    namespace = "moe.rukamori.archivetune"
    compileSdk = 37


    defaultConfig {
    applicationId = "com.jusdots.jusplayer"
        minSdk = 26
        targetSdk = 37
        versionCode = 144
        versionName = "15.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        // ponytail: app-level API keys only; missing/blank = feature disabled (never a user secret).
        // Baked into BuildConfig by design — Together/Extractor paths already treat blank as disabled.
        val lastfmApiKey =
            localProperties.getProperty("LASTFM_API_KEY")
                ?: System.getenv("LASTFM_API_KEY")
                ?: ""
        val lastfmSecret =
            localProperties.getProperty("LASTFM_SECRET")
                ?: System.getenv("LASTFM_SECRET")
                ?: ""
        buildConfigField("String", "LASTFM_API_KEY", "\"$lastfmApiKey\"")
        buildConfigField("String", "LASTFM_SECRET", "\"$lastfmSecret\"")

        val togetherBearerToken =
            localProperties.getProperty("TOGETHER_BEARER_TOKEN")
                ?: System.getenv("TOGETHER_BEARER_TOKEN")
                ?: ""
        buildConfigField("String", "TOGETHER_BEARER_TOKEN", "\"$togetherBearerToken\"")

        val canvasBearerToken =
            localProperties.getProperty("CANVAS_BEARER_TOKEN")
                ?: System.getenv("CANVAS_BEARER_TOKEN")
                ?: ""
        buildConfigField("String", "CANVAS_BEARER_TOKEN", "\"$canvasBearerToken\"")

        val extractorBearer =
            localProperties.getProperty("EXTRACTOR_BEARER")
                ?: System.getenv("EXTRACTOR_BEARER")
                ?: ""
        buildConfigField("String", "EXTRACTOR_BEARER", "\"$extractorBearer\"")

        val nightlyBuildHash =
            (
                localProperties.getProperty("NIGHTLY_BUILD_HASH")
                    ?: System.getenv("NIGHTLY_BUILD_HASH")
                    ?: ""
                ).trim()
        buildConfigField("String", "NIGHTLY_BUILD_HASH", "\"$nightlyBuildHash\"")
        buildConfigField("String", "DISTRIBUTION", "\"gms\"")
        buildConfigField("boolean", "UPDATER_AVAILABLE", "true")
    }

    flavorDimensions += listOf("distribution", "device", "abi")
    productFlavors {
        create("gms") {
            dimension = "distribution"
            isDefault = true
            buildConfigField("String", "DISTRIBUTION", "\"gms\"")
            buildConfigField("boolean", "UPDATER_AVAILABLE", "true")
            buildConfigField("String", "DISCORD_APPLICATION_ID", "\"$discordApplicationId\"")
            buildConfigField("long", "DISCORD_APPLICATION_ID_LONG", "${discordApplicationIdLong}L")
            buildConfigField("String", "DISCORD_REDIRECT_SCHEME", "\"$discordRedirectScheme\"")
            manifestPlaceholders["discordRedirectScheme"] = discordRedirectScheme
        }
        create("foss") {
            dimension = "distribution"
            buildConfigField("String", "DISTRIBUTION", "\"foss\"")
            buildConfigField("boolean", "UPDATER_AVAILABLE", "true")
            buildConfigField("String", "DISCORD_APPLICATION_ID", "\"$discordApplicationId\"")
            buildConfigField("long", "DISCORD_APPLICATION_ID_LONG", "${discordApplicationIdLong}L")
            buildConfigField("String", "DISCORD_REDIRECT_SCHEME", "\"$discordRedirectScheme\"")
            manifestPlaceholders["discordRedirectScheme"] = discordRedirectScheme
        }
        create("mobile") {
            dimension = "device"
            buildConfigField("String", "DEVICE", "\"mobile\"")
        }
        create("tv") {
            dimension = "device"
            buildConfigField("String", "DEVICE", "\"tv\"")
        }
        create("wear") {
            dimension = "device"
            buildConfigField("String", "DEVICE", "\"wear\"")
        }
        create("universal") {
            dimension = "abi"
            ndk {
                abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            }
            buildConfigField("String", "ARCHITECTURE", "\"universal\"")
        }
        create("arm64") {
            dimension = "abi"
            ndk { abiFilters += "arm64-v8a" }
            buildConfigField("String", "ARCHITECTURE", "\"arm64\"")
        }
        create("armeabi") {
            dimension = "abi"
            ndk { abiFilters += "armeabi-v7a" }
            buildConfigField("String", "ARCHITECTURE", "\"armeabi\"")
        }
        create("x86") {
            dimension = "abi"
            ndk { abiFilters += "x86" }
            buildConfigField("String", "ARCHITECTURE", "\"x86\"")
        }
        create("x86_64") {
            dimension = "abi"
            ndk { abiFilters += "x86_64" }
            buildConfigField("String", "ARCHITECTURE", "\"x86_64\"")
        }
    }

    signingConfigs {
        // CI passes a stable debug key via DEBUG_KEYSTORE_PATH so every debug APK keeps one
        // signature (AGP otherwise generates a throwaway key per runner). Unset locally →
        // AGP's default ~/.android/debug.keystore.
        System.getenv("DEBUG_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }?.let { debugKeystorePath ->
            create("stableDebug") {
                storeFile = file(debugKeystorePath)
                storePassword = System.getenv("DEBUG_KEYSTORE_STORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("DEBUG_KEYSTORE_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("DEBUG_KEYSTORE_KEY_PASSWORD") ?: "android"
            }
        }
        create("release") {
            // P0 hardening: release MUST use real keystore, never silently fall back to debug.
            // Lazy: allow `./gradlew help` / debug builds to configure without keystore.
            // Hard fail only when a Release task is in the task graph.
            val keystoreFile = file("keystore/release.keystore")
            val isReleaseTask = gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }
            if (!keystoreFile.isFile) {
                if (isReleaseTask) {
                    throw GradleException(
                        "Release keystore missing: ${keystoreFile.absolutePath}. " +
                            "Add GitHub secret RELEASE_KEYSTORE_BASE64 (base64 of keystore) — CI decodes it before any Gradle invocation. " +
                            "Local: place real keystore at app/keystore/release.keystore. " +
                            "Refusing to sign release with debug keystore."
                    )
                } else {
                    logger.warn("Release keystore missing (${keystoreFile.path}) — not building Release, using placeholder to allow help/debug.")
                    storeFile = keystoreFile // placeholder, won't be used unless Release task
                    storePassword = "missing"
                    keyAlias = "missing"
                    keyPassword = "missing"
                    return@create
                }
            }
            val storePass: String? =
                System.getenv("RELEASE_KEYSTORE_PASSWORD")
                    ?: System.getenv("STORE_PASSWORD")
                    ?: System.getenv("KEYSTORE_PASSWORD")
                    ?: (project.findProperty("RELEASE_KEYSTORE_PASSWORD") as String?)
                    ?: localProperties.getProperty("RELEASE_KEYSTORE_PASSWORD")
                    ?: localProperties.getProperty("STORE_PASSWORD")
                    ?: localProperties.getProperty("KEYSTORE_PASSWORD")
            val alias: String? =
                System.getenv("RELEASE_KEY_ALIAS")
                    ?: System.getenv("KEY_ALIAS")
                    ?: (project.findProperty("RELEASE_KEY_ALIAS") as String?)
                    ?: localProperties.getProperty("RELEASE_KEY_ALIAS")
                    ?: localProperties.getProperty("KEY_ALIAS")
            val keyPass: String? =
                System.getenv("RELEASE_KEY_PASSWORD")
                    ?: System.getenv("KEY_PASSWORD")
                    ?: (project.findProperty("RELEASE_KEY_PASSWORD") as String?)
                    ?: localProperties.getProperty("RELEASE_KEY_PASSWORD")
                    ?: localProperties.getProperty("KEY_PASSWORD")
            if (storePass.isNullOrBlank() || alias.isNullOrBlank() || keyPass.isNullOrBlank()) {
                if (isReleaseTask) {
                    throw GradleException(
                        "Release keystore present but credentials missing: set RELEASE_KEYSTORE_PASSWORD, " +
                            "RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD (or aliases STORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD) " +
                            "via env / Gradle property / local.properties. Found storePass=${if (storePass.isNullOrBlank()) "MISSING" else "***"}, alias=${alias ?: "MISSING"}, keyPass=${if (keyPass.isNullOrBlank()) "MISSING" else "***"}"
                    )
                } else {
                    logger.warn("Release keystore creds missing but not building Release — placeholder.")
                    storeFile = keystoreFile
                    storePassword = storePass?.ifBlank { "missing" } ?: "missing"
                    keyAlias = alias?.ifBlank { "missing" } ?: "missing"
                    keyPassword = keyPass?.ifBlank { "missing" } ?: "missing"
                    return@create
                }
            }
            storeFile = keystoreFile
            storePassword = storePass
            keyAlias = alias
            keyPassword = keyPass
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
            if (signingConfigs.findByName("stableDebug") != null) {
                signingConfig = signingConfigs.getByName("stableDebug")
            }
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = false
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
        prefab = true
    }

    // Essentia rebuild path (opt-in, zero impact until prebuilts land):
    // drop Essentia Android headers + per-ABI libessentia.so into
    // app/src/main/cpp/third_party/essentia/{include,lib/<abi>}, then delete
    // the matching app/src/main/jniLibs/<abi>/libessentia_jni.so blob so the
    // source build is the single provider of that .so. ABIs without a
    // prebuilt compile the stub (JVM fallback) — see cpp/CMakeLists.txt.
    if (file("src/main/cpp/third_party/essentia").isDirectory) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
            }
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        lintConfig = file("lint.xml")
        warningsAsErrors = false
        abortOnError = false
        checkDependencies = false
    }

    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
            keepDebugSymbols += listOf(
                "**/libandroidx.graphics.path.so",
                "**/libdatastore_shared_counter.so"
            )
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/NOTICE.md"
            excludes += "META-INF/CONTRIBUTORS.md"
            excludes += "META-INF/LICENSE.md"
        }
    }

}

kotlin {
    jvmToolchain(21)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.guava)
    implementation(libs.coroutines.guava)
    implementation(libs.concurrent.futures)

    implementation(libs.activity)
    implementation(libs.navigation)
    implementation(libs.hilt.navigation)
    implementation(libs.datastore)
    implementation(libs.work.runtime)
    implementation("androidx.browser:browser:1.10.0")

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.util)
    compileOnly("androidx.compose.ui:ui-tooling-preview:${libs.versions.compose.get()}")
    debugImplementation("androidx.compose.ui:ui-tooling-preview:${libs.versions.compose.get()}")
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.animation)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.reorderable)

    implementation(libs.viewmodel)
    implementation(libs.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    implementation(libs.material3)
    implementation(libs.palette)
    // Compose for TV (BitChord TV UI port)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.tv.foundation)
    implementation(libs.androidx.leanback)
    // Wear OS UI (wear flavor only, mirrors the tv flavor above)
    add("wearImplementation", libs.wear.compose.material3)
    add("wearImplementation", libs.wear.compose.foundation)
    add("wearImplementation", libs.wear.compose.navigation)
    add("wearImplementation", libs.wear.platform)
    add("wearImplementation", libs.play.services.wearable)
    implementation(libs.androidsvg)
    implementation(libs.aboutlibraries.core)
    implementation(libs.markwon.core)
    implementation(libs.markwon.ext.strikethrough)
    implementation(libs.markwon.ext.tables)
    implementation(libs.markwon.ext.tasklist)
    implementation(libs.markwon.html)
    implementation(libs.markwon.image)
    implementation(libs.markwon.linkify)
    implementation(libs.markwon.simple.ext)

    implementation(libs.coil)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)
    // ponytail: ships hand-written baseline-prof.txt on API <33 (AGP embeds it on 33+).
    implementation(libs.profileinstaller)

    implementation(libs.shimmer)

    // Glance Widget support
    implementation("androidx.glance:glance:1.1.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")

    implementation(libs.media3)
    implementation("androidx.media3:media3-exoplayer-hls:${libs.versions.media3.get()}")
    implementation(libs.media3.session)
    implementation(libs.media3.okhttp)
    implementation("androidx.media3:media3-ui:${libs.versions.media3.get()}")
    implementation("androidx.media3:media3-ui-compose:${libs.versions.media3.get()}")
    add("gmsImplementation", libs.media3.cast)
    add("gmsImplementation", libs.mediarouter)
    add("gmsImplementation", libs.play.services.wearable)
    implementation(libs.squigglyslider)

    implementation(libs.room.runtime)
    implementation(libs.kuromoji.ipadic)
    ksp(libs.room.compiler)
    implementation(libs.room.ktx)

    implementation(libs.apache.lang3)

    implementation(libs.hilt)
    implementation(libs.re2j)
    annotationProcessor(libs.kotlin.metadata.jvm)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)

    if (rootProject.file("core/build.gradle.kts").isFile) {
        implementation(project(":core"))
    }
    if (rootProject.file("lyrics/kugou/build.gradle.kts").isFile) {
        implementation(project(":lyrics:kugou"))
    }
    if (rootProject.file("lyrics/lrclib/build.gradle.kts").isFile) {
        implementation(project(":lyrics:lrclib"))
    }
    if (rootProject.file("lyrics/simpmusic/build.gradle.kts").isFile) {
        implementation(project(":lyrics:simpmusic"))
    }
    if (rootProject.file("lyrics/paxsenix/build.gradle.kts").isFile) {
        implementation(project(":lyrics:paxsenix"))
    }
    if (rootProject.file("lyrics/betterlyrics/build.gradle.kts").isFile) {
        implementation(project(":lyrics:betterlyrics"))
    }
    if (rootProject.file("lyrics/unison/build.gradle.kts").isFile) {
        implementation(project(":lyrics:unison"))
    }
    if (rootProject.file("lyrics/youlyplus/build.gradle.kts").isFile) {
        implementation(project(":lyrics:youlyplus"))
    }
    implementation(project(":lastfm"))
    implementation(project(":canvas"))
    implementation(project(":shazamkit"))
    implementation(project(":spotifycore"))
    if (rootProject.file("moriextractor/build.gradle.kts").isFile) {
        implementation(project(":moriextractor"))
    }
    if (rootProject.file("morideobfuscator/build.gradle.kts").isFile) {
        implementation(project(":morideobfuscator"))
    }
    implementation("com.materialkolor:material-kolor:5.0.0-alpha07")

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.websockets)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.server.content.negotiation)

    // ponytail: desugaring dep removed — flag is false and minSdk 26 covers java.time/stream natively
    implementation(libs.timber)
    testImplementation(libs.junit)
    testImplementation(libs.turbine)
    implementation(libs.translator)
    implementation("androidx.lifecycle:lifecycle-process:2.11.0")
    implementation("androidx.compose.material3.adaptive:adaptive:1.3.0-rc01")
    implementation(libs.accompanist.lyrics.ui)
    implementation(libs.accompanist.lyrics.core)

    implementation("org.json:json:20240303")
    // ponytail: explicit pinned blob — was fileTree("libs") pulling any dropped jar/aar into release
    implementation(files("libs/glyph-matrix-sdk-2_0.aar"))
    implementation("com.github.wendykierp:JTransforms:3.1")

    implementation("com.github.shubh72010.JusPlayer-Engine:engine-api:v1.6.0")
    implementation("com.github.shubh72010.JusPlayer-Engine:engine-provider-newpipe:v1.6.0") {
        exclude(group = "com.github.shubh72010.JusPlayer-Engine", module = "extractor")
    }
    implementation("com.github.shubh72010.JusPlayer-Engine:engine-provider-api:v1.6.0")
    implementation("com.github.shubh72010.JusPlayer-Engine:engine-model:v1.6.0")
}

androidComponents {
    onVariants(selector().all()) { variant ->
        val capitalizedVariantName =
            variant.name.replaceFirstChar { character ->
                if (character.isLowerCase()) character.titlecase() else character.toString()
            }
        val generateIconPack =
            tasks.register<GenerateIconPackTask>("generate${capitalizedVariantName}IconPack") {
                metadataFile.set(rootProject.layout.projectDirectory.file("IconPack/metadata.json"))
                svgDirectory.set(rootProject.layout.projectDirectory.dir("IconPack/svg"))
                applicationId.set(variant.applicationId)
                // Wear variants launch the watch activity; every other variant keeps the phone entry point.
                targetActivityClassName.set(
                    if (variant.name.contains("wear", ignoreCase = true)) {
                        "moe.rukamori.archivetune.WearActivity"
                    } else {
                        "moe.rukamori.archivetune.MainActivity"
                    },
                )
                resourceOutputDirectory.set(
                    layout.buildDirectory.dir("generated/iconPack/${variant.name}/res"),
                )
                assetOutputDirectory.set(
                    layout.buildDirectory.dir("generated/iconPack/${variant.name}/assets"),
                )
                manifestOutputFile.set(
                    layout.buildDirectory.file(
                        "generated/iconPack/${variant.name}/AndroidManifest.xml",
                    ),
                )
            }

        variant.sources.res?.addGeneratedSourceDirectory(
            generateIconPack,
            GenerateIconPackTask::resourceOutputDirectory,
        )
        variant.sources.assets?.addGeneratedSourceDirectory(
            generateIconPack,
            GenerateIconPackTask::assetOutputDirectory,
        )
        variant.sources.manifests.addGeneratedManifestFile(
            generateIconPack,
            GenerateIconPackTask::manifestOutputFile,
        )
        // Content is variant-independent, so one task feeds every variant.
        variant.sources.kotlin?.addGeneratedSourceDirectory(
            generateSettingsSearchIndex,
            SettingsSearchIndexTask::outputDirectory,
        )
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn"
        )
        // ponytail: warnings visible — was suppressWarnings=true hiding Kotlin warnings in every build
        suppressWarnings.set(false)
    }
}

configurations.configureEach {
    resolutionStrategy.force(
        "androidx.compose.runtime:runtime:${libs.versions.compose.get()}",
        "androidx.compose.foundation:foundation:${libs.versions.compose.get()}",
        "androidx.compose.ui:ui:${libs.versions.compose.get()}",
        "androidx.compose.ui:ui-util:${libs.versions.compose.get()}",
        "androidx.compose.ui:ui-tooling:${libs.versions.compose.get()}",
        "androidx.compose.animation:animation-graphics:${libs.versions.compose.get()}",
        "org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlinMetadata.get()}",
    )
}
