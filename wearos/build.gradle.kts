import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "moe.rukamori.archivetune.wear"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.jusdots.jusplayer"
        minSdk = 26
        targetSdk = 36
        versionCode = 143
        versionName = "15.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            kotlin.directories.add("protocol")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/NOTICE.md"
            excludes += "META-INF/CONTRIBUTORS.md"
            excludes += "META-INF/LICENSE.md"
        }
    }

    lint {
        warningsAsErrors = false
        abortOnError = false
        checkDependencies = false
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation(libs.activity)
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.animation)
    implementation(libs.compose.material.icons.extended)

    val wearComposeVersion = "1.6.2"
    implementation("androidx.wear.compose:compose-material3:$wearComposeVersion")
    implementation("androidx.wear.compose:compose-foundation:$wearComposeVersion")
    implementation("androidx.wear.compose:compose-navigation:$wearComposeVersion")

    implementation("androidx.wear:wear:1.4.0")
    implementation("androidx.wear:wear-ongoing:1.1.1")
    implementation("androidx.wear:wear-input:1.2.0")

    implementation("com.google.android.gms:play-services-wearable:20.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation(libs.coroutines.guava)

    implementation(libs.media3)
    implementation(libs.media3.session)
    implementation(libs.media3.okhttp)

    implementation(libs.coil)
    implementation(libs.coil.network.okhttp)
    implementation(libs.palette)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Standalone mode engine (YouTube Music search + stream extraction via NewPipeProvider)
    implementation("com.github.shubh72010.JusPlayer-Engine:engine-api:v1.6.0")
    implementation("com.github.shubh72010.JusPlayer-Engine:engine-provider-newpipe:v1.6.0") {
        exclude(group = "com.github.shubh72010.JusPlayer-Engine", module = "extractor")
    }
    implementation("com.github.shubh72010.JusPlayer-Engine:engine-provider-api:v1.6.0")
    implementation("com.github.shubh72010.JusPlayer-Engine:engine-model:v1.6.0")
    implementation(libs.newpipe.extractor)

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
}
