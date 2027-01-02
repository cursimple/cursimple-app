package com.x500x.cursimple.core.kernel.model

/**
 * Remove shared institution names for compact display only. Preserve complete locations for
 * details, editing and export; match names at any position.
 */

private val ORG_KEYWORDS = arrayOf("大学", "学院", "学校", "中学", "小学", "职院", "研究院")
private const val MAX_NAME_PREFIX = 6
private val MULTI_SPACE = Regex("\\s{2,}")
private val TRIM_CHARS = " 　-—·,，()（）".toCharArray()

private fun Char.isCjk(): Boolean = this in '一'..'龥'

private fun campusTailLength(location: String, offset: Int): Int {
    var length = 0
    for (prefix in 0..4) {
        val at = offset + prefix
        if (at + 2 <= location.length && location.startsWith("校区", at)) length = prefix + 2
        if (at >= location.length || !location[at].isCjk()) break
    }
    return length
}

/**
 * Enumerate candidate prefixes around institution keywords; cross-location frequency
 * distinguishes shared names from room text.
 */
private fun orgCandidatesIn(location: String): Set<String> {
    var result: LinkedHashSet<String>? = null
    for (keyword in ORG_KEYWORDS) {
        var index = location.indexOf(keyword)
        while (index >= 0) {
            val keywordEnd = index + keyword.length
            val campusLen = campusTailLength(location, keywordEnd)
            val end = keywordEnd + campusLen
            for (prefixLength in 1..MAX_NAME_PREFIX) {
                val start = index - prefixLength
                if (start < 0 || !location[start].isCjk()) break
                val set = result ?: LinkedHashSet<String>().also { result = it }
                set.add(location.substring(start, end))
                if (campusLen > 0) set.add(location.substring(start, keywordEnd))
            }
            index = location.indexOf(keyword, index + 1)
        }
    }
    return result ?: emptySet()
}

/**
 * Identify institution text shared by at least two locations; return empty without agreement.
 */
fun sharedLocationSuffix(locations: List<String>): String {
    var nonBlankCount = 0
    for (location in locations) if (location.isNotBlank()) nonBlankCount++
    if (nonBlankCount < 2) return ""
    val counts = LinkedHashMap<String, Int>()
    for (location in locations) {
        if (location.isBlank()) continue
        for (candidate in orgCandidatesIn(location)) {
            counts[candidate] = (counts[candidate] ?: 0) + 1
        }
    }
    var best = ""
    var topCount = 1
    for ((candidate, count) in counts) {
        if (count >= 2 && (count > topCount || (count == topCount && candidate.length > best.length))) {
            topCount = count
            best = candidate
        }
    }
    return best
}

private fun cleanLocation(location: String, targets: List<String>): String {
    var result = location
    for (target in targets) result = result.replace(target, " ")
    return result.replace(MULTI_SPACE, " ").trim(*TRIM_CHARS)
}

/**
 * Remove related institution and campus forms anywhere in the location. Preserve the original
 * if empty; [strippedLocationOrNull] instead hides institution-only values.
 */
fun stripLocationSuffix(location: String, suffix: String): String =
    stripLocationSuffix(location, suffix, orgCandidatesIn(location))

private fun stripLocationSuffix(location: String, suffix: String, candidates: Set<String>): String {
    if (suffix.isEmpty() || candidates.isEmpty()) return location
    // Remove longer campus forms first so partial suffixes do not remain.
    val targets = candidates
        .filter { it == suffix || it.startsWith(suffix) || suffix.startsWith(it) }
        .sortedByDescending { it.length }
    if (targets.isEmpty()) return location
    return cleanLocation(location, targets).ifBlank { location }
}

/** Return the room text after institution removal, or null for institution-only locations. */
fun strippedLocationOrNull(location: String, suffix: String): String? {
    if (location.isBlank()) return null
    if (suffix.isEmpty()) return location.takeIf { it.isNotBlank() }
    val candidates = orgCandidatesIn(location)
    val stripped = stripLocationSuffix(location, suffix, candidates)
    // Original-text fallback denotes an institution-only location.
    if (stripped == location && candidates.isNotEmpty()) {
        if (cleanLocation(location, candidates.sortedByDescending { it.length }).isBlank()) return null
    }
    return stripped.takeIf { it.isNotBlank() }
}
