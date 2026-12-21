package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoCreateEngineTest {

    @Test
    fun parseCharacterPatchComputesExactFieldDiffsOnlyForChangedFields() {
        val original = CharacterModel(
            id = "char_1",
            name = "许昼",
            details = "26岁，市档案馆编目员，入夜怕黑。",
            voice = "白天结巴声小，紧张先冒不、不是。",
            aliases = listOf("小昼", "F区那个结巴"),
            faction = "市档案馆",
            powerTier = "",
            powerRank = null,
            relations = "晏无昼的影子宿主",
            dynamicStatus = "active",
            enabled = true,
            staleReason = "",
            updatedAt = ""
        )
        val session = CoCreateSessionContext(
            sessionKey = "book_1_char_char_1",
            scope = CoCreateScope.CHARACTER,
            anchorTitle = "许昼",
            anchorSummary = "人物档案",
            snapshotJson = CoCreateEngine.snapshotCharacter(original)
        )
        val modelJson = """
            ```json
            {
              "changeSummary": "去掉结巴设定，改成表面客气其实嫌麻烦，外号改为正常称呼",
              "name": "许昼",
              "faction": "市档案馆",
              "voice": "表面客气但惜字如金，碰上馆内规矩直接冷脸。典型台词：‘签字，放桌角，别耽误我下班。’",
              "details": "26岁，市档案馆编目员，入夜怕黑。",
              "relations": "晏无昼的影子宿主",
              "aliases": ["小昼", "许编目"]
            }
            ```
        """.trimIndent()

        val proposal = CoCreateEngine.parseExtraction(CoCreateScope.CHARACTER, modelJson, session)
        assertNotNull(proposal.characterPatch)
        assertEquals("许昼", proposal.characterPatch?.name)
        assertEquals(listOf("小昼", "许编目"), proposal.characterPatch?.aliases)
        assertEquals(2, proposal.diffs.size)
        assertTrue(proposal.diffs.any { it.fieldKey == "voice" })
        assertTrue(proposal.diffs.any { it.fieldKey == "aliases" })
    }

    @Test
    fun parseSlotMachinePreservesUnchangedFields() {
        val original = SlotMachineRoll(
            setting = "民国租界霓虹雨夜",
            protagonist = "欠债的落魄修表匠",
            hook = "能听见死者最后十秒的心声",
            incident = "修好一块停摆三十年的怀表后，时间倒流回命案现场",
            suggestedTitle = "停摆十秒",
            isAiGenerated = true
        )
        val session = CoCreateSessionContext(
            sessionKey = "slot_test",
            scope = CoCreateScope.SLOT_MACHINE,
            anchorTitle = "脑洞老虎机",
            anchorSummary = "",
            snapshotJson = CoCreateEngine.snapshotSlotMachine(original)
        )
        val raw = """
            {
              "changeSummary": "替换金手指为更有代价的记忆借贷",
              "hook": "每次拨动表盘可借用他人一段技能，但必须抵押自己一段真实回忆"
            }
        """.trimIndent()

        val proposal = CoCreateEngine.parseExtraction(CoCreateScope.SLOT_MACHINE, raw, session)
        val roll = proposal.slotRoll!!
        assertEquals("民国租界霓虹雨夜", roll.setting)
        assertEquals("欠债的落魄修表匠", roll.protagonist)
        assertTrue(roll.hook.contains("抵押自己一段真实回忆"))
        assertEquals(1, proposal.diffs.size)
        assertEquals("hook", proposal.diffs.first().fieldKey)
    }

    @Test
    fun parseChapterPlotInstructionExtractsCleanDiff() {
        val draft = DraftModel(
            id = "draft_1",
            chapterNumber = 3,
            title = "封存的档案柜",
            text = "走廊尽头的感应灯灭了。",
            instruction = "原指令",
            colloquial = "mild",
            parts = 3,
            segmenting = true,
            canReplaceLastSegment = false,
            lastSegmentStart = 0,
            lastSegmentLength = 0,
            review = "",
            reviewCurrent = false,
            pacing = PacingModel(),
            versions = emptyList()
        )
        val session = CoCreateSessionContext(
            sessionKey = "book_1_chapter_3",
            scope = CoCreateScope.CHAPTER_PLOT,
            anchorTitle = "第3章 · 封存的档案柜",
            anchorSummary = "",
            snapshotJson = CoCreateEngine.snapshotChapterDraft(draft)
        )
        val raw = """
            {
              "changeSummary": "安排宋晚晴提前堵门，用工牌编号试探许昼",
              "instruction": "1. 走廊灯灭后宋晚晴直接亮手电照住许昼胸前工牌。\n2. 许昼不正面回答，反问她昨晚谁动了F-7-31卷宗。"
            }
        """.trimIndent()

        val proposal = CoCreateEngine.parseExtraction(CoCreateScope.CHAPTER_PLOT, raw, session)
        assertTrue(proposal.chapterInstruction!!.contains("宋晚晴"))
        assertEquals(1, proposal.diffs.size)
        assertEquals("原指令", proposal.diffs.first().before)
    }

    @Test
    fun buildChatTurnsRespectsMaxWindowAndIncludesLatestInput() {
        val history = (1..20).map { i ->
            CoCreateMessage(
                id = "m_$i",
                role = if (i % 2 == 1) "user" else "assistant",
                content = "消息 $i"
            )
        }
        val turns = CoCreateEngine.buildChatTurns(history, "最新大白话要求")
        assertEquals(CoCreateChatStore.MAX_HISTORY_TURNS_FOR_PROMPT + 1, turns.size)
        assertEquals("user", turns.last().role)
        assertEquals("最新大白话要求", turns.last().content)
    }
}
