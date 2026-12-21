package cn.moye.app

object CoreStyle {

    fun splitSamples(raw: String, minChars: Int = 300, maxChars: Int = 800): List<String> {
        val normalized = raw.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyList()
        val rawParas = normalized.split(Regex("\\n\\s*\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        val buf = StringBuilder()

        fun flush() {
            val s = buf.toString().trim()
            if (s.isNotEmpty()) result += s
            buf.setLength(0)
        }

        for (para in rawParas) {
            if (para.length > maxChars) {
                if (buf.isNotEmpty()) flush()
                var start = 0
                while (start < para.length) {
                    val end = (start + maxChars).coerceAtMost(para.length)
                    var cut = end
                    if (end < para.length) {
                        val lastPunct = para.lastIndexOfAny(charArrayOf('。', '！', '？', '\n'), end - 1)
                        if (lastPunct > start + minChars / 2) cut = lastPunct + 1
                    }
                    result += para.substring(start, cut).trim()
                    start = cut
                }
                continue
            }
            if (buf.isNotEmpty() && buf.length + para.length + 2 > maxChars) {
                flush()
            }
            if (buf.isNotEmpty()) buf.append("\n\n")
            buf.append(para)
            if (buf.length >= minChars) {
                flush()
            }
        }
        flush()
        return result.filter { it.isNotEmpty() }
    }

    fun computeEditRatio(original: String, edited: String): Double {
        val a = original.trim()
        val b = edited.trim()
        if (a.isEmpty() || b.isEmpty() || a == b) return 0.0
        val diff = TextDiff.compute(a, b)
        val changed = diff.addedChars + diff.removedChars
        val denom = maxOf(a.length, b.length).coerceAtLeast(1)
        return (changed.toDouble() / denom.toDouble()).coerceIn(0.0, 1.0)
    }

    fun shouldCaptureEditedSample(original: String, edited: String): Boolean =
        edited.trim().length >= 120 && computeEditRatio(original, edited) > 0.30

    fun shouldGenerateArcSummary(chapterNo: Int): Boolean =
        chapterNo > 0 && chapterNo % 10 == 0
}

fun computeEditRatio(original: String, edited: String): Double =
    CoreStyle.computeEditRatio(original, edited)
