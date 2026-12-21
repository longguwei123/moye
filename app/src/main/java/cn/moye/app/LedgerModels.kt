package cn.moye.app

import androidx.compose.runtime.Immutable

enum class LedgerEntityType(val wire: String, val label: String) {
    CHARACTER("character", "人物"),
    ITEM("item", "物品"),
    LOCATION("location", "地点"),
    FACTION("faction", "势力"),
    SECRET("secret", "秘密"),
    THREAD("thread", "线索");

    companion object {
        fun fromWire(raw: String): LedgerEntityType =
            entries.firstOrNull { it.wire.equals(raw.trim(), ignoreCase = true) } ?: CHARACTER
    }
}

enum class LedgerChangeOp(val wire: String, val label: String) {
    SET("set", "属性变化"),
    MOVE("move", "位置移动"),
    GIVE("give", "物品转移"),
    LEARN("learn", "获知秘密"),
    STATUS("status", "状态变化"),
    OPEN("open", "埋下线索"),
    CLOSE("close", "回收线索"),
    RELATE("relate", "关系变化");

    companion object {
        fun fromWire(raw: String): LedgerChangeOp =
            entries.firstOrNull { it.wire.equals(raw.trim(), ignoreCase = true) } ?: SET
    }
}

enum class LedgerIssueSeverity(val label: String) {
    HARD("硬伤"),
    SUSPECT("疑似"),
    REMINDER("提醒")
}

@Immutable
data class LedgerEntity(
    val bookId: String,
    val entityId: String,
    val type: LedgerEntityType,
    val name: String,
    val aliases: List<String> = emptyList(),
    val attrs: Map<String, String> = emptyMap(),
    val createdChapter: Int = 1
) {
    fun allNames(): List<String> = (listOf(name) + aliases).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}

@Immutable
data class LedgerChange(
    val id: Long = 0L,
    val bookId: String,
    val branchId: String = "main",
    val chapterIndex: Int,
    val seq: Int = 0,
    val op: LedgerChangeOp,
    val entityId: String,
    val field: String = "",
    val fromValue: String = "",
    val toValue: String = "",
    val targetEntityId: String = "",
    val dueChapter: Int? = null,
    val evidence: String = "",
    val source: String = "manual", // ai_extract | manual | import
    val confirmedAt: Long = 0L
) {
    fun summaryText(): String {
        val cleanEntity = entityId.substringAfter(":")
        val cleanTarget = targetEntityId.substringAfter(":")
        return when (op) {
            LedgerChangeOp.SET -> {
                val fieldLabel = when (field) {
                    "level" -> "境界/等级"
                    "faction" -> "阵营"
                    else -> field.ifBlank { "属性" }
                }
                if (fromValue.isNotBlank()) "$cleanEntity $fieldLabel：$fromValue → $toValue"
                else "$cleanEntity $fieldLabel → $toValue"
            }
            LedgerChangeOp.MOVE -> "$cleanEntity 移动至 ${toValue.ifBlank { cleanTarget }}"
            LedgerChangeOp.GIVE -> {
                val holder = toValue.ifBlank { cleanTarget }
                if (fromValue.isNotBlank()) "物品「$cleanEntity」：$fromValue → $holder"
                else "物品「$cleanEntity」归属 → $holder"
            }
            LedgerChangeOp.LEARN -> "${targetEntityId.substringAfter(":").ifBlank { toValue }} 获知秘密「$cleanEntity」"
            LedgerChangeOp.STATUS -> "$cleanEntity 状态 → $toValue"
            LedgerChangeOp.OPEN -> {
                val due = dueChapter?.let { "（预计第${it}章回收）" }.orEmpty()
                "埋下线索「$cleanEntity」$due"
            }
            LedgerChangeOp.CLOSE -> "回收线索「$cleanEntity」"
            LedgerChangeOp.RELATE -> {
                val target = cleanTarget.ifBlank { field }
                "$cleanEntity 与 $target 关系 → $toValue"
            }
        }
    }
}

@Immutable
data class LedgerLadder(
    val bookId: String,
    val ladderId: String,
    val name: String,
    val levels: List<String>
) {
    fun indexOfLevel(levelName: String): Int {
        val clean = levelName.trim()
        if (clean.isEmpty()) return -1
        return levels.indexOfFirst { it.trim().equals(clean, ignoreCase = true) }
    }
}

@Immutable
data class LedgerCharacterState(
    val entityId: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    val status: String = "在世",
    val location: String = "",
    val levels: Map<String, String> = emptyMap(), // ladderName or "level" -> value
    val faction: String = "",
    val relations: Map<String, String> = emptyMap(), // otherName -> tag
    val items: List<String> = emptyList(),
    val knownSecrets: List<String> = emptyList(),
    val timeline: List<LedgerChange> = emptyList()
) {
    val isDead: Boolean
        get() = status.contains("死") || status.contains("亡") || status.contains("陨落") || status.contains("身故")
}

@Immutable
data class LedgerItemState(
    val entityId: String,
    val name: String,
    val aliases: List<String> = emptyList(),
    val holder: String = "",
    val status: String = "完好"
)

@Immutable
data class LedgerSecretState(
    val entityId: String,
    val name: String,
    val keywords: List<String> = emptyList(),
    val knowers: Set<String> = emptySet()
)

@Immutable
data class LedgerThreadState(
    val entityId: String,
    val name: String,
    val detail: String = "",
    val openedChapter: Int = 1,
    val dueChapter: Int? = null,
    val status: String = "未回收" // 未回收 | 已回收 | 放弃
) {
    val isOpen: Boolean get() = status == "未回收"
}

@Immutable
data class LedgerSnapshot(
    val bookId: String = "",
    val branchId: String = "main",
    val upToChapter: Int = 0,
    val maxChapterInLedger: Int = 0,
    val characters: List<LedgerCharacterState> = emptyList(),
    val items: List<LedgerItemState> = emptyList(),
    val secrets: List<LedgerSecretState> = emptyList(),
    val threads: List<LedgerThreadState> = emptyList(),
    val ladders: List<LedgerLadder> = emptyList(),
    val totalChanges: Int = 0
)

@Immutable
data class LedgerAuditIssue(
    val ruleId: String,
    val severity: LedgerIssueSeverity,
    val title: String,
    val detail: String,
    val quote: String = "",
    val entityName: String = ""
)

@Immutable
data class LedgerProposedEntity(
    val type: LedgerEntityType,
    val name: String,
    val detail: String = "",
    val selected: Boolean = true
)

@Immutable
data class LedgerProposedChange(
    val change: LedgerChange,
    val selected: Boolean = true
)

@Immutable
data class LedgerPendingProposal(
    val bookId: String,
    val branchId: String,
    val chapterIndex: Int,
    val chapterTitle: String,
    val changes: List<LedgerProposedChange> = emptyList(),
    val newEntities: List<LedgerProposedEntity> = emptyList(),
    val rawFallbackText: String? = null,
    val loading: Boolean = false,
    val error: String? = null
)
