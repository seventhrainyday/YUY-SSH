# M0 — 脚手架（Scaffold）

## 目标
一个能编译、能安装、能启动的 Jetpack Compose (Material 3, 深色优先) 空壳应用，
带导航骨架 + Hilt 依赖注入 + 单元测试工具链。

## 技术栈（本里程碑实际落地版本）
- Gradle 8.11.1（wrapper） / AGP 8.7.3
- Kotlin 2.0.21 + Compose Compiler Gradle plugin
- Jetpack Compose BOM 2024.12.01, Material 3
- Navigation Compose 2.8.5
- Hilt 2.52 (KSP 2.0.21-1.0.28)
- minSdk 26 / targetSdk 35 / JDK 17

## 已包含
- `PocketSshApp` (@HiltAndroidApp) + `MainActivity` (@AndroidEntryPoint, edge-to-edge)
- `ui/theme`：深色 M3 配色（Ink/Surface/Accent），Typography
- `ui/PocketSshApp.kt`：Scaffold + NavigationBar 底部导航（连接 / 设置）
- 两个占位页 `ConnectionsScreen` / `SettingsScreen`
- 自适应图标（矢量，原创，`>_` 终端符号）+ 深色窗口背景主题
- 冒烟单测 `ScaffoldSanityTest`
- 依赖许可证记录 `docs/licenses.md`

## 构建与验证
```bash
source ~/tools/env.sh   # JAVA_HOME / ANDROID_HOME / PATH
cd pocketssh
./gradlew assembleDebug          # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # 冒烟单测通过
```

## 验收（本次实测）
- `assembleDebug` → BUILD SUCCESSFUL
- APK：app/build/outputs/apk/debug/app-debug.apk（17 MB）
- `aapt2 dump badging`：package=com.pocketssh, versionName=0.1.0, minSdk=26, targetSdk=35, label=PocketSSH
- `testDebugUnitTest` → BUILD SUCCESSFUL
- 依赖审计：releaseRuntimeClasspath 共 83 个坐标，全部 Apache-2.0，无 copyleft

APK sha256: baad0d2a6ba5584ae8298e91b9b50b43f42fb4c296f2483a96d8289750a84635
