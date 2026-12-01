package com.example.domain

enum class WordStatus {
    /** Said and expected. */
    MATCH,
    /** Expected but not said (or not recognized). */
    MISSING,
    /** Said but not part of the reference phrase. */
    EXTRA
}

data class DiffToken(val text: String, val status: WordStatus)

/**
 * Word-level comparison between what the learner said/typed and a reference phrase, using a
 * longest-common-subsequence alignment on normalized words. Display text keeps the original
 * casing/punctuation of the reference (or of the learner for EXTRA words).
 */
object WordDiff {

    private val splitter = Regex("\\s+")

    fun normalize(word: String): String =
        word.lowercase()
            .replace('’', '\'')
            .trim { !it.isLetterOrDigit() && it != '\'' }

    private fun words(text: String): List<String> =
        text.trim().split(splitter).filter { normalize(it).isNotEmpty() }

    fun align(said: String, target: String): List<DiffToken> {
        val s = words(said)
        val t = words(target)
        val sn = s.map(::normalize)
        val tn = t.map(::normalize)
        // LCS table
        val dp = Array(s.size + 1) { IntArray(t.size + 1) }
        for (i in s.indices.reversed()) {
            for (j in t.indices.reversed()) {
                dp[i][j] = if (sn[i] == tn[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            }
        }
        val out = mutableListOf<DiffToken>()
        var i = 0
        var j = 0
        while (i < s.size && j < t.size) {
            when {
                sn[i] == tn[j] -> { out += DiffToken(t[j], WordStatus.MATCH); i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> { out += DiffToken(s[i], WordStatus.EXTRA); i++ }
                else -> { out += DiffToken(t[j], WordStatus.MISSING); j++ }
            }
        }
        while (i < s.size) { out += DiffToken(s[i++], WordStatus.EXTRA) }
        while (j < t.size) { out += DiffToken(t[j++], WordStatus.MISSING) }
        return out
    }

    /** Share of reference words the learner produced (0..1). */
    fun coverage(said: String, target: String): Float {
        val tokens = align(said, target)
        val expected = tokens.count { it.status != WordStatus.EXTRA }
        if (expected == 0) return 0f
        return tokens.count { it.status == WordStatus.MATCH }.toFloat() / expected
    }

    /** Contiguous runs of missing reference words, e.g. ["the pharmacy"], for targeted replay. */
    fun missingChunks(said: String, target: String): List<String> {
        val chunks = mutableListOf<String>()
        val current = mutableListOf<String>()
        for (token in align(said, target)) {
            when (token.status) {
                WordStatus.MISSING -> current += token.text
                WordStatus.MATCH -> if (current.isNotEmpty()) { chunks += current.joinToString(" "); current.clear() }
                WordStatus.EXTRA -> Unit
            }
        }
        if (current.isNotEmpty()) chunks += current.joinToString(" ")
        return chunks
    }
}
