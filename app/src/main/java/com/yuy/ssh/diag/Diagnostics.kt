package com.yuy.ssh.diag

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Builds a redacted diagnostic bundle (no password / private key / passphrase ever). */
object Diagnostics {

    data class Counts(
        val connections: Int = 0,
        val snippets: Int = 0,
        val identities: Int = 0,
        val knownHosts: Int = 0,
        val proxies: Int = 0,
        val forwards: Int = 0,
    )

    fun build(
        context: Context,
        counts: Counts,
        theme: String = "",
        terminalTheme: String = "",
        terminalFontSp: Float = 0f,
    ): String {
        val pkg = context.packageManager
        val info = runCatching { pkg.getPackageInfo(context.packageName, 0) }.getOrNull()
        val versionName = info?.versionName ?: "?"
        val versionCode = if (Build.VERSION.SDK_INT >= 28) {
            info?.longVersionCode?.toString() ?: "?"
        } else {
            @Suppress("DEPRECATION") info?.versionCode?.toString() ?: "?"
        }
        val dm = context.resources.displayMetrics
        val sb = StringBuilder()
        sb.appendLine("YUY-SSH 诊断包（已脱敏：不含密码 / 私钥 / 口令）")
        sb.appendLine("生成时间: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date()))
        sb.appendLine("版本: $versionName ($versionCode)  包名: ${context.packageName}")
        sb.appendLine("设备: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        sb.appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
        sb.appendLine("屏幕: ${dm.widthPixels}x${dm.heightPixels} @ ${dm.densityDpi}dpi")
        sb.appendLine("语言: ${Locale.getDefault()}  时区: ${TimeZone.getDefault().id}")
        sb.appendLine("主题: $theme  终端配色: $terminalTheme  字号: ${terminalFontSp}sp")
        sb.appendLine("数据: 连接 ${counts.connections} · 片段 ${counts.snippets} · 密钥 ${counts.identities} · 已知主机 ${counts.knownHosts} · 代理 ${counts.proxies} · 转发 ${counts.forwards}")
        sb.appendLine("--- 最近事件（脱敏日志） ---")
        val logs = DiagLog.dump()
        if (logs.isEmpty()) sb.appendLine("(无)") else logs.forEach { sb.appendLine(it) }
        return sb.toString()
    }
}
