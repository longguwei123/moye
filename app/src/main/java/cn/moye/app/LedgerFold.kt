package cn.moye.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure Kotlin event-sourcing folder & formatter for the Story State Ledger.
 * Zero Android dependencies for fast JVM unit testing.
 */
object LedgerFolder {

    fun fold(
        bookId: String,
        branchId: String,
        entities: List<LedgerEntity>,
        changes: List<LedgerChange>,
        ladders: List<LedgerLadder>,
        upToChapter: Int = Int.MAX_VALUE
    ): LedgerSnapshot {
        val branchChanges = changes
            .filter { it.branchId == branchId && it.chapterIndex <= upToChapter }
            .sortedWith(compareBy<LedgerChange> { it.chapterIndex }.thenBy { it.seq }.thenBy { it.id })

        val maxChapter = changes.filter { it.branchId == branchId }.maxOfOrNull { it.chapterIndex } ?: 0

        data class MutableChar(
            val entityId: String,
            val name: String,
            val aliases: MutableList<String> = mutableListOf(),
            var status: String = "在世",
            var location: String = "",
            val levels: LinkedHashMap<String, String> = LinkedHashMap(),
            var faction: String = "",
            val relations: LinkedHashMap<String, String> = LinkedHashMap(),
            val timeline: MutableList<LedgerChange> = mutableListOf()
        )

        data class MutableItem(
            val entityId: String,
            val name: String,
            val aliases: MutableList<String> = mutableListOf(),
            var holder: String = "",
            var status: String = "完好"
        )

        data class MutableSecret(
            val entityId: String,
            val name: String,
            val keywords: MutableList<String> = mutableListOf(),
            val knowers: LinkedHashSet<String> = LinkedHashSet()
        )

        data class MutableThread(
            val entityId: String,
            val name: String,
            var detail: String = "",
            var openedChapter: Int = 1,
            var dueChapter: Int? = null,
            var status: String = "未回收"
        )

        val charMap = LinkedHashMap<String, MutableChar>()
        val itemMap = LinkedHashMap<String, MutableItem>()
        val secretMap = LinkedHashMap<String, MutableSecret>()
        val threadMap = LinkedHashMap<String, MutableThread>()

        fun normId(type: LedgerEntityType, raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.contains(":")) trimmed else "${type.wire}:$trimmed"
        }

        fun ensureChar(rawId: String): MutableChar {
            val id = normId(LedgerEntityType.CHARACTER, rawId)
            return charMap.getOrPut(id) {
                MutableChar(entityId = id, name = id.substringAfter(":"))
            }
        }

        fun ensureItem(rawId: String): MutableItem {
            val id = normId(LedgerEntityType.ITEM, rawId)
            return itemMap.getOrPut(id) {
                MutableItem(entityId = id, name = id.substringAfter(":"))
            }
        }

        fun ensureSecret(rawId: String): MutableSecret {
            val id = normId(LedgerEntityType.SECRET, rawId)
            val name = id.substringAfter(":")
            return secretMap.getOrPut(id) {
                MutableSecret(entityId = id, name = name, keywords = mutableListOf(name))
            }
        }

        fun ensureThread(rawId: String, chapter: Int): MutableThread {
            val id = normId(LedgerEntityType.THREAD, rawId)
            return threadMap.getOrPut(id) {
                MutableThread(entityId = id, name = id.substringAfter(":"), openedChapter = chapter)
            }
        }

        // Seed base entities (created up to requested chapter).
        for (e in entities) {
            if (e.createdChapter > upToChapter) continue
            when (e.type) {
                LedgerEntityType.CHARACTER -> {
                    val c = ensureChar(e.entityId)
                    c.aliases.addAll(e.aliases.filter { it.isNotBlank() && it !in c.aliases })
                    e.attrs["status"]?.takeIf { it.isNotBlank() }?.let { c.status = it }
                    e.attrs["location"]?.takeIf { it.isNotBlank() }?.let { c.location = it }
                    e.attrs["level"]?.takeIf { it.isNotBlank() }?.let { c.levels["level"] = it }
                    e.attrs["faction"]?.takeIf { it.isNotBlank() }?.let { c.faction = it }
                }
                LedgerEntityType.ITEM -> {
                    val item = ensureItem(e.entityId)
                    item.aliases.addAll(e.aliases.filter { it.isNotBlank() && it !in item.aliases })
                    e.attrs["holder"]?.takeIf { it.isNotBlank() }?.let { item.holder = it }
                    e.attrs["status"]?.takeIf { it.isNotBlank() }?.let { item.status = it }
                }
                LedgerEntityType.SECRET -> {
                    val s = ensureSecret(e.entityId)
                    e.attrs["keywords"]?.split(",", "，", "、", "|")
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() && it !in s.keywords }
                        ?.let { s.keywords.addAll(it) }
                    e.attrs["knowers"]?.split(",", "，", "、", "|")
                        ?.map { it.trim() }
                        ?.filter { it.isNotEmpty() }
                        ?.let { s.knowers.addAll(it) }
                }
                LedgerEntityType.THREAD -> {
                    val t = ensureThread(e.entityId, e.createdChapter)
                    e.attrs["detail"]?.takeIf { it.isNotBlank() }?.let { t.detail = it }
                    e.attrs["status"]?.takeIf { it.isNotBlank() }?.let { t.status = it }
                    e.attrs["dueChapter"]?.toIntOrNull()?.let { t.dueChapter = it }
                }
                else -> Unit
            }
        }

        // Replay event log in strict chronological order.
        for (ch in branchChanges) {
            when (ch.op) {
                LedgerChangeOp.SET -> {
                    val c = ensureChar(ch.entityId)
                    val key = ch.field.ifBlank { "level" }
                    if (key == "faction") {
                        c.faction = ch.toValue
                    } else if (key == "status") {
                        c.status = ch.toValue
                    } else if (key == "location") {
                        c.location = ch.toValue
                    } else {
                        c.levels[key] = ch.toValue
                    }
                    c.timeline += ch
                }
                LedgerChangeOp.MOVE -> {
                    val c = ensureChar(ch.entityId)
                    c.location = ch.toValue.ifBlank { ch.targetEntityId.substringAfter(":") }
                    c.timeline += ch
                }
                LedgerChangeOp.STATUS -> {
                    if (ch.entityId.startsWith("item:")) {
                        val item = ensureItem(ch.entityId)
                        item.status = ch.toValue
                    } else {
                        val c = ensureChar(ch.entityId)
                        c.status = ch.toValue
                        c.timeline += ch
                    }
                }
                LedgerChangeOp.GIVE -> {
                    val item = ensureItem(ch.entityId)
                    val newHolder = ch.toValue.ifBlank { ch.targetEntityId.substringAfter(":") }
                    item.holder = newHolder
                    if (newHolder.isNotBlank()) {
                        ensureChar(newHolder).timeline += ch
                    }
                }
                LedgerChangeOp.LEARN -> {
                    val s = ensureSecret(ch.entityId)
                    val who = ch.targetEntityId.substringAfter(":").ifBlank { ch.toValue }.trim()
                    if (who.isNotEmpty()) {
                        s.knowers.add(who)
                        ensureChar(who).timeline += ch
                    }
                }
                LedgerChangeOp.OPEN -> {
                    val t = ensureThread(ch.entityId, ch.chapterIndex)
                    t.status = "未回收"
                    if (ch.toValue.isNotBlank()) t.detail = ch.toValue
                    if (ch.dueChapter != null) t.dueChapter = ch.dueChapter
                }
                LedgerChangeOp.CLOSE -> {
                    val t = ensureThread(ch.entityId, ch.chapterIndex)
                    t.status = if (ch.toValue.contains("放弃")) "放弃" else "已回收"
                }
                LedgerChangeOp.RELATE -> {
                    val c = ensureChar(ch.entityId)
                    val target = ch.targetEntityId.substringAfter(":").ifBlank { ch.field }.trim()
                    if (target.isNotEmpty()) {
                        c.relations[target] = ch.toValue
                    }
                    c.timeline += ch
                }
            }
        }

        // Assemble immutable snapshot views.
        val itemsByHolder = itemMap.values.groupBy { it.holder.trim() }
        val secretsList = secretMap.values.map {
            LedgerSecretState(
                entityId = it.entityId,
                name = it.name,
                keywords = it.keywords.distinct(),
                knowers = it.knowers.toSet()
            )
        }

        val charsList = charMap.values.map { c ->
            val held = itemsByHolder[c.name].orEmpty()
                .filter { !it.status.contains("消耗") && !it.status.contains("遗失") }
                .map { it.name }
            val known = secretsList.filter { s ->
                c.name in s.knowers || c.aliases.any { it in s.knowers }
            }.map { it.name }
            LedgerCharacterState(
                entityId = c.entityId,
                name = c.name,
                aliases = c.aliases.distinct(),
                status = c.status,
                location = c.location,
                levels = c.levels.toMap(),
                faction = c.faction,
                relations = c.relations.toMap(),
                items = held,
                knownSecrets = known,
                timeline = c.timeline.toList()
            )
        }.sortedByDescending { it.timeline.size }

        val itemsList = itemMap.values.map {
            LedgerItemState(it.entityId, it.name, it.aliases.distinct(), it.holder, it.status)
        }
        val threadsList = threadMap.values.map {
            LedgerThreadState(it.entityId, it.name, it.detail, it.openedChapter, it.dueChapter, it.status)
        }.sortedWith(compareBy<LedgerThreadState> { !it.isOpen }.thenBy { it.dueChapter ?: Int.MAX_VALUE })

        return LedgerSnapshot(
            bookId = bookId,
            branchId = branchId,
            upToChapter = if (upToChapter == Int.MAX_VALUE) maxChapter else upToChapter,
            maxChapterInLedger = maxChapter,
            characters = charsList,
            items = itemsList,
            secrets = secretsList,
            threads = threadsList,
            ladders = ladders,
            totalChanges = branchChanges.size
        )
    }
}

/**
 * Formats a compact ledger snapshot for prompt context injection (design_v2/02 §7).
 */
object LedgerSnapshotFormatter {

    fun formatCompact(
        snapshot: LedgerSnapshot,
        presentNames: Set<String> = emptySet(),
        currentChapter: Int = snapshot.upToChapter + 1
    ): String {
        if (snapshot.characters.isEmpty() && snapshot.threads.isEmpty() && snapshot.items.isEmpty()) {
            return ""
        }
        val sb = StringBuilder()

        val selectedChars = if (presentNames.isNotEmpty()) {
            val matched = snapshot.characters.filter { c ->
                c.name in presentNames || c.aliases.any { it in presentNames }
            }
            if (matched.isNotEmpty()) matched else snapshot.characters.take(8)
        } else {
            snapshot.characters.take(10)
        }

        for (c in selectedChars) {
            val parts = mutableListOf<String>()
            parts += c.name
            if (c.status.isNotBlank() && c.status != "在世") parts += "状态:${c.status}"
            if (c.levels.isNotEmpty()) {
                parts += c.levels.entries.joinToString("/") { (k, v) ->
                    if (k == "level") v else "$k:$v"
                }
            }
            if (c.location.isNotBlank()) parts += c.location
            if (c.items.isNotEmpty()) parts += "持有:${c.items.joinToString("、")}"
            if (c.knownSecrets.isNotEmpty()) parts += "知道:${c.knownSecrets.joinToString("、")}"
            val unknownSecrets = snapshot.secrets
                .filter { s -> c.name !in s.knowers && c.aliases.none { it in s.knowers } }
                .take(3)
                .map { it.name }
            if (unknownSecrets.isNotEmpty()) parts += "不知道:${unknownSecrets.joinToString("、")}"
            if (c.relations.isNotEmpty()) {
                parts += "关系:" + c.relations.entries.take(3).joinToString("、") { "${it.key}(${it.value})" }
            }
            sb.append(parts.joinToString("｜")).append('\n')
        }

        val dueSoonThreads = snapshot.threads.filter { t ->
            t.isOpen && (t.dueChapter == null || t.dueChapter <= currentChapter + 10)
        }.take(6)

        if (dueSoonThreads.isNotEmpty()) {
            for (t in dueSoonThreads) {
                val due = t.dueChapter?.let { "（第${it}章到期）" }.orEmpty()
                sb.append("待回收：").append(t.name).append(due)
                if (t.detail.isNotBlank()) sb.append(" - ").append(t.detail.take(40))
                sb.append('\n')
            }
        }
        return sb.toString().trim()
    }
}

/**
 * Parses AI JSON output from `ledger.extract` into a user-confirmable LedgerPendingProposal.
 */
object LedgerExtractAdapter {

    fun parseProposal(
        bookId: String,
        branchId: String,
        chapterIndex: Int,
        chapterTitle: String,
        validatedJson: JSONObject?,
        rawFallbackText: String?,
        existingEntities: List<LedgerEntity>
    ): LedgerPendingProposal {
        if (validatedJson == null) {
            return LedgerPendingProposal(
                bookId = bookId,
                branchId = branchId,
                chapterIndex = chapterIndex,
                chapterTitle = chapterTitle,
                rawFallbackText = rawFallbackText,
                error = "AI 未返回标准 JSON，已保留原文供参考"
            )
        }

        val existingNames = existingEntities.flatMap { it.allNames() }.toSet()
        val changes = mutableListOf<LedgerProposedChange>()
        val changesArr = validatedJson.optJSONArray("changes") ?: JSONArray()
        for (i in 0 until changesArr.length()) {
            val obj = changesArr.optJSONObject(i) ?: continue
            val op = LedgerChangeOp.fromWire(obj.optString("op", "set"))
            val entity = obj.optString("entity").trim()
            if (entity.isEmpty()) continue
            val field = obj.optString("field").trim()
            val fromVal = obj.optString("from").trim()
            val toVal = obj.optString("to").trim()
            val target = obj.optString("who").trim().ifEmpty { obj.optString("target").trim() }
            val due = if (obj.has("dueChapter") && !obj.isNull("dueChapter")) {
                obj.optInt("dueChapter", -1).takeIf { it > 0 }
            } else null
            val evidence = obj.optString("evidence").trim()

            changes += LedgerProposedChange(
                change = LedgerChange(
                    bookId = bookId,
                    branchId = branchId,
                    chapterIndex = chapterIndex,
                    seq = i,
                    op = op,
                    entityId = entity,
                    field = field,
                    fromValue = fromVal,
                    toValue = toVal,
                    targetEntityId = target,
                    dueChapter = due,
                    evidence = evidence,
                    source = "ai_extract"
                ),
                selected = true
            )
        }

        val newEntities = mutableListOf<LedgerProposedEntity>()
        val newArr = validatedJson.optJSONArray("newEntities") ?: JSONArray()
        for (i in 0 until newArr.length()) {
            val obj = newArr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isEmpty() || name in existingNames) continue
            val type = LedgerEntityType.fromWire(obj.optString("type", "character"))
            val detail = obj.optString("detail").trim()
            newEntities += LedgerProposedEntity(type = type, name = name, detail = detail, selected = true)
        }

        return LedgerPendingProposal(
            bookId = bookId,
            branchId = branchId,
            chapterIndex = chapterIndex,
            chapterTitle = chapterTitle,
            changes = changes,
            newEntities = newEntities
        )
    }
}
