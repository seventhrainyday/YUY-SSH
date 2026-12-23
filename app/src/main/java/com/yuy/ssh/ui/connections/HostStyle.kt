package com.yuy.ssh.ui.connections

import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.ZoneId

/** Pure helpers for host cards (avatar color, expiry/last-used labels). */
object HostStyle {
    /** Avatar palette: dark, saturated, white initials reach >= 4.5:1 contrast on every entry. */
    internal val avatarPalette = listOf(
        Color(0xFF0C7D63),
        Color(0xFF2F6FBF),
        Color(0xFF8E44AD),
        Color(0xFFA06609),
        Color(0xFF117A8B),
        Color(0xFFC0392B),
        Color(0xFF3E7B27),
        Color(0xFF5B4B8A),
    )

    /** Deterministic FNV-1a hash so the same group/host keeps the same colour. */
    fun avatarColor(key: String): Color {
        if (key.isEmpty()) return avatarPalette[0]
        var h = 0x811C9DC5.toInt()
        for (ch in key) h = (h xor ch.code) * 0x01000193
        // final avalanche mix (FNV-1a alone clusters short similar names)
        h = h xor (h ushr 16)
        h *= 0x7FEB352D
        h = h xor (h ushr 15)
        return avatarPalette[Math.floorMod(h, avatarPalette.size)]
    }

    /** Squircle gradient (two stops) for the avatar badge, stable per key. */
    fun avatarGradient(key: String): List<Color> {
        val base = avatarColor(key)
        val i = avatarPalette.indexOf(base)
        val second = avatarPalette[(i + 3 + (i % 2)) % avatarPalette.size]
        return listOf(base, second)
    }

    /**
     * Avatar key used by BOTH the host list and the host detail page:
     * group name when the host belongs to a group (same group = same colour),
     * otherwise the host itself so ungrouped hosts still differ.
     */
    fun avatarKey(groupName: String?, host: String, id: Long = 0L): String =
        groupName?.takeIf { it.isNotBlank() } ?: (host.ifBlank { "?" } + "#" + id)

    fun initialOf(name: String): String =
        name.trim().takeIf { it.isNotEmpty() }?.substring(0, 1)?.uppercase() ?: "?"

    /** Days until expiry (negative = already expired). null when no expiry. */
    fun daysLeft(expireAt: Long?, now: Long): Long? =
        expireAt?.let { Math.floorDiv(it - now, 86_400_000L) }

    fun expiryLabel(expireAt: Long?, now: Long): String? {
        val d = daysLeft(expireAt, now) ?: return null
        return when {
            d < 0 -> "已过期 ${-d} 天"
            d == 0L -> "今天到期"
            else -> "剩 $d 天"
        }
    }

    fun isExpired(expireAt: Long?, now: Long): Boolean = (daysLeft(expireAt, now) ?: 1) < 0

    /** Expiring within 7 days (red highlight). */
    fun isExpiringSoon(expireAt: Long?, now: Long): Boolean {
        val d = daysLeft(expireAt, now) ?: return false
        return d in 0..7
    }

    fun lastUsedLabel(lastUsedAt: Long?, now: Long): String? {
        if (lastUsedAt == null || lastUsedAt <= 0) return null
        val diff = now - lastUsedAt
        return when {
            diff < 60_000 -> "刚刚使用"
            diff < 3_600_000 -> "${diff / 60_000} 分钟前"
            diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
            diff < 7 * 86_400_000 -> "${diff / 86_400_000} 天前"
            else -> Instant.ofEpochMilli(lastUsedAt).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        }
    }

    fun dayString(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}
