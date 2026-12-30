import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        FileInputStream(keystorePropertiesFile).use { load(it) }
    }
}

android {
    namespace = "com.stempeldokumen.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.stempeldokumen.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // FLAG_SECURE is disabled only in debug builds so QA can capture screenshots.
            // Debug builds are not distributed as releases.
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    sourceSets {
        // Fakes shared by JVM (Robolectric) unit tests and instrumented tests on the emulator.
        getByName("test") {
            java.srcDir("src/sharedTest/java")
        }
        getByName("androidTest") {
            java.srcDir("src/sharedTest/java")
            assets.srcDir(rootProject.file("testdata/samples"))
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("stempel.rootDir", rootProject.projectDir.absolutePath)
    maxHeapSize = "2g"
}

val verifyNoPermissions by tasks.registering {
    group = "verification"
    description = "Fails if the merged release manifest declares any <uses-permission>."
    dependsOn("processReleaseManifest")
    doLast {
        val intermediates = layout.buildDirectory.dir("intermediates").get().asFile
        val candidates = intermediates.walkTopDown()
            .filter { f ->
                f.isFile &&
                    f.name == "AndroidManifest.xml" &&
                    f.invariantSeparatorsPath.contains("merged_manifest") &&
                    f.invariantSeparatorsPath.contains("/release/")
            }
            .toList()
        val manifest = candidates.firstOrNull { it.invariantSeparatorsPath.contains("processReleaseManifest") }
            ?: candidates.firstOrNull()
            ?: throw GradleException("Merged release manifest not found; run processReleaseManifest first.")
        val found = Regex("""<uses-permission\b[^>]*>""").findAll(manifest.readText()).map { it.value }.toList()
        if (found.isNotEmpty()) {
            throw GradleException("Release manifest must declare zero permissions, found: ${found.joinToString("; ")}")
        }
        logger.lifecycle("verifyNoPermissions: OK - no <uses-permission> in ${manifest.relativeTo(projectDir)}")
    }
}

tasks.matching { it.name == "check" }.configureEach {
    dependsOn(verifyNoPermissions)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.exifinterface)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.exifinterface)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
