package cn.moye.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class CorePrecheckIssue(
    val sceneNo: Int,
    val kind: String,
    val detail: String
)

object CorePrecheck {
    private val MOVE_WORDS = listOf(
        "赶往", "前往", "来到", "回到", "走进", "抵达", "去往", "离开", "返回", "奔向", "转到", "进入", "出了", "到了"
    )

    fun check(
        cards: List<CoreSceneCard>,
        ledger: LedgerSnapshot,
        currentChapterNo: Int
    ): List<CorePrecheckIssue> {
        val issues = mutableListOf<CorePrecheckIssue>()
        val deadNames = ledger.characters.filter { it.isDead }.map { it.name }.toSet()

        // 1. Dead character in cast
        for (card in cards) {
            for (name in card.cast) {
                if (name in deadNames) {
                    issues += CorePrecheckIssue(
                        sceneNo = card.no,
                        kind = "状态矛盾",
                        detail = "已故人物「$name」出现在第 ${card.no} 场 cast 中"
                    )
                }
            }
        }

        // 2. Location jump between consecutive scenes without movement cue
        for (i in 1 until cards.size) {
            val prev = cards[i - 1]
            val cur = cards[i]
            if (prev.location.isNotBlank() && cur.location.isNotBlank() && prev.location != cur.location) {
                val shared = prev.cast.intersect(cur.cast.toSet())
                if (shared.isNotEmpty()) {
                    val textBlob = cur.causeFrom + " " + cur.beats.joinToString(" ")
                    val hasMove = MOVE_WORDS.any { textBlob.contains(it) }
                    if (!hasMove) {
                        issues += CorePrecheckIssue(
                            sceneNo = cur.no,
                            kind = "因果断裂",
                            detail = "${shared.joinToString("、")}从「${prev.location}」直接跳到「${cur.location}」，beats 中缺少移动过渡"
                        )
                    }
                }
            }
        }

        // 3. reveal & forbid overlap
        for (card in cards) {
            for (rev in card.reveal) {
                for (forb in card.forbid) {
                    if (rev.isNotBlank() && forb.isNotBlank() &&
                        (rev.contains(forb) || forb.contains(rev))
                    ) {
                        issues += CorePrecheckIssue(
                            sceneNo = card.no,
                            kind = "知情越界",
                            detail = "第 ${card.no} 场 reveal「$rev」与 forbid「$forb」冲突"
                        )
                    }
                }
            }
        }

        // 4. Due threads untouched in entire chapter
        val dueThreads = ledger.threads.filter { it.isOpen && it.dueChapter != null && it.dueChapter <= currentChapterNo }
        if (dueThreads.isNotEmpty()) {
            val chapterBlob = cards.joinToString("\n") { c ->
                listOf(c.goal, c.obstacle, c.turn, c.outcome, c.beats.joinToString(" "), c.reveal.joinToString(" "))
                    .joinToString(" ")
            }
            for (t in dueThreads) {
                if (!chapterBlob.contains(t.name)) {
                    issues += CorePrecheckIssue(
                        sceneNo = cards.firstOrNull()?.no ?: 1,
                        kind = "伏笔到期",
                        detail = "已到期伏笔「${t.name}」（原定第 ${t.dueChapter} 章）整章未触及"
                    )
                }
            }
        }

        return issues
    }
}

sealed class ContinueRoute {
    data class WriteSceneBeat(val beat: SceneBeat) : ContinueRoute()
    data class WriteSegment(val replacePrevious: Boolean) : ContinueRoute()
}

object CoreWritingRouter {
    fun decideContinueAction(beats: List<SceneBeat>, replacePrevious: Boolean): ContinueRoute {
        if (!replacePrevious) {
            val nextUndone = beats.firstOrNull { !it.done }
            if (nextUndone != null) return ContinueRoute.WriteSceneBeat(nextUndone)
        }
        return ContinueRoute.WriteSegment(replacePrevious)
    }
}

object CoreSceneCardCodec {
    fun parsePlanJson(obj: JSONObject): Pair<List<CoreSceneCard>, String> {
        val arr = obj.optJSONArray("scenes") ?: JSONArray()
        val cards = mutableListOf<CoreSceneCard>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            cards += CoreSceneCard.fromJson(item, fallbackNo = i + 1)
        }
        return cards to obj.optString("chapterHook").trim()
    }

    fun toSceneBeat(card: CoreSceneCard, id: String = "beat-${card.no}", done: Boolean = false): SceneBeat =
        SceneBeat(
            id = id,
            title = card.toDisplayTitle(),
            detail = card.toReadableDetail(),
            done = done,
            card = card.toJsonString()
        )

    fun fromSceneBeat(beat: SceneBeat): CoreSceneCard {
        CoreSceneCard.fromJsonStringOrNull(beat.card)?.let { return it }
        return CoreSceneCard(
            no = 1,
            type = "其他",
            goal = beat.title,
            beats = beat.detail.lines().map { it.trim().removePrefix("-").trim() }.filter { it.isNotEmpty() }
        )
    }

    fun directorCardToSceneCard(
        card: DirectorPlotCard,
        tone: DirectorTone,
        extraNote: String
    ): CoreSceneCard {
        val type = when (tone) {
            DirectorTone.TENSE, DirectorTone.OPPRESSIVE -> "打斗"
            DirectorTone.SUSPENSE -> "悬疑"
            DirectorTone.PULL -> "对话交锋"
            DirectorTone.WARM, DirectorTone.HUMOR -> "日常"
            DirectorTone.THRILL -> "爽点"
            DirectorTone.NONE -> "其他"
        }
        val beats = buildList {
            add(card.direction.trim())
            if (card.payoff.isNotBlank()) add("推进看点：${card.payoff.trim()}")
            if (extraNote.isNotBlank()) add("作者补充：${extraNote.trim()}")
        }.filter { it.isNotBlank() }
        return CoreSceneCard(
            no = 1,
            type = type,
            goal = card.direction.trim(),
            obstacle = card.risk.trim(),
            beats = beats,
            outcome = card.hook.trim(),
            words = 1000
        )
    }
}

data class CoreChapterJobState(
    val bookId: String,
    val step: String, // "planning" | "waiting_confirm" | "writing" | "done"
    val currentSceneIndex: Int = 0,
    val totalScenes: Int = 0,
    val autoContinue: Boolean = true,
    val interrupted: Boolean = false
)

object CoreChapterJobStore {
    private fun key(bookId: String) = "core_job:$bookId"

    fun save(prefs: SharedPreferences, state: CoreChapterJobState) {
        val obj = JSONObject()
            .put("bookId", state.bookId)
            .put("step", state.step)
            .put("currentSceneIndex", state.currentSceneIndex)
            .put("totalScenes", state.totalScenes)
            .put("autoContinue", state.autoContinue)
        prefs.edit().putString(key(state.bookId), obj.toString()).apply()
    }

    fun load(prefs: SharedPreferences, bookId: String, markInterrupted: Boolean = false): CoreChapterJobState? {
        val raw = prefs.getString(key(bookId), null) ?: return null
        return try {
            val o = JSONObject(raw)
            val step = o.optString("step")
            if (step.isBlank() || step == "done") return null
            CoreChapterJobState(
                bookId = bookId,
                step = step,
                currentSceneIndex = o.optInt("currentSceneIndex", 0),
                totalScenes = o.optInt("totalScenes", 0),
                autoContinue = o.optBoolean("autoContinue", true),
                interrupted = markInterrupted
            )
        } catch (_: Exception) {
            null
        }
    }

    fun clear(prefs: SharedPreferences, bookId: String) {
        prefs.edit().remove(key(bookId)).apply()
    }
}
