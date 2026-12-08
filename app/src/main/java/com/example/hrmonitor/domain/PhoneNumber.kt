package com.example.hrmonitor.domain

object PhoneNumber {
    private val WA_ID = Regex("^628\\d{8,11}$")

    fun normalizeWa(raw: String): String? {
        var d = raw.filter { it.isDigit() }
        if (d.isEmpty()) return null
        if (d.startsWith("00")) d = d.removePrefix("00")
        d = when {
            d.startsWith("62") -> d
            d.startsWith("0") -> "62" + d.drop(1)
            d.startsWith("8") -> "62$d"
            else -> return null
        }
        return d.takeIf { WA_ID.matches(it) }
    }
}
