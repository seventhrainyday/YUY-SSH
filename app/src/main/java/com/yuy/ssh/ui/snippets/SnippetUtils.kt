package com.yuy.ssh.ui.snippets

/** Helpers for snippet commands: {{var}} placeholders, rendering and dangerous-command detection. */
object SnippetUtils {

    private val PLACEHOLDER = Regex("\\{\\{\\s*([A-Za-z0-9_]+)\\s*\\}\\}")

    /** Distinct placeholder names in order of appearance, e.g. "{{host}}" -> ["host"]. */
    fun placeholders(command: String): List<String> =
        PLACEHOLDER.findAll(command).map { it.groupValues[1] }.distinct().toList()

    /** Replace {{name}} with values[name]; unknown placeholders are left as-is. */
    fun render(command: String, values: Map<String, String>): String =
        PLACEHOLDER.replace(command) { m -> values[m.groupValues[1]] ?: m.value }

    private val DANGEROUS_TOKENS = listOf(
        "rm -rf", "rm -fr", "rm -r -f", "rm -rf /", "mkfs", "dd if=", ":(){", ":(){:|:&};:",
        "shutdown", "reboot", "poweroff", "halt", "init 0", "chmod -r 777 /", "> /dev/sd",
        "of=/dev/",
    )

    /** Eligible for "auto-run after login": non-blank, no {{vars}}, not dangerous, not a duplicate. */
    fun autoRunEligible(command: String, postLoginCommand: String = ""): Boolean =
        command.isNotBlank() &&
            placeholders(command).isEmpty() &&
            !isDangerous(command) &&
            command != postLoginCommand

    fun isDangerous(command: String): Boolean {
        val c = command.lowercase()
        return DANGEROUS_TOKENS.any { it in c }
    }
}
