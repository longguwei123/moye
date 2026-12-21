package cn.moye.app

import org.json.JSONArray
import org.json.JSONObject

data class CoreStyleSample(
    val id: String,
    val type: String,
    val text: String,
    val source: String = "manual"
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("type", type)
        .put("text", text)
        .put("source", source)

    companion object {
        fun fromJson(obj: JSONObject): CoreStyleSample = CoreStyleSample(
            id = obj.optString("id"),
            type = obj.optString("type", "其他").ifBlank { "其他" },
            text = obj.optString("text"),
            source = obj.optString("source", "manual").ifBlank { "manual" }
        )
    }
}

data class CoreKnowledgeChange(
    val character: String,
    val learns: String
)

data class CoreSceneCard(
    val no: Int = 1,
    val type: String = "其他",
    val pov: String = "",
    val location: String = "",
    val time: String = "",
    val cast: List<String> = emptyList(),
    val causeFrom: String = "",
    val goal: String = "",
    val obstacle: String = "",
    val beats: List<String> = emptyList(),
    val turn: String = "",
    val outcome: String = "",
    val reveal: List<String> = emptyList(),
    val forbid: List<String> = emptyList(),
    val knowledgeChanges: List<CoreKnowledgeChange> = emptyList(),
    val words: Int = 1200
) {
    fun toDisplayTitle(): String {
        val parts = listOf(
            "场景$no",
            type.ifBlank { "其他" },
            location.ifBlank { "未定地点" }
        )
        return parts.joinToString(" · ")
    }

    fun toReadableDetail(): String = buildString {
        if (pov.isNotBlank() || time.isNotBlank()) {
            appendLine("视角：${pov.ifBlank { "未定" }}｜时间：${time.ifBlank { "紧接上文" }}｜出场：${cast.joinToString("、").ifBlank { "未定" }}")
        }
        if (causeFrom.isNotBlank()) appendLine("起因：$causeFrom")
        if (goal.isNotBlank()) appendLine("目标：$goal")
        if (obstacle.isNotBlank()) appendLine("阻碍：$obstacle")
        if (beats.isNotEmpty()) {
            appendLine("经过：")
            beats.forEach { appendLine("- $it") }
        }
        if (turn.isNotBlank()) appendLine("转折：$turn")
        if (outcome.isNotBlank()) appendLine("结果：$outcome")
        if (reveal.isNotEmpty()) appendLine("揭露：${reveal.joinToString("；")}")
        if (forbid.isNotEmpty()) appendLine("禁泄：${forbid.joinToString("；")}")
    }.trim()

    fun toJson(): JSONObject = JSONObject()
        .put("no", no)
        .put("type", type)
        .put("pov", pov)
        .put("location", location)
        .put("time", time)
        .put("cast", JSONArray(cast))
        .put("causeFrom", causeFrom)
        .put("goal", goal)
        .put("obstacle", obstacle)
        .put("beats", JSONArray(beats))
        .put("turn", turn)
        .put("outcome", outcome)
        .put("reveal", JSONArray(reveal))
        .put("forbid", JSONArray(forbid))
        .put("knowledgeChanges", JSONArray().apply {
            knowledgeChanges.forEach { kc ->
                put(JSONObject().put("character", kc.character).put("learns", kc.learns))
            }
        })
        .put("words", words)

    fun toJsonString(): String = toJson().toString()

    companion object {
        fun fromJson(obj: JSONObject, fallbackNo: Int = 1): CoreSceneCard {
            fun strList(key: String): List<String> {
                val arr = obj.optJSONArray(key) ?: return emptyList()
                val out = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i).trim()
                    if (s.isNotEmpty()) out += s
                }
                return out
            }
            val kcList = mutableListOf<CoreKnowledgeChange>()
            val kcArr = obj.optJSONArray("knowledgeChanges")
            if (kcArr != null) {
                for (i in 0 until kcArr.length()) {
                    val item = kcArr.optJSONObject(i) ?: continue
                    val ch = item.optString("character").trim()
                    val lr = item.optString("learns").trim()
                    if (ch.isNotEmpty() || lr.isNotEmpty()) {
                        kcList += CoreKnowledgeChange(ch, lr)
                    }
                }
            }
            return CoreSceneCard(
                no = obj.optInt("no", fallbackNo).coerceAtLeast(1),
                type = obj.optString("type", "其他").trim().ifBlank { "其他" },
                pov = obj.optString("pov").trim(),
                location = obj.optString("location").trim(),
                time = obj.optString("time").trim(),
                cast = strList("cast"),
                causeFrom = obj.optString("causeFrom").trim(),
                goal = obj.optString("goal").trim(),
                obstacle = obj.optString("obstacle").trim(),
                beats = strList("beats"),
                turn = obj.optString("turn").trim(),
                outcome = obj.optString("outcome").trim(),
                reveal = strList("reveal"),
                forbid = strList("forbid"),
                knowledgeChanges = kcList,
                words = obj.optInt("words", 1200).coerceIn(300, 4000)
            )
        }

        fun fromJsonStringOrNull(raw: String?): CoreSceneCard? {
            if (raw.isNullOrBlank()) return null
            return try {
                fromJson(JSONObject(raw))
            } catch (_: Exception) {
                null
            }
        }
    }
}

fun interface CoreLedgerReader {
    fun readSnapshot(bookId: String, branchId: String): LedgerSnapshot
}

class CoreContext(
    private val ledgerReader: CoreLedgerReader,
    private val globalStyleSamplesProvider: () -> List<CoreStyleSample> = { emptyList() }
) {
    private data class Slot(
        val key: String,
        var value: String,
        val floor: Int,
        val max: Int,
        val priority: Int,
        val keepTail: Boolean
    )

    companion object {
        const val WRITE_BUDGET = 14_000
        const val PLAN_BUDGET = 16_000
        private const val ELLIPSIS = "（略）"

        fun truncate(text: String, maxLen: Int, keepTail: Boolean): String {
            if (maxLen <= 0) return ""
            if (text.length <= maxLen) return text
            if (maxLen <= ELLIPSIS.length) return text.take(maxLen)
            val keep = maxLen - ELLIPSIS.length
            return if (keepTail) {
                ELLIPSIS + text.takeLast(keep)
            } else {
                text.take(keep) + ELLIPSIS
            }
        }

        fun extractCurrentVolumeSection(outline: String, currentChapterNo: Int): String {
            val clean = outline.trim()
            if (clean.isEmpty()) return ""
            val volumeRegex = Regex("(?m)^\\s*(?:#+\\s*)?第[一二三四五六七八九十百零0-9]+卷[^\\n]*")
            val matches = volumeRegex.findAll(clean).toList()
            if (matches.isEmpty()) return clean.take(800)
            val sections = matches.mapIndexed { idx, m ->
                val end = if (idx + 1 < matches.size) matches[idx + 1].range.first else clean.length
                clean.substring(m.range.first, end).trim()
            }
            val volIdx = ((currentChapterNo - 1).coerceAtLeast(0) / 30).coerceIn(0, sections.lastIndex)
            return sections[volIdx]
        }

        fun parseStyleSamplesFromBook(book: JSONObject): List<CoreStyleSample> {
            val arr = book.optJSONArray("styleSamples") ?: return emptyList()
            val out = mutableListOf<CoreStyleSample>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val s = CoreStyleSample.fromJson(o)
                if (s.text.isNotBlank()) out += s
            }
            return out
        }
    }

    fun forWrite(
        book: JSONObject,
        draft: JSONObject,
        sceneCard: CoreSceneCard? = null
    ): Map<String, String> {
        val bookId = book.optString("id")
        val branchId = book.optString("branchId", "main").ifBlank { "main" }
        val chapterNo = currentChapterNo(book)
        val snapshot = ledgerReader.readSnapshot(bookId, branchId)
        val prevTextRaw = buildPrevText(book, draft)
        val styleSamplesRaw = buildStyleSamples(book, sceneCard?.type)
        val targetCastNames = resolveCastNames(book, draft, sceneCard, prevTextRaw)
        val sceneCastRaw = buildSceneCast(book, snapshot, targetCastNames)
        val sceneFactsRaw = buildSceneFacts(snapshot, targetCastNames, sceneCard?.location.orEmpty(), chapterNo)
        val recapRaw = buildStoryRecap(book)
        val bookCoreRaw = buildBookCore(book, chapterNo)

        val slots = listOf(
            Slot("prev.text", prevTextRaw, floor = 1200, max = 3000, priority = 1, keepTail = true),
            Slot("style.samples", styleSamplesRaw, floor = 600, max = 2400, priority = 2, keepTail = false),
            Slot("scene.cast", sceneCastRaw, floor = 2000, max = 2000, priority = 2, keepTail = false),
            Slot("scene.facts", sceneFactsRaw, floor = 400, max = 1800, priority = 3, keepTail = false),
            Slot("story.recap", recapRaw, floor = 300, max = 1800, priority = 4, keepTail = true),
            Slot("book.core", bookCoreRaw, floor = 300, max = 1500, priority = 5, keepTail = false)
        )
        applyBudget(slots, WRITE_BUDGET)

        val out = LinkedHashMap<String, String>()
        out["book.title"] = book.optString("title", "未命名作品")
        out["style.portrait"] = book.optString("stylePortrait").trim()
        out["chapter.goal"] = draft.optString("instruction").trim()
        slots.forEach { out[it.key] = it.value }
        return out
    }

    fun forPlan(book: JSONObject, draft: JSONObject): Map<String, String> {
        val bookId = book.optString("id")
        val branchId = book.optString("branchId", "main").ifBlank { "main" }
        val chapterNo = currentChapterNo(book)
        val snapshot = ledgerReader.readSnapshot(bookId, branchId)

        val slots = listOf(
            Slot("prev.ending", buildPrevEnding(book), floor = 600, max = 1200, priority = 1, keepTail = true),
            Slot("book.cast", buildBookCast(book, snapshot), floor = 1200, max = 3000, priority = 3, keepTail = false),
            Slot("book.threads", buildBookThreads(snapshot, chapterNo), floor = 600, max = 2000, priority = 3, keepTail = false),
            Slot("story.recap", buildStoryRecap(book), floor = 300, max = 1800, priority = 4, keepTail = true),
            Slot("book.core", buildBookCore(book, chapterNo), floor = 300, max = 1500, priority = 5, keepTail = false)
        )
        applyBudget(slots, PLAN_BUDGET)

        val out = LinkedHashMap<String, String>()
        slots.forEach { out[it.key] = it.value }
        out["chapter.no"] = chapterNo.toString()
        out["chapter.title"] = draft.optString("title").trim().ifBlank { "第${chapterNo}章" }
        out["chapter.goal"] = draft.optString("instruction").trim()
        return out
    }

    fun forCheck(book: JSONObject, draft: JSONObject): Map<String, String> {
        val bookId = book.optString("id")
        val branchId = book.optString("branchId", "main").ifBlank { "main" }
        val chapterNo = currentChapterNo(book)
        val snapshot = ledgerReader.readSnapshot(bookId, branchId)
        return mapOf(
            "book.cast" to truncate(buildBookCast(book, snapshot), 3000, keepTail = false),
            "book.threads" to truncate(buildBookThreads(snapshot, chapterNo), 2000, keepTail = false)
        )
    }

    private fun applyBudget(slots: List<Slot>, budget: Int) {
        for (slot in slots) {
            slot.value = truncate(slot.value, slot.max, slot.keepTail)
        }
        var total = slots.sumOf { it.value.length }
        if (total <= budget) return

        for (prio in 5 downTo 1) {
            if (total <= budget) break
            val group = slots.filter { it.priority == prio && it.value.length > it.floor }
            for (slot in group) {
                if (total <= budget) break
                val excess = total - budget
                val reducible = (slot.value.length - slot.floor).coerceAtLeast(0)
                val cut = minOf(excess, reducible)
                if (cut > 0) {
                    val target = slot.value.length - cut
                    val before = slot.value.length
                    slot.value = truncate(slot.value, target, slot.keepTail)
                    total -= (before - slot.value.length)
                }
            }
        }
    }

    private fun currentChapterNo(book: JSONObject): Int {
        val chapters = book.optJSONArray("chapters")
        return (chapters?.length() ?: 0) + 1
    }

    private fun buildPrevText(book: JSONObject, draft: JSONObject): String {
        val draftText = draft.optString("text").trim()
        if (draftText.isNotEmpty()) return draftText
        val chapters = book.optJSONArray("chapters") ?: return ""
        if (chapters.length() == 0) return ""
        val lastChapter = chapters.optJSONObject(chapters.length() - 1) ?: return ""
        return lastChapter.optString("text").trim()
    }

    private fun buildPrevEnding(book: JSONObject): String {
        val chapters = book.optJSONArray("chapters") ?: return ""
        if (chapters.length() == 0) return ""
        val lastChapter = chapters.optJSONObject(chapters.length() - 1) ?: return ""
        val sb = StringBuilder()
        val beats = lastChapter.optJSONArray("sceneBeats")
        if (beats != null && beats.length() > 0) {
            for (i in beats.length() - 1 downTo 0) {
                val b = beats.optJSONObject(i) ?: continue
                val card = CoreSceneCard.fromJsonStringOrNull(b.optString("card"))
                if (card != null && card.outcome.isNotBlank()) {
                    sb.appendLine("上一章末场结果：${card.outcome}")
                    break
                }
            }
        }
        val tail = lastChapter.optString("text").trim().takeLast(800)
        if (tail.isNotEmpty()) {
            sb.append(tail)
        }
        return sb.toString().trim()
    }

    private fun buildStyleSamples(book: JSONObject, sceneType: String?): String {
        val bookSamples = parseStyleSamplesFromBook(book)
        val picked = mutableListOf<CoreStyleSample>()
        val targetType = sceneType?.trim().orEmpty()
        if (targetType.isNotEmpty()) {
            picked += bookSamples.filter { it.type == targetType }.take(2)
        }
        if (picked.size < 2) {
            val ids = picked.map { it.id }.toSet()
            picked += bookSamples.filter { it.id !in ids }.take(2 - picked.size)
        }
        if (picked.size < 2) {
            val globalSamples = globalStyleSamplesProvider()
            val ids = picked.map { it.id }.toSet()
            val globalTyped = if (targetType.isNotEmpty()) {
                globalSamples.filter { it.type == targetType && it.id !in ids }
            } else emptyList()
            picked += globalTyped.take(2 - picked.size)
            if (picked.size < 2) {
                val ids2 = picked.map { it.id }.toSet()
                picked += globalSamples.filter { it.id !in ids2 }.take(2 - picked.size)
            }
        }
        if (picked.isEmpty()) return ""
        return picked.mapIndexed { idx, s -> "【样本${idx + 1} · ${s.type}】\n${s.text.trim()}" }
            .joinToString("\n\n")
    }

    private data class CharEntry(
        val name: String,
        val faction: String,
        val voice: String,
        val details: String,
        val aliases: List<String>
    )

    private fun enabledCharacters(book: JSONObject): List<CharEntry> {
        val arr = book.optJSONArray("knowledge") ?: return emptyList()
        val out = mutableListOf<CharEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("kind") != "character") continue
            if (!o.optBoolean("enabled", true)) continue
            val name = o.optString("name").trim()
            if (name.isEmpty()) continue
            val aliases = mutableListOf<String>()
            val aArr = o.optJSONArray("aliases")
            if (aArr != null) {
                for (j in 0 until aArr.length()) {
                    val a = aArr.optString(j).trim()
                    if (a.isNotEmpty()) aliases += a
                }
            }
            out += CharEntry(
                name = name,
                faction = o.optString("faction").trim(),
                voice = o.optString("voice").trim(),
                details = o.optString("details").trim(),
                aliases = aliases
            )
        }
        return out
    }

    private fun resolveCastNames(
        book: JSONObject,
        draft: JSONObject,
        sceneCard: CoreSceneCard?,
        prevText: String
    ): List<String> {
        if (sceneCard != null && sceneCard.cast.isNotEmpty()) {
            return sceneCard.cast.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
        val probe = "${draft.optString("instruction")}\n${prevText.takeLast(1200)}"
        val chars = enabledCharacters(book)
        val matched = chars.filter { c ->
            probe.contains(c.name) || c.aliases.any { probe.contains(it) }
        }.map { it.name }.take(5)
        return if (matched.isNotEmpty()) matched else chars.take(5).map { it.name }
    }

    private fun buildSceneCast(
        book: JSONObject,
        snapshot: LedgerSnapshot,
        castNames: List<String>
    ): String {
        if (castNames.isEmpty()) return ""
        val charMap = enabledCharacters(book).associateBy { it.name }
        val ledgerMap = snapshot.characters.associateBy { it.name }
        return castNames.mapNotNull { name ->
            val card = charMap[name]
            val led = ledgerMap[name]
            if (card == null && led == null) return@mapNotNull "- $name"
            val parts = mutableListOf<String>()
            if (card != null && card.faction.isNotBlank()) parts += "身份:${card.faction}"
            if (card != null && card.voice.isNotBlank()) parts += "口吻:${card.voice.take(120)}"
            if (card != null && card.details.isNotBlank()) parts += "要点:${card.details.take(140)}"
            if (led != null) {
                val stateBits = buildList {
                    add(led.status)
                    if (led.location.isNotBlank()) add("位于${led.location}")
                    if (led.levels.isNotEmpty()) add(led.levels.values.joinToString("/"))
                    if (led.items.isNotEmpty()) add("持有:${led.items.take(4).joinToString("、")}")
                }
                parts += "当前状态:${stateBits.joinToString("，")}"
            }
            "- $name｜${parts.joinToString("｜")}"
        }.joinToString("\n")
    }

    private fun buildSceneFacts(
        snapshot: LedgerSnapshot,
        castNames: List<String>,
        location: String,
        currentChapterNo: Int
    ): String {
        val castSet = castNames.toSet()
        val lines = mutableListOf<String>()
        if (snapshot.secrets.isNotEmpty() && castSet.isNotEmpty()) {
            val knownLines = mutableListOf<String>()
            val unknownLines = mutableListOf<String>()
            for (sec in snapshot.secrets) {
                val knowers = castNames.filter { it in sec.knowers }
                val nonKnowers = castNames.filter { it !in sec.knowers }
                if (knowers.isNotEmpty()) {
                    knownLines += "- [已知] ${knowers.joinToString("、")} 知道「${sec.name}」"
                }
                if (nonKnowers.isNotEmpty()) {
                    unknownLines += "- [未知] ${nonKnowers.joinToString("、")} 尚不知道「${sec.name}」"
                }
            }
            lines += knownLines.takeLast(8)
            lines += unknownLines.takeLast(8)
        }
        val openThreads = snapshot.threads.filter { it.isOpen }
        for (t in openThreads) {
            val due = t.dueChapter != null && t.dueChapter <= currentChapterNo
            val combined = "${t.name} ${t.detail}"
            val related = castNames.any { combined.contains(it) } ||
                (location.isNotBlank() && combined.contains(location))
            if (due || related) {
                val dueTag = if (due) "【已到期】" else t.dueChapter?.let { "（预计第${it}章）" }.orEmpty()
                lines += "- [伏笔]$dueTag ${t.name}：${t.detail.take(100)}"
            }
        }
        return lines.joinToString("\n")
    }

    private fun buildBookCast(book: JSONObject, snapshot: LedgerSnapshot): String {
        val chars = enabledCharacters(book)
        val ledgerMap = snapshot.characters.associateBy { it.name }
        val lines = mutableListOf<String>()
        for (c in chars) {
            val led = ledgerMap[c.name]
            val role = c.faction.ifBlank { "未定" }
            val voice = c.voice.take(80).ifBlank { "未定" }
            val status = led?.let {
                listOf(it.status, it.location.takeIf { l -> l.isNotBlank() }?.let { l -> "在$l" }.orEmpty())
                    .filter { s -> s.isNotBlank() }.joinToString("，")
            } ?: "在世"
            val known = led?.knownSecrets?.takeLast(5)?.joinToString("、").orEmpty().ifBlank { "无" }
            lines += "${c.name}｜$role｜$voice｜$status｜已知:$known"
        }
        for (led in snapshot.characters) {
            if (chars.none { it.name == led.name }) {
                val status = listOf(led.status, led.location.takeIf { it.isNotBlank() }?.let { "在$it" }.orEmpty())
                    .filter { it.isNotBlank() }.joinToString("，")
                val known = led.knownSecrets.takeLast(5).joinToString("、").ifBlank { "无" }
                lines += "${led.name}｜${led.faction.ifBlank { "未定" }}｜未定｜$status｜已知:$known"
            }
        }
        return lines.joinToString("\n")
    }

    private fun buildBookThreads(snapshot: LedgerSnapshot, currentChapterNo: Int): String {
        val open = snapshot.threads.filter { it.isOpen }
        if (open.isEmpty()) return ""
        return open.joinToString("\n") { t ->
            val due = t.dueChapter != null && t.dueChapter <= currentChapterNo
            val tag = if (due) "【已到期】" else t.dueChapter?.let { "（预计第${it}章）" }.orEmpty()
            "- $tag${t.name}：${t.detail.take(120)}"
        }
    }

    private fun buildStoryRecap(book: JSONObject): String {
        val parts = mutableListOf<String>()
        val arcs = book.optJSONArray("arcSummaries")
        if (arcs != null && arcs.length() > 0) {
            val lastArc = arcs.optJSONObject(arcs.length() - 1)
            if (lastArc != null) {
                val fromNo = lastArc.optInt("fromNo", 1)
                val toNo = lastArc.optInt("toNo", 10)
                val txt = lastArc.optString("text").trim()
                if (txt.isNotEmpty()) {
                    parts += "【阶段摘要 第${fromNo}-${toNo}章】\n$txt"
                }
            }
        }
        val chapters = book.optJSONArray("chapters")
        if (chapters != null && chapters.length() > 0) {
            val start = (chapters.length() - 3).coerceAtLeast(0)
            val recent = mutableListOf<String>()
            for (i in start until chapters.length()) {
                val ch = chapters.optJSONObject(i) ?: continue
                val sum = ch.optString("summary").trim()
                if (sum.isNotEmpty()) {
                    val title = ch.optString("title").ifBlank { "第${i + 1}章" }
                    recent += "- 第${i + 1}章《$title》：$sum"
                }
            }
            if (recent.isNotEmpty()) {
                parts += "【最近章节摘要】\n${recent.joinToString("\n")}"
            }
        }
        return parts.joinToString("\n\n")
    }

    private fun buildBookCore(book: JSONObject, currentChapterNo: Int): String {
        val sb = StringBuilder()
        val genre = book.optString("genre").trim()
        val intent = book.optString("intent").ifBlank { book.optString("idea") }.trim()
        if (genre.isNotEmpty()) sb.appendLine("题材：$genre")
        if (intent.isNotEmpty()) sb.appendLine("核心想法：$intent")

        val knowledge = book.optJSONArray("knowledge")
        if (knowledge != null) {
            val rules = mutableListOf<String>()
            for (i in 0 until knowledge.length()) {
                val o = knowledge.optJSONObject(i) ?: continue
                val kind = o.optString("kind")
                if ((kind == "rule" || kind == "static" || kind == "world") && o.optBoolean("enabled", true)) {
                    val n = o.optString("name").trim()
                    val d = o.optString("details").trim()
                    if (n.isNotEmpty() || d.isNotEmpty()) rules += "- $n：$d"
                }
            }
            if (rules.isNotEmpty()) {
                sb.appendLine("世界硬规则：")
                rules.forEach { sb.appendLine(it) }
            }
        }

        val outline = book.optString("outline").trim()
        if (outline.isNotEmpty()) {
            val vol = extractCurrentVolumeSection(outline, currentChapterNo)
            if (vol.isNotEmpty()) {
                sb.appendLine("当前卷总纲：")
                sb.appendLine(vol)
            }
        }
        return sb.toString().trim()
    }
}
