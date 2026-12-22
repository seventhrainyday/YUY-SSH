package com.yuy.ssh.ssh

import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpATTRS
import com.jcraft.jsch.SftpProgressMonitor
import com.jcraft.jsch.SftpException as JschSftpException
import java.io.InputStream
import java.io.OutputStream

enum class SftpErrorKind {
    NO_SUBSYSTEM,
    PERMISSION_DENIED,
    NOT_FOUND,
    DISCONNECTED,
    TIMEOUT,
    NO_SPACE,
    ALREADY_EXISTS,
    NOT_A_DIR,
    OTHER,
}

/** A classified SFTP error with a user-facing message. */
class SftpException(
    val kind: SftpErrorKind,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/** Thrown when a transfer is cancelled by the progress callback. */
class SftpCancelledException : Exception("已取消")

/**
 * A dedicated SFTP channel over its own SSH connection (independent from terminal
 * sessions). All calls are blocking; call them from an IO dispatcher.
 */
interface SftpSession : AutoCloseable {
    /** The user's home directory (`realpath(".")`), or "/" when unavailable. */
    val home: String

    fun realpath(path: String): String
    fun list(path: String): List<SftpEntry>
    fun stat(path: String): SftpEntry
    fun mkdir(path: String)
    fun rename(oldPath: String, newPath: String)
    /** Deletes a file, or an (empty) directory. */
    fun delete(path: String)
    fun chmod(path: String, mode: Int)

    /**
     * Streams the remote file into [sink]. [onProgress] gets (transferred, total) and
     * returning false cancels the transfer (throws [SftpCancelledException]).
     */
    fun download(path: String, sink: OutputStream, onProgress: (Long, Long) -> Boolean)

    /**
     * Streams [source] to [destPath] atomically (temp file -> size check -> rename).
     * [total] is for progress and size verification (may be -1 when unknown).
     */
    fun upload(destPath: String, source: InputStream, total: Long, onProgress: (Long, Long) -> Boolean)

    override fun close()
}

/** Maps raw JSch exceptions to classified, user-facing [SftpException]s. */
object SftpErrors {

    const val HINT_NO_SUBSYSTEM =
        "服务器未提供 SFTP 子系统（常见于 Alpine / Dropbear 最小系统）。" +
            "可在服务器安装 openssh-sftp-server（Alpine: apk add openssh-sftp-server）后重试。"

    fun map(e: Throwable): SftpException {
        if (e is SftpException) return e
        if (e is JschSftpException) return fromSftpId(e.id, e.message ?: "", e)
        val msg = e.message ?: ""
        val lower = msg.lowercase()
        return when {
            lower.contains("channel request failed") ||
                lower.contains("channel is not opened") ||
                lower.contains("failed to send channel request") ||
                lower.contains("unknown channel type") ||
                lower.contains("sftp") && lower.contains("not") ->
                SftpException(SftpErrorKind.NO_SUBSYSTEM, HINT_NO_SUBSYSTEM, e)

            lower.contains("timeout") || lower.contains("timed out") ->
                SftpException(SftpErrorKind.TIMEOUT, "连接超时（timeout）。请检查网络或加大超时后重试。", e)

            e is JSchException && (lower.contains("session is down") ||
                lower.contains("not connected") ||
                lower.contains("connection is closed") ||
                lower.contains("broken pipe")) ->
                SftpException(SftpErrorKind.DISCONNECTED, "会话已断开（连接被关闭），请重试。", e)

            lower.contains("permission denied") ->
                SftpException(SftpErrorKind.PERMISSION_DENIED, "权限不足（Permission denied）。", e)

            lower.contains("no space") || lower.contains("disk full") ->
                SftpException(SftpErrorKind.NO_SPACE, "远程磁盘空间不足（No space left on device）。", e)

            lower.contains("no such file") ->
                SftpException(SftpErrorKind.NOT_FOUND, "文件或目录不存在。", e)

            lower.contains("not a directory") ->
                SftpException(SftpErrorKind.NOT_A_DIR, "目标不是目录。", e)

            else -> SftpException(SftpErrorKind.OTHER, "SFTP 错误：$msg", e)
        }
    }

    private fun fromSftpId(id: Int, msg: String, e: Throwable): SftpException = when (id) {
        2 -> SftpException(SftpErrorKind.NOT_FOUND, "文件或目录不存在。", e)          // SSH_FX_NO_SUCH_FILE
        3 -> SftpException(SftpErrorKind.PERMISSION_DENIED, "权限不足（Permission denied）。", e) // SSH_FX_PERMISSION_DENIED
        4 -> if (msg.contains("no space", true) || msg.contains("disk full", true)) {
            SftpException(SftpErrorKind.NO_SPACE, "远程磁盘空间不足。", e)
        } else {
            SftpException(SftpErrorKind.OTHER, "SFTP 操作失败：$msg", e)
        }
        6, 7 -> SftpException(SftpErrorKind.DISCONNECTED, "会话已断开，请重试。", e)   // NO_CONNECTION / CONNECTION_LOST
        11 -> SftpException(SftpErrorKind.NO_SPACE, "远程磁盘空间不足。", e)           // NO_SPACE_ON_FILESYSTEM
        else -> SftpException(SftpErrorKind.OTHER, "SFTP 错误（$id）：$msg", e)
    }
}

/** [SftpSession] backed by a JSch [ChannelSftp] on a dedicated [Session]. */
internal class JschSftpSession(
    private val session: Session,
    private val ftp: ChannelSftp,
    private val hops: List<Session>,
) : SftpSession {

    // ChannelSftp is not thread-safe; serialise operations.
    private val lock = Any()

    override val home: String by lazy { runCatching { ftp.realpath(".") }.getOrDefault("/") }

    override fun realpath(path: String): String = guarded { ftp.realpath(path) }

    override fun list(path: String): List<SftpEntry> = guarded {
        @Suppress("UNCHECKED_CAST")
        val vec = ftp.ls(path) as java.util.Vector<ChannelSftp.LsEntry>
        val prefix = if (path.endsWith("/")) path else "$path/"
        val out = ArrayList<SftpEntry>(vec.size)
        for (e in vec) {
            val n = e.filename
            if (n == "." || n == "..") continue
            val a: SftpATTRS = e.attrs
            val full = prefix + n
            var isDir = a.isDir
            val isLink = a.isLink
            var target: String? = null
            if (isLink) {
                target = runCatching { ftp.readlink(full) }.getOrNull()
                // Follow the link to decide whether it points at a directory.
                isDir = runCatching { ftp.stat(full).isDir }.getOrDefault(false)
            }
            out.add(
                SftpEntry(
                    name = n,
                    path = full,
                    isDir = isDir,
                    size = a.size,
                    modifiedAt = a.mTime.toLong() * 1000L,
                    permissions = a.permissions,
                    isSymlink = isLink,
                    linkTarget = target,
                    ownerId = runCatching { a.getUId() }.getOrDefault(-1),
                    groupId = runCatching { a.getGId() }.getOrDefault(-1),
                )
            )
        }
        out.sortedWith(compareByDescending<SftpEntry> { it.isDir }.thenBy { it.name.lowercase() })
    }

    override fun stat(path: String): SftpEntry = guarded {
        val a = ftp.stat(path)
        SftpEntry(
            name = path.substringAfterLast('/').ifEmpty { path },
            path = path,
            isDir = a.isDir,
            size = a.size,
            modifiedAt = a.mTime.toLong() * 1000L,
            permissions = a.permissions,
            isSymlink = a.isLink,
            ownerId = runCatching { a.getUId() }.getOrDefault(-1),
            groupId = runCatching { a.getGId() }.getOrDefault(-1),
        )
    }

    override fun mkdir(path: String) = guarded { ftp.mkdir(path) }

    override fun rename(oldPath: String, newPath: String) = guarded { ftp.rename(oldPath, newPath) }

    override fun delete(path: String) = guarded {
        val attrs = runCatching { ftp.stat(path) }.getOrNull()
        if (attrs != null && attrs.isDir) ftp.rmdir(path) else ftp.rm(path)
    }

    override fun chmod(path: String, mode: Int) = guarded { ftp.chmod(mode, path) }

    override fun download(path: String, sink: OutputStream, onProgress: (Long, Long) -> Boolean) {
        var cancelled = false
        val monitor = object : SftpProgressMonitor {
            private var moved = 0L
            private var total = -1L
            override fun init(op: Int, src: String, dest: String, max: Long) {
                total = max
                moved = 0
                onProgress(0, max)
            }

            override fun count(count: Long): Boolean {
                moved += count
                val cont = onProgress(moved, total)
                if (!cont) cancelled = true
                return cont
            }

            override fun end() {}
        }
        try {
            synchronized(lock) { ftp.get(path, sink, monitor) }
        } catch (e: Throwable) {
            if (cancelled) throw SftpCancelledException()
            throw translate(e)
        }
        if (cancelled) throw SftpCancelledException()
    }

    /**
     * Atomic upload: stream into a unique temp file in the same directory, verify the
     * size, then rename over [destPath] (keeping the previous permission bits).
     * On cancel/failure the temp file is removed and the destination is untouched.
     *
     * Note on rename: SSH_FXP_RENAME (what JSch's ChannelSftp.rename sends) does not
     * overwrite an existing target on OpenSSH. We try the plain rename first (works when
     * the target doesn't exist / server allows overwrite); if the server refuses, we
     * delete the target then rename. That fallback has a small window where the file is
     * missing if the second rename fails — documented and accepted (no posix-rename
     * extension support in JSch).
     */
    override fun upload(destPath: String, source: InputStream, total: Long, onProgress: (Long, Long) -> Boolean) {
        var cancelled = false
        val monitor = object : SftpProgressMonitor {
            private var moved = 0L
            override fun init(op: Int, src: String, dest: String, max: Long) {
                moved = 0
                onProgress(0, if (max > 0) max else total)
            }

            override fun count(count: Long): Boolean {
                moved += count
                val cont = onProgress(moved, if (total > 0) total else -1L)
                if (!cont) cancelled = true
                return cont
            }

            override fun end() {}
        }

        val slash = destPath.lastIndexOf('/')
        val parent = if (slash > 0) destPath.substring(0, slash) else ""
        val base = destPath.substring(slash + 1)
        val tmpPath = (if (parent.isEmpty()) "" else "$parent/") + ".$base.yuy-tmp-${System.nanoTime()}"
        val oldPerm = runCatching { synchronized(lock) { ftp.stat(destPath).permissions } }.getOrNull()

        var replaced = false
        try {
            synchronized(lock) { ftp.put(source, tmpPath, monitor, ChannelSftp.OVERWRITE) }
            if (cancelled) throw SftpCancelledException()

            // verify what actually landed on the server before replacing the target
            val written = runCatching { synchronized(lock) { ftp.stat(tmpPath).size } }.getOrNull()
            if (total > 0 && written != null && written != total) {
                throw IllegalStateException("写入校验失败：服务器 $written 字节 ≠ 源 $total 字节")
            }

            try {
                synchronized(lock) { ftp.rename(tmpPath, destPath) }
            } catch (e: Throwable) {
                // target exists and server refuses overwrite -> delete + rename (small risk window)
                runCatching { synchronized(lock) { ftp.rm(destPath) } }
                synchronized(lock) { ftp.rename(tmpPath, destPath) }
            }
            replaced = true
            if (oldPerm != null && oldPerm != 0) {
                runCatching { synchronized(lock) { ftp.chmod(oldPerm, destPath) } }
            }
        } catch (e: Throwable) {
            if (cancelled) throw SftpCancelledException()
            if (e is SftpException || e is SftpCancelledException) throw e
            throw translate(e)
        } finally {
            if (!replaced) runCatching { synchronized(lock) { ftp.rm(tmpPath) } }
        }
    }

    override fun close() {
        runCatching { ftp.disconnect() }
        for (s in hops.asReversed()) runCatching { s.disconnect() }
    }

    private inline fun <T> guarded(block: () -> T): T =
        try {
            synchronized(lock) { block() }
        } catch (e: Throwable) {
            throw translate(e)
        }

    private fun translate(e: Throwable): Exception = when {
        e is SftpCancelledException -> e
        e is SftpException -> e
        else -> SftpErrors.map(e)
    }
}
