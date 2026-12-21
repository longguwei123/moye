package cn.moye.app

import androidx.compose.runtime.Immutable
import kotlin.math.sqrt

/**
 * Pure-local, zero-cost Chinese prose craftsmanship radar.
 *
 * NOT a fake "AI detector bypass" tool — instead, it measures real editorial signals that make
 * Chinese web fiction crisp and readable on mobile:
 * 1. Machine-tell cliché hits (e.g. "不禁", "五味杂陈", "仿佛")
 * 2. Sentence length rhythm variance (burstiness & short-sentence punch)
 * 3. Mobile paragraph readability (detects >160-char "wall of text" paragraphs)
 * 4. Dialogue proportion & overused filler words
 * 5. Cast voice completeness & voice similarity check
 */
object ProseRadar {

    private val CLICHE_WORDS = listOf(
        "不禁", "不由自主", "五味杂陈", "难以言喻", "心中涌起", "油然而生", "挥之不去",
        "淋漓尽致", "不言而喻", "总而言之", "综上所述", "值得注意的是", "仿佛", "似乎",
        "宛如", "如同", "若有所思", "微微一笑", "淡淡地", "轻轻地", "一丝不易察觉",
        "不易察觉", "不可名状", "潜移默化", "错综复杂", "波澜壮阔", "心照不宣",
        "浑然不觉", "深思熟虑", "小心翼翼", "无可奈何", "显而易见", "与此同时",
        "眼神微眯", "深吸了一口气", "嘴角勾起一抹"
    )

    private val OVERUSE_WATCH = listOf(
        "突然", "忽然", "慢慢", "缓缓", "渐渐", "竟然", "居然", "顿时", "瞬间", "立刻", "连忙", "微微"
    )

    @Immutable
    data class WordHit(val word: String, val count: Int)

    @Immutable
    data class WallParagraph(val paragraphIndex: Int, val charCount: Int, val preview: String)

    @Immutable
    data class VoiceAlert(val title: String, val detail: String)

    @Immutable
    data class Report(
        val wordCount: Int,
        val paragraphCount: Int,
        val sentenceCount: Int,
        val avgSentenceLen: Double,
        val sentenceStdDev: Double,
        val shortSentenceRatio: Double,
        val dialogueRatio: Double,
        val clicheHits: List<WordHit>,
        val overuseHits: List<WordHit>,
        val longParagraphs: List<WallParagraph>,
        val flatRhythmWarning: Boolean,
        val voiceAlerts: List<VoiceAlert>,
        val overallTips: List<String>
    ) {
        val totalCliches: Int get() = clicheHits.sumOf { it.count }
    }

    fun analyze(text: String, characters: List<CharacterModel> = emptyList()): Report {
        val wordCount = ProseFormatter.countWords(text)
        val paragraphs = text.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n')
            .map { it.trim { ch -> ch.isWhitespace() || ch == '\u3000' } }
            .filter { it.isNotEmpty() }

        val longParagraphs = paragraphs.mapIndexedNotNull { idx, p ->
            val len = ProseFormatter.countWords(p)
            if (len >= 160) WallParagraph(idx + 1, len, p.take(36) + "…") else null
        }

        val sentences = text.split(Regex("[。！？!?\\n]+"))
            .map { it.trim { ch -> ch.isWhitespace() || ch == '\u3000' || ch == '“' || ch == '”' || ch == '「' || ch == '」' } }
            .filter { it.length >= 2 }

        val lengths = sentences.map { ProseFormatter.countWords(it).toDouble() }
        val avgLen = if (lengths.isEmpty()) 0.0 else lengths.average()
        val stdDev = if (lengths.size < 2) 0.0 else {
            val variance = lengths.sumOf { (it - avgLen) * (it - avgLen) } / lengths.size
            sqrt(variance)
        }
        val shortRatio = if (lengths.isEmpty()) 0.0 else lengths.count { it <= 10.0 }.toDouble() / lengths.size

        // Detect flat rhythm: 5+ consecutive sentences with very similar lengths (within +-4 chars)
        var flatStreak = 0
        var hasFlatRhythm = false
        for (i in 1 until lengths.size) {
            if (kotlin.math.abs(lengths[i] - lengths[i - 1]) <= 4.0 && lengths[i] >= 12.0) {
                flatStreak++
                if (flatStreak >= 4) {
                    hasFlatRhythm = true
                    break
                }
            } else {
                flatStreak = 0
            }
        }

        // Cliché & overuse hits
        val clicheHits = CLICHE_WORDS.mapNotNull { w ->
            val c = countOccurrences(text, w)
            if (c > 0) WordHit(w, c) else null
        }.sortedByDescending { it.count }

        val overuseHits = OVERUSE_WATCH.mapNotNull { w ->
            val c = countOccurrences(text, w)
            if (c >= 3) WordHit(w, c) else null
        }.sortedByDescending { it.count }

        val stats = EditorTools.stats(text)
        val dialogueRatio = if (stats.characters == 0) 0.0 else stats.quoted.toDouble() / stats.characters

        val voiceAlerts = checkCastVoices(characters)

        val tips = mutableListOf<String>()
        if (clicheHits.isNotEmpty()) {
            val topWords = clicheHits.take(4).joinToString("、") { "「${it.word}」×${it.count}" }
            tips += "命中 ${clicheHits.sumOf { it.count }} 处机器腔高频词（$topWords），建议改写成具体动作或感官反应。"
        }
        if (hasFlatRhythm || (sentences.size >= 8 && stdDev < 5.5)) {
            tips += "句长波动偏平（标准差 ${String.format(java.util.Locale.US, "%.1f", stdDev)}），穿插几个 8 字以内的短句会让节奏更利落。"
        }
        if (longParagraphs.isNotEmpty()) {
            tips += "有 ${longParagraphs.size} 个超过 160 字的大长段，手机读者容易滑走，建议在动作转换处回车拆段。"
        }
        if (wordCount >= 400 && dialogueRatio < 0.08) {
            tips += "本章对白偏少（${(dialogueRatio * 100).toInt()}%），可让人物多用短对话推进冲突，减少旁白叙述。"
        }
        if (overuseHits.isNotEmpty()) {
            val topOver = overuseHits.take(3).joinToString("、") { "「${it.word}」×${it.count}" }
            tips += "修饰副词略重复：$topOver，顺手删掉一半会更干脆。"
        }
        if (tips.isEmpty() && wordCount >= 120) {
            tips += "节奏、段落呼吸感与措辞都很干净，读起来像老练作者的手感！"
        }

        return Report(
            wordCount = wordCount,
            paragraphCount = paragraphs.size,
            sentenceCount = sentences.size,
            avgSentenceLen = avgLen,
            sentenceStdDev = stdDev,
            shortSentenceRatio = shortRatio,
            dialogueRatio = dialogueRatio,
            clicheHits = clicheHits,
            overuseHits = overuseHits,
            longParagraphs = longParagraphs,
            flatRhythmWarning = hasFlatRhythm,
            voiceAlerts = voiceAlerts,
            overallTips = tips
        )
    }

    fun checkCastVoices(characters: List<CharacterModel>): List<VoiceAlert> {
        val enabled = characters.filter { it.enabled }
        if (enabled.isEmpty()) return emptyList()
        val alerts = mutableListOf<VoiceAlert>()

        val missing = enabled.filter { it.voice.isBlank() }
        if (missing.isNotEmpty()) {
            val names = missing.take(3).joinToString("、") { it.name }
            alerts += VoiceAlert(
                title = "${missing.size} 位角色还没填「说话口吻」",
                detail = "$names 缺少语气设定，补一句说话风格或典型台词能让 AI 对话更有辨识度。"
            )
        }

        val withVoice = enabled.filter { it.voice.length >= 6 }
        for (i in withVoice.indices) {
            for (j in i + 1 until withVoice.size) {
                val sim = jaccardBigram(withVoice[i].voice, withVoice[j].voice)
                if (sim >= 0.42) {
                    alerts += VoiceAlert(
                        title = "「${withVoice[i].name}」与「${withVoice[j].name}」口吻偏接近",
                        detail = "两位角色的口吻描述重合度较高，建议给其中一位加明显差异（如口癖、句子长短或称呼习惯）。"
                    )
                }
            }
        }
        return alerts.take(4)
    }

    private fun jaccardBigram(a: String, b: String): Double {
        val setA = SmartContextEngine.tokenize(a).toSet()
        val setB = SmartContextEngine.tokenize(b).toSet()
        if (setA.isEmpty() || setB.isEmpty()) return 0.0
        val inter = setA.intersect(setB).size.toDouble()
        val union = setA.union(setB).size.toDouble()
        return if (union == 0.0) 0.0 else inter / union
    }

    private fun countOccurrences(haystack: String, needle: String): Int {
        if (needle.isEmpty() || haystack.isEmpty()) return 0
        var count = 0
        var idx = 0
        while (true) {
            val found = haystack.indexOf(needle, idx)
            if (found < 0) break
            count++
            idx = found + needle.length
        }
        return count
    }
}
