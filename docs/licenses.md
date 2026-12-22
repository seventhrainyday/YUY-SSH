# Third-party licenses — PocketSSH (M0 + M1)

Audited against the resolved `releaseRuntimeClasspath` and each library's LICENSE file.

## M0 scaffold (83 coordinates) + M1 (115 coordinates, release runtime)

| Library | Used for | License |
|---|---|---|
| AndroidX (core, activity, lifecycle, navigation, compose.*, annotation, collection, concurrent-futures, profileinstaller, savedstate, startup, tracing, emoji2, arch.core) | UI, lifecycle, navigation | Apache-2.0 |
| Jetpack Compose (ui, foundation, runtime, material3, material-icons) | UI toolkit | Apache-2.0 |
| Dagger / Hilt (com.google.dagger:dagger, hilt-android, hilt-compiler) | Dependency injection | Apache-2.0 |
| Kotlin stdlib (org.jetbrains.kotlin:*) | Language runtime | Apache-2.0 |
| kotlinx.coroutines (org.jetbrains.kotlinx:kotlinx-coroutines-*) | Async | Apache-2.0 |
| kotlinx.serialization (core) | Serialization (transitive; used later) | Apache-2.0 |
| org.jetbrains:annotations | Nullability annotations | Apache-2.0 |
| **androidx.room (room-runtime, room-ktx, room-common)** +**androidx.sqlite (sqlite, sqlite-framework)** | Local persistence (M1) | Apache-2.0 |
| com.google.code.findbugs:jsr305 | Annotations (transitive) | Apache-2.0 |
| com.google.guava:listenablefuture | Concurrency helper (transitive) | Apache-2.0 |
| jakarta.inject:jakarta.inject-api / javax.inject:javax.inject | DI annotations (transitive) | Apache-2.0 |

**Test-only (not shipped in the APK):** Robolectric 4.14.1 (Apache-2.0), androidx.test core/junit (Apache-2.0),
androidx.room:room-testing (Apache-2.0), kotlinx-coroutines-test (Apache-2.0), JUnit 4.13.2 (EPL-1.0 — test-only, not distributed).

All runtime dependencies through M1 are permissive (Apache-2.0). No copyleft in the app classpath.

> Re-audit at every milestone. Added from M2+: SSH engine `mwiede/jsch` (BSD-style),
> `org.connectbot:termlib` (Apache-2.0) + libvterm (MIT), BouncyCastle (Bouncy Castle Licence, MIT-like).
