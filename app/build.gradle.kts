import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.yuy.ssh"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.yuy.ssh"
        minSdk = 26
        targetSdk = 37
        // 1.13：可用 -PfakeVersionCode/-PfakeVersionName 构建「旧版本」测试包，验证检查更新流程（发布包不要带）
        versionCode = (project.findProperty("fakeVersionCode") as String?)?.toIntOrNull() ?: 45
        versionName = (project.findProperty("fakeVersionName") as String?) ?: "1.13.1"
        vectorDrawables { useSupportLibrary = true }
    }

    // Per-ABI APKs (+ one universal APK): avoids shipping all 4 ABIs in every install.
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    // Release signing: keystore.properties (gitignored, local) OR env vars (CI secrets).
    // keystore.properties keys: storeFile, storePassword, keyAlias, keyPassword
    val ksPropsFile = rootProject.file("keystore.properties")
    val ksProps = Properties().apply {
        if (ksPropsFile.exists()) ksPropsFile.inputStream().use { load(it) }
    }
    fun signingValue(env: String, prop: String): String? =
        System.getenv(env)?.takeIf { it.isNotBlank() } ?: ksProps.getProperty(prop)?.takeIf { it.isNotBlank() }

    val yuyKeystore = signingValue("YUY_KEYSTORE", "storeFile")
    val yuyKsPass = signingValue("YUY_KS_PASS", "storePassword")
    val yuyKeyAlias = signingValue("YUY_KEY_ALIAS", "keyAlias") ?: "yuy-ssh"
    val yuyKeyPass = signingValue("YUY_KEY_PASS", "keyPassword")
    signingConfigs {
        if (!yuyKeystore.isNullOrBlank() && !yuyKsPass.isNullOrBlank() && !yuyKeyPass.isNullOrBlank()) {
            create("release") {
                storeFile = file(yuyKeystore)
                storePassword = yuyKsPass
                keyAlias = yuyKeyAlias
                keyPassword = yuyKeyPass
            }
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
            if (!yuyKeystore.isNullOrBlank() && !yuyKsPass.isNullOrBlank() && !yuyKeyPass.isNullOrBlank()) {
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
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
    testOptions {
        unitTests { isIncludeAndroidResources = true }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-process:2.11.1")
    implementation("androidx.biometric:biometric:1.4.0")
    implementation("androidx.fragment:fragment-ktx:1.9.2")
    implementation("androidx.activity:activity-compose:1.13.1")

    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.10.2")

    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // 5D: home-screen widget (Glance). Apache-2.0.
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("dev.chrisbanes.haze:haze:1.5.3")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("com.google.dagger:hilt-android:2.61")
    ksp("com.google.dagger:hilt-compiler:2.61")
    implementation("androidx.hilt:hilt-navigation-compose:1.4.0")

    // Terminal emulator: Compose-native, Apache-2.0 (libvterm = MIT)
    implementation(project(":termlib-fork"))

    // SSH protocol engine + crypto (M2): mwiede/jsch = BSD-style, BouncyCastle = MIT-like
    implementation("com.github.mwiede:jsch:2.28.9")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.test.ext:junit:1.3.0")
    testImplementation("androidx.room:room-testing:2.8.5")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    // In-process SSH server for engine integration tests (test-only, Apache-2.0)
    testImplementation("org.apache.sshd:sshd-core:2.21.0")
    testImplementation("org.apache.sshd:sshd-sftp:2.21.0")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
