package com.yuy.ssh.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateAsset(
    val name: String,
    val size: Long,
    val url: String,
)

data class UpdateInfo(
    val tag: String,
    val versionName: String,
    val versionCode: Int?,
    val notes: String,
    val assets: List<UpdateAsset>,
    val htmlUrl: String,
)

/**
 * 1.13 检查更新：查 GitHub Release 最新版，与当前 versionCode 比较（只提示升级，不提示降级）。
 * - versionCode 优先从 Release notes 里的 `versionCode N` 读取（tag 只有 versionName）；
 *   没有写时退化为 versionName 语义比较，仍只允许更高版本。
 * - 下载到 cache/updates，严格校验文件大小 == Release 资产 size，否则删除并报错（不装半成品）。
 */
object UpdateChecker {
    const val REPO = "seventhrainyday/YUY-SSH"
    const val API_URL = "https://api.github.com/repos/$REPO/releases/latest"
    private const val UA = "YUY-SSH-UpdateChecker"

    data class Decision(
        val hasUpdate: Boolean,
        val reason: String,
        val info: UpdateInfo? = null,
        val asset: UpdateAsset? = null,
    )

    fun parseRelease(json: String): UpdateInfo? = runCatching {
        val o = JSONObject(json)
        val tag = o.optString("tag_name")
        if (tag.isBlank()) return@runCatching null
        val body = o.optString("body")
        val assetsArr = o.optJSONArray("assets")
        val assets = ArrayList<UpdateAsset>()
        if (assetsArr != null) {
            for (i in 0 until assetsArr.length()) {
                val a = assetsArr.getJSONObject(i)
                assets += UpdateAsset(a.optString("name"), a.optLong("size"), a.optString("browser_download_url"))
            }
        }
        val code = Regex("versionCode\\s*[:：=]?\\s*(\\d+)").find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
        UpdateInfo(
            tag = tag,
            versionName = tag.removePrefix("v").removePrefix("V"),
            versionCode = code,
            notes = body,
            assets = assets,
            htmlUrl = o.optString("html_url"),
        )
    }.getOrNull()

    /** 选当前设备 ABI 对应的签名包；没有精确匹配就用 universal。 */
    fun pickAsset(assets: List<UpdateAsset>, abis: List<String>): UpdateAsset? {
        for (abi in abis) {
            assets.firstOrNull { it.name == "app-$abi-release.apk" }?.let { return it }
        }
        return assets.firstOrNull { it.name == "app-universal-release.apk" }
            ?: assets.firstOrNull { it.name.endsWith("-release.apk") }
    }

    fun compareVersionNames(a: String, b: String): Int {
        fun parts(s: String) = s.trim().removePrefix("v").removePrefix("V").split('-', ' ').first()
            .split('.').map { it.toIntOrNull() ?: 0 }.let { it + List((3 - it.size).coerceAtLeast(0)) { 0 } }
        val pa = parts(a); val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }; val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    fun evaluate(info: UpdateInfo?, currentCode: Int, currentName: String, abis: List<String>): Decision {
        if (info == null) return Decision(false, "没有找到 Release")
        val rc = info.versionCode
        val has = if (rc != null) {
            rc > currentCode
        } else {
            compareVersionNames(info.versionName, currentName) > 0
        }
        if (!has) {
            val why = if (rc != null) "当前已是最新（$currentName / $currentCode ≥ ${info.versionName} / $rc）"
            else "当前已是最新（$currentName ≥ ${info.versionName}）"
            return Decision(false, why, info, null)
        }
        return Decision(true, "发现新版本 ${info.versionName}" + (rc?.let { "（versionCode $it）" } ?: ""), info, pickAsset(info.assets, abis))
    }

    fun summarizeNotes(notes: String, maxChars: Int = 320): String {
        val lines = notes.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("<!--") }
            .map { it.replace(Regex("^#+\\s*"), "").replace(Regex("^[-*]\\s*"), "· ") }
        val out = lines.joinToString("\n") { it }
        return if (out.length <= maxChars) out else out.take(maxChars).trimEnd() + "…"
    }

    suspend fun fetchLatest(): Result<UpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", UA)
            }
            try {
                val code = conn.responseCode
                if (code == 404) return@runCatching null
                if (code !in 200..299) error("GitHub API HTTP $code")
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                parseRelease(text) ?: error("Release 响应无法解析")
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * 下载到 [dest]（先写 .part 再改名）。校验：写入字节数 == 资产 size 且 > 0；返回实际文件。
     */
    suspend fun download(
        asset: UpdateAsset,
        dest: File,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (asset.size <= 0) error("Release 未提供文件大小，无法校验，已取消下载")
            dest.parentFile?.mkdirs()
            val part = File(dest.parentFile, dest.name + ".part")
            val conn = (URL(asset.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "application/octet-stream")
            }
            var written = 0L
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("下载失败：HTTP $code")
                val total = if (conn.contentLengthLong > 0) conn.contentLengthLong else asset.size
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            written += n
                            onProgress(written, total)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            if (written != asset.size) {
                part.delete()
                error("大小校验失败：下载 $written 字节 ≠ Release 资产 ${asset.size} 字节，已删除（不安装半成品）")
            }
            if (dest.exists()) dest.delete()
            if (!part.renameTo(dest)) error("无法保存安装包")
            dest
        }
    }
}
