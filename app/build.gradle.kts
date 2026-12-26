import java.io.File

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

val natives: Configuration by configurations.creating
val generatedGdxJniDir = layout.buildDirectory.dir("generated/gdxJniLibs")

// Automatically increment versionCode on every new Git commit (so manual edits on GitHub
// immediately trigger a new installable OTA build without having to edit this file manually).
val gitCommitCount: Int = try {
    val proc = ProcessBuilder("git", "rev-list", "--count", "HEAD")
        .directory(rootProject.projectDir)
        .redirectErrorStream(true)
        .start()
    val out = proc.inputStream.bufferedReader().readText().trim()
    proc.waitFor()
    out.toIntOrNull()?.coerceAtLeast(1) ?: 1
} catch (_: Throwable) {
    1
}

val baseManualVersionCode = 100
val computedVersionCode = System.getenv("OTA_VERSION_CODE")?.toIntOrNull()
    ?: (baseManualVersionCode + gitCommitCount)
val computedVersionName = System.getenv("OTA_VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: "0.2.$computedVersionCode"

android {
    namespace = "de.cekay.hoshihopper"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.cekay.hoshihopper"
        minSdk = 26
        targetSdk = 35
        versionCode = computedVersionCode
        versionName = computedVersionName

        buildConfigField("String", "GITHUB_REPO", "\"cekay79/hoshi-hopper\"")
        buildConfigField("String", "OTA_RELEASE_TAG", "\"ota\"")
        buildConfigField("String", "FIRESTORE_DB_ID", "\"hoshi-hopper-db\"")
        buildConfigField(
            "String",
            "WEB_CLIENT_ID",
            "\"468234406239-8nncpv8e0v0afqnltmsg6ktlilabkb27.apps.googleusercontent.com\""
        )
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDirs(generatedGdxJniDir)
        }
    }

    val devKeystore = rootProject.file("keystore/cekay-dev.jks")
    signingConfigs {
        if (devKeystore.exists()) {
            create("cekayDev") {
                storeFile = devKeystore
                storePassword = System.getenv("CEKAY_KEYSTORE_PASSWORD") ?: "cekaydev2026"
                keyAlias = System.getenv("CEKAY_KEY_ALIAS") ?: "cekay-dev"
                keyPassword = System.getenv("CEKAY_KEY_PASSWORD") ?: "cekaydev2026"
            }
        }
    }

    buildTypes {
        debug {
            if (devKeystore.exists()) {
                signingConfig = signingConfigs.getByName("cekayDev")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (devKeystore.exists()) {
                signingConfig = signingConfigs.getByName("cekayDev")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // LibGDX Core + Android OpenGL ES 2.0 Backend + Native .so Archives
    implementation(libs.gdx.core)
    implementation(libs.gdx.backend.android)
    val gdxVer = libs.versions.gdx.get()
    natives("com.badlogicgames.gdx:gdx-platform:$gdxVer:natives-arm64-v8a")
    natives("com.badlogicgames.gdx:gdx-platform:$gdxVer:natives-armeabi-v7a")
    natives("com.badlogicgames.gdx:gdx-platform:$gdxVer:natives-x86_64")

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}

val copyAndroidNatives by tasks.registering {
    inputs.files(natives)
    outputs.dir(generatedGdxJniDir)
    doLast {
        val outRoot = generatedGdxJniDir.get().asFile
        natives.files.forEach { jar ->
            val abi = when {
                jar.name.contains("arm64-v8a") -> "arm64-v8a"
                jar.name.contains("armeabi-v7a") -> "armeabi-v7a"
                jar.name.contains("x86_64") -> "x86_64"
                jar.name.contains("x86") -> "x86"
                else -> null
            }
            if (abi != null) {
                val targetDir = File(outRoot, abi).apply { mkdirs() }
                copy {
                    from(zipTree(jar))
                    into(targetDir)
                    include("*.so")
                }
            }
        }
    }
}

tasks.matching { it.name == "preBuild" || it.name.contains("JniLibFolders") }.configureEach {
    dependsOn(copyAndroidNatives)
}
