package com.yuy.ssh.ui.terminal

/**
 * 1.13.1：长按选区工具栏的纯数据模型（供 Compose 渲染与回归测试共用）。
 *
 * 验收约定：长按终端进入选区模式（双手柄 + 放大镜 + 拖到边缘自动滚动），
 * 选区工具栏 = [actions] 四个按钮；「菜单」展开 [menuActions] 五项，
 * 长按不再直接弹整屏菜单。
 */
object SelectionToolbarModel {
    /** 选区工具栏按钮（从左到右）。 */
    val actions: List<String> = listOf("复制", "全选", "分享", "菜单")

    /** 「菜单」展开项（顺序即菜单顺序）；「保持屏幕常亮」在 UI 上追加 开/关 状态。 */
    val menuActions: List<String> = listOf(
        "复制整个会话（选择文本）",
        "复制全部会话",
        "粘贴",
        "保存副本",
        "保持屏幕常亮",
        "清除",
    )

    const val KEEP_SCREEN_ON = "保持屏幕常亮"

    fun keepScreenOnLabel(on: Boolean): String = "$KEEP_SCREEN_ON：${if (on) "关" else "开"}"
}
