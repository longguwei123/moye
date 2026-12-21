package cn.moye.app

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PipelineAndDirectorTest {

    @Test
    fun noviceModeDefaultsToTrue() {
        val prefs = EditorPrefs()
        assertTrue(prefs.noviceMode)
        assertEquals(450, prefs.directorTargetWords)
        assertEquals(15, prefs.authorshipThresholdPercent)
    }

    @Test
    fun pipelineEvaluatorGuidesFromTopicToDraftingWithoutHardBlocking() {
        val emptyLedger = LedgerSnapshot()
        // 1. Blank book -> TOPIC
        val s1 = PipelineEvaluator.evaluate(
            bookId = "b1", title = "未命名故事", genre = "", intent = "", outline = "",
            skeleton = emptyMap(), characterCount = 0, worldRuleCount = 0,
            confirmedChapterCount = 0, draftWords = 0, ledger = emptyLedger, auditIssues = emptyList()
        )
        assertEquals(PipelineStage.TOPIC, s1.activeStage)

        // 2. Topic done, missing pitch -> PITCH
        val s2 = PipelineEvaluator.evaluate(
            bookId = "b1", title = "未命名故事", genre = "玄幻", intent = "废柴逆袭", outline = "",
            skeleton = emptyMap(), characterCount = 0, worldRuleCount = 0,
            confirmedChapterCount = 0, draftWords = 0, ledger = emptyLedger, auditIssues = emptyList()
        )
        assertEquals(PipelineStage.PITCH, s2.activeStage)

        // 3. Pitch done, missing hero/rules -> WORLDBUILDING
        val s3 = PipelineEvaluator.evaluate(
            bookId = "b1", title = "青云剑主", genre = "玄幻", intent = "废柴逆袭", outline = "第一卷起航",
            skeleton = mapOf("core" to "废柴捡到残剑"), characterCount = 0, worldRuleCount = 0,
            confirmedChapterCount = 0, draftWords = 0, ledger = emptyLedger, auditIssues = emptyList()
        )
        assertEquals(PipelineStage.WORLDBUILDING, s3.activeStage)

        // 4. Worldbuilding done -> DRAFTING with Director Mode CTA
        val s4 = PipelineEvaluator.evaluate(
            bookId = "b1", title = "青云剑主", genre = "玄幻", intent = "废柴逆袭", outline = "第一卷起航",
            skeleton = mapOf("core" to "废柴捡到残剑"), characterCount = 1, worldRuleCount = 1,
            confirmedChapterCount = 0, draftWords = 0, ledger = emptyLedger, auditIssues = emptyList()
        )
        assertEquals(PipelineStage.DRAFTING, s4.activeStage)
        assertTrue(s4.openDirectorOnNavigate)
    }

    @Test
    fun directorCardParserExtractsThreeDifferentiatedCards() {
        val json = JSONObject(
            """
            {
              "cards": [
                {"title": "隐忍示弱", "direction": "故意输掉比试暗记破绽", "payoff": "延迟爽点", "hook": "三日后再战", "risk": "憋屈过长会掉读者"},
                {"title": "当场反杀", "direction": "借残剑之力一招震退对手", "payoff": "即时爽点", "hook": "引来内门长老注视", "risk": "过早暴露底牌"},
                {"title": "意外变数", "direction": "演武台地裂露出古阵", "payoff": "奇遇伏笔", "hook": "两人同时坠入地底", "risk": "主线暂时偏离比试"}
              ]
            }
            """.trimIndent()
        )
        val cards = DirectorCardParser.parse(json, "")
        assertEquals(3, cards.size)
        assertEquals("隐忍示弱", cards[0].title)
        assertEquals("当场反杀", cards[1].title)
        assertEquals("意外变数", cards[2].title)
    }

    @Test
    fun authorshipCalculatorMeasuresUneditedPartiallyEditedAndHumanOnly() {
        val humanOnly = AuthorshipCalculator.calculate("b1", 0, emptyList(), "全靠作者一个字一个字手打的正文。")
        assertFalse(humanOnly.usedAi)
        assertEquals(100, humanOnly.percentInt)

        val rawAi = "林凡推开青铜古门，拾起地上温润的血玉佩，转身走入雨夜。"
        val untouched = AuthorshipCalculator.calculate("b1", 0, listOf(rawAi), rawAi)
        assertTrue(untouched.usedAi)
        assertEquals(0, untouched.percentInt)

        val edited = "林凡一脚踹开锈迹斑斑的青铜门，冷笑着把那块渗血的玉佩揣进怀里，头也不回地冲进了暴雨之中。"
        val revised = AuthorshipCalculator.calculate("b1", 0, listOf(rawAi), edited)
        assertTrue(revised.percentInt >= 30)
    }

    @Test
    fun worldLadderManualOverrideAndAdaptiveBenchmarkOutlineCountWork() {
        val state = PipelineEvaluator.evaluate(
            bookId = "b1", title = "都市日常", genre = "都市", intent = "开店赚钱", outline = "主线大纲",
            skeleton = mapOf("core" to "神豪美食"), characterCount = 1, worldRuleCount = 1,
            confirmedChapterCount = 0, draftWords = 0, ledger = LedgerSnapshot(), auditIssues = emptyList(),
            manualOverrides = mapOf("world_ladder" to true)
        )
        val ladderItem = state.stageChecklists[PipelineStage.WORLDBUILDING].orEmpty().first { it.id == "world_ladder" }
        assertTrue(ladderItem.done)

        val fourChaptersJson = JSONObject(
            """
            {
              "chapters": [
                {"title": "第1章", "goal": "开局危机", "conflict": "退婚", "hook": "古戒发光"},
                {"title": "第2章", "goal": "拜师残魂", "conflict": "考核", "hook": "黑衣人夜袭"},
                {"title": "第3章", "goal": "首战反杀", "conflict": "擂台", "hook": "拍卖会密信"},
                {"title": "第4章", "goal": "拍下灵药", "conflict": "竞价", "hook": "城外截杀"}
              ]
            }
            """.trimIndent()
        )
        val mergedJson = TemplatedTaskAdapters.adaptRolledChaptersToPlanNodes(
            startChapterNumber = 1,
            count = 10,
            validatedJson = fourChaptersJson,
            adaptiveCount = true
        )
        val nodes = JSONObject(mergedJson).getJSONArray("nodes")
        var chapterNodeCount = 0
        for (i in 0 until nodes.length()) {
            if (nodes.getJSONObject(i).optString("kind") == "chapter") chapterNodeCount++
        }
        assertEquals(4, chapterNodeCount)
    }
}
