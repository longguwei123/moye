package cn.moye.app

/**
 * Pure Kotlin deterministic contradiction checker for the Story State Ledger.
 * Zero network calls, zero AI quota cost, instant local feedback.
 */
object LedgerRules {

    private val FLASHBACK_WORDS = listOf(
        "回忆", "想起", "梦见", "梦中", "当年", "生前", "遗言", "遗物", "墓", "坟",
        "祭奠", "缅怀", "昔日", "曾经", "过去", "已故", "死去", "死后", "牌位", "灵位", "往事"
    )

    private val ITEM_USE_VERBS = listOf(
        "拿出", "取出", "祭出", "拔出", "掏出", "摸出", "举起", "挥动", "握着", "手握", "使用", "催动", "亮出", "递出"
    )

    private val DIALOGUE_OPENERS = setOf('“', '「', '"')

    fun auditChapter(
        chapterIndex: Int,
        chapterText: String,
        snapshotBeforeChapter: LedgerSnapshot,
        pendingChanges: List<LedgerChange> = emptyList(),
        maxLevelJump: Int = 2,
        staleThreadChapters: Int = 80
    ): List<LedgerAuditIssue> {
        val issues = mutableListOf<LedgerAuditIssue>()
        val paragraphs = chapterText.split(Regex("\\r?\\n+")).map { it.trim() }.filter { it.isNotEmpty() }

        // 1. 死者出场（排除回忆/追忆语境词）
        val deadChars = snapshotBeforeChapter.characters.filter { it.isDead }
        for (dead in deadChars) {
            val names = (listOf(dead.name) + dead.aliases).filter { it.length >= 2 }.distinct()
            var reported = false
            for (para in paragraphs) {
                if (reported) break
                val matchedName = names.firstOrNull { para.contains(it) } ?: continue
                if (isFlashbackContext(para, matchedName)) continue
                issues += LedgerAuditIssue(
                    ruleId = "dead_character_appears",
                    severity = LedgerIssueSeverity.SUSPECT,
                    title = "疑似死者出场：${dead.name}",
                    detail = "账本记录「${dead.name}」状态为「${dead.status}」，但本章段落出现其姓名且未见明显回忆语境。",
                    quote = para.take(80),
                    entityName = dead.name
                )
                reported = true
            }
        }

        // 2. 等级倒退（硬伤）与 3. 等级跳级（提醒）
        val levelChanges = pendingChanges.filter { it.op == LedgerChangeOp.SET && (it.field.isBlank() || it.field == "level" || snapshotBeforeChapter.ladders.any { l -> l.name == it.field || l.ladderId == it.field }) }
        for (ch in levelChanges) {
            val charName = ch.entityId.substringAfter(":")
            val prevChar = snapshotBeforeChapter.characters.firstOrNull { it.entityId == ch.entityId || it.name == charName }
            val fieldKey = ch.field.ifBlank { "level" }
            val fromLevel = ch.fromValue.ifBlank { prevChar?.levels?.get(fieldKey).orEmpty() }
            val toLevel = ch.toValue.trim()
            if (fromLevel.isBlank() || toLevel.isBlank()) continue

            val matchedLadder = snapshotBeforeChapter.ladders.firstOrNull { ladder ->
                ladder.indexOfLevel(fromLevel) >= 0 && ladder.indexOfLevel(toLevel) >= 0
            } ?: continue

            val oldIdx = matchedLadder.indexOfLevel(fromLevel)
            val newIdx = matchedLadder.indexOfLevel(toLevel)
            if (newIdx < oldIdx) {
                issues += LedgerAuditIssue(
                    ruleId = "level_regression",
                    severity = LedgerIssueSeverity.HARD,
                    title = "境界/等级倒退：$charName",
                    detail = "在「${matchedLadder.name}」体系中，从「$fromLevel」降为「$toLevel」，请核对是否漏写重伤跌境原因。",
                    quote = ch.evidence.take(80),
                    entityName = charName
                )
            } else if (newIdx - oldIdx > maxLevelJump) {
                issues += LedgerAuditIssue(
                    ruleId = "level_jump",
                    severity = LedgerIssueSeverity.REMINDER,
                    title = "单章跨级过快：$charName",
                    detail = "在「${matchedLadder.name}」体系中，本章从「$fromLevel」直接跨至「$toLevel」（跨越 ${newIdx - oldIdx} 级）。",
                    quote = ch.evidence.take(80),
                    entityName = charName
                )
            }
        }

        // 4. 物品不在手上（疑似）
        val heldItems = snapshotBeforeChapter.items.filter { it.holder.isNotBlank() }
        val allCharNames = snapshotBeforeChapter.characters.flatMap { c ->
            (listOf(c.name) + c.aliases).map { alias -> alias to c.name }
        }.filter { it.first.length >= 2 }

        for (item in heldItems) {
            val itemNames = (listOf(item.name) + item.aliases).filter { it.length >= 2 }.distinct()
            var reported = false
            for (para in paragraphs) {
                if (reported) break
                val matchedItem = itemNames.firstOrNull { para.contains(it) } ?: continue
                val verb = ITEM_USE_VERBS.firstOrNull { para.contains(it) } ?: continue
                val verbPos = para.indexOf(verb)
                val itemPos = para.indexOf(matchedItem, startIndex = verbPos.coerceAtLeast(0))
                if (itemPos < 0 || itemPos - verbPos > 24) continue

                val prefix = para.substring((verbPos - 18).coerceAtLeast(0), verbPos)
                val actor = allCharNames.firstOrNull { (alias, _) -> prefix.contains(alias) }?.second ?: continue
                if (!actor.equals(item.holder, ignoreCase = true)) {
                    issues += LedgerAuditIssue(
                        ruleId = "item_holder_mismatch",
                        severity = LedgerIssueSeverity.SUSPECT,
                        title = "物品归属疑似错位：${item.name}",
                        detail = "账本记录「${item.name}」当前持有者为「${item.holder}」，但本章疑似由「$actor」$verb。",
                        quote = para.take(80),
                        entityName = item.name
                    )
                    reported = true
                }
            }
        }

        // 5. 知情越界（疑似）
        for (secret in snapshotBeforeChapter.secrets) {
            val keywords = secret.keywords.filter { it.length >= 2 }.distinct()
            if (keywords.isEmpty()) continue
            var reported = false
            for (para in paragraphs) {
                if (reported) break
                val quotePos = para.indexOfFirst { it in DIALOGUE_OPENERS }
                if (quotePos < 0) continue
                val hitKeyword = keywords.firstOrNull { para.indexOf(it, startIndex = quotePos) >= 0 } ?: continue
                val beforeQuote = para.substring((quotePos - 28).coerceAtLeast(0), quotePos)
                val speaker = allCharNames
                    .mapNotNull { (alias, canonical) ->
                        val pos = beforeQuote.lastIndexOf(alias)
                        if (pos >= 0) pos to canonical else null
                    }
                    .maxByOrNull { it.first }
                    ?.second
                    ?: continue
                if (speaker !in secret.knowers) {
                    issues += LedgerAuditIssue(
                        ruleId = "secret_knowledge_leak",
                        severity = LedgerIssueSeverity.SUSPECT,
                        title = "疑似知情越界：$speaker",
                        detail = "账本记录「$speaker」尚未获知秘密「${secret.name}」，但本章对白中提及了关键词「$hitKeyword」。",
                        quote = para.take(80),
                        entityName = speaker
                    )
                    reported = true
                }
            }
        }

        // 6. 线索到期 & 7. 线索埋下过久未回收（提醒）
        for (thread in snapshotBeforeChapter.threads) {
            if (!thread.isOpen) continue
            val due = thread.dueChapter
            if (due != null && due <= chapterIndex) {
                issues += LedgerAuditIssue(
                    ruleId = "thread_due",
                    severity = LedgerIssueSeverity.REMINDER,
                    title = "伏笔/承诺到期：${thread.name}",
                    detail = "第 ${thread.openedChapter} 章埋下的线索预计在第 $due 章回收，当前已到第 $chapterIndex 章。",
                    entityName = thread.name
                )
            } else if (chapterIndex - thread.openedChapter >= staleThreadChapters) {
                issues += LedgerAuditIssue(
                    ruleId = "thread_stale",
                    severity = LedgerIssueSeverity.REMINDER,
                    title = "长期未回收伏笔：${thread.name}",
                    detail = "自第 ${thread.openedChapter} 章埋下已超过 ${chapterIndex - thread.openedChapter} 章仍未回收。",
                    entityName = thread.name
                )
            }
        }

        return issues.sortedBy { it.severity.ordinal }
    }

    private fun isFlashbackContext(paragraph: String, matchedName: String): Boolean {
        val idx = paragraph.indexOf(matchedName)
        if (idx < 0) return false
        val windowStart = (idx - 32).coerceAtLeast(0)
        val windowEnd = (idx + matchedName.length + 32).coerceAtMost(paragraph.length)
        val window = paragraph.substring(windowStart, windowEnd)
        return FLASHBACK_WORDS.any { window.contains(it) }
    }
}
