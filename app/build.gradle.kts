import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun loadLocalEnv(envFile: java.io.File): Properties {
    val props = Properties()
    if (envFile.exists()) {
        envFile.forEachLine { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachLine
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) return@forEachLine
            val key = line.substring(0, eqIdx).trim()
            val value = line.substring(eqIdx + 1).trim().removeSurrounding("\"").removeSurrounding("'")
            if (key.isNotEmpty()) props[key] = value
        }
    }
    return props
}

val localEnv = loadLocalEnv(rootProject.file(".env"))
fun resolveEnv(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: localEnv.getProperty(name)?.takeIf { it.isNotBlank() }

val releaseKeystorePath = resolveEnv("OPENT9_KEYSTORE_PATH")
val releaseKeystorePassword = resolveEnv("OPENT9_KEYSTORE_PASSWORD")
val releaseKeyAlias = resolveEnv("OPENT9_KEY_ALIAS")
val releaseKeyPassword = resolveEnv("OPENT9_KEY_PASSWORD")
val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    file(releaseKeystorePath).exists()

android {
    namespace = "com.opent9.keyboard"
    compileSdk = 34
    ndkVersion = "26.1.10909125"

    defaultConfig {
        applicationId = "com.opent9.keyboard"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "3.0.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++20"
                arguments += "-DANDROID_STL=c++_shared"
            }
        }

        ndk {
            abiFilters.addAll(listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64"))
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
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
        prefab = true
    }

    androidResources {
        noCompress += listOf("dawg", "bin")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
}

gradle.taskGraph.whenReady {
    val requestsReleaseArtifact = allTasks.any { task ->
        task.project == project && (
            task.name.equals("assembleRelease", ignoreCase = true) ||
                task.name.equals("bundleRelease", ignoreCase = true) ||
                task.name.equals("packageRelease", ignoreCase = true) ||
                task.name.equals("signReleaseBundle", ignoreCase = true)
            )
    }
    if (requestsReleaseArtifact && !hasReleaseSigning) {
        throw GradleException(
            "Release signing is not configured. Copy .env.example to .env (or export env vars) " +
                "with valid OPENT9_KEYSTORE_PATH, OPENT9_KEYSTORE_PASSWORD, OPENT9_KEY_ALIAS, and OPENT9_KEY_PASSWORD."
        )
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("com.google.oboe:oboe:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("io.mockk:mockk:1.13.8")
    testImplementation("org.robolectric:robolectric:4.11.1")
    testImplementation("androidx.test:core:1.5.0")
}
