package cn.moye.app

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class PipelineStage(val stepNumber: Int, val title: String, val shortTitle: String, val isOneTime: Boolean) {
    TOPIC(1, "① 设定", "设定", true),
    PITCH(2, "② 文风样本", "样本", true),
    WORLDBUILDING(3, "③ 3 章细纲", "细纲", true),
    DRAFTING(4, "④ 场景卡", "场景", false),
    PUBLISH(5, "⑤ 执笔", "执笔", false),
    REVIEW_DATA(6, "⑥ 入账", "入账", false);

    companion object {
        fun fromWire(raw: String): PipelineStage =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: TOPIC
    }
}

@Immutable
data class PipelineChecklistItem(
    val id: String,
    val label: String,
    val done: Boolean,
    val manualToggleable: Boolean = false,
    val optional: Boolean = false
)

@Immutable
data class BookPipelineState(
    val bookId: String = "",
    val activeStage: PipelineStage = PipelineStage.TOPIC,
    val stageChecklists: Map<PipelineStage, List<PipelineChecklistItem>> = emptyMap(),
    val nextActionTitle: String = "先确定题材方向或摇一个脑洞",
    val nextActionButton: String = "去准备",
    val targetScreen: AppScreen = AppScreen.STUDIO,
    val openDirectorOnNavigate: Boolean = false,
    val completedStagesCount: Int = 0
)

/**
 * Pure-Kotlin 6-stage pipeline evaluator (Phase 3b).
 * Guides pure novices step-by-step without ever hard-blocking navigation.
 */
object PipelineEvaluator {

    fun evaluate(
        bookId: String,
        title: String,
        genre: String,
        intent: String,
        outline: String,
        skeleton: Map<String, String>,
        characterCount: Int,
        worldRuleCount: Int,
        confirmedChapterCount: Int,
        draftWords: Int,
        ledger: LedgerSnapshot,
        auditIssues: List<LedgerAuditIssue>,
        manualOverrides: Map<String, Boolean> = emptyMap(),
        latestAuthorshipRatio: Double? = null,
        authorshipThreshold: Double = 0.15
    ): BookPipelineState {
        val hasGenreOrIdea = genre.isNotBlank() || intent.isNotBlank()
        val hasBenchmark = manualOverrides["topic_benchmark"] == true

        val corePitch = skeleton["core"].orEmpty().trim().ifEmpty { intent.trim() }
        val hasPitch = corePitch.isNotEmpty()
        val hasTitle = title.isNotBlank() && title != "未命名故事"
        val hasSynopsis = outline.isNotBlank() || skeleton["firstThree"].orEmpty().isNotBlank()

        val hasHero = characterCount >= 1 || ledger.characters.isNotEmpty()
        val hasRuleOrPower = worldRuleCount >= 1 || skeleton["obstacle"].orEmpty().isNotBlank() || ledger.items.isNotEmpty()
        val hasLadder = ledger.ladders.isNotEmpty() ||
            manualOverrides["world_ladder"] == true ||
            manualOverrides["world_ladder_skip"] == true

        val hasConfirmedChapter = confirmedChapterCount >= 1
        val noHardAudit = auditIssues.none { it.severity == LedgerIssueSeverity.HARD }
        val authorshipOk = latestAuthorshipRatio == null || latestAuthorshipRatio >= authorshipThreshold

        val publishedManual = manualOverrides["publish_done"] == true
        val stockpileManual = manualOverrides["publish_stockpile"] == true
        val reviewDataManual = manualOverrides["review_data_done"] == true

        val checklists = linkedMapOf(
            PipelineStage.TOPIC to listOf(
                PipelineChecklistItem("topic_idea", "已选题材与核心脑洞", hasGenreOrIdea),
                PipelineChecklistItem("topic_benchmark", "已选 1 本对标书（可跳过）", hasBenchmark, manualToggleable = true, optional = true)
            ),
            PipelineStage.PITCH to listOf(
                PipelineChecklistItem("pitch_core", "一句话卖点（≤60字）", hasPitch),
                PipelineChecklistItem("pitch_title", "确定书名", hasTitle),
                PipelineChecklistItem("pitch_synopsis", "三章路线或全书总纲", hasSynopsis)
            ),
            PipelineStage.WORLDBUILDING to listOf(
                PipelineChecklistItem("world_hero", "主角设定卡", hasHero),
                PipelineChecklistItem("world_rule", "金手指/核心阻碍设定", hasRuleOrPower),
                PipelineChecklistItem("world_ladder", "等级/实力体系（账本，可跳过）", hasLadder, manualToggleable = true, optional = true)
            ),
            PipelineStage.DRAFTING to listOf(
                PipelineChecklistItem("draft_confirmed", "已定稿至少 1 章（当前 $confirmedChapterCount 章）", hasConfirmedChapter),
                PipelineChecklistItem("draft_audit", "账本体检无硬伤", noHardAudit),
                PipelineChecklistItem("draft_authorship", "亲手改写度达标（≥${(authorshipThreshold * 100).toInt()}% 软提醒）", authorshipOk, optional = true)
            ),
            PipelineStage.PUBLISH to listOf(
                PipelineChecklistItem("publish_done", "已复制排版并发布章节", publishedManual, manualToggleable = true),
                PipelineChecklistItem("publish_stockpile", "存稿余量充足", stockpileManual, manualToggleable = true, optional = true)
            ),
            PipelineStage.REVIEW_DATA to listOf(
                PipelineChecklistItem("review_data_done", "记录读者留存与反馈（第 4 期深化）", reviewDataManual, manualToggleable = true, optional = true)
            )
        )

        val stageDoneMap = checklists.mapValues { (_, items) ->
            val required = items.filterNot { it.optional }
            if (required.isEmpty()) items.any { it.done } else required.all { it.done }
        }
        val completedCount = stageDoneMap.values.count { it }

        val activeStage = when {
            stageDoneMap[PipelineStage.TOPIC] != true -> PipelineStage.TOPIC
            stageDoneMap[PipelineStage.PITCH] != true -> PipelineStage.PITCH
            stageDoneMap[PipelineStage.WORLDBUILDING] != true -> PipelineStage.WORLDBUILDING
            !hasConfirmedChapter || draftWords > 0 || !noHardAudit -> PipelineStage.DRAFTING
            !publishedManual -> PipelineStage.PUBLISH
            else -> PipelineStage.DRAFTING
        }

        val (nextTitle, nextBtn, targetScreen, openDirector) = when (activeStage) {
            PipelineStage.TOPIC -> Quad(
                "先完善题材方向与一句话脑洞，再进入立项",
                "去完善选题",
                AppScreen.STUDIO,
                false
            )
            PipelineStage.PITCH -> Quad(
                "补齐书名、一句话卖点与黄金三章路线",
                "去总纲立项",
                AppScreen.STUDIO,
                false
            )
            PipelineStage.WORLDBUILDING -> Quad(
                "创建主角卡与核心阻碍设定，防止写着写着跑偏",
                "去建设定卡",
                AppScreen.STUDIO,
                false
            )
            PipelineStage.DRAFTING -> {
                if (!noHardAudit) {
                    Quad(
                        "账本体检发现 ${auditIssues.size} 处疑似冲突，建议先核对",
                        "查看体检",
                        AppScreen.STUDIO,
                        false
                    )
                } else if (draftWords > 0) {
                    Quad(
                        "第 ${confirmedChapterCount + 1} 章进行中（已写 $draftWords 字），用导演模式选卡推进",
                        "导演模式续写",
                        AppScreen.EDITOR,
                        true
                    )
                } else {
                    Quad(
                        "开始第 ${confirmedChapterCount + 1} 章：选一张剧情卡即可起草开篇",
                        "导演模式开写",
                        AppScreen.EDITOR,
                        true
                    )
                }
            }
            PipelineStage.PUBLISH -> Quad(
                "已有 $confirmedChapterCount 章定稿，去复制发书格式并标记已发布",
                "去阅读/发布",
                AppScreen.CHAPTER_READER,
                false
            )
            PipelineStage.REVIEW_DATA -> Quad(
                "复盘读者反馈后，继续用导演模式推进下一章",
                "继续写新章",
                AppScreen.EDITOR,
                true
            )
        }

        return BookPipelineState(
            bookId = bookId,
            activeStage = activeStage,
            stageChecklists = checklists,
            nextActionTitle = nextTitle,
            nextActionButton = nextBtn,
            targetScreen = targetScreen,
            openDirectorOnNavigate = openDirector,
            completedStagesCount = completedCount
        )
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}

enum class DirectorTone(val label: String, val directive: String) {
    NONE("不限基调", "自然贴合当前场景氛围"),
    OPPRESSIVE("压抑蓄势", "氛围沉重压抑，突出主角处境艰难与隐忍张力，为后续爆发蓄力"),
    TENSE("紧张对峙", "节奏紧凑、呼吸感短促，双方言语交锋步步紧逼，危机一触即发"),
    PULL("拉扯试探", "人物各怀心思、言外有意，通过细节动作与停顿制造情感或利益拉扯"),
    THRILL("爆爽打脸", "干脆利落亮出底牌反制，反派错愕吃瘪，旁观者反应真实有画面感"),
    WARM("温情松弛", "节奏舒缓有烟火气，通过日常小细节体现人物羁绊与人情味"),
    HUMOR("轻松搞笑", "对白机智有反差感，节奏明快，用细节制造自然笑点而不尬演"),
    SUSPENSE("悬疑诡谲", "细节埋伏线索，信息层层剥开，营造不安感并在段尾留下强悬念")
}

@Immutable
data class DirectorPlotCard(
    val title: String,
    val direction: String,
    val payoff: String,
    val hook: String,
    val risk: String
)

object DirectorCardParser {
    fun parse(validatedJson: JSONObject?, rawFallback: String): List<DirectorPlotCard> {
        val obj = validatedJson ?: try {
            JSONObject(JsonShape.stripCodeFence(rawFallback))
        } catch (_: Exception) {
            null
        } ?: return emptyList()

        val arr = obj.optJSONArray("cards") ?: return emptyList()
        val result = mutableListOf<DirectorPlotCard>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val title = item.optString("title").trim()
            val direction = item.optString("direction").trim()
            if (title.isEmpty() || direction.isEmpty()) continue
            result += DirectorPlotCard(
                title = title,
                direction = direction,
                payoff = item.optString("payoff").trim().ifEmpty { "推进主线矛盾" },
                hook = item.optString("hook").trim().ifEmpty { "留下悬念引出下文" },
                risk = item.optString("risk").trim().ifEmpty { "注意控制节奏，避免铺垫过长" }
            )
        }
        return result.take(4)
    }
}

@Immutable
data class ChapterAuthorshipStats(
    val bookId: String,
    val chapterIndex: Int,
    val aiChars: Int,
    val finalChars: Int,
    val editedChars: Int,
    val ratio: Double
) {
    val percentInt: Int get() = (ratio * 100.0).toInt().coerceIn(0, 100)
    val usedAi: Boolean get() = aiChars > 0
}

/**
 * Pure-Kotlin authorship ratio calculator (Phase 3d).
 * Measures how much of the AI-generated prose was revised or expanded by the human author.
 */
object AuthorshipCalculator {

    fun calculate(
        bookId: String,
        chapterIndex: Int,
        aiRawSegments: List<String>,
        finalChapterText: String
    ): ChapterAuthorshipStats {
        val combinedAi = aiRawSegments.joinToString("\n").trim()
        val aiCount = ProseFormatter.countWords(combinedAi)
        val finalCount = ProseFormatter.countWords(finalChapterText)
        if (aiCount <= 0) {
            return ChapterAuthorshipStats(
                bookId = bookId,
                chapterIndex = chapterIndex,
                aiChars = 0,
                finalChars = finalCount,
                editedChars = finalCount,
                ratio = 1.0
            )
        }
        val cleanFinal = finalChapterText.trim()
        if (cleanFinal == combinedAi) {
            return ChapterAuthorshipStats(
                bookId = bookId,
                chapterIndex = chapterIndex,
                aiChars = aiCount,
                finalChars = finalCount,
                editedChars = 0,
                ratio = 0.0
            )
        }

        // Compute character-level edit distance / common subsequence on normalized non-whitespace characters.
        val a = combinedAi.filterNot { it.isWhitespace() }
        val b = cleanFinal.filterNot { it.isWhitespace() }
        if (a.isEmpty()) {
            return ChapterAuthorshipStats(bookId, chapterIndex, 0, finalCount, finalCount, 1.0)
        }
        val unchanged = longestCommonSubsequenceBounded(a, b)
        val deletedOrReplaced = (a.length - unchanged).coerceAtLeast(0)
        val inserted = (b.length - unchanged).coerceAtLeast(0)
        val edited = (deletedOrReplaced + inserted).coerceAtMost(maxOf(a.length, b.length))
        val denom = maxOf(a.length, b.length).coerceAtLeast(1)
        val ratio = (edited.toDouble() / denom.toDouble()).coerceIn(0.0, 1.0)

        return ChapterAuthorshipStats(
            bookId = bookId,
            chapterIndex = chapterIndex,
            aiChars = aiCount,
            finalChars = finalCount,
            editedChars = edited,
            ratio = ratio
        )
    }

    private fun longestCommonSubsequenceBounded(a: String, b: String): Int {
        // Bound lengths for O(N*M) safety on long chapters
        val s1 = if (a.length > 3000) a.take(3000) else a
        val s2 = if (b.length > 3000) b.take(3000) else b
        val n = s1.length
        val m = s2.length
        var prev = IntArray(m + 1)
        var curr = IntArray(m + 1)
        for (i in 1..n) {
            val c1 = s1[i - 1]
            for (j in 1..m) {
                curr[j] = if (c1 == s2[j - 1]) {
                    prev[j - 1] + 1
                } else {
                    maxOf(prev[j], curr[j - 1])
                }
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[m]
    }
}
