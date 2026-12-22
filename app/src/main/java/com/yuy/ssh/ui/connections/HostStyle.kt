package com.yuy.ssh.ui.connections

import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.ZoneId

/** Pure helpers for host cards (avatar color, expiry/last-used labels). */
object HostStyle {
    private val palette = listOf(
        Color(0xFF35C4A0),
        Color(0xFF5B9DFF),
        Color(0xFFC586C0),
        Color(0xFFE0C069),
        Color(0xFF56B6C2),
        Color(0xFFFF8B6B),
        Color(0xFF8FBF6A),
        Color(0xFFB39DDB),
    )

    fun avatarColor(key: String): Color {
        if (key.isEmpty()) return palette[0]
        val idx = ((key.hashCode() % palette.size) + palette.size) % palette.size
        return palette[idx]
    }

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
