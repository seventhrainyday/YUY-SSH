package com.yuy.ssh.ui.connections

/** Pure policy: when should we raise an expiry reminder for a host. */
object ExpiryPolicy {
    const val DEFAULT_DAYS = 7

    fun shouldNotify(expireAt: Long?, now: Long, days: Int = DEFAULT_DAYS): Boolean {
        val d = HostStyle.daysLeft(expireAt, now) ?: return false
        return d in 0..days.toLong()
    }
}
