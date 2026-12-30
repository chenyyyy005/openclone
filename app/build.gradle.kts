import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val appVersionCode = 12
val upstreamVersion = "0.4.5"
val buildNumber = 3
val appVersionName = "$upstreamVersion-build$buildNumber"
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
    archivesName.set("OpenClone-$appVersionName")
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

    sourceSets {
        getByName("main") {
            assets.srcDir(layout.buildDirectory.dir("generated/spoof_stub_assets"))
        }
        getByName("test") {
            java.srcDir("src/spoofStub/java")
        }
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

// Compile the pure-Java spoof stub into a standalone DEX 035 bundled under
// assets/spoof_stub.dex. Keeping it outside the main Java sourceSet avoids
// polluting OpenClone's own classes.dex while keeping full GPL-3.0 source
// reproducibility across Windows and Linux CI builds.
val spoofStubSrcDir = layout.projectDirectory.dir("src/spoofStub/java")
val spoofStubClassesDir = layout.buildDirectory.dir("intermediates/spoof_stub/classes")
val spoofStubAssetsDir = layout.buildDirectory.dir("generated/spoof_stub_assets")

val compileSpoofStubClasses by tasks.registering(JavaCompile::class) {
    source = fileTree(spoofStubSrcDir) { include("**/*.java") }
    destinationDirectory.set(spoofStubClassesDir)
    sourceCompatibility = "1.8"
    targetCompatibility = "1.8"
    options.encoding = "UTF-8"
    classpath = files(provider {
        File(android.sdkDirectory, "platforms/android-${android.compileSdk}/android.jar")
    })
}

val buildSpoofStubDex by tasks.registering(JavaExec::class) {
    dependsOn(compileSpoofStubClasses)
    inputs.dir(spoofStubClassesDir)
    outputs.file(spoofStubAssetsDir.map { it.file("spoof_stub.dex") })
    mainClass.set("com.android.tools.r8.D8")
    classpath(files(provider {
        File(android.sdkDirectory, "build-tools/${android.buildToolsVersion}/lib/d8.jar")
    }))
    doFirst {
        val outDir = spoofStubAssetsDir.get().asFile
        outDir.mkdirs()
        val classFiles = spoofStubClassesDir.get().asFile
            .walkTopDown()
            .filter { it.isFile && it.extension == "class" }
            .map { it.absolutePath }
            .sorted()
            .toList()
        require(classFiles.isNotEmpty()) { "No spoof stub .class files compiled" }
        val androidJar = File(
            android.sdkDirectory,
            "platforms/android-${android.compileSdk}/android.jar",
        )
        args = listOf(
            "--min-api", "21",
            "--lib", androidJar.absolutePath,
            "--output", outDir.absolutePath,
        ) + classFiles
    }
    doLast {
        val outDir = spoofStubAssetsDir.get().asFile
        val dex = File(outDir, "classes.dex")
        val target = File(outDir, "spoof_stub.dex")
        require(dex.isFile) { "d8 did not produce classes.dex in $outDir" }
        if (target.exists()) target.delete()
        check(dex.renameTo(target)) { "Failed to rename $dex to $target" }
    }
}

tasks.configureEach {
    if (name == "preBuild" ||
        (name.startsWith("merge") && name.endsWith("Assets")) ||
        (name.startsWith("generate") && name.endsWith("Assets")) ||
        name.contains("Lint")
    ) {
        dependsOn(buildSpoofStubDex)
    }
}

val debugApkDir = layout.buildDirectory.dir("outputs/apk/debug")
val suffixTag = testBuildTag
val finalBaseName = "OpenClone-$appVersionName"
tasks.matching { it.name == "assembleDebug" }.configureEach {
    doLast {
        val dir = debugApkDir.get().asFile
        val expectedName = if (suffixTag != null) "$finalBaseName-$suffixTag.apk" else "$finalBaseName.apk"
        val builtDebugApk = File(dir, "$finalBaseName-debug.apk")
        val targetApk = File(dir, expectedName)
        if (builtDebugApk.isFile) {
            if (targetApk.exists() && targetApk != builtDebugApk) targetApk.delete()
            builtDebugApk.renameTo(targetApk)
        }
    }
}
