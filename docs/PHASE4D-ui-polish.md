# 阶段四 4D — 界面收尾（v1.5.5）

## 1. 主机头像配色
- `HostStyle.avatarPalette` 换成 8 个深饱和色（对比度全部 ≥4.5:1 白字，单测断言）
- `avatarColor` 改用 FNV-1a 哈希（确定性），不再是 String.hashCode
- 新增 `HostStyle.avatarKey(groupName, host)`：有分组用分组名（同组同色），无分组用 host（不同主机不同色）
  —— 列表 `ConnectionsScreen` 与详情 `HostDetailScreen` 统一用它（之前两处 key 传入不一致）
- `HostStyleAvatarTest`（3）：对比度、确定性/区分度、avatarKey 规则

## 2. 浅色主题漏出 Material 淡紫
- `Theme.kt` 的 light/dark `colorScheme` 补全全部角色：`secondaryContainer / onSecondaryContainer /
  tertiary(+Container) / surfaceContainerLowest..Highest / outlineVariant / errorContainer / inverse* / scrim ...`
- `ColorSchemeTest`（2）：断言 secondaryContainer/tertiary/surfaceContainerHighest 不再是 M3 默认紫

## 3. 工具页视觉密度
- 新增 `ToolsViewModel.counts`：命令片段、端口转发（含"运行中"数）、密钥库、已知主机、代理的实时数量
- `ToolsContent`：Card 容器 + `HorizontalDivider` 分隔，每行右侧显示数量/状态（如「3 条 · 1 运行中」）
- 删掉过期的「该功能将在阶段三提供」占位对话框
- 拆出无状态 `ToolsContent(counts=…)` 便于截图测试（Robolectric）

## 4. SFTP 两处
- 面包屑：改 `crumbs.forEachIndexed` 只在之间放分隔符，分隔符由 "/" 改 "›"（原来 "/" 根 + "/" 分隔 → "//home" 视觉重复）
  `SftpFormat.breadcrumbDisplay()` + `SftpBreadcrumbTest`（1）：`/home/user → "/ › home › user"`，无 "//"、" / /"
- 「隐藏文件」chip：标签改「显示隐藏文件」，选中时带 ✓ 图标 + 文字后缀，选中态明确（主题修好后 selected 色为青绿系）

## 5. 截图集（**真机** Redroid Android 13 x86_64，720×1280）
深浅各一张，共 14 张：`docs/screenshots/device-{host-detail,edit,terminal,settings,sessions,identities,tools}-{light,dark}.png`
（之前 Robolectric 的 `hosts-*/sftp-*/tools-*.png` 保留，标注为 Robolectric 非真机）

## 测试
`./gradlew testDebugUnitTest` → **112 tests / 0 failed**（4D 新增 6：HostStyleAvatarTest 3、ColorSchemeTest 2、SftpBreadcrumbTest 1）
版本 1.5.5（versionCode 19）
