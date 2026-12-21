package com.practice.securewifi.custom_list.custom_list_edit.util

/**
 * Parses a plain text password list: one password per line.
 * Empty lines are ignored, surrounding whitespace and a UTF-8 BOM are stripped,
 * and duplicate passwords are removed while preserving the original order.
 */
object PasswordTxtParser {

    const val MAX_PASSWORDS = 200_000
    const val MAX_FILE_CHARS = 10_000_000

    fun parse(content: String, maxPasswords: Int = MAX_PASSWORDS): List<String> {
        val passwords = LinkedHashSet<String>()
        content.lineSequence().forEach { rawLine ->
            if (passwords.size >= maxPasswords) return passwords.toList()
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isNotEmpty()) {
                passwords.add(line)
            }
        }
        return passwords.toList()
    }
}
