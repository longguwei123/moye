package cn.moye.app

import kotlin.math.max
import kotlin.math.sqrt

data class LintHit(
    val start: Int,
    val end: Int,
    val rule: String,
    val message: String,
    val severity: Int
)

data class LintReport(
    val hits: List<LintHit>,
    val scorePer1k: Double,
    val stats: Map<String, Double>
)

object CoreLint {

    val CLICHE_WORDS: List<String> = listOf(
        "不禁", "不由自主", "不由得", "五味杂陈", "难以言喻", "心中涌起", "油然而生",
        "挥之不去", "淋漓尽致", "不言而喻", "总而言之", "综上所述", "值得注意的是",
        "若有所思", "微微一笑", "嘴角微扬", "嘴角勾起", "一丝不易察觉", "不易察觉",
        "不可名状", "错综复杂", "心照不宣", "深吸一口气", "倒吸一口凉气", "瞳孔骤缩",
        "瞳孔猛地一缩", "眼中闪过", "眸光一闪", "空气仿佛凝固", "时间仿佛静止",
        "心跳漏了一拍", "如释重负", "百感交集", "意味深长", "深邃的眼眸",
        "命运的齿轮", "仿佛整个世界", "不得不说", "毫无疑问", "与此同时"
    )

    private val EMO_LABEL_REGEX = Regex(
        "(感到|觉得|心中|心里|内心|胸口)[^，。！？\\n]{0,6}(愤怒|悲伤|恐惧|喜悦|紧张|不安|震惊|失落|温暖|酸涩|苦涩|五味杂陈|一沉|一紧|一颤)"
    )
    private val PARA_SUMMARY_REGEX = Regex(
        "(或许|也许|这就是|原来|终于明白|从此|这一刻|命运|人生|成长|意义|注定)"
    )
    private val PARALLEL_REGEX_1 = Regex("不仅[^。！？\\n]{1,30}而且")
    private val PARALLEL_REGEX_2 = Regex("一方面[^。！？\\n]{1,40}另一方面")
    private val SIMILE_REGEX = Regex("(仿佛|宛如|如同|好似|犹如|像是)")
    private val ADVERB_TAG_REGEX = Regex("[\\u4e00-\\u9fa5]{1,3}地(说|道|问|笑|喊|回答)")
    private val TRACE_REGEX = Regex("(一丝|一抹|一股|一缕|一阵)")
    private val DASH_ELLIPSIS_REGEX = Regex("(——|……)")

    private data class Span(val start: Int, val end: Int, val text: String, val wordLen: Int)

    fun analyze(text: String): LintReport {
        if (text.isBlank()) {
            return LintReport(
                hits = emptyList(),
                scorePer1k = 0.0,
                stats = mapOf(
                    "sentenceStd" to 0.0,
                    "dialogueRatio" to 0.0,
                    "deRatio" to 0.0,
                    "avgParagraphLen" to 0.0
                )
            )
        }

        val wordCount = countContentChars(text)
        val hits = mutableListOf<LintHit>()

        // 1. CLICHE
        for (word in CLICHE_WORDS) {
            var idx = text.indexOf(word)
            while (idx >= 0) {
                hits += LintHit(
                    start = idx,
                    end = idx + word.length,
                    rule = "CLICHE",
                    message = "套话「$word」",
                    severity = 2
                )
                idx = text.indexOf(word, idx + word.length)
            }
        }

        // 2. EMO_LABEL
        for (m in EMO_LABEL_REGEX.findAll(text)) {
            hits += LintHit(
                start = m.range.first,
                end = m.range.last + 1,
                rule = "EMO_LABEL",
                message = "直接命名情绪，建议改为动作或对话",
                severity = 3
            )
        }

        val paragraphs = splitParagraphs(text)
        val sentences = splitSentences(text)

        // 3. PARA_SUMMARY
        for (para in paragraphs) {
            val paraSentences = splitSentences(para.text, baseOffset = para.start)
            val lastSentence = paraSentences.lastOrNull() ?: continue
            if (PARA_SUMMARY_REGEX.containsMatchIn(lastSentence.text)) {
                hits += LintHit(
                    start = lastSentence.start,
                    end = lastSentence.end,
                    rule = "PARA_SUMMARY",
                    message = "段尾升华或总结，建议收在具体动作上",
                    severity = 3
                )
            }
        }

        // 4. PARALLEL
        for (m in PARALLEL_REGEX_1.findAll(text)) {
            hits += LintHit(m.range.first, m.range.last + 1, "PARALLEL", "排比对举「不仅…而且」", 2)
        }
        for (m in PARALLEL_REGEX_2.findAll(text)) {
            hits += LintHit(m.range.first, m.range.last + 1, "PARALLEL", "排比对举「一方面…另一方面」", 2)
        }
        for (sent in sentences) {
            val clauses = splitClauses(sent.text, sent.start)
            if (clauses.size >= 3) {
                var i = 0
                while (i <= clauses.size - 3) {
                    val p0 = firstTwoContentChars(clauses[i].text)
                    val p1 = firstTwoContentChars(clauses[i + 1].text)
                    val p2 = firstTwoContentChars(clauses[i + 2].text)
                    if (p0.length == 2 && p0 == p1 && p1 == p2) {
                        hits += LintHit(
                            start = clauses[i].start,
                            end = clauses[i + 2].end,
                            rule = "PARALLEL",
                            message = "连续 3 个分句以「$p0」开头",
                            severity = 2
                        )
                        i += 3
                    } else {
                        i++
                    }
                }
            }
        }

        // 5. SIMILE_DENSE
        val simileMatches = SIMILE_REGEX.findAll(text).toList()
        val simileAllowed = max(3, (3.0 * wordCount / 1000.0).toInt())
        if (simileMatches.size > simileAllowed) {
            for (idx in simileAllowed until simileMatches.size) {
                val m = simileMatches[idx]
                hits += LintHit(m.range.first, m.range.last + 1, "SIMILE_DENSE", "比喻过密", 1)
            }
        }

        // 6. MONOTONE (8-sentence non-overlapping window, std < 4)
        var sIdx = 0
        while (sIdx + 8 <= sentences.size) {
            val window = sentences.subList(sIdx, sIdx + 8)
            val std = stdDev(window.map { it.wordLen.toDouble() })
            if (std < 4.0) {
                hits += LintHit(
                    start = window.first().start,
                    end = window.last().end,
                    rule = "MONOTONE",
                    message = "连续 8 句句长单调",
                    severity = 1
                )
            }
            sIdx += 8
        }

        // 7. PARA_START
        var pIdx = 0
        while (pIdx <= paragraphs.size - 3) {
            val a = firstTwoContentChars(paragraphs[pIdx].text)
            val b = firstTwoContentChars(paragraphs[pIdx + 1].text)
            val c = firstTwoContentChars(paragraphs[pIdx + 2].text)
            if (a.length == 2 && a == b && b == c) {
                hits += LintHit(
                    start = paragraphs[pIdx].start,
                    end = paragraphs[pIdx + 2].end,
                    rule = "PARA_START",
                    message = "连续 3 段以「$a」开头",
                    severity = 1
                )
                pIdx += 3
            } else {
                pIdx++
            }
        }

        // 8. ADVERB_TAG
        for (m in ADVERB_TAG_REGEX.findAll(text)) {
            hits += LintHit(m.range.first, m.range.last + 1, "ADVERB_TAG", "副词修饰对话标签", 1)
        }

        // 9. TRACE
        val traceMatches = TRACE_REGEX.findAll(text).toList()
        val traceAllowed = max(4, (4.0 * wordCount / 1000.0).toInt())
        if (traceMatches.size > traceAllowed) {
            for (idx in traceAllowed until traceMatches.size) {
                val m = traceMatches[idx]
                hits += LintHit(m.range.first, m.range.last + 1, "TRACE", "量词套话「${m.value}」过密", 1)
            }
        }

        // 10. DASH_ELLIPSIS
        val dashMatches = DASH_ELLIPSIS_REGEX.findAll(text).toList()
        val dashAllowed = max(4, (4.0 * wordCount / 1000.0).toInt())
        if (dashMatches.size > dashAllowed) {
            for (idx in dashAllowed until dashMatches.size) {
                val m = dashMatches[idx]
                hits += LintHit(m.range.first, m.range.last + 1, "DASH_ELLIPSIS", "破折号/省略号堆砌", 1)
            }
        }

        // 11. DE_DENSITY (stats only)
        val sentenceStd = if (sentences.isEmpty()) 0.0 else stdDev(sentences.map { it.wordLen.toDouble() })
        val dialogueRatio = if (wordCount == 0) 0.0 else countDialogueChars(text).toDouble() / wordCount.toDouble()
        val deRatio = if (wordCount == 0) 0.0 else text.count { it == '的' }.toDouble() / wordCount.toDouble()
        val avgParagraphLen = if (paragraphs.isEmpty()) 0.0 else paragraphs.map { it.wordLen.toDouble() }.average()

        val sortedHits = hits.sortedWith(compareByDescending<LintHit> { it.severity }.thenBy { it.start })
        val scorePer1k = if (wordCount == 0) 0.0 else sortedHits.sumOf { it.severity } * 1000.0 / wordCount.toDouble()

        return LintReport(
            hits = sortedHits,
            scorePer1k = scorePer1k,
            stats = mapOf(
                "sentenceStd" to sentenceStd,
                "dialogueRatio" to dialogueRatio,
                "deRatio" to deRatio,
                "avgParagraphLen" to avgParagraphLen
            )
        )
    }

    fun sentenceContaining(text: String, start: Int, end: Int): String {
        if (text.isEmpty()) return ""
        val s = start.coerceIn(0, text.length)
        val e = end.coerceIn(s, text.length)
        val terminators = charArrayOf('。', '！', '？', '!', '?', '\n')
        var left = s
        while (left > 0 && text[left - 1] !in terminators) left--
        var right = e
        while (right < text.length && text[right] !in terminators) right++
        if (right < text.length && text[right] != '\n') right++
        return text.substring(left, right).trim()
    }

    fun isContentChar(ch: Char): Boolean {
        val code = ch.code
        val isCjk = code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
        return isCjk || ch.isLetterOrDigit()
    }

    fun countContentChars(text: String): Int {
        var count = 0
        for (ch in text) if (isContentChar(ch)) count++
        return count
    }

    private fun splitParagraphs(text: String): List<Span> {
        val out = mutableListOf<Span>()
        var start = 0
        var i = 0
        while (i <= text.length) {
            if (i == text.length || text[i] == '\n') {
                if (i > start) {
                    val sub = text.substring(start, i)
                    val w = countContentChars(sub)
                    if (w > 0) out += Span(start, i, sub, w)
                }
                start = i + 1
            }
            i++
        }
        return out
    }

    private fun splitSentences(text: String, baseOffset: Int = 0): List<Span> {
        val terminators = charArrayOf('。', '！', '？', '!', '?', '…', '\n')
        val out = mutableListOf<Span>()
        var start = 0
        var i = 0
        while (i < text.length) {
            if (text[i] in terminators) {
                var end = i + 1
                while (end < text.length && text[end] in charArrayOf('…', '”', '」', '"', '\'')) end++
                val sub = text.substring(start, end)
                val w = countContentChars(sub)
                if (w > 0) out += Span(baseOffset + start, baseOffset + end, sub, w)
                start = end
                i = end
            } else {
                i++
            }
        }
        if (start < text.length) {
            val sub = text.substring(start)
            val w = countContentChars(sub)
            if (w > 0) out += Span(baseOffset + start, baseOffset + text.length, sub, w)
        }
        return out
    }

    private fun splitClauses(text: String, baseOffset: Int): List<Span> {
        val out = mutableListOf<Span>()
        var start = 0
        for (i in text.indices) {
            if (text[i] == '，' || text[i] == '；' || text[i] == ',') {
                val sub = text.substring(start, i)
                val w = countContentChars(sub)
                if (w > 0) out += Span(baseOffset + start, baseOffset + i, sub, w)
                start = i + 1
            }
        }
        if (start < text.length) {
            val sub = text.substring(start)
            val w = countContentChars(sub)
            if (w > 0) out += Span(baseOffset + start, baseOffset + text.length, sub, w)
        }
        return out
    }

    private fun firstTwoContentChars(text: String): String {
        val sb = StringBuilder(2)
        for (ch in text) {
            if (isContentChar(ch)) {
                sb.append(ch)
                if (sb.length == 2) break
            }
        }
        return sb.toString()
    }

    private fun stdDev(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size.toDouble()
        return sqrt(variance)
    }

    private fun countDialogueChars(text: String): Int {
        var inQuote = false
        var count = 0
        for (ch in text) {
            when (ch) {
                '“', '「' -> inQuote = true
                '”', '」' -> inQuote = false
                else -> if (inQuote && isContentChar(ch)) count++
            }
        }
        return count
    }
}
