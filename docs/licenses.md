# Third-party licenses — YUY-SSH

Audited against the resolved `releaseRuntimeClasspath` and each library's LICENSE file.

## Runtime dependencies (M2 snapshot: 162 coordinates)

| Library | Used for | License |
|---|---|---|
| AndroidX (core, activity, lifecycle, navigation, compose.*, annotation, collection, concurrent-futures, profileinstaller, savedstate, startup, tracing, emoji2, arch.core) | UI, lifecycle, navigation | Apache-2.0 |
| Jetpack Compose (ui, foundation, runtime, material3, material-icons) | UI toolkit | Apache-2.0 |
| com.google.android.material:material | Transitive (from termlib) | Apache-2.0 |
| Dagger / Hilt (dagger, hilt-android, hilt-core) | Dependency injection | Apache-2.0 |
| Kotlin stdlib (org.jetbrains.kotlin:*) | Language runtime | Apache-2.0 |
| kotlinx.coroutines / kotlinx.serialization | Async / serialization | Apache-2.0 |
| androidx.room + androidx.sqlite | Local persistence (M1) | Apache-2.0 |
| androidx.biometric:biometric:1.4.0 | App lock (fingerprint) (M7) | Apache-2.0 |
| androidx.fragment:fragment-ktx:1.9.2 | FragmentActivity for BiometricPrompt (M7) | Apache-2.0 |
| androidx.lifecycle:lifecycle-process:2.11.1 | ProcessLifecycle for re-lock (M7) | Apache-2.0 |
| termlib-fork (local fork of org.connectbot:termlib 0.3.15) | Terminal emulator + 搜索桥接 (M10) | Apache-2.0 |
| **com.github.mwiede:jsch:2.28.9** | **SSH protocol engine (M2)** | **BSD-style** |
| **org.bouncycastle:bcprov-jdk18on:1.87** | Ed25519 / crypto provider (M2) | **Bouncy Castle Licence (MIT-like)** |
| **org.connectbot:termlib:0.3.15** → 已改为本地 **termlib-fork** (M10) | 终端模拟器 (M2) | **Apache-2.0** |
| └ **libvterm** (bundled in termlib, JNI) | Terminal core | **MIT** |
| org.slf4j:slf4j-api | Logging facade (transitive from termlib) | MIT |
| com.google.code.findbugs:jsr305, com.google.errorprone:error_prone_annotations, com.google.guava:listenablefuture, org.jspecify:jspecify, jakarta.inject, javax.inject | Transitive annotations/util | Apache-2.0 |

**Test-only (not shipped in the APK):** Robolectric 4.18.1, androidx.test core/junit, androidx.room:room-testing,
kotlinx-coroutines-test, JUnit 4.13.2 (EPL-1.0 — test-only), **org.apache.sshd:sshd-core:2.21.0** (Apache-2.0, in-process SSH server),
org.apache.sshd:sshd-common (Apache-2.0).

All runtime dependencies are permissive (Apache-2.0 / BSD-style / MIT / Bouncy Castle MIT-like). **No copyleft in the app classpath.**

> Audit the resolved tree each milestone: `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`.

## androidx.camera (camera-core / camera-camera2 / camera-lifecycle / camera-view 1.4.1) — Apache-2.0

Used for QR scanning (frame analysis).

## com.google.zxing:core:3.5.3 — Apache-2.0

QR generation (export) + decoding from CameraX Y-plane frames (4C).

## androidx.work:work-runtime-ktx:2.10.0 — Apache-2.0

Daily expiry-reminder scheduling (4B).


---

## Re-audit (v1.6.0, 4E)
`./gradlew :app:dependencies --configuration releaseRuntimeClasspath` re-checked: all runtime
coordinates remain permissive (Apache-2.0 / BSD-style / MIT / BouncyCastle MIT-like). No copyleft
in the app classpath. New since M2 snapshot: zxing:core (Apache-2.0), androidx.camera:*:1.4.1
(Apache-2.0), androidx.work (Apache-2.0), androidx.hilt:hilt-navigation-compose (Apache-2.0).

## dev.chrisbanes.haze:haze:1.5.3 — Apache-2.0

Backdrop blur (glass bars) in the glass material system (5B). Used with graceful fallback when blur is unavailable.

## Fonts (app/src/main/res/font) — SIL Open Font License 1.1

JetBrains Mono (JetBrains), Fira Code (tonsky), Cascadia Code (Microsoft). Bundled for the terminal font picker (5C).

## androidx.glance:glance-appwidget:1.1.1 — Apache-2.0

Home-screen widget (5D). Depends on glance (Apache-2.0) + appwidget protobuf (Apache-2.0).
