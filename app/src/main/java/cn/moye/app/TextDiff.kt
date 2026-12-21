package cn.moye.app

import androidx.compose.runtime.Immutable

enum class DiffOp { EQUAL, REMOVED, ADDED }

@Immutable
data class DiffSegment(
    val op: DiffOp,
    val text: String
)

@Immutable
data class DiffResult(
    val segments: List<DiffSegment>,
    val addedChars: Int,
    val removedChars: Int,
    val unchangedChars: Int
) {
    val hasChanges: Boolean get() = addedChars > 0 || removedChars > 0
}

/**
 * Fast, CJK-friendly visual diff engine for prose revision previews.
 * Uses direct character LCS for concise selections and clause-tokenized LCS with character
 * refinement for longer chapters so it stays fast and memory-bounded on mobile.
 */
object TextDiff {

    private const val DIRECT_CHAR_LIMIT = 500

    fun compute(original: String, revised: String): DiffResult {
        if (original == revised) {
            val segs = if (original.isEmpty()) emptyList() else listOf(DiffSegment(DiffOp.EQUAL, original))
            return DiffResult(segs, 0, 0, original.length)
        }
        if (original.isEmpty()) {
            return DiffResult(listOf(DiffSegment(DiffOp.ADDED, revised)), revised.length, 0, 0)
        }
        if (revised.isEmpty()) {
            return DiffResult(listOf(DiffSegment(DiffOp.REMOVED, original)), 0, original.length, 0)
        }

        // Trim common prefix & suffix first for massive speedups on local edits.
        var prefix = 0
        val minLen = minOf(original.length, revised.length)
        while (prefix < minLen && original[prefix] == revised[prefix]) {
            prefix++
        }
        var suffix = 0
        while (suffix < minLen - prefix &&
            original[original.length - 1 - suffix] == revised[revised.length - 1 - suffix]
        ) {
            suffix++
        }

        val midOld = original.substring(prefix, original.length - suffix)
        val midNew = revised.substring(prefix, revised.length - suffix)

        val raw = mutableListOf<DiffSegment>()
        if (prefix > 0) raw += DiffSegment(DiffOp.EQUAL, original.substring(0, prefix))

        if (midOld.isEmpty()) {
            raw += DiffSegment(DiffOp.ADDED, midNew)
        } else if (midNew.isEmpty()) {
            raw += DiffSegment(DiffOp.REMOVED, midOld)
        } else if (midOld.length <= DIRECT_CHAR_LIMIT && midNew.length <= DIRECT_CHAR_LIMIT) {
            raw += charLcs(midOld, midNew)
        } else {
            raw += tokenThenRefine(midOld, midNew)
        }

        if (suffix > 0) raw += DiffSegment(DiffOp.EQUAL, original.substring(original.length - suffix))

        val merged = mergeAdjacent(raw)
        var added = 0
        var removed = 0
        var unchanged = 0
        for (seg in merged) {
            when (seg.op) {
                DiffOp.ADDED -> added += seg.text.length
                DiffOp.REMOVED -> removed += seg.text.length
                DiffOp.EQUAL -> unchanged += seg.text.length
            }
        }
        return DiffResult(merged, added, removed, unchanged)
    }

    private fun tokenThenRefine(oldText: String, newText: String): List<DiffSegment> {
        val oldTokens = tokenizeClauses(oldText)
        val newTokens = tokenizeClauses(newText)
        if (oldTokens.size * newTokens.size > 160_000) {
            // Ultra-long completely rewritten fallback: keep clean block comparison.
            return listOf(
                DiffSegment(DiffOp.REMOVED, oldText),
                DiffSegment(DiffOp.ADDED, newText)
            )
        }
        val coarse = mergeAdjacent(listLcs(oldTokens, newTokens))
        val refined = mutableListOf<DiffSegment>()
        var i = 0
        while (i < coarse.size) {
            if (i + 1 < coarse.size &&
                coarse[i].op == DiffOp.REMOVED &&
                coarse[i + 1].op == DiffOp.ADDED &&
                coarse[i].text.length <= DIRECT_CHAR_LIMIT &&
                coarse[i + 1].text.length <= DIRECT_CHAR_LIMIT
            ) {
                refined += charLcs(coarse[i].text, coarse[i + 1].text)
                i += 2
            } else {
                refined += coarse[i]
                i++
            }
        }
        return refined
    }

    private fun tokenizeClauses(text: String): List<String> {
        val tokens = mutableListOf<String>()
        val sb = StringBuilder()
        for (ch in text) {
            sb.append(ch)
            if (ch == '\n' || ch == '。' || ch == '！' || ch == '？' || ch == '，' ||
                ch == '；' || ch == '：' || ch == '”' || ch == '」' || ch == '.' || ch == ',' ||
                sb.length >= 24
            ) {
                tokens += sb.toString()
                sb.clear()
            }
        }
        if (sb.isNotEmpty()) tokens += sb.toString()
        return tokens
    }

    private fun charLcs(a: String, b: String): List<DiffSegment> {
        val m = a.length
        val n = b.length
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        val out = mutableListOf<DiffSegment>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                a[i] == b[j] -> {
                    out += DiffSegment(DiffOp.EQUAL, a[i].toString())
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out += DiffSegment(DiffOp.REMOVED, a[i].toString())
                    i++
                }
                else -> {
                    out += DiffSegment(DiffOp.ADDED, b[j].toString())
                    j++
                }
            }
        }
        while (i < m) {
            out += DiffSegment(DiffOp.REMOVED, a[i].toString())
            i++
        }
        while (j < n) {
            out += DiffSegment(DiffOp.ADDED, b[j].toString())
            j++
        }
        return out
    }

    private fun listLcs(a: List<String>, b: List<String>): List<DiffSegment> {
        val m = a.size
        val n = b.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        val out = mutableListOf<DiffSegment>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                a[i] == b[j] -> {
                    out += DiffSegment(DiffOp.EQUAL, a[i])
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out += DiffSegment(DiffOp.REMOVED, a[i])
                    i++
                }
                else -> {
                    out += DiffSegment(DiffOp.ADDED, b[j])
                    j++
                }
            }
        }
        while (i < m) {
            out += DiffSegment(DiffOp.REMOVED, a[i])
            i++
        }
        while (j < n) {
            out += DiffSegment(DiffOp.ADDED, b[j])
            j++
        }
        return out
    }

    private fun mergeAdjacent(raw: List<DiffSegment>): List<DiffSegment> {
        if (raw.isEmpty()) return emptyList()
        val result = mutableListOf<DiffSegment>()
        var currentOp = raw[0].op
        val sb = StringBuilder(raw[0].text)
        for (idx in 1 until raw.size) {
            val seg = raw[idx]
            if (seg.text.isEmpty()) continue
            if (seg.op == currentOp) {
                sb.append(seg.text)
            } else {
                if (sb.isNotEmpty()) result += DiffSegment(currentOp, sb.toString())
                currentOp = seg.op
                sb.clear()
                sb.append(seg.text)
            }
        }
        if (sb.isNotEmpty()) result += DiffSegment(currentOp, sb.toString())
        return result
    }
}
