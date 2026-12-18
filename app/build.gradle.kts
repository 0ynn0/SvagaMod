import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.navigation.safeargs)
    alias(libs.plugins.apollo)
}

kotlin {
    jvmToolchain(21)
}

val releaseKeystore = file("release-keystore.jks")
val releaseStorePassword = providers.environmentVariable("KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("KEY_PASSWORD").orNull
val hasReleaseSigning = releaseKeystore.isFile && listOf(
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { !it.isNullOrBlank() }

// Svaga+ staging address for local debug builds only. It lives in the git-ignored
// local.properties (`svaga.stagingUrl=https://...`) and never reaches CI or release APKs.
val svagaStagingUrl: String = rootProject.file("local.properties").takeIf { it.isFile }?.let { file ->
    Properties().apply { file.inputStream().use { load(it) } }.getProperty("svaga.stagingUrl")
}?.trim().orEmpty()

android {
    signingConfigs {
        getByName("debug") {
            keyAlias = "debug"
            keyPassword = "123456"
            storeFile = file("debug-keystore.jks")
            storePassword = "123456"
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    namespace = "com.github.andreyasadchy.xtra"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.olesha.entertainment.svagatv"
        minSdk = 23
        targetSdk = 36
        versionCode = 19
        versionName = "0.1.0"
        buildConfigField("String", "SVAGA_STAGING_URL", "\"\"")
        // Off in the dev build: it installs as ".dev", so a release APK would not update it.
        buildConfigField("boolean", "UPDATES_ENABLED", "true")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-DEBUG"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "SVAGA_STAGING_URL", "\"${svagaStagingUrl.replace("\\", "").replace("\"", "")}\"")
        }
        release {
            isShrinkResources = true
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // Local test build: R8 and not debuggable like release, so ART compiles it ahead of time,
        // plus the src/debug dev tools and staging URL. No LeakCanary. Never published.
        create("dev") {
            initWith(getByName("release"))
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-DEV"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "UPDATES_ENABLED", "false")
            matchingFallbacks += listOf("release")
            buildConfigField("String", "SVAGA_STAGING_URL", "\"${svagaStagingUrl.replace("\\", "").replace("\"", "")}\"")
        }
    }
    sourceSets.getByName("dev") {
        java.directories.add("src/debug/java")
        kotlin.directories.add("src/debug/java")
        res.directories.add("src/debug/res")
        manifest.srcFile("src/debug/AndroidManifest.xml")
    }
    buildFeatures {
        buildConfig = true
        viewBinding = true
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    androidResources {
        generateLocaleConfig = true
    }
    lint {
        disable += "ContentDescription"
    }
    packaging.jniLibs.excludes.addAll(listOf(
        "lib/x86/libtranslate_jni.so",
        "lib/x86/liblanguage_id_l2c_jni.so",
        "lib/x86_64/libtranslate_jni.so",
        "lib/x86_64/liblanguage_id_l2c_jni.so",
        "lib/armeabi-v7a/libtranslate_jni.so",
        "lib/armeabi-v7a/liblanguage_id_l2c_jni.so",
    ))
}

dependencies {
    implementation("com.google.android.gms:play-services-cronet:18.1.1")
    implementation("com.google.mlkit:language-id:17.0.6")
    implementation("com.google.mlkit:translate:17.0.3")

    implementation(libs.material)
    implementation(libs.zxing.core)
    implementation(libs.markwon.core)
    implementation(libs.markwon.linkify)

    implementation(libs.activity)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.coordinatorlayout)
    implementation(libs.core.ktx)
    implementation(libs.fragment.ktx)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.navigation.fragment)
    implementation(libs.navigation.ui)
    implementation(libs.paging.runtime)
    implementation(libs.preference.ktx)
    implementation(libs.recyclerview)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.room.paging)
    implementation(libs.security.crypto)
    implementation(libs.swiperefreshlayout)
    implementation(libs.transition)
    implementation(libs.viewpager2)
    implementation(libs.webkit)
    implementation(libs.window)
    implementation(libs.work.runtime)

    implementation(libs.cronet.api)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.conscrypt)
    implementation(libs.serialization.json)
    implementation(libs.apollo.api)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.cast)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)

    implementation(libs.coil)
    implementation(libs.coil.gif)
    implementation(libs.coil.okhttp)

    implementation(libs.hilt)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.work)
    ksp(libs.hilt.extension.compiler)

    implementation(libs.coroutines)

    // Baseline Profile installer for faster app startup
    implementation(libs.profileinstaller)
    baselineProfile(project(":baselineprofile"))

    // Debug tools - LeakCanary for memory leak detection
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.14")
    // Debug tools - HTTP inspector for the Svaga+ client
    debugImplementation("com.github.chuckerteam.chucker:library:4.1.0")
    "devImplementation"("com.github.chuckerteam.chucker:library:4.1.0")

    // Testing dependencies
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.2.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.0")
    testImplementation("org.mockito:mockito-core:5.10.0")
    testImplementation("org.mockito:mockito-inline:5.2.0")
    testImplementation("androidx.arch.core:core-testing:2.2.0")
}

baselineProfile {
    automaticGenerationDuringBuild = false
    saveInSrc = true
    mergeIntoMain = true
}

// Profile tooling installs only these disposable variants, with the local debug key.
// Keep the ordinary release package and conditional release signing unchanged.
androidComponents.finalizeDsl { extension ->
    extension.buildTypes.filter {
        it.name.startsWith("nonMinified") || it.name.startsWith("benchmark")
    }.forEach {
        it.applicationIdSuffix = ".benchmark"
        it.signingConfig = extension.signingConfigs.getByName("debug")
    }
}

apollo {
    service("service") {
        packageName.set("com.github.andreyasadchy.xtra.graphql")
    }
}

// Keep the authoritative Room schema alongside migration fixtures after compilation.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Delete large build log files from ~/.gradle/daemon/X.X/daemon-XXX.out.log
// Source: https://discuss.gradle.org/t/gradle-daemon-produces-a-lot-of-logs/9905
File("${project.gradle.gradleUserHomeDir.absolutePath}/daemon/${project.gradle.gradleVersion}").listFiles()?.forEach {
    if (it.name.endsWith(".out.log")) {
        // println("Deleting gradle log file: $it") // Optional debug output
        it.delete()
    }
}
