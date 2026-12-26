import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val appVersionCode = 10
val upstreamVersion = "0.4.5"
val zhBuildNumber = 1
val appVersionName = "$upstreamVersion zh build$zhBuildNumber"
val archiveVersionSlug = "$upstreamVersion-zh-build$zhBuildNumber"
val isReleaseTag = System.getenv("GITHUB_REF_TYPE") == "tag"
val testBuildTag = if (isReleaseTag) {
    null
} else {
    (
        (project.findProperty("testVersion") as? String)
            ?: System.getenv("OPENCLONE_TEST_VERSION")
            ?: System.getenv("GITHUB_RUN_NUMBER")?.trim()?.takeIf { it.isNotEmpty() }?.let { "v$it" }
    )?.trim()?.takeIf { it.isNotEmpty() }
}

base {
    archivesName.set("OpenClone-$archiveVersionSlug")
}

/**
 * Release signing. The keystore and its passwords never live in the repository:
 * locally they come from `signing.properties` at the project root, and in CI from
 * OPENCLONE_KEYSTORE* environment variables. Without either, `assembleRelease`
 * still works but produces an unsigned APK.
 */
val releaseSigningFile = rootProject.file("signing.properties")
val releaseSigningFromFile = releaseSigningFile.isFile
val releaseSigningFromEnv = !System.getenv("OPENCLONE_KEYSTORE").isNullOrBlank()
val hasReleaseSigning = releaseSigningFromFile || releaseSigningFromEnv

android {
    namespace = "dev.bill.openclone"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.bill.openclone"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                if (releaseSigningFromFile) {
                    val props = Properties().apply {
                        releaseSigningFile.inputStream().use { load(it) }
                    }
                    storeFile = rootProject.file(props.getProperty("storeFile"))
                    storePassword = props.getProperty("storePassword")
                    keyAlias = props.getProperty("keyAlias")
                    keyPassword = props.getProperty("keyPassword")
                } else {
                    storeFile = file(System.getenv("OPENCLONE_KEYSTORE"))
                    storePassword = System.getenv("OPENCLONE_KEYSTORE_PASSWORD")
                    keyAlias = System.getenv("OPENCLONE_KEY_ALIAS")
                    keyPassword = System.getenv("OPENCLONE_KEY_PASSWORD")
                }
            }
        }
    }

    buildTypes {
        debug {
            if (testBuildTag != null) {
                versionNameSuffix = "-$testBuildTag"
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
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
        viewBinding = true
    }

    // Print full assertion messages in CI logs; the default only shows the
    // exception type and file:line, which hides which command or input failed.
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.testLogging {
                exceptionFormat =
                    org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }
    }

    // ARSCLib / apksig pull in large Java libraries. Keep the packaging simple.
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // The three BouncyCastle jars each ship this file.
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Binary AndroidManifest.xml + resources.arsc read/write.
    // REAndroid ARSCLib, Apache-2.0, pure Java, works on Android.
    // https://github.com/REAndroid/ARSCLib
    implementation("io.github.reandroid:ARSCLib:1.4.0")

    // APK v1/v2/v3 signing, from AOSP apksigner.
    implementation("com.android.tools.build:apksig:8.5.2")

    // Self-signed certificate generation for the clone signing key.
    implementation("org.bouncycastle:bcpkix-jdk18on:1.78.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
}

if (testBuildTag != null) {
    val debugApkDir = layout.buildDirectory.dir("outputs/apk/debug")
    val tag = testBuildTag
    tasks.matching { it.name == "assembleDebug" }.configureEach {
        doLast {
            val dir = debugApkDir.get().asFile
            dir.listFiles { f ->
                f.isFile && f.name.endsWith(".apk") && !f.name.endsWith("-$tag.apk")
            }?.forEach { apk ->
                val renamed = File(dir, apk.name.removeSuffix(".apk") + "-$tag.apk")
                if (renamed.exists()) renamed.delete()
                apk.renameTo(renamed)
            }
        }
    }
}
