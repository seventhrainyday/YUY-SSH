package com.yuy.ssh.ui.sftp

import com.yuy.ssh.ssh.SftpEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SftpFormatTest {

    @Test
    fun human_size() {
        assertEquals("0 B", SftpFormat.humanSize(0))
        assertEquals("512 B", SftpFormat.humanSize(512))
        assertEquals("1.0 KB", SftpFormat.humanSize(1024))
        assertEquals("1.5 KB", SftpFormat.humanSize(1536))
        assertEquals("1.0 MB", SftpFormat.humanSize(1024L * 1024))
        assertEquals("—", SftpFormat.humanSize(-1))
    }

    @Test
    fun permissions() {
        assertEquals("0644", SftpFormat.octal(0x1A4))
        assertEquals("-rw-r--r--", SftpFormat.rwx(0x1A4, isDir = false))
        assertEquals("drwxr-xr-x", SftpFormat.rwx(0x1ED, isDir = true))
    }

    @Test
    fun text_detection() {
        assertTrue(SftpFormat.isProbablyText("hello 你好".toByteArray()))
        assertTrue(SftpFormat.isProbablyText(ByteArray(0)))
        assertFalse(SftpFormat.isProbablyText(byteArrayOf(1, 0, 2)))
        assertFalse(SftpFormat.isProbablyText(byteArrayOf(0xC3.toByte(), 0x28)))
    }

    private fun entry(name: String, dir: Boolean = false, size: Long = 0, time: Long = 0) =
        SftpEntry(name = name, path = "/$name", isDir = dir, size = size, modifiedAt = time)

    @Test
    fun filter_and_sort() {
        val list = listOf(
            entry("b.txt", size = 30, time = 2),
            entry("dir", dir = true, time = 1),
            entry(".hidden", size = 1, time = 9),
            entry("a.txt", size = 10, time = 3),
        )
        // hidden filtered by default; dirs first; name asc
        val r1 = SftpFormat.filterAndSort(list, "", showHidden = false, sort = SftpSort.NAME, ascending = true)
        assertEquals(listOf("dir", "a.txt", "b.txt"), r1.map { it.name })

        // hidden shown
        val r2 = SftpFormat.filterAndSort(list, "", showHidden = true, sort = SftpSort.NAME, ascending = true)
        assertTrue(r2.any { it.name == ".hidden" })

        // query filter (case-insensitive)
        val r3 = SftpFormat.filterAndSort(list, "TXT", showHidden = false, sort = SftpSort.NAME, ascending = true)
        assertEquals(listOf("a.txt", "b.txt"), r3.map { it.name })

        // size sort descending (dirs still first)
        val r4 = SftpFormat.filterAndSort(list, "", showHidden = false, sort = SftpSort.SIZE, ascending = false)
        assertEquals("b.txt", r4[1].name) // dir first, then largest
    }

    @Test
    fun paths() {
        assertEquals(listOf("/" to "/", "a" to "/a", "b" to "/a/b"), SftpFormat.breadcrumbs("/a/b"))
        assertEquals("/a", SftpFormat.parentOf("/a/b"))
        assertEquals("/", SftpFormat.parentOf("/a"))
        assertEquals("/", SftpFormat.parentOf("/"))
        assertEquals("/x", SftpFormat.joinPath("/", "x"))
        assertEquals("/a/x", SftpFormat.joinPath("/a", "x"))
    }

    @Test
    fun file_kinds() {
        assertEquals(SftpFileKind.DIR, SftpFormat.fileKind("x", isDir = true))
        assertEquals(SftpFileKind.IMAGE, SftpFormat.fileKind("a.PNG", isDir = false))
        assertEquals(SftpFileKind.ARCHIVE, SftpFormat.fileKind("a.zip", isDir = false))
        assertEquals(SftpFileKind.CODE, SftpFormat.fileKind("a.kt", isDir = false))
        assertEquals(SftpFileKind.OTHER, SftpFormat.fileKind("a.bin", isDir = false))
    }
}
