plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.aesoltec.afrowebserv"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aistudio.afrowebserv.krpxza"
        minSdk = 26
        targetSdk = 36
        versionCode = 54
        versionName = "10.22"
    }

    signingConfigs {
        create("release") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        jvmToolchain(21)
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/NOTICE.md",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            )
        }
    }

    sourceSets {
        getByName("main") {
            assets.directories.add(rootProject.file("mission").path)
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.okhttp)
    implementation(libs.sshj)
    implementation(libs.bouncycastle.bcpkix)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
}

val appVer = android.defaultConfig.versionName ?: "1.0"
val versionedDebugApkName = "AfroWebServ-v${appVer}.apk"
val versionedReleaseApkName = "AfroWebServ-v${appVer}-release.apk"
val apkExportDir = rootProject.layout.projectDirectory.dir("apk")

val exportVersionedDebugApk by tasks.registering(Copy::class) {
    val srcApk = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk")
    from(srcApk)
    into(apkExportDir)
    rename { versionedDebugApkName }
    doLast {
        val exported = apkExportDir.file(versionedDebugApkName).asFile
        val autonomous = apkExportDir.file("AfroWebServ-autonomous.apk").asFile
        if (exported.exists()) {
            exported.copyTo(autonomous, overwrite = true)
        }
    }
    onlyIf { srcApk.get().asFile.exists() }
}

val exportVersionedReleaseApk by tasks.registering(Copy::class) {
    val srcApk = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
    from(srcApk)
    into(apkExportDir)
    rename { versionedReleaseApkName }
    onlyIf { srcApk.get().asFile.exists() }
}

tasks.matching { it.name == "assembleDebug" }.configureEach {
    finalizedBy(exportVersionedDebugApk)
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy(exportVersionedReleaseApk)
}
