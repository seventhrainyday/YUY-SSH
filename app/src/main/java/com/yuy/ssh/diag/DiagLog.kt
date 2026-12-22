package com.yuy.ssh.diag

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tiny in-memory ring buffer for the diagnostic bundle.
 * NEVER pass passwords / private keys / passphrases here - only event text.
 */
object DiagLog {
    private const val MAX = 100
    private val lines = ArrayDeque<String>()

    @Synchronized
    fun add(tag: String, message: String) {
        val ts = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date())
        lines.addLast("$ts [$tag] $message".take(300))
        while (lines.size > MAX) lines.removeFirst()
    }

    @Synchronized
    fun dump(): List<String> = lines.toList()
}
