// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signing = Properties().apply {
    val f = rootProject.file("keys/signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val appName = providers.gradleProperty("app.name").get()
val appId = providers.gradleProperty("app.id").get()

// The official app must only ever be signed with its own key, or phones would refuse the next update. Any other key stops the build.
val official = "1819DAD9BF53FDE079A71B1E484CA0725CEAEE70196AF3567A8DA5EC7C18B4DB"
if (signing.isNotEmpty() && appId == "uk.jj.delistme") {
    val store = KeyStore.getInstance(rootProject.file(signing.getProperty("storeFile")), signing.getProperty("storePassword").toCharArray())
    val found = MessageDigest.getInstance("SHA-256").digest(store.getCertificate(signing.getProperty("keyAlias")).encoded).joinToString("") { "%02X".format(it) }
    check(found == official) { "This isn't the official Delist Me key. Use delistme-release.jks from Drive." }
}

android {
    namespace = "uk.jj.removal"
    compileSdk = 36

    defaultConfig {
        applicationId = appId
        minSdk = 29
        targetSdk = 35
        versionCode = 3
        versionName = "1.0.2"
        resValue("string", "app_name", appName)
        resourceConfigurations += listOf("en", "de", "es", "fr", "in", "it", "pt-rBR", "ru", "tr", "hi", "b+zh+Hans")
    }

    signingConfigs {
        create("release") {
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = false
            enableV4Signing = false
            if (signing.isNotEmpty()) {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signing.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
        }
        // Private test builds: same code as release, but a separate app ID and a throwaway key,
        // so a test copy can never be mistaken for, or block, the official app.
        create("preview") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".test"
            versionNameSuffix = "-test"
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true; resValues = true }

    packaging {
        resources { excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version", "/kotlin/**", "DebugProbesKt.bin") }
    }
    dependenciesInfo { includeInApk = false; includeInBundle = false }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
                it.systemProperty("robolectric.dependency.repo.id", "gcs")
                it.systemProperty("shots.dir", rootProject.file("build/shots").absolutePath)
                it.maxHeapSize = "3g"; it.setForkEvery(1) // a fresh start for each test class, so one can't upset the next
                it.jvmArgs("--add-opens=java.base/java.net=ALL-UNNAMED")
                if (!it.name.contains("Debug")) it.exclude("**/ShotsTest*")
            }
        }
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    testImplementation("junit:junit:4.13.2")
    testImplementation(bom)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.6.1")
    // A real mail server that runs only inside the tests.
    testImplementation("com.icegreen:greenmail:2.1.3")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
