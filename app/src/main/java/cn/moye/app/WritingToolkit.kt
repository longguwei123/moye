package cn.moye.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Writer-grade editor toolkit:
 * - Real typing-level Undo/Redo stack with burst coalescing
 * - Chinese novel auto-formatter & publishing clipboard formatter
 * - Smart paired punctuation insertion & 1-tap paragraph bounds detection
 * - In-draft Find & Replace
 * - Plot direction, Idea Bootstrap, A/B variants, Scene beats, Polish Coach & Architect helpers
 */
class TextUndoStack(private val maxSteps: Int = 60, private val coalesceWindowMs: Long = 750L) {
    data class Snapshot(val text: String, val cursor: Int)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()
    private var lastPushMs: Long = 0L
    private var lastDeltaSign: Int = 0

    val canUndo: Boolean get() = undoStack.size > 1
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun reset(initialText: String, cursor: Int = initialText.length) {
        undoStack.clear()
        redoStack.clear()
        undoStack.addLast(Snapshot(initialText, cursor.coerceIn(0, initialText.length)))
        lastPushMs = 0L
        lastDeltaSign = 0
    }

    fun recordTyping(
        newText: String,
        cursor: Int,
        nowMs: Long = System.currentTimeMillis(),
        forceNewStep: Boolean = false
    ) {
        if (undoStack.isEmpty()) {
            reset(newText, cursor)
            return
        }
        val current = undoStack.last()
        if (current.text == newText) return

        val delta = newText.length - current.text.length
        val sign = when {
            delta > 0 -> 1
            delta < 0 -> -1
            else -> 0
        }
        val safeCursor = cursor.coerceIn(0, newText.length)
        val shouldCoalesce = !forceNewStep &&
            undoStack.size > 1 &&
            sign != 0 &&
            sign == lastDeltaSign &&
            kotlin.math.abs(delta) <= 4 &&
            nowMs - lastPushMs in 0..coalesceWindowMs

        if (shouldCoalesce) {
            undoStack.removeLast()
            undoStack.addLast(Snapshot(newText, safeCursor))
        } else {
            undoStack.addLast(Snapshot(newText, safeCursor))
            while (undoStack.size > maxSteps) undoStack.removeFirst()
        }
        redoStack.clear()
        lastPushMs = nowMs
        lastDeltaSign = sign
    }

    fun undo(): Snapshot? {
        if (!canUndo) return null
        val popped = undoStack.removeLast()
        redoStack.addLast(popped)
        lastDeltaSign = 0
        lastPushMs = 0L
        return undoStack.last()
    }

    fun redo(): Snapshot? {
        if (!canRedo) return null
        val restored = redoStack.removeLast()
        undoStack.addLast(restored)
        lastDeltaSign = 0
        lastPushMs = 0L
        return restored
    }
}

object SmartPunctuation {
    data class InsertResult(val text: String, val selectionStart: Int, val selectionEnd: Int)

    private val PAIRS = mapOf(
        "“”" to ("“" to "”"),
        "「」" to ("「" to "」"),
        "（）" to ("（" to "）"),
        "《》" to ("《" to "》")
    )

    private val CLOSERS = setOf('”', '」', '）', '》')

    fun insert(source: String, selStart: Int, selEnd: Int, token: String): InsertResult {
        val start = minOf(selStart, selEnd).coerceIn(0, source.length)
        val end = maxOf(selStart, selEnd).coerceIn(0, source.length)
        val pair = PAIRS[token]
        if (pair != null) {
            val (open, close) = pair
            // Smart skip-out: if cursor is right before the matching closing quote, step out of it!
            if (start == end && start + close.length <= source.length &&
                source.substring(start, start + close.length) == close
            ) {
                val stepped = start + close.length
                return InsertResult(source, stepped, stepped)
            }
            val selected = source.substring(start, end)
            val next = source.substring(0, start) + open + selected + close + source.substring(end)
            val cursor = if (selected.isEmpty()) start + open.length else start + open.length + selected.length + close.length
            return InsertResult(next, cursor, cursor)
        }
        val next = source.substring(0, start) + token + source.substring(end)
        val cursor = start + token.length
        return InsertResult(next, cursor, cursor)
    }

    /**
     * One-tap new paragraph ("↵新段"): if cursor sits right before a closing quote at end of line,
     * steps out of the quote first, then inserts blank line + two full-width spaces (　　).
     */
    fun insertNewParagraph(source: String, selStart: Int, selEnd: Int, indent: Boolean = true): InsertResult {
        var pos = maxOf(selStart, selEnd).coerceIn(0, source.length)
        if (selStart == selEnd && pos < source.length && source[pos] in CLOSERS) {
            val afterCloser = pos + 1
            if (afterCloser == source.length || source[afterCloser] == '\n' || source[afterCloser] == '\r') {
                pos = afterCloser
            }
        }
        val pad = if (indent) "\u3000\u3000" else ""
        if (source.isBlank()) {
            return InsertResult(pad, pad.length, pad.length)
        }
        val before = source.substring(0, pos).trimEnd(' ', '\t')
        val after = source.substring(pos)
        val sep = when {
            before.isEmpty() -> ""
            before.endsWith("\n\n") -> ""
            before.endsWith("\n") -> "\n"
            else -> "\n\n"
        }
        val inserted = "$sep$pad"
        val next = before + inserted + after
        val cursor = before.length + inserted.length
        return InsertResult(next, cursor, cursor)
    }

    /**
     * One-tap new dialogue paragraph ("↵对白"): starts a fresh indented paragraph with paired Chinese
     * quotes and drops the cursor right inside “|” so the writer immediately types spoken lines!
     */
    fun insertNewDialogue(source: String, selStart: Int, selEnd: Int, indent: Boolean = true): InsertResult {
        val para = insertNewParagraph(source, selStart, selEnd, indent)
        val c = para.selectionEnd
        val next = para.text.substring(0, c) + "“”" + para.text.substring(c)
        return InsertResult(next, c + 1, c + 1)
    }

    /**
     * Locates the non-empty paragraph surrounding [cursor] for 1-tap "润本段" without tedious finger selection.
     */
    fun findParagraphBounds(source: String, cursor: Int): Pair<Int, Int>? {
        if (source.isBlank()) return null
        var pos = cursor.coerceIn(0, source.length)
        // If cursor is on an empty line or trailing newline, step back to nearest non-whitespace char.
        if (pos == source.length || source[pos] == '\n' || source[pos] == '\r') {
            var probe = (pos - 1).coerceAtLeast(0)
            while (probe > 0 && (source[probe] == '\n' || source[probe] == '\r' || source[probe] == ' ' || source[probe] == '\u3000')) {
                probe--
            }
            pos = probe
        }
        var start = pos
        while (start > 0 && source[start - 1] != '\n' && source[start - 1] != '\r') {
            start--
        }
        var end = pos
        while (end < source.length && source[end] != '\n' && source[end] != '\r') {
            end++
        }
        if (end <= start || source.substring(start, end).isBlank()) return null
        return start to end
    }
}

object ProseFormatter {
    private const val INDENT = "\u3000\u3000"

    fun formatChineseProse(raw: String, indentFirstLine: Boolean = true, blankLineBetweenParagraphs: Boolean = true): String {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val paragraphs = mutableListOf<String>()
        for (line in lines) {
            val cleaned = line.trim { it.isWhitespace() || it == '\u3000' }
            if (cleaned.isEmpty()) continue
            val normalized = cleaned
                .replace("...", "……")
                .replace("--", "——")
            paragraphs += if (indentFirstLine) INDENT + normalized else normalized
        }
        val separator = if (blankLineBetweenParagraphs) "\n\n" else "\n"
        return paragraphs.joinToString(separator)
    }

    fun formatForPublishing(title: String, body: String): String {
        val formattedBody = formatChineseProse(body, indentFirstLine = true, blankLineBetweenParagraphs = true)
        return if (title.isBlank()) formattedBody else "${title.trim()}\n\n$formattedBody"
    }

    fun countWords(text: String): Int {
        var count = 0
        for (ch in text) {
            if (!ch.isWhitespace() && ch != '\u3000') count++
        }
        return count
    }
}

object FindReplace {
    fun findAll(text: String, query: String, ignoreCase: Boolean = true): List<IntRange> {
        if (query.isEmpty() || text.isEmpty()) return emptyList()
        val matches = mutableListOf<IntRange>()
        var index = 0
        while (index <= text.length - query.length) {
            val found = text.indexOf(query, index, ignoreCase)
            if (found < 0) break
            matches += found until (found + query.length)
            index = found + query.length
        }
        return matches
    }

    fun replaceOne(text: String, range: IntRange, replacement: String): String {
        if (range.first < 0 || range.last + 1 > text.length) return text
        return text.substring(0, range.first) + replacement + text.substring(range.last + 1)
    }

    fun replaceAll(text: String, query: String, replacement: String, ignoreCase: Boolean = true): Pair<String, Int> {
        val matches = findAll(text, query, ignoreCase)
        if (matches.isEmpty()) return text to 0
        val sb = StringBuilder(text.length)
        var cursor = 0
        for (r in matches) {
            sb.append(text, cursor, r.first)
            sb.append(replacement)
            cursor = r.last + 1
        }
        sb.append(text, cursor, text.length)
        return sb.toString() to matches.size
    }
}

object PlotDirectionsHelper {
    fun buildPrompt(
        bookTitle: String,
        genre: String,
        chapterGoal: String,
        tailText: String,
        charactersSummary: String
    ): String {
        val goalBlock = if (chapterGoal.isBlank()) "（作者暂未写本章细纲，请紧扣现有正文自然推进）" else chapterGoal
        val castBlock = if (charactersSummary.isBlank()) "" else "\n已建人物与口吻：\n$charactersSummary\n"
        val excerpt = if (tailText.isBlank()) "（本章尚未落笔，请给出三个最有抓力的开场切入）" else SegmentWriter.tail(tailText)
        return """
作者正在写《$bookTitle》（题材：${genre.ifBlank { "未指定" }}），现在写到这里卡住了。
请紧扣已有正文，给出 3 个截然不同的【下一步具体推进方向】，每条必须可直接用来续写下一段约 400 字的戏：
- 方向 1（tag：冲突推进）：引入具体阻碍、打断或迫近的危机；
- 方向 2（tag：细节反转）：从现场物件、某句漏嘴的话或反常细节翻出新信息；
- 方向 3（tag：人物张力）：通过对话交锋、沉默或试探推进人物关系。

严格输出纯 JSON（不要代码块或多余解释）：
{"directions":[
  {"tag":"冲突推进","title":"8字以内短标题","summary":"30-60字具体发生什么","prompt":"给主笔的一句具体场面指令"},
  {"tag":"细节反转","title":"8字以内短标题","summary":"30-60字具体发生什么","prompt":"给主笔的一句具体场面指令"},
  {"tag":"人物张力","title":"8字以内短标题","summary":"30-60字具体发生什么","prompt":"给主笔的一句具体场面指令"}
]}
$castBlock
本章目标：$goalBlock

已有正文末尾：
$excerpt
        """.trimIndent()
    }

    fun parse(raw: String): List<PlotDirection> {
        val cleaned = stripMarkdownFence(raw)
        try {
            val json = JSONObject(cleaned)
            val arr = json.optJSONArray("directions")
            if (arr != null && arr.length() > 0) {
                return parseJsonArray(arr)
            }
        } catch (_: Exception) {
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start >= 0 && end > start) {
                try {
                    val arr = JSONObject(cleaned.substring(start, end + 1)).optJSONArray("directions")
                    if (arr != null && arr.length() > 0) return parseJsonArray(arr)
                } catch (_: Exception) {
                }
            }
        }

        val fallbackLines = cleaned.lines()
            .map { it.trim().replaceFirst(Regex("^[0-9一二三]+[、.．\\s]+"), "") }
            .filter { it.length >= 6 }
            .take(3)
        val tags = listOf("冲突推进", "细节反转", "人物张力")
        return fallbackLines.mapIndexed { idx, line ->
            PlotDirection(
                tag = tags.getOrElse(idx) { "推进灵感" },
                title = line.take(12),
                summary = line,
                promptHint = line
            )
        }
    }

    private fun parseJsonArray(arr: JSONArray): List<PlotDirection> {
        val out = mutableListOf<PlotDirection>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            val summary = obj.optString("summary").trim()
            if (title.isEmpty() && summary.isEmpty()) continue
            out += PlotDirection(
                tag = obj.optString("tag").trim().ifEmpty { "方向 ${i + 1}" },
                title = title.ifEmpty { summary.take(10) },
                summary = summary.ifEmpty { title },
                promptHint = obj.optString("prompt").trim().ifEmpty { summary.ifEmpty { title } }
            )
        }
        return out
    }

    fun stripMarkdownFence(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        val lastFence = trimmed.lastIndexOf("```")
        return if (firstNewline in 0 until lastFence) {
            trimmed.substring(firstNewline + 1, lastFence).trim()
        } else {
            trimmed
        }
    }
}

object IdeaBootstrapHelper {
    data class CastSeed(
        val name: String,
        val faction: String,
        val relations: String,
        val voice: String,
        val details: String
    )

    data class RuleSeed(val name: String, val details: String)

    data class ChapterSeed(
        val title: String,
        val goal: String,
        val details: String,
        val place: String,
        val hook: String
    )

    data class Kit(
        val title: String,
        val genre: String,
        val idea: String,
        val cast: List<CastSeed>,
        val rules: List<RuleSeed>,
        val chapters: List<ChapterSeed>,
        val openings: List<String>,
        val seeds: List<String>
    )

    fun buildPrompt(bookTitle: String, genre: String, idea: String): String = """
作者想写一部新小说：
书名：《${bookTitle.ifBlank { "暂未定名" }}》
题材：${genre.ifBlank { "由你根据想法判断" }}
核心想法：$idea

请把这句话扩写成一套【立刻可以动笔的原创开局包】，包含：
1. 3 位核心人物（写出鲜明的人物性格反差、立场动机与自然真实的说话语气，可附 1 句典型台词；禁止把人物写成有固定字数限制、怪异称谓格式或禁语清单的机械复读机）；
2. 1~2 条支撑故事运转的核心世界规则或代价（必须与开局处境和人物行为完全逻辑自洽，严禁编造动辄灭族的极端规则怪谈或自相矛盾的硬伤）；
3. 前 3 章具体细纲（每章有明确目标、冲突变化、地点、章末钩子）；
4. 3 句能直接当第一章第一句落笔的开场句（从具体动作或物件切入，不要概括背景）；
5. 5 条可随手取用的感官细节素材。

严格输出纯 JSON（不要代码块或多余解释）：
{
  "title":"书名",
  "genre":"题材",
  "cast":[{"name":"姓名","faction":"身份阵营","relations":"人物关系","voice":"自然说话语气与1句典型台词","details":"人物背景、性格反差与核心执念"}],
  "rules":[{"name":"规则名称","details":"具体规则与代价（需与剧情逻辑自洽）"}],
  "chapters":[{"title":"章名(不含第几章)","goal":"本章目标","details":"冲突与变化","place":"地点","hook":"章末钩子"}],
  "openings":["开场句1","开场句2","开场句3"],
  "seeds":["感官细节1","感官细节2","感官细节3","感官细节4","感官细节5"]
}
    """.trimIndent()

    fun parse(raw: String, fallbackTitle: String, fallbackGenre: String, fallbackIdea: String): Kit {
        val cleaned = PlotDirectionsHelper.stripMarkdownFence(raw)
        val jsonStr = run {
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
        }
        val obj = JSONObject(jsonStr)
        val cast = mutableListOf<CastSeed>()
        val castArr = obj.optJSONArray("cast")
        if (castArr != null) {
            for (i in 0 until castArr.length()) {
                val c = castArr.optJSONObject(i) ?: continue
                val name = c.optString("name").trim().take(80)
                if (name.isEmpty()) continue
                cast += CastSeed(
                    name = name,
                    faction = c.optString("faction").trim().take(80),
                    relations = c.optString("relations").trim().take(400),
                    voice = c.optString("voice").trim().take(400),
                    details = c.optString("details").trim().ifEmpty { "主要人物" }.take(1200)
                )
            }
        }
        val rules = mutableListOf<RuleSeed>()
        val rulesArr = obj.optJSONArray("rules")
        if (rulesArr != null) {
            for (i in 0 until rulesArr.length()) {
                val r = rulesArr.optJSONObject(i) ?: continue
                val name = r.optString("name").trim().take(80)
                val details = r.optString("details").trim().take(1200)
                if (name.isNotEmpty() && details.isNotEmpty()) rules += RuleSeed(name, details)
            }
        }
        val chapters = mutableListOf<ChapterSeed>()
        val chapArr = obj.optJSONArray("chapters")
        if (chapArr != null) {
            for (i in 0 until chapArr.length()) {
                val ch = chapArr.optJSONObject(i) ?: continue
                val title = ch.optString("title").trim().ifEmpty { "第${i + 1}章" }.take(80)
                val goal = ch.optString("goal").trim().take(300)
                chapters += ChapterSeed(
                    title = title,
                    goal = goal,
                    details = ch.optString("details").trim().take(400),
                    place = ch.optString("place").trim().take(80),
                    hook = ch.optString("hook").trim().take(200)
                )
            }
        }
        fun stringList(key: String, maxLen: Int): List<String> {
            val arr = obj.optJSONArray(key) ?: return emptyList()
            val out = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim().take(maxLen)
                if (s.isNotEmpty()) out += s
            }
            return out
        }
        if (cast.isEmpty() && chapters.isEmpty() && rules.isEmpty()) {
            throw IllegalArgumentException("模型返回的开局结构不完整，请重试或微调想法")
        }
        return Kit(
            title = obj.optString("title").trim().ifEmpty { fallbackTitle }.take(80),
            genre = obj.optString("genre").trim().ifEmpty { fallbackGenre }.take(20),
            idea = fallbackIdea,
            cast = cast.take(8),
            rules = rules.take(6),
            chapters = chapters.take(12),
            openings = stringList("openings", 200).take(10),
            seeds = stringList("seeds", 80).take(15)
        )
    }
}

object AbVariantHelper {
    const val MARKER_A = "<<<版本A>>>"
    const val MARKER_B = "<<<版本B>>>"

    fun wrapPrompt(baseSegmentPrompt: String): String = """
$baseSegmentPrompt

【双版本对比要求】
请针对上面这一段，一次性写出【两种不同手感】的候选版本（每版约 380–450 字），严格使用下方分隔标记，不要输出其他解释：
$MARKER_A
（版本A：偏细腻克制、暗流涌动，多用小动作、环境细节和潜台词推进）
$MARKER_B
（版本B：偏强冲突、快节奏、对话交锋直接，更有戏剧钩子）
    """.trimIndent()

    fun parse(raw: String): AbVariantPair? {
        val cleaned = raw.trim()
        val idxA = cleaned.indexOf(MARKER_A)
        val idxB = cleaned.indexOf(MARKER_B)
        if (idxA >= 0 && idxB > idxA) {
            val a = cleaned.substring(idxA + MARKER_A.length, idxB).trim()
            val b = cleaned.substring(idxB + MARKER_B.length).trim()
            if (a.isNotEmpty() && b.isNotEmpty()) {
                return AbVariantPair("A 版 · 细腻暗流", a, "B 版 · 强冲突推进", b)
            }
        }
        val regexB = Regex("(?m)^[#【\\[*\\s]*版本\\s*[Bb二2](?:\\s*[（(][^\\n）)]*[）)])?\\s*[：:】\\]*]*\\s*")
        val match = regexB.find(cleaned)
        if (match != null) {
            val regexA = Regex("(?m)^[#【\\[*\\s]*版本\\s*[Aa一1](?:\\s*[（(][^\\n）)]*[）)])?\\s*[：:】\\]*]*\\s*")
            val left = cleaned.substring(0, match.range.first)
                .replaceFirst(regexA, "")
                .trim()
            val right = cleaned.substring(match.range.last + 1).trim()
            if (left.isNotEmpty() && right.isNotEmpty()) {
                return AbVariantPair("A 版 · 细腻暗流", left, "B 版 · 强冲突推进", right)
            }
        }
        return null
    }
}

object SceneBeatHelper {
    fun buildPrompt(chapterTitle: String, goal: String, existingText: String): String {
        val tail = if (existingText.isBlank()) "（本章尚未落笔）" else "已写末尾：\n${SegmentWriter.tail(existingText).takeLast(500)}"
        return """
把下面这一章拆解成 3 到 4 张紧凑的【场景节拍卡】（每张卡对应约 500–800 字的一场连续戏）。
章名：$chapterTitle
本章目标：${goal.ifBlank { "紧扣现有正文自然推进，制造冲突并在章末留钩子" }}
$tail

严格输出纯 JSON（不要代码块或解释）：
{"beats":[
  {"title":"8字以内场景标题","detail":"25-60字：谁在做什么、遇到什么阻力、信息或情绪怎么变化"},
  {"title":"...","detail":"..."},
  {"title":"...","detail":"..."}
]}
        """.trimIndent()
    }

    fun parse(raw: String): List<SceneBeat> {
        val cleaned = PlotDirectionsHelper.stripMarkdownFence(raw)
        val jsonCandidate = run {
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned
        }
        try {
            val arr = JSONObject(jsonCandidate).optJSONArray("beats")
            if (arr != null && arr.length() > 0) {
                val out = mutableListOf<SceneBeat>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title").trim()
                    val detail = o.optString("detail").trim()
                    if (title.isEmpty() && detail.isEmpty()) continue
                    out += SceneBeat(
                        id = StoryHistory.id(),
                        title = title.ifEmpty { "场景 ${i + 1}" }.take(30),
                        detail = detail.ifEmpty { title }.take(240),
                        done = false
                    )
                }
                if (out.isNotEmpty()) return out.take(6)
            }
        } catch (_: Exception) {
        }
        return cleaned.lines()
            .map { it.trim().replaceFirst(Regex("^[0-9一二三四]+[、.．\\s]+"), "") }
            .filter { it.length >= 6 }
            .take(4)
            .mapIndexed { idx, line ->
                SceneBeat(
                    id = StoryHistory.id(),
                    title = "场 ${idx + 1} · ${line.take(10)}",
                    detail = line.take(240),
                    done = false
                )
            }
    }
}

/**
 * Wraps selection polish / naturalize prompts so the model returns revised prose PLUS a concise
 * 2-3 sentence craft breakdown ("为什么这么改") to help beginners grow into pro writers.
 */
object PolishCoachHelper {
    const val MARKER_TEXT = "<<<修订正文>>>"
    const val MARKER_COACH = "<<<大神拆解>>>"

    fun wrapPrompt(basePrompt: String): String = """
$basePrompt

【输出格式要求】
请先按要求输出修订后的完整正文，然后在末尾附上 2～3 句极简「大神技法拆解」（点破本次修改删了什么套话、用了什么动作/节奏/潜台词手法，帮作者提升功力），严格使用下方两个分隔标记：
$MARKER_TEXT
（这里只放修订后的纯正文，不要加标题或引号包裹）
$MARKER_COACH
（2～3 条简短要点，每条不超过 45 字）
    """.trimIndent()

    fun parse(raw: String): Pair<String, String> {
        val cleaned = raw.trim()
        val idxText = cleaned.indexOf(MARKER_TEXT)
        val idxCoach = cleaned.indexOf(MARKER_COACH)
        if (idxText >= 0 && idxCoach > idxText) {
            val prose = cleaned.substring(idxText + MARKER_TEXT.length, idxCoach).trim()
            val coach = cleaned.substring(idxCoach + MARKER_COACH.length).trim()
            if (prose.isNotEmpty()) return prose to coach
        }
        if (idxCoach > 0) {
            val prose = cleaned.substring(0, idxCoach).replace(MARKER_TEXT, "").trim()
            val coach = cleaned.substring(idxCoach + MARKER_COACH.length).trim()
            if (prose.isNotEmpty()) return prose to coach
        }
        return cleaned.replace(MARKER_TEXT, "").trim() to ""
    }
}

/**
 * Prompts & parsers for Wave 4 Architect Studio, Character Voice Auto-Fill,
 * Beginner 3-Choice Editor Idea Proposals, and "给戏不代写" Beat Coach.
 */
object ArchitectHelper {
    fun buildDeriveSkeletonPrompt(bookTitle: String, genre: String, coreInput: String, intent: String): String = """
请根据下面这部小说的核心卖点，推演一份完整的【一页纸立项六要素骨架】，严格遵守字数上限（六个字段总计绝不能超过 400 字）：
书名：《${bookTitle.ifBlank { "未命名" }}》
题材：${genre.ifBlank { "由你判断" }}
核心卖点 / 想法：${coreInput.ifBlank { intent }}

严格输出纯 JSON（不要代码块或多余解释），键名固定为 6 个：
{
  "core": "核心卖点，50字以内",
  "hero": "主角执念、性格与缺陷，60字以内",
  "obstacle": "核心压迫源、代价与最大阻碍，60字以内",
  "opening": "开篇第一幕具体危机场景，60字以内",
  "firstThree": "黄金三章推进路线（第1/2/3章各做什么），105字以内",
  "rules": "创作铁律底线与终局方向，80字以内"
}
    """.trimIndent()

    fun parseSkeleton(raw: String, fallbackCore: String): Map<String, String> {
        val cleaned = PlotDirectionsHelper.stripMarkdownFence(raw)
        val jsonStr = run {
            val s = cleaned.indexOf('{')
            val e = cleaned.lastIndexOf('}')
            if (s >= 0 && e > s) cleaned.substring(s, e + 1) else cleaned
        }
        val obj = JSONObject(jsonStr)
        val out = linkedMapOf<String, String>()
        var total = 0
        for (i in GuidedStory.KEYS.indices) {
            val k = GuidedStory.KEYS[i]
            val lim = GuidedStory.LIMITS[i]
            val rawVal = obj.optString(k).trim().ifEmpty {
                if (k == "core") fallbackCore.trim().ifEmpty { "待补充核心卖点" } else "待补充"
            }
            val remaining = (420 - total - (GuidedStory.KEYS.size - 1 - i) * 6).coerceAtLeast(6)
            val clipped = rawVal.take(minOf(lim, remaining))
            out[k] = clipped
            total += clipped.length
        }
        return out
    }

    fun buildCharacterFillPrompt(
        bookTitle: String,
        genre: String,
        intent: String,
        name: String,
        faction: String,
        existingDetails: String
    ): String = """
请为小说《$bookTitle》（题材：${genre.ifBlank { "未指定" }}）中的人物补全立体档案，写出有辨识度且自然真实的性格与说话语气，防止所有角色千人一面：
核心想法：${intent.take(300)}
人物姓名：$name
身份/阵营：${faction.ifBlank { "待定" }}
已有设定：${existingDetails.ifBlank { "暂无，请结合全书氛围原创" }}

严格输出纯 JSON（不要代码块或解释）：
{
  "voice": "自然说话语气与1-2句典型台词（40-100字：体现性格、情绪起伏时的真实说话方式，像活生生的人，禁止写成限定字数或禁语清单的机械模板）",
  "details": "人物小传、性格反差与核心执念（120-260字）",
  "relations": "与主角或关键势力的核心关系与潜在张力（40-100字）",
  "aliases": "1-3个常用外号或称呼，用顿号分隔（可留空）"
}
    """.trimIndent()

    fun parseCharacterFill(raw: String): CharacterFillSuggestion {
        val cleaned = PlotDirectionsHelper.stripMarkdownFence(raw)
        val jsonStr = run {
            val s = cleaned.indexOf('{')
            val e = cleaned.lastIndexOf('}')
            if (s >= 0 && e > s) cleaned.substring(s, e + 1) else cleaned
        }
        val obj = JSONObject(jsonStr)
        val voice = obj.optString("voice").trim().take(400)
        val details = obj.optString("details").trim().take(1200)
        if (voice.isEmpty() && details.isEmpty()) {
            throw IllegalArgumentException("模型未返回有效人物设定，请重试")
        }
        return CharacterFillSuggestion(
            voice = voice,
            details = details,
            relations = obj.optString("relations").trim().take(400),
            aliases = obj.optString("aliases").trim().take(120)
        )
    }

    fun buildIdeaProposalsPrompt(vibe: String, genre: String): String = """
你是一位擅长带新人的金牌网文责编。作者现在想开一本新书，但完全没有灵感。
作者偏好题材：${genre.ifBlank { "不限热门题材" }}
想要的情绪/爽感方向：${vibe.ifBlank { "强钩子反转 + 好上手" }}

请给出 3 个截然不同、极具画面感且适合新手写长篇的【原创开书脑洞提案】。
每个提案除了书名和故事想法，必须附带一句「为什么这个开头能留住读者」的责编拆解，让作者在挑点子的同时学会判断好题材。

严格输出纯 JSON（请聚焦核心亮点收敛推演，不要代码块或多余解释）：
{"proposals":[
  {"tag":"4-6字卖点标签","title":"抓人书名","genre":"题材","idea":"60-110字核心脑洞（主角反差身份+核心金手指/困境+开局事件）","whyItWorks":"30-55字责编拆解：为什么这个设定好写且留存高"},
  {"tag":"...","title":"...","genre":"...","idea":"...","whyItWorks":"..."},
  {"tag":"...","title":"...","genre":"...","idea":"...","whyItWorks":"..."}
]}
    """.trimIndent()

    fun parseIdeaProposals(raw: String): List<IdeaProposal> {
        val cleaned = PlotDirectionsHelper.stripMarkdownFence(raw)
        val jsonStr = run {
            val s = cleaned.indexOf('{')
            val e = cleaned.lastIndexOf('}')
            if (s >= 0 && e > s) cleaned.substring(s, e + 1) else cleaned
        }
        val obj = JSONObject(jsonStr)
        val arr = obj.optJSONArray("proposals") ?: throw IllegalArgumentException("未解析到脑洞提案列表")
        val out = mutableListOf<IdeaProposal>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            val idea = o.optString("idea").trim()
            if (title.isEmpty() || idea.isEmpty()) continue
            out += IdeaProposal(
                tag = o.optString("tag").trim().ifEmpty { "脑洞 ${i + 1}" },
                title = title.take(40),
                genre = o.optString("genre").trim().ifEmpty { "都市" }.take(20),
                idea = idea.take(360),
                whyItWorks = o.optString("whyItWorks").trim().take(180)
            )
        }
        if (out.isEmpty()) throw IllegalArgumentException("模型返回的脑洞列表为空，请重试")
        return out.take(3)
    }

    fun buildBeatCoachPrompt(
        bookTitle: String,
        chapterTitle: String,
        goal: String,
        tailText: String,
        extraHint: String
    ): String {
        val excerpt = if (tailText.isBlank()) "（本章尚未落笔，请给出开场第一幕的分镜动作）" else SegmentWriter.tail(tailText).takeLast(900)
        val hintLine = if (extraHint.isBlank()) "" else "\n作者本段想写的方向：$extraHint"
        return """
你是「扶着作者自己写」的创作教练。绝对不要代写小说正文！
请根据《$bookTitle》当前进度，为下一段戏写出【3 步电影分镜式动作提纲】，让作者照着这 3 步自己填肉写正文：
- 每步只写具体的动作、物件、潜台词或环境打断，不要写抽象情绪；
- 末尾附 1 句【本段避坑提醒】（例如防套话或防说教）。

当前章：$chapterTitle
本章目标：${goal.ifBlank { "自然推进冲突与人物张力" }}$hintLine

最近正文末尾：
$excerpt

请用清晰简洁的中文分条输出（总共不超过 220 字）：
1. 【起手动作】...
2. 【交锋/转折】...
3. 【停笔小钩】...
💡 避坑提醒：...
        """.trimIndent()
    }

    fun buildAiSlotRollPrompt(
        genre: String,
        lockedSetting: String?,
        lockedProtagonist: String?,
        lockedHook: String?,
        lockedIncident: String?,
        salt: Long = System.currentTimeMillis()
    ): String {
        val lockedLines = buildList {
            if (!lockedSetting.isNullOrBlank()) add("- setting（已锁定，必须原样保留）：$lockedSetting")
            if (!lockedProtagonist.isNullOrBlank()) add("- protagonist（已锁定，必须原样保留）：$lockedProtagonist")
            if (!lockedHook.isNullOrBlank()) add("- hook（已锁定，必须原样保留）：$lockedHook")
            if (!lockedIncident.isNullOrBlank()) add("- incident（已锁定，必须原样保留）：$lockedIncident")
        }
        val lockBlock = if (lockedLines.isEmpty()) {
            "目前 4 个滚轮全部未锁定，请大胆跳出常见套路，现编一组极具反差感、画面感与网文爽点的新鲜脑洞！"
        } else {
            "作者已经锁定了以下滚轮，请你【原样保留已锁定项】，并专门为未锁定的滚轮现编与已锁定项产生最强戏剧冲突和化学反应的内容：\n" +
                lockedLines.joinToString("\n")
        }
        return """
你是一位脑洞大开的畅销网文创意策划（本次随机灵感盐值：$salt，每次必须给出截然不同的全新点子，拒绝老套路）。
偏好题材：${genre.ifBlank { "不限，可自由跨界混搭" }}
$lockBlock

严格输出纯 JSON（请直接收敛推演，不要代码块或多余解释）：
{
  "setting": "10-22字世界背景或舞台氛围",
  "protagonist": "10-22字反差感主角身份与性格缺点",
  "hook": "14-28字独特金手指或致命困境",
  "incident": "16-36字立刻能开写的开局突发变故",
  "suggestedTitle": "4-10字抓人书名"
}
        """.trimIndent()
    }

    fun parseAiSlotRoll(
        raw: String,
        lockedSetting: String?,
        lockedProtagonist: String?,
        lockedHook: String?,
        lockedIncident: String?
    ): SlotMachineRoll {
        val cleaned = PlotDirectionsHelper.stripMarkdownFence(raw)
        val jsonStr = run {
            val s = cleaned.indexOf('{')
            val e = cleaned.lastIndexOf('}')
            if (s >= 0 && e > s) cleaned.substring(s, e + 1) else cleaned
        }
        val obj = JSONObject(jsonStr)
        val setting = lockedSetting?.takeIf { it.isNotBlank() } ?: obj.optString("setting").trim()
        val protagonist = lockedProtagonist?.takeIf { it.isNotBlank() } ?: obj.optString("protagonist").trim()
        val hook = lockedHook?.takeIf { it.isNotBlank() } ?: obj.optString("hook").trim()
        val incident = lockedIncident?.takeIf { it.isNotBlank() } ?: obj.optString("incident").trim()
        if (setting.isEmpty() || protagonist.isEmpty() || hook.isEmpty() || incident.isEmpty()) {
            throw IllegalArgumentException("模型返回的脑洞滚轮不完整，请再摇一次")
        }
        return SlotMachineRoll(
            setting = setting.take(40),
            protagonist = protagonist.take(40),
            hook = hook.take(60),
            incident = incident.take(80),
            suggestedTitle = obj.optString("suggestedTitle").trim().take(24),
            isAiGenerated = true
        )
    }

    fun buildAiStarterPackPrompt(
        genre: String,
        vibe: String,
        avoidTitle: String?,
        salt: Long = System.currentTimeMillis()
    ): String {
        val genreHint = if (genre.isBlank() || genre == "随机题材") "完全随机挑一个最有意思的热门或新奇题材" else genre
        val avoidLine = if (avoidTitle.isNullOrBlank()) "" else "\n避重提示：不要与上一套《$avoidTitle》雷同，换全新的世界观、人物关系和核心卖点。"
        return """
你是一位顶级网文总编，请现场为作者全新捏造一套【绝不重样、30秒即可落笔的完整原创开局包】（随机盐值：$salt）。
题材要求：$genreHint
情绪氛围：${vibe.ifBlank { "强钩子反转 + 人物立体鲜活" }}$avoidLine

开局包必须包含：
1. 原创抓人书名 title、题材 genre、完整有画面感的核心卖点 idea（60-140字，自然讲清主角处境与开局悬念，不要写半截话）、一句编辑推荐语 note（25字以内）；
2. 3 位核心人物（写出鲜明立体的性格反差、关系张力与自然真实的说话语气，可附 1 句最能体现性格的典型台词；严禁堆砌中二叠词，禁止把角色写成限定每句字数、固定称谓格式或禁语清单的复读机）；
3. 1~2 条支撑故事运转的核心世界规则或代价（必须与开局事件、人物动机完全逻辑自洽，严禁编造“触发必死但主角刚开局就违背却没事”的矛盾设定或动辄灭族的极端规则怪谈）；
4. 前 3 章具体细纲（每章有目标、冲突变化、地点、章末钩子）；
5. 3 句能直接当第一章第一句落笔的开场句（从具体动作或物件切入，不写背景科普）；
6. 5 条可随手取用的感官细节素材。

严格输出纯 JSON（请聚焦核心冲突高效收敛推演，不要代码块或多余解释）：
{
  "title": "抓人书名",
  "genre": "题材",
  "note": "一句话卖点短评",
  "idea": "核心故事想法与开局冲突",
  "cast": [{"name":"姓名","faction":"身份阵营","relations":"人物关系","voice":"自然说话语气与1句典型台词","details":"人物背景、性格反差与核心执念"}],
  "rules": [{"name":"规则名称","details":"具体规则与代价（与开局逻辑自洽）"}],
  "chapters": [{"title":"章名(不含第几章)","goal":"本章目标","details":"冲突与变化","place":"地点","hook":"章末钩子"}],
  "openings": ["开场句1","开场句2","开场句3"],
  "seeds": ["感官细节1","感官细节2","感官细节3","感官细节4","感官细节5"]
}
        """.trimIndent()
    }

    fun parseAiStarterPack(raw: String, fallbackGenre: String): GeneratedStarterPack {
        val cleaned = PlotDirectionsHelper.stripMarkdownFence(raw)
        val jsonStr = run {
            val s = cleaned.indexOf('{')
            val e = cleaned.lastIndexOf('}')
            if (s >= 0 && e > s) cleaned.substring(s, e + 1) else cleaned
        }
        val obj = JSONObject(jsonStr)
        val idea = obj.optString("idea").trim().ifEmpty { obj.optString("note").trim() }
        val note = obj.optString("note").trim().ifEmpty { idea.take(36) }
        val kit = IdeaBootstrapHelper.parse(
            raw = jsonStr,
            fallbackTitle = "AI 定制新书",
            fallbackGenre = if (fallbackGenre == "随机题材") "都市" else fallbackGenre,
            fallbackIdea = idea
        )
        val preview = buildString {
            if (kit.cast.isNotEmpty()) {
                append("【核心人物】\n")
                kit.cast.forEach { c ->
                    val profile = c.details.take(80)
                    val tone = c.voice.take(70)
                    val desc = when {
                        profile.isNotBlank() && profile != "主要人物" && tone.isNotBlank() -> "$profile｜语气：$tone"
                        profile.isNotBlank() && profile != "主要人物" -> profile
                        else -> tone
                    }
                    append("· ${c.name}（${c.faction.ifBlank { "主要人物" }}）：$desc\n")
                }
            }
            if (kit.rules.isNotEmpty()) {
                append("\n【世界规则】\n")
                kit.rules.forEach { r -> append("· ${r.name}：${r.details}\n") }
            }
            if (kit.chapters.isNotEmpty()) {
                append("\n【前 ${kit.chapters.size} 章细纲】\n")
                kit.chapters.forEachIndexed { idx, ch ->
                    append("· 第${idx + 1}章 ${ch.title}：${ch.goal}\n")
                }
            }
            if (kit.openings.isNotEmpty()) {
                append("\n【可直接落笔的开场句】\n「${kit.openings.first()}」")
            }
        }.trim()
        return GeneratedStarterPack(
            rawJson = jsonStr,
            title = kit.title,
            genre = kit.genre,
            idea = idea.ifBlank { kit.idea },
            note = note,
            castCount = kit.cast.size,
            ruleCount = kit.rules.size,
            chapterCount = kit.chapters.size,
            openingCount = kit.openings.size,
            preview = preview
        )
    }
}
