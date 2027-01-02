package com.x500x.cursimple.core.kernel.model

/** A standalone attachment stays at its original position in the note's Markdown. */
data class MemoDocumentRef(val id: String, val name: String) {
    val mimeType: String? get() = mimeFor(name)

    companion object {
        private val pattern = Regex("""\[([^\]\r\n]+)]\(cursimple-document:([a-f0-9]{64})\)""")
        private val supportedTypes = mapOf(
            "pdf" to "application/pdf",
            "doc" to "application/msword",
            "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "xls" to "application/vnd.ms-excel",
            "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "ppt" to "application/vnd.ms-powerpoint",
            "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "odt" to "application/vnd.oasis.opendocument.text",
            "ods" to "application/vnd.oasis.opendocument.spreadsheet",
            "odp" to "application/vnd.oasis.opendocument.presentation",
            "rtf" to "application/rtf",
            "txt" to "text/plain",
            "md" to "text/markdown",
            "csv" to "text/csv",
            "mp3" to "audio/mpeg",
            "m4a" to "audio/mp4",
            "aac" to "audio/aac",
            "wav" to "audio/wav",
            "flac" to "audio/flac",
            "ogg" to "audio/ogg",
            "mp4" to "video/mp4",
            "m4v" to "video/mp4",
            "mov" to "video/quicktime",
            "webm" to "video/webm",
        )
        val mimeTypes: Set<String> = supportedTypes.values.toSet()

        fun mimeFor(name: String): String? = supportedTypes[name.substringAfterLast('.', "").lowercase()]

        fun parse(line: String): MemoDocumentRef? = pattern.matchEntire(line.trim())?.let { match ->
            val name = match.groupValues[1]
            if (name.length > 160 || name.any { it.isISOControl() || it in "\\/[]" } || mimeFor(name) == null) null
            else MemoDocumentRef(match.groupValues[2], name)
        }

        fun ids(body: String): Set<String> = body.lineSequence().mapNotNull { parse(it)?.id }.toSet()

        fun safeName(raw: String): String? {
            val name = CharArray(raw.length) { i ->
                val c = raw[i]
                if (c.isISOControl() || c in "\\/[]") '_' else c
            }.concatToString().trim()
            val extension = name.substringAfterLast('.', "")
            if (mimeFor(name) == null) return null
            return name.substringBeforeLast('.').take(159 - extension.length).ifBlank { "document" } + "." + extension
        }
    }

    fun markdown(): String {
        require(MemoImageRef.validId(id) && name == safeName(name))
        return "[$name](cursimple-document:$id)"
    }
}
