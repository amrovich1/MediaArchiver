plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}


// Readex Pro identity font: embedded into the APK/AAB at build time from the
// official google/fonts repository, pinned to a commit and verified by SHA-256
// so the shipped font is exactly the identity font (variable wght 400-700).
// The OFL license ships in assets/licenses/readex_pro_ofl.txt.
val readexResDir = layout.buildDirectory.dir("generated/readexRes")
val readexAssetsDir = layout.buildDirectory.dir("generated/readexAssets")
val downloadReadexPro by tasks.registering {
    val resOut = readexResDir
    val assetsOut = readexAssetsDir
    outputs.dir(resOut)
    outputs.dir(assetsOut)
    doLast {
        val base = "https://raw.githubusercontent.com/google/fonts/ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl/readexpro/"
        val files = listOf(
            Triple(base + "ReadexPro%5BHEXP%2Cwght%5D.ttf",
                resOut.get().file("font/readex_pro.ttf").asFile,
                "268bba7e1e8f3b14d798b3fb0e40ebaa3fc39308c9ac0020e2faf6df181cc30e"),
            Triple(base + "OFL.txt",
                assetsOut.get().file("licenses/readex_pro_ofl.txt").asFile,
                "b41267a3903a45955f77b44596e080480c577fb7221df59672d0bc8cd8cd4b6f")
        )
        for ((url, dest, expectedSha) in files) {
            dest.parentFile.mkdirs()
            val bytes = java.net.URI(url).toURL().openStream().use { it.readBytes() }
            val sha = java.security.MessageDigest.getInstance("SHA-256")
                .digest(bytes).joinToString("") { "%02x".format(it) }
            check(sha == expectedSha) { "Readex Pro download hash mismatch for $url: $sha" }
            dest.writeBytes(bytes)
        }
    }
}
tasks.named("preBuild") { dependsOn(downloadReadexPro) }
// Generated font res/assets must exist before any resource/asset task runs;
// srcDir(Provider) alone does not create a task dependency.
tasks.configureEach {
    if (name.contains("Resources") || name.contains("Assets") || name.startsWith("lint")) {
        dependsOn(downloadReadexPro)
    }
}

android {
    namespace = "com.mediaarchiver"
    sourceSets {
        getByName("main") {
            res.srcDir(readexResDir)
            assets.srcDir(readexAssetsDir)
        }
    }
    compileSdk = 36

    val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()

    defaultConfig {
        applicationId = "com.mediaarchiver"
        minSdk = 29
        targetSdk = 36
        versionCode = ciRunNumber ?: 3
        versionName = if (ciRunNumber != null) "2.1.$ciRunNumber" else "2.1.0"
        buildConfigField("String", "GITHUB_REPO", "\"amrovich1/MediaArchiver\"")
        val googleWebClientId = (System.getenv("GOOGLE_WEB_CLIENT_ID") ?: "").replace("\"", "\\\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "IS_PLAY_EDITION", "true")
            buildConfigField("boolean", "ENABLE_YTDLP", "false")
            buildConfigField("boolean", "ENABLE_SELF_UPDATER", "false")
            buildConfigField("boolean", "ENABLE_SOCIAL_RESOLVERS", "false")
        }
        create("full") {
            dimension = "distribution"
            buildConfigField("boolean", "IS_PLAY_EDITION", "false")
            buildConfigField("boolean", "ENABLE_YTDLP", "true")
            buildConfigField("boolean", "ENABLE_SELF_UPDATER", "true")
            buildConfigField("boolean", "ENABLE_SOCIAL_RESOLVERS", "true")
        }
    }

    splits {
        abi {
            val reqTasks = gradle.startParameter.taskNames
            isEnable = reqTasks.any {
                it.contains("assemble", ignoreCase = true) &&
                    it.contains("Release", ignoreCase = true) &&
                    !it.contains("bundle", ignoreCase = true) &&
                    !it.contains("Play", ignoreCase = true)
            }
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val ciKeystore = file("contentslayer.jks")
            val ciPass = System.getenv("KS_PASS")
            if (ciKeystore.exists() && !ciPass.isNullOrEmpty()) {
                storeFile = ciKeystore
                storePassword = ciPass
                keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "contentslayer"
                keyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: ciPass
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debugConfig")
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val ciKeystore = file("contentslayer.jks")
            val ciPass = System.getenv("KS_PASS")
            if (ciKeystore.exists() && !ciPass.isNullOrEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            )
        }
    }
}

dependencies {
    val ytdl = "0.18.1"
    "fullImplementation"("io.github.junkfood02.youtubedl-android:library:$ytdl")
    "fullImplementation"("io.github.junkfood02.youtubedl-android:ffmpeg:$ytdl")

    "playImplementation"("com.android.billingclient:billing-ktx:8.0.0")

    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-window-size-class")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    implementation("androidx.navigation:navigation-compose:2.8.9")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    implementation("androidx.datastore:datastore-preferences:1.1.4")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("commons-net:commons-net:3.11.1")
    implementation("com.github.mwiede:jsch:0.2.21")
    implementation("com.hierynomus:smbj:0.13.0")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation("org.tukaani:xz:1.10")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.webkit:webkit:1.18.0")

    val libtorrentVersion = "2.1.0-39"
    implementation("org.libtorrent4j:libtorrent4j:$libtorrentVersion")
    implementation("org.libtorrent4j:libtorrent4j-android-arm64:$libtorrentVersion")
    implementation("org.libtorrent4j:libtorrent4j-android-arm:$libtorrentVersion")
    implementation("org.libtorrent4j:libtorrent4j-android-x86_64:$libtorrentVersion")

    val media3Version = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media3:media3-transformer:$media3Version")
    implementation("androidx.media3:media3-effect:$media3Version")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("com.google.crypto.tink:tink-android:1.15.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-collections-immutable:0.3.8")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.room:room-testing:$roomVersion")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.json:json:20240303")
}
