package com.yuy.ssh.update

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateCheckerTest {

    private val releaseJson = """
        {
          "tag_name": "v1.13.0",
          "html_url": "https://github.com/seventhrainyday/YUY-SSH/releases/tag/v1.13.0",
          "body": "# v1.13.0\n\n## 新功能\n- 拖拽排序\n- 检查更新\n\nversionCode 44\n",
          "assets": [
            {"name": "app-arm64-v8a-release.apk", "size": 11000000, "browser_download_url": "https://example/dl/arm64"},
            {"name": "app-armeabi-v7a-release.apk", "size": 10000000, "browser_download_url": "https://example/dl/v7a"},
            {"name": "app-x86_64-release.apk", "size": 10500000, "browser_download_url": "https://example/dl/x86_64"},
            {"name": "app-universal-release.apk", "size": 20000000, "browser_download_url": "https://example/dl/univ"}
          ]
        }
    """.trimIndent()

    @Test
    fun parse_release_reads_tag_version_code_notes_and_assets() {
        val info = UpdateChecker.parseRelease(releaseJson)!!
        assertEquals("v1.13.0", info.tag)
        assertEquals("1.13.0", info.versionName)
        assertEquals(44, info.versionCode)
        assertEquals(4, info.assets.size)
        assertTrue(info.notes.contains("拖拽排序"))
        assertEquals(null, UpdateChecker.parseRelease("{}"))
    }

    @Test
    fun evaluate_only_offers_newer_versions_and_never_downgrade() {
        val info = UpdateChecker.parseRelease(releaseJson)!!
        val abis = listOf("arm64-v8a", "armeabi-v7a")

        // 当前 44，远端 44 → 已是最新
        val same = UpdateChecker.evaluate(info, currentCode = 44, currentName = "1.13.0", abis = abis)
        assertFalse(same.hasUpdate); assertTrue(same.reason.contains("已是最新"))

        // 当前 43 → 有新版，选 arm64 包
        val older = UpdateChecker.evaluate(info, currentCode = 43, currentName = "1.12.1", abis = abis)
        assertTrue(older.hasUpdate)
        assertEquals("app-arm64-v8a-release.apk", older.asset?.name)

        // 当前 45（比 Release 新，例如内测版）→ 不提示降级
        val newer = UpdateChecker.evaluate(info, currentCode = 45, currentName = "1.14.0", abis = abis)
        assertFalse(newer.hasUpdate)
        assertTrue(newer.reason.contains("已是最新"))
    }

    @Test
    fun evaluate_falls_back_to_name_compare_when_notes_lack_version_code() {
        val noCode = UpdateChecker.parseRelease(
            """{"tag_name":"v1.13.1","body":"notes","assets":[]}"""
        )!!
        assertEquals(null, noCode.versionCode)
        assertTrue(UpdateChecker.evaluate(noCode, 44, "1.13.0", listOf("x86_64")).hasUpdate)
        assertFalse(UpdateChecker.evaluate(noCode, 44, "1.14.0", listOf("x86_64")).hasUpdate)
        // 降级：远端 1.12.9 < 当前 1.13.0
        val oldTag = UpdateChecker.parseRelease("""{"tag_name":"v1.12.9","body":"","assets":[]}""")!!
        assertFalse(UpdateChecker.evaluate(oldTag, 43, "1.13.0", listOf("x86_64")).hasUpdate)
    }

    @Test
    fun pick_asset_matches_abi_and_falls_back_to_universal() {
        val assets = UpdateChecker.parseRelease(releaseJson)!!.assets
        assertEquals("app-arm64-v8a-release.apk", UpdateChecker.pickAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))?.name)
        assertEquals("app-armeabi-v7a-release.apk", UpdateChecker.pickAsset(assets, listOf("armeabi-v7a"))?.name)
        assertEquals("app-x86_64-release.apk", UpdateChecker.pickAsset(assets, listOf("x86_64", "x86"))?.name)
        assertEquals("app-universal-release.apk", UpdateChecker.pickAsset(assets, listOf("riscv64"))?.name)
    }

    @Test
    fun notes_summary_strips_markdown_and_truncates() {
        val s = UpdateChecker.summarizeNotes("# 标题\n## 改动\n- 第一项\n* 第二项\n\n正文")
        assertFalse(s.startsWith("#"))
        assertTrue(s.contains("· 第一项"))
        assertTrue(s.contains("· 第二项"))
        val long = UpdateChecker.summarizeNotes((1..100).joinToString("\n") { "line $it" }, maxChars = 40)
        assertTrue(long.length <= 41)
        assertTrue(long.endsWith("…"))
    }

    @Test
    fun download_verifies_size_and_refuses_partial_file() = runBlocking {
        val payload = ByteArray(4096) { (it % 251).toByte() }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/ok.apk") { ex ->
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val dir = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "yuy-update-test-${System.nanoTime()}").apply { mkdirs() }

            // 大小一致 → 成功
            val good = UpdateAsset("ok.apk", payload.size.toLong(), "$base/ok.apk")
            val f = UpdateChecker.download(good, File(dir, "ok.apk")).getOrThrow()
            assertEquals(payload.size.toLong(), f.length())

            // 资产 size 与实际不符 → 失败并删除 .part（不落半成品）
            val bad = UpdateAsset("bad.apk", payload.size.toLong() + 10, "$base/ok.apk")
            val res = UpdateChecker.download(bad, File(dir, "bad.apk"))
            assertTrue(res.isFailure)
            assertTrue(res.exceptionOrNull()!!.message!!.contains("大小校验失败"))
            assertFalse(File(dir, "bad.apk").exists())
            assertFalse(File(dir, "bad.apk.part").exists())

            // size 未知（0）→ 直接拒绝
            val noSize = UpdateAsset("none.apk", 0, "$base/ok.apk")
            assertTrue(UpdateChecker.download(noSize, File(dir, "none.apk")).isFailure)
        } finally {
            server.stop(0)
        }
    }
}
