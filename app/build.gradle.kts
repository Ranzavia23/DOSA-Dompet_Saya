import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val keyPropertiesFile = rootProject.file("key.properties")
val keyProperties = Properties().apply {
    if (keyPropertiesFile.isFile) {
        keyPropertiesFile.inputStream().use { load(it) }
    }
}
val releaseStoreFilePath = keyProperties.getProperty("storeFile")?.trim().orEmpty()
val releaseStorePassword = keyProperties.getProperty("storePassword").orEmpty()
val releaseKeyAlias = keyProperties.getProperty("keyAlias")?.trim().orEmpty()
val releaseKeyPassword = keyProperties.getProperty("keyPassword").orEmpty()
val releaseStoreFileResolved: File? = if (releaseStoreFilePath.isNotEmpty()) {
    val candidate = File(releaseStoreFilePath)
    if (candidate.isAbsolute) candidate else rootProject.file(releaseStoreFilePath)
} else {
    null
}
val hasValidReleaseSigning = keyPropertiesFile.isFile &&
    releaseStoreFileResolved != null &&
    releaseStoreFileResolved.isFile &&
    releaseStorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty()

android {
    namespace = "id.dosa.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "id.dosa.app"
        minSdk = 33
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            if (hasValidReleaseSigning) {
                storeFile = releaseStoreFileResolved
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            ndk {
                abiFilters += "arm64-v8a"
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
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
    }
}

gradle.taskGraph.whenReady {
    val releasePackagingTasks = setOf(
        ":app:assembleRelease",
        ":app:bundleRelease",
        ":app:packageRelease",
        ":app:validateSigningRelease",
    )
    if (allTasks.any { it.path in releasePackagingTasks } && !hasValidReleaseSigning) {
        val reason = when {
            !keyPropertiesFile.isFile ->
                "File key.properties tidak ditemukan di root proyek."
            releaseStoreFileResolved == null || !releaseStoreFileResolved.isFile ->
                "File keystore yang ditunjuk properti storeFile pada key.properties tidak ditemukan."
            else ->
                "Properti signing (storeFile, storePassword, keyAlias, keyPassword) pada key.properties belum lengkap."
        }
        throw GradleException(
            "Build release dibatalkan: $reason Lihat panduan konfigurasi signing di README.md.",
        )
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
