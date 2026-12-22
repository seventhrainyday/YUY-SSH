package com.pocketssh.sshconfig

import org.junit.Assert.assertEquals
import org.junit.Test

class SshConfigParserTest {

    @Test
    fun parses_hosts_and_ignores_wildcards() {
        val text = """
            # a comment
            Host web
              HostName 10.0.0.1
              Port 2222
              User root
            Host db api
              HostName db.example.com
              User deploy
              IdentityFile ~/.ssh/id_ed25519
            Host *
              Port 22
        """.trimIndent()

        val hosts = SshConfigParser.parse(text)
        assertEquals(3, hosts.size)

        val web = hosts.first { it.alias == "web" }
        assertEquals("10.0.0.1", web.hostName)
        assertEquals(2222, web.port)
        assertEquals("root", web.user)

        val api = hosts.first { it.alias == "api" }
        assertEquals("db.example.com", api.hostName)
        assertEquals("deploy", api.user)
        assertEquals(22, api.port)
    }

    @Test
    fun alias_without_hostname_uses_alias_and_defaults() {
        val host = SshConfigParser.parse("Host solo\n  User bob").single()
        assertEquals("solo", host.hostName)
        assertEquals("bob", host.user)
        assertEquals(22, host.port)
    }
}
