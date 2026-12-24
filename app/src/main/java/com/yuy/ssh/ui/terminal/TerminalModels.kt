package com.yuy.ssh.ui.terminal

import com.yuy.ssh.data.entity.KnownHostEntity
import com.yuy.ssh.ssh.HostKeyInfo

enum class ConnStatus { Idle, Connecting, Connected, Reconnecting, Disconnected }

data class HostKeyPrompt(val info: HostKeyInfo, val existing: KnownHostEntity?)

/** Ordering helper for the terminal keyboard bar (custom order + unknown keys appended). */
object TerminalKeyOrder {
    fun reorder(defaultOrder: List<String>, custom: List<String>): List<String> {
        if (custom.isEmpty()) return defaultOrder
        val known = custom.filter { it in defaultOrder }
        return known + defaultOrder.filter { it !in known }
    }
}

/** Pure countdown helper for the reconnect banner (seconds remaining, ceiling). */
object RetryCountdown {
    fun secondsUntil(targetMs: Long?, now: Long): Int {
        if (targetMs == null) return 0
        return (((targetMs - now) + 999) / 1000).toInt().coerceAtLeast(0)
    }
}

/** 1.13：键盘栏键位模型（两行大键默认布局 + 可自定义附加键）。 */
data class BarKey(
    val label: String,
    val seq: String? = null,
    /** ctrl / alt / snippets / ime（发送类键为空串，用 [seq]）。 */
    val action: String = "",
)

object TerminalKeys {
    const val ACTION_CTRL = "ctrl"
    const val ACTION_ALT = "alt"
    const val ACTION_SNIPPETS = "snippets"
    const val ACTION_IME = "ime"

    /** 默认两行第一行：命令/ESC/TAB/↑/HOME/END */
    val ROW1: List<BarKey> = listOf(
        BarKey("命令", action = ACTION_SNIPPETS),
        BarKey("ESC", "\u001b"),
        BarKey("TAB", "\t"),
        BarKey("↑", "\u001b[A"),
        BarKey("HOME", "\u001b[H"),
        BarKey("END", "\u001b[F"),
    )

    /** 默认两行第二行：CTRL/CTRL+C/←/↓/→/输入 */
    val ROW2: List<BarKey> = listOf(
        BarKey("CTRL", action = ACTION_CTRL),
        BarKey("CTRL+C", "\u0003"),
        BarKey("←", "\u001b[D"),
        BarKey("↓", "\u001b[B"),
        BarKey("→", "\u001b[C"),
        BarKey("输入", action = ACTION_IME),
    )

    private val F_SUFFIX = listOf("OP", "OQ", "OR", "OS", "[15~", "[17~", "[18~", "[19~", "[20~", "[21~", "[23~", "[24~")

    /** 可自定义的候选键：Alt、PgUp、PgDn、|、~、/、-、_、:、*、F1–F12。 */
    val EXTRA_CATALOG: List<BarKey> = buildList {
        add(BarKey("ALT", action = ACTION_ALT))
        add(BarKey("PgUp", "\u001b[5~"))
        add(BarKey("PgDn", "\u001b[6~"))
        listOf("|" to "|", "~" to "~", "/" to "/", "-" to "-", "_" to "_", ":" to ":", "*" to "*").forEach { add(BarKey(it.first, it.second)) }
        F_SUFFIX.forEachIndexed { i, s -> add(BarKey("F${i + 1}", "\u001b" + s)) }
    }

    fun normalize(custom: List<String>): List<String> =
        custom.filter { l -> EXTRA_CATALOG.any { it.label == l } }.distinct()

    fun extras(custom: List<String>): List<BarKey> =
        normalize(custom).mapNotNull { l -> EXTRA_CATALOG.firstOrNull { it.label == l } }

    /** 单行模式：命令/CTRL/ESC/TAB/方向 + 附加键 + 输入（横向可滚动）。 */
    fun singleRowKeys(custom: List<String>): List<BarKey> = buildList {
        add(BarKey("命令", action = ACTION_SNIPPETS))
        add(BarKey("CTRL", action = ACTION_CTRL))
        add(BarKey("ESC", "\u001b"))
        add(BarKey("TAB", "\t"))
        add(BarKey("←", "\u001b[D"))
        add(BarKey("↓", "\u001b[B"))
        add(BarKey("↑", "\u001b[A"))
        add(BarKey("→", "\u001b[C"))
        addAll(extras(custom))
        add(BarKey("输入", action = ACTION_IME))
    }
}
