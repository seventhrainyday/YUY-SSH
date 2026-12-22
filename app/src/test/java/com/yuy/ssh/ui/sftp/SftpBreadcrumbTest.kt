package com.yuy.ssh.ui.sftp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SftpBreadcrumbTest {
    @Test
    fun no_double_slash_in_display() {
        assertEquals("/ › home › user", SftpFormat.breadcrumbDisplay("/home/user"))
        assertEquals("/ › home", SftpFormat.breadcrumbDisplay("/home"))
        assertEquals("/", SftpFormat.breadcrumbDisplay("/"))
        assertFalse(SftpFormat.breadcrumbDisplay("/home/user").contains("//"))
        assertFalse(SftpFormat.breadcrumbDisplay("/home").contains("/ /"))
    }
}
