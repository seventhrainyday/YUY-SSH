package com.yuy.ssh.ssh

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 6C SSH Agent 转发实测：JSch（setConfig("ForwardAgent","yes") → ChannelAgentForwarding）把本机已加载的密钥
 * 转发给真实 OpenSSH 9.2（/tmp/yuy-ca-test，127.0.0.1:22025，AuthorizedKeysFile = id_user.pub）。
 * 远端登录后执行嵌套 `ssh` 再连 22025：开了转发 → 经 forwarded agent 认证成功；没开 → Permission denied。
 * 夹具不存在时跳过（搭建步骤见 docs/DEVICE-ACCEPTANCE.md §19）。
 */
class AgentForwardRealSshdTest {

    private fun fixture(): File {
        val dir = File("/tmp/yuy-ca-test")
        assumeTrue("需要 /tmp/yuy-ca-test 夹具（sshd 22025）", File(dir, "id_user").exists())
        return dir
    }

    private fun config(pem: String, forward: Boolean) = SshConnectConfig(
        host = "127.0.0.1",
        port = 22025,
        username = "hermes",
        auth = SshAuth.PrivateKey(pem, null, null),
        connectTimeoutMs = 10_000,
        agentForwarding = forward,
    )

    private val nestedSsh =
        // 输出用 printf 拼出标记，避免 PTY 回显的命令行本身就含 AGENT_NESTED_OK
        "ssh -o BatchMode=yes -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null " +
            "-o PasswordAuthentication=no -p 22025 hermes@127.0.0.1 \"printf 'AGENT%s' _NESTED_OK; echo\"\n"

    private fun runNested(forward: Boolean): String {
        val dir = fixture()
        val pem = File(dir, "id_user").readText()
        val out = StringBuilder()
        val done = CountDownLatch(1)
        val handle = JschEngine().open(
            config = config(pem, forward),
            verifier = { true },
            onOutput = { bytes ->
                out.append(String(bytes, Charsets.UTF_8))
                if (out.contains("AGENT_NESTED_OK") || out.contains("Permission denied")) done.countDown()
            },
            onDisconnected = {},
        )
        try {
            handle.write(nestedSsh.toByteArray())
            // 等输出出现，最多 12 秒；没等到也不当成成功
            done.await(12, TimeUnit.SECONDS)
            // 结束远端嵌套 ssh 之后回显一行标记，便于确认 shell 还活着
            handle.write("echo DONE_MARK\n".toByteArray())
            Thread.sleep(800)
            return out.toString()
        } finally {
            handle.close()
        }
    }

    @Test
    fun agent_forwarding_lets_remote_use_local_key() {
        val out = runNested(forward = true)
        assertTrue("nested ssh via forwarded agent should succeed, got:\n$out", out.contains("AGENT_NESTED_OK"))
    }

    @Test
    fun without_agent_forwarding_nested_ssh_is_rejected() {
        val out = runNested(forward = false)
        assertFalse("nested ssh must not succeed without forwarding, got:\n$out", out.contains("AGENT_NESTED_OK"))
        assertTrue("expected permission denied, got:\n$out", out.contains("Permission denied"))
    }
}
