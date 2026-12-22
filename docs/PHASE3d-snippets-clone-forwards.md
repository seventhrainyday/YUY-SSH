# 阶段三（第 4 部分）— 片段增强 / 连接克隆 / 转发运行态（v1.4.3）

## 命令片段增强
- **搜索**：片段页顶部搜索框（名称 / 命令 / 分类）
- **收藏**：卡片右侧星标（存于 AppSettings，收藏项排前）
- **变量占位符**：命令里写 `{{host}}` 等 → 发送前弹窗逐个填写 → `SnippetUtils.render` 替换
- **危险命令确认**：命中黑名单（rm -rf / mkfs / dd if= / reboot / shutdown / fork bomb / chmod -R 777 / …）→ 确认对话框
- `SnippetUtils`（placeholders / render / isDangerous）纯函数 + 单测

## 连接克隆
- 主机长按菜单「克隆」→ `ConnectionRepository.cloneConnection`：名称加「 副本」，复制 host/port/user/认证方式/密文、
  跳板、代理、标签、分组、备注、到期、identityId
- 列表顶部提示「已克隆主机」

## 端口转发运行态（`session/ForwardRuntime.kt`）
- `ForwardRuntime` @Singleton：按规则 id 记录 `运行中 / 已停止 / 失败原因`、实际绑定端口
- 规则卡显示状态 + 「启动 / 停止」按钮（用该连接当前的 SSH session handle；无会话时提示先开终端）
- **本地转发运行中可「浏览器打开」**（`http://127.0.0.1:<port>`）
- 删除规则时清掉运行时状态

## 测试 / 产物
- `./gradlew testDebugUnitTest` → **92 tests, 0 failed**（新增 `SnippetUtilsTest` 3）
- 版本 1.4.3（versionCode 13）

## 阶段三余下
二维码导入/导出连接。
