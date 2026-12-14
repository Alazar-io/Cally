package com.callscope.app.core.util

/**
 * Masks phone numbers for safe display in Milestone 0 diagnostics without exposing raw digits
 * when no contact name is cached.
 */
object PhoneNumberMasker {

    private val specialPresentationValues = setOf("-1", "-2", "-3")

    fun mask(rawNumber: String?): String {
        val trimmed = rawNumber?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed in specialPresentationValues) {
            return "Unknown / Withheld"
        }
        val lower = trimmed.lowercase()
        if (lower == "unknown" || lower == "private" || lower == "restricted" || lower == "anonymous") {
            return "Unknown / Withheld"
        }

        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) {
            return "Withheld"
        }

        return when {
            digitsOnly.length <= 2 -> "•".repeat(digitsOnly.length)
            digitsOnly.length <= 4 -> "•".repeat(digitsOnly.length - 1) + digitsOnly.last()
            digitsOnly.length <= 6 -> "•".repeat(digitsOnly.length - 2) + digitsOnly.takeLast(2)
            else -> {
                val hasPlusPrefix = trimmed.startsWith("+")
                val prefix = if (hasPlusPrefix) "+" else ""
                val visibleTail = digitsOnly.takeLast(4)
                val maskedCount = (digitsOnly.length - 4).coerceAtLeast(3)
                "$prefix${"•".repeat(maskedCount)}$visibleTail"
            }
        }
    }
}
