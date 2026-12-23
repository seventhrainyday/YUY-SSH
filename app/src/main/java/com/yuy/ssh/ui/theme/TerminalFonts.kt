package com.yuy.ssh.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import java.io.File

/** 5C: bundled + user-imported terminal fonts. */
data class TerminalFontOption(val id: String, val label: String, val license: String = "")

object TerminalFonts {
    val all: List<TerminalFontOption> = listOf(
        TerminalFontOption("system", "系统等宽"),
        TerminalFontOption("jetbrains", "JetBrains Mono", "OFL-1.1"),
        TerminalFontOption("fira", "Fira Code", "OFL-1.1"),
        TerminalFontOption("cascadia", "Cascadia Code", "OFL-1.1"),
    )

    val bundledLicense = "SIL Open Font License 1.1 (JetBrains Mono, Fira Code, Cascadia Code)"

    const val IMPORTED_ID = "imported"

    private fun resId(id: String): Int? = when (id) {
        "jetbrains" -> com.yuy.ssh.R.font.jetbrains_mono
        "fira" -> com.yuy.ssh.R.font.fira_code
        "cascadia" -> com.yuy.ssh.R.font.cascadia_code
        else -> null
    }

    fun labelFor(id: String): String =
        all.firstOrNull { it.id == id }?.label ?: if (id == IMPORTED_ID) "已导入字体" else "系统等宽"

    /** Resolves the Typeface for a font id; falls back to MONOSPACE on any error. */
    fun typefaceFor(context: Context, id: String, importedPath: String? = null): Typeface {
        if (id == IMPORTED_ID && !importedPath.isNullOrBlank()) {
            val f = File(importedPath)
            if (f.exists()) {
                runCatching { return Typeface.createFromFile(f) }
            }
            return Typeface.MONOSPACE
        }
        val res = resId(id) ?: return Typeface.MONOSPACE
        return runCatching { ResourcesCompat.getFont(context, res) }.getOrNull() ?: Typeface.MONOSPACE
    }
}
