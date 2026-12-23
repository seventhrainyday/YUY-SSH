package com.yuy.ssh.sshconfig

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun wildcard_defaults_apply_to_later_hosts_and_specific_wins() {
        val text = """
            Host *
              User ops
              Port 2200
            Host web
              HostName 10.0.0.1
            Host db
              HostName 10.0.0.2
              Port 2222
              User postgres
        """.trimIndent()

        val hosts = SshConfigParser.parse(text)
        assertEquals(2, hosts.size)
        val web = hosts.first { it.alias == "web" }
        assertEquals("ops", web.user)
        assertEquals(2200, web.port)
        val db = hosts.first { it.alias == "db" }
        assertEquals("postgres", db.user)
        assertEquals(2222, db.port)
    }

    @Test
    fun parses_proxyjump_identityfile_and_ignores_match_blocks() {
        val text = """
            Host internal
              HostName 10.1.1.1
              ProxyJump ops@bastion:2222,hop2
              IdentityFile "~/.ssh/id_work"
            Match host x
              User ignored
        """.trimIndent()

        val h = SshConfigParser.parse(text).single()
        assertEquals("ops@bastion:2222,hop2", h.proxyJump)
        assertEquals("~/.ssh/id_work", h.identityFile)
        assertEquals("", h.user ?: "")
        assertEquals(listOf("bastion", "hop2"), SshConfigImport.proxyJumpHops(h.proxyJump))
    }

    @Test
    fun proxyjump_none_resets_default_and_multiple_identityfile_keeps_first() {
        val text = """
            Host *
              ProxyJump bastion
              IdentityFile ~/.ssh/a
            Host direct
              HostName 10.2.2.2
              ProxyJump none
              IdentityFile ~/.ssh/b
        """.trimIndent()
        val h = SshConfigParser.parse(text).single()
        assertEquals(null, h.proxyJump)
        assertEquals("~/.ssh/a", h.identityFile)
    }

    @Test
    fun duplicate_host_blocks_keep_first() {
        val text = """
            Host dup
              HostName 10.0.0.1
            Host dup
              HostName 10.0.0.9
        """.trimIndent()
        val hosts = SshConfigParser.parse(text)
        assertEquals(2, hosts.size)
        val plan = SshConfigImport.plan(hosts, emptyList(), emptySet())
        assertEquals(1, plan.items.size)
        assertEquals("10.0.0.1", plan.items[0].host.hostName)
        assertTrue(plan.warnings.any { it.contains("重复") })
    }

    @Test
    fun import_plan_binds_existing_identity_and_resolves_jumps_by_name_or_host() {
        val text = """
            Host bastion
              HostName 203.0.113.9
              User ops
            Host app
              HostName 10.0.0.5
              User deploy
              IdentityFile ~/.ssh/id_ed25519
              ProxyJump bastion
            Host db
              HostName 10.0.0.6
              ProxyJump app
        """.trimIndent()
        val hosts = SshConfigParser.parse(text)
        val existing = listOf(SshExistingConn(id = 7, name = "old-bastion", host = "203.0.113.9"))
        val plan = SshConfigImport.plan(hosts, existing, identityNames = setOf("id_ed25519", "other"))

        assertEquals(3, plan.items.size)
        val app = plan.items.first { it.host.alias == "app" }
        assertEquals("id_ed25519", app.identityName)
        assertEquals(listOf("bastion"), app.jumpNames)
        val db = plan.items.first { it.host.alias == "db" }
        assertEquals(listOf("app"), db.jumpNames)
        assertTrue(plan.warnings.isEmpty())
    }

    @Test
    fun import_plan_warns_on_missing_identity_hop_and_marks_existing_connection() {
        val text = """
            Host app
              HostName 10.0.0.5
              IdentityFile ~/.ssh/id_missing
              ProxyJump ghost
        """.trimIndent()
        val existing = listOf(SshExistingConn(id = 3, name = "app", host = "10.0.0.5"))
        val plan = SshConfigImport.plan(SshConfigParser.parse(text), existing, emptySet())
        val item = plan.items.single()
        assertEquals(3L, item.existingConnectionId)
        assertEquals(null, item.identityName)
        assertTrue(item.jumpNames.isEmpty())
        assertEquals(2, plan.warnings.size)
    }
}
