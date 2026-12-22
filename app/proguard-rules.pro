# ---- YUY-SSH R8 keep rules (release: minify + shrinkResources) ----

# Our own classes: keep entry points, Room entities/DAOs (reflection by Room), Hilt modules.
-keep class com.yuy.ssh.** { *; }

# JSch: reflection on cipher/kex classes, exception types, optional provider lookup by name.
-keep class com.jcraft.jsch.** { *; }
-dontwarn com.jcraft.jsch.**
-keep class com.jcraft.jzlib.** { *; }
-dontwarn com.jcraft.jzlib.**

# BouncyCastle: security providers are looked up by name/reflection.
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# termlib-fork (Compose terminal + native libvterm bridge)
-keep class org.connectbot.terminal.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# zxing (QR encode/decode)
-keep class com.google.zxing.** { *; }

# Room generated implementations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Kotlinx coroutines / serialization-free; suppress warnings from optional deps
-dontwarn kotlinx.coroutines.**
-dontwarn java.awt.**
