package com.yuy.ssh.ui.sftp

import org.junit.Assert.assertEquals
import org.junit.Test

class SftpShortPathTest {
    @Test
    fun short_path_keeps_tail_for_deep_paths() {
        assertEquals("/etc", shortPath("/etc"))
        assertEquals("…/data/zdual-dst", shortPath("/opt/data/zdual-dst"))
        assertEquals("…dual-src", shortPath("/opt/data/very/long/directory/path/zdual-src", max = 9))
        assertEquals("/opt/data/zdual-dst", shortPath("/opt/data/zdual-dst", max = 19))
    }
}
