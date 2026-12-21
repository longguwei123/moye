package cn.moye.app

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.ln

/**
 * Upgraded offline retrieval & dynamic scene-cast engine.
 *
 * Improvements over legacy ContextSearch / HumanStyle.voiceSheet:
 * 1. Dynamic Scene Cast Detection: scans the active draft tail, chapter goal, scene beat, and
 *    user hint against EVERY character's name AND aliases, prioritizing characters who are actually
 *    present in the current scene instead of blindly truncating at the first 6 entries.
 * 2. Voice Deduplication: optionally omits characters already injected into the system prompt by
 *    HumanStyle.voiceSheet() to avoid wasting tokens on duplicate speech profiles.
 * 3. Alias-Expanded BM25 Retrieval: expands character aliases in the query and scores older
 *    chapters with true BM25 (k1=1.5, b=0.75).
 * 4. Active Unresolved Foreshadowing Pinning: surfaces long-hanging threads cleanly.
 */
object SmartContextEngine {

    private val STOP_BIGRAMS = setOf(
        "本章", "章节", "正文", "继续", "续写", "人物", "故事", "一个", "这个", "那个",
        "然后", "已经", "没有", "他的", "她的", "他们", "自己", "什么", "时候", "因为",
        "所以", "但是", "如果", "就是", "还是", "不是", "可以", "一下", "出来", "起来"
    )

    data class CastEntry(
        val id: String,
        val name: String,
        val aliases: List<String>,
        val voice: String,
        val status: String,
        val details: String
    )

    data class Bm25Hit(
        val chapterIndex: Int,
        val title: String,
        val score: Double,
        val excerpt: String
    )

    /**
     * Mirrors HumanStyle.voiceSheet(book) selection logic so callers can avoid sending duplicate
     * character speech rules in both system and user prompts.
     */
    fun humanStyleInjectedNames(book: JSONObject): Set<String> {
        if (HumanStyle.level(book) == "off") return emptySet()
        val entries = book.optJSONObject("knowledge")?.optJSONArray("entries") ?: return emptySet()
        val names = mutableSetOf<String>()
        var used = 0
        var totalChars = 0
        for (i in 0 until entries.length()) {
            if (used >= 6) break
            val row = entries.optJSONObject(i) ?: continue
            if (row.optString("kind") != "character") continue
            if (!row.optBoolean("enabled", true)) continue
            val name = row.optString("name").trim()
            val voice = row.optString("voice").trim()
            if (name.isEmpty() || voice.isEmpty()) continue
            val lineLen = 2 + name.length + 1 + voice.length
            if (totalChars + lineLen > 420) break
            if (totalChars > 0) totalChars += 1
            totalChars += lineLen
            names += name
            used++
        }
        return names
    }

    /**
     * Builds a scene-prioritized speech sheet so characters currently on stage ALWAYS get their
     * voice rules injected, even in novels with 20+ cast members.
     */
    fun buildSceneVoiceSheet(
        book: JSONObject,
        sceneContextText: String,
        maxChars: Int = 560,
        excludeNames: Set<String> = emptySet()
    ): String {
        val entries = extractEnabledCast(book)
        if (entries.isEmpty()) return ""

        val onStage = mutableListOf<CastEntry>()
        val offStage = mutableListOf<CastEntry>()
        for (c in entries) {
            val present = sceneContextText.contains(c.name) || c.aliases.any { it.isNotBlank() && sceneContextText.contains(it) }
            if (present) onStage += c else offStage += c
        }

        val ordered = (onStage + offStage).filter { it.voice.isNotBlank() && it.name !in excludeNames }
        if (ordered.isEmpty()) return ""

        val sb = StringBuilder()
        var used = 0
        for (c in ordered) {
            if (used >= 7) break
            val marker = if (c in onStage) "★在场" else "备选"
            val aliasHint = if (c.aliases.isNotEmpty()) "（又名${c.aliases.take(2).joinToString("/")}）" else ""
            val line = "· [$marker] ${c.name}$aliasHint：${c.voice}"
            if (sb.length + line.length > maxChars) break
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(line)
            used++
        }
        if (sb.isEmpty()) return ""
        val heading = if (excludeNames.isEmpty()) {
            "【本场出场人物口吻 · 优先按在场角色区分台词】"
        } else {
            "【补充出场人物口吻 · 避免多人串腔】"
        }
        return "$heading\n$sb\n"
    }

    /**
     * Expands query text with known character names & aliases so referencing "老陈" also retrieves
     * earlier chapters that called him "陈默".
     */
    fun expandQueryWithAliases(book: JSONObject, query: String): String {
        if (query.isBlank()) return ""
        val cast = extractEnabledCast(book)
        val extra = StringBuilder(query)
        for (c in cast) {
            val allNames = listOf(c.name) + c.aliases.filter { it.isNotBlank() }
            if (allNames.any { query.contains(it) }) {
                for (alias in allNames) {
                    if (!query.contains(alias)) {
                        extra.append(' ').append(alias)
                    }
                }
            }
        }
        return extra.toString()
    }

    /**
     * True BM25 scoring over historical chapters (excluding the 2 most recent chapters which are
     * already bridged directly). Pure JVM, zero Android dependencies.
     */
    fun bm25SearchChapters(
        documents: List<Pair<String, String>>,
        query: String,
        limit: Int = 2,
        k1: Double = 1.5,
        b: Double = 0.75
    ): List<Bm25Hit> {
        if (documents.isEmpty() || query.isBlank() || limit <= 0) return emptyList()
        val queryTerms = tokenize(query).distinct()
        if (queryTerms.isEmpty()) return emptyList()

        val docTokens = documents.map { (title, body) -> tokenize("$title\n$body") }
        val docFreqMaps = docTokens.map { tokens ->
            val map = HashMap<String, Int>()
            for (t in tokens) map[t] = (map[t] ?: 0) + 1
            map
        }
        val avgLen = docTokens.map { it.size }.average().coerceAtLeast(1.0)
        val nDocs = documents.size.toDouble()

        val df = HashMap<String, Int>()
        for (term in queryTerms) {
            var count = 0
            for (freqMap in docFreqMaps) {
                if (freqMap.containsKey(term)) count++
            }
            df[term] = count
        }

        val scored = mutableListOf<Bm25Hit>()
        for (i in documents.indices) {
            val freqMap = docFreqMaps[i]
            val dl = docTokens[i].size.toDouble().coerceAtLeast(1.0)
            var score = 0.0
            for (term in queryTerms) {
                val tf = (freqMap[term] ?: 0).toDouble()
                if (tf <= 0.0) continue
                val n = (df[term] ?: 0).toDouble()
                val idf = ln(1.0 + (nDocs - n + 0.5) / (n + 0.5))
                val denom = tf + k1 * (1.0 - b + b * (dl / avgLen))
                score += idf * ((tf * (k1 + 1.0)) / denom)
            }
            if (score > 0.0) {
                val (title, body) = documents[i]
                val excerpt = bestWindow(body, queryTerms, 360)
                scored += Bm25Hit(chapterIndex = i, title = title, score = score, excerpt = excerpt)
            }
        }
        return scored.sortedWith(compareByDescending<Bm25Hit> { it.score }.thenByDescending { it.chapterIndex }).take(limit)
    }

    /**
     * Builds a concise smart supplement (Scene Cast Voices + BM25 Alias-Matched History + Hanging Foreshadowing)
     * to enrich AI prompts without bloating token budgets.
     */
    fun buildSmartSupplement(
        book: JSONObject,
        sceneQueryText: String,
        activeBeatText: String = "",
        deduplicateSystemVoices: Boolean = false
    ): String {
        val sb = StringBuilder()

        val exclude = if (deduplicateSystemVoices) humanStyleInjectedNames(book) else emptySet()
        val voiceBlock = buildSceneVoiceSheet(
            book = book,
            sceneContextText = "$activeBeatText\n$sceneQueryText",
            excludeNames = exclude
        )
        if (voiceBlock.isNotEmpty()) sb.append(voiceBlock).append('\n')

        val chapters = book.optJSONArray("chapters")
        if (chapters != null && chapters.length() > 2) {
            val olderDocs = mutableListOf<Pair<String, String>>()
            for (i in 0 until chapters.length() - 2) {
                val c = chapters.optJSONObject(i) ?: continue
                olderDocs += c.optString("title", "第${i + 1}章") to c.optString("text")
            }
            val expandedQuery = expandQueryWithAliases(book, "$activeBeatText\n$sceneQueryText")
            val hits = bm25SearchChapters(olderDocs, expandedQuery, limit = 2)
            if (hits.isNotEmpty()) {
                sb.append("【BM25 智能召回的远期相关前文（含别名匹配）】\n")
                for (h in hits) {
                    sb.append("· 第${h.chapterIndex + 1}章《${h.title}》片段：\n${h.excerpt}\n")
                }
                sb.append('\n')
            }
        }

        // Unresolved foreshadowing reminder (max 4 most urgent)
        val totalChapters = chapters?.length() ?: 0
        val threads = book.optJSONObject("storyState")?.optJSONArray("threads")
        if (threads != null && threads.length() > 0) {
            val activeThreads = mutableListOf<String>()
            for (i in 0 until threads.length()) {
                val t = threads.optJSONObject(i) ?: continue
                if (!t.optBoolean("confirmed", false) || t.optBoolean("stale", false)) continue
                val status = t.optString("status")
                if (status.contains("已回收")) continue
                val srcIdx = t.optInt("sourceChapterIndex", -1)
                val age = if (srcIdx >= 0) (totalChapters - srcIdx - 1).coerceAtLeast(0) else 0
                val ageTag = if (age > 0) "（已悬置${age}章）" else ""
                activeThreads += "· ${StoryState.name(t)}$ageTag：${t.optString("details").take(80)}"
                if (activeThreads.size >= 4) break
            }
            if (activeThreads.isNotEmpty()) {
                sb.append("【当前尚未回收的伏笔线索（若契合本场可顺手呼应，勿生硬强收）】\n")
                sb.append(activeThreads.joinToString("\n")).append("\n\n")
            }
        }

        return sb.toString().trim()
    }

    fun tokenize(text: String): List<String> {
        val out = mutableListOf<String>()
        for (word in text.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+"))) {
            if (word.isEmpty()) continue
            if (word.matches(Regex("[a-z0-9]+"))) {
                if (word.length > 1) out += word
                continue
            }
            val cps = word.codePoints().toArray()
            if (cps.size == 1) {
                out += word
            } else {
                for (i in 0 until cps.size - 1) {
                    val bigram = String(cps, i, 2)
                    if (bigram !in STOP_BIGRAMS) out += bigram
                }
            }
        }
        return out
    }

    private fun bestWindow(text: String, queryTerms: List<String>, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val step = (maxChars / 2).coerceAtLeast(80)
        var bestStart = 0
        var bestScore = -1
        var pos = 0
        while (pos < text.length) {
            val end = (pos + maxChars).coerceAtMost(text.length)
            val slice = text.substring(pos, end).lowercase(Locale.ROOT)
            var hits = 0
            for (t in queryTerms) if (slice.contains(t)) hits++
            if (hits > bestScore) {
                bestScore = hits
                bestStart = pos
            }
            if (end >= text.length) break
            pos += step
        }
        val safeEnd = (bestStart + maxChars).coerceAtMost(text.length)
        val prefix = if (bestStart > 0) "…" else ""
        val suffix = if (safeEnd < text.length) "…" else ""
        return prefix + text.substring(bestStart, safeEnd).trim() + suffix
    }

    private fun extractEnabledCast(book: JSONObject): List<CastEntry> {
        val entries = book.optJSONObject("knowledge")?.optJSONArray("entries") ?: return emptyList()
        val out = mutableListOf<CastEntry>()
        for (i in 0 until entries.length()) {
            val r = entries.optJSONObject(i) ?: continue
            if (r.optString("kind") != "character") continue
            if (!r.optBoolean("enabled", true)) continue
            val name = r.optString("name").trim()
            if (name.isEmpty()) continue
            val aliases = mutableListOf<String>()
            val arr = r.optJSONArray("aliases")
            if (arr != null) {
                for (j in 0 until arr.length()) {
                    val a = arr.optString(j).trim()
                    if (a.isNotEmpty()) aliases += a
                }
            }
            out += CastEntry(
                id = r.optString("id"),
                name = name,
                aliases = aliases,
                voice = r.optString("voice").trim(),
                status = r.optString("dynamicStatus", "active"),
                details = r.optString("details").trim()
            )
        }
        return out
    }
}
