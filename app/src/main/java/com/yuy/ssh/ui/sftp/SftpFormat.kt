package com.yuy.ssh.ui.sftp

import com.yuy.ssh.ssh.SftpEntry
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.text.SimpleDateFormat
import java.util.Date

enum class SftpSort { NAME, SIZE, TIME }

enum class SftpFileKind { DIR, IMAGE, TEXT, ARCHIVE, CODE, OTHER }

/** Pure formatting / filtering helpers for the SFTP screen (unit-tested). */
object SftpFormat {
    /** 同名改名规则（双栏/本机传输共用）：`name (1).ext`、`name (2).ext`… */
    fun uniqueName(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (true) {
            val cand = "$base ($i)$ext"
            if (cand !in taken) return cand
            i++
        }
    }


    fun humanSize(bytes: Long): String {
        if (bytes < 0) return "—"
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB", "PB")
        var v = bytes.toDouble() / 1024.0
        var i = 0
        while (v >= 1024 && i < units.size - 1) {
            v /= 1024.0
            i++
        }
        return "%.1f %s".format(v, units[i])
    }

    fun formatTime(millis: Long): String {
        if (millis <= 0) return "—"
        return SimpleDateFormat("yyyy-MM-dd HH:mm").format(Date(millis))
    }

    fun octal(mode: Int): String = "%04o".format(mode and 0x1FF)

    fun rwx(mode: Int, isDir: Boolean): String {
        val chars = CharArray(9) { '-' }
        val masks = intArrayOf(256, 128, 64, 32, 16, 8, 4, 2, 1)
        val letters = charArrayOf('r', 'w', 'x', 'r', 'w', 'x', 'r', 'w', 'x')
        for (i in 0..8) if ((mode and masks[i]) != 0) chars[i] = letters[i]
        return (if (isDir) "d" else "-") + String(chars)
    }

    /** Heuristic: no NUL bytes in the first 8 KiB and valid UTF-8. */
    fun isProbablyText(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val limit = minOf(bytes.size, 8192)
        for (i in 0 until limit) if (bytes[i].toInt() == 0) return false
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
            true
        } catch (_: CharacterCodingException) {
            false
        }
    }

    fun filterAndSort(
        entries: List<SftpEntry>,
        query: String,
        showHidden: Boolean,
        sort: SftpSort,
        ascending: Boolean,
    ): List<SftpEntry> {
        val q = query.trim().lowercase()
        val filtered = entries.filter {
            (showHidden || !it.name.startsWith(".")) &&
                (q.isEmpty() || it.name.lowercase().contains(q))
        }
        val base: Comparator<SftpEntry> = when (sort) {
            SftpSort.NAME -> compareBy { it.name.lowercase() }
            SftpSort.SIZE -> compareBy { it.size }
            SftpSort.TIME -> compareBy { it.modifiedAt }
        }
        val ordered = if (ascending) base else base.reversed()
        return filtered.sortedWith(compareByDescending<SftpEntry> { it.isDir }.then(ordered))
    }

    /** Breadcrumb display text, e.g. "/home/user" -> "/ › home › user" (no "//" doubling). */
    fun breadcrumbDisplay(path: String): String =
        breadcrumbs(path).joinToString(" › ") { it.first }

    fun breadcrumbs(path: String): List<Pair<String, String>> {
        val parts = path.split('/').filter { it.isNotEmpty() }
        val out = ArrayList<Pair<String, String>>()
        out.add("/" to "/")
        var acc = ""
        for (p in parts) {
            acc = "$acc/$p"
            out.add(p to acc)
        }
        return out
    }

    fun parentOf(path: String): String {
        val p = path.trimEnd('/')
        if (p.isEmpty()) return "/"
        val idx = p.lastIndexOf('/')
        return if (idx <= 0) "/" else p.substring(0, idx)
    }

    fun joinPath(dir: String, name: String): String =
        if (dir == "/" || dir.isEmpty()) "/$name" else "${dir.trimEnd('/')}/$name"

    fun fileKind(name: String, isDir: Boolean, isSymlink: Boolean = false): SftpFileKind {
        if (isDir) return SftpFileKind.DIR
        if (isSymlink) return SftpFileKind.OTHER
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "ico" -> SftpFileKind.IMAGE
            "zip", "tar", "gz", "tgz", "bz2", "xz", "7z", "rar" -> SftpFileKind.ARCHIVE
            "sh", "kt", "java", "py", "js", "ts", "json", "yaml", "yml", "toml", "xml", "ini", "conf", "cfg", "sql" -> SftpFileKind.CODE
            "txt", "md", "log", "csv", "conf2" -> SftpFileKind.TEXT
            else -> SftpFileKind.OTHER
        }
    }
}
