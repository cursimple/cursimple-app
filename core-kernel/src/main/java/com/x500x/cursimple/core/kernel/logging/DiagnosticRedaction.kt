package com.x500x.cursimple.core.kernel.logging

object DiagnosticRedaction {
    private const val credential = """(?:proxy[-_ ]?authorization|authorization|(?:set[-_ ]?)?cookie|(?:x[-_ ]?)?api[-_ ]?key|access[-_ ]?token|refresh[-_ ]?token|(?:j|php)?session[-_ ]?id|csrf[-_ ]?token|password|passwd|token|ticket|credential|secret|signature|sig)"""
    private const val quotedValue = """"(?:[^"\\\r\n]|\\[^\r\n])*+"|'(?:[^'\\\r\n]|\\[^\r\n])*+'"""
    private val field = Regex("""(?i)(\b$credential["']?[ \t]*[:=][ \t]*)($quotedValue|(?:Bearer|Basic)[ \t]+[^\s,;"}]+|[^\s&,;"}]+)""")
    private val cookie = Regex("""(?i)(\b(?:set[-_ ]?)?cookie["']?[ \t]*[:=][ \t]*)($quotedValue|[^\r\n]+)""")
    private val bearer = Regex("""(?i)\b(Bearer|Basic)[ \t]+[A-Za-z0-9._~+/\-=]+""")
    private val url = Regex("""https?://[^<>\s"'\\]+""", RegexOption.IGNORE_CASE)
    private val dataUri = Regex("""data:[^,\s]+,[A-Za-z0-9+/_=\-%]+""", RegexOption.IGNORE_CASE)
    private val apiKey = Regex("""\bsk-[A-Za-z0-9_-]{12,}\b""")

    fun text(raw: String): String {
        var safe = dataUri.replace(raw, "[image or file data removed]")
        safe = url.replace(safe) { match ->
            val address = match.value.substringBefore('?').substringBefore('#')
            val origin = address.substringAfter("://").substringBefore('/').substringAfterLast('@')
            "${address.substringBefore("://")}://$origin/…"
        }
        safe = cookie.replace(safe, ::redactedField)
        safe = field.replace(safe, ::redactedField)
        safe = bearer.replace(safe) { "${it.groupValues[1]} [redacted]" }
        return apiKey.replace(safe, "[redacted]")
    }

    fun sensitiveKey(key: String): Boolean =
        SENSITIVE_FIELD.matches(key.trim())

    private val SENSITIVE_FIELD = Regex("(?i)$credential")

    private fun redactedField(match: MatchResult): String {
        val value = match.groupValues[2]
        val quote = value.first().takeIf { (it == '"' || it == '\'') && value.last() == it }
        return match.groupValues[1] + if (quote == null) "[redacted]" else "$quote[redacted]$quote"
    }
}
