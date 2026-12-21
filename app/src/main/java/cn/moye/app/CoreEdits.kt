package cn.moye.app

data class Edit(
    val find: String,
    val replace: String,
    val why: String = ""
)

data class ApplyResult(
    val newText: String,
    val applied: List<Edit>,
    val skipped: List<Edit>
)

object CoreEdits {

    fun apply(text: String, edits: List<Edit>): ApplyResult {
        var current = text
        val applied = mutableListOf<Edit>()
        val skipped = mutableListOf<Edit>()

        for (edit in edits) {
            if (edit.find.isEmpty()) {
                skipped += edit
                continue
            }
            val matches = findAllOccurrences(current, edit.find)
            if (matches.size == 1) {
                val start = matches[0]
                val end = start + edit.find.length
                current = current.substring(0, start) + edit.replace + current.substring(end)
                applied += edit
            } else {
                skipped += edit
            }
        }
        return ApplyResult(newText = current, applied = applied, skipped = skipped)
    }

    private fun findAllOccurrences(haystack: String, needle: String): List<Int> {
        val indices = mutableListOf<Int>()
        var idx = haystack.indexOf(needle)
        while (idx >= 0) {
            indices += idx
            idx = haystack.indexOf(needle, idx + needle.length)
        }
        return indices
    }
}
