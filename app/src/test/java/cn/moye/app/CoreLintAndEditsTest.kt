package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLintAndEditsTest {

    @Test
    fun eachRuleHitsAndMisses() {
        assertTrue(CoreLint.analyze("他不禁深吸一口气。").hits.any { it.rule == "CLICHE" })
        assertFalse(CoreLint.analyze("他推开门坐下。").hits.any { it.rule == "CLICHE" })

        assertTrue(CoreLint.analyze("她心里感到一阵愤怒。").hits.any { it.rule == "EMO_LABEL" })
        assertFalse(CoreLint.analyze("她把茶杯重重墩在桌上。").hits.any { it.rule == "EMO_LABEL" })

        assertTrue(CoreLint.analyze("雨停了。也许这就是成长的意义。").hits.any { it.rule == "PARA_SUMMARY" })
        assertFalse(CoreLint.analyze("雨停了。他甩掉伞上的水进屋。").hits.any { it.rule == "PARA_SUMMARY" })

        assertTrue(CoreLint.analyze("他不仅拿了钱而且烧了账本。").hits.any { it.rule == "PARALLEL" })
        assertFalse(CoreLint.analyze("他拿了钱，顺手烧了账本。").hits.any { it.rule == "PARALLEL" })

        assertTrue(CoreLint.analyze("月光仿佛水，风宛如刀，云如同烟，影好似鬼。").hits.any { it.rule == "SIMILE_DENSE" })
        assertFalse(CoreLint.analyze("月光像水一样照在墙上。").hits.any { it.rule == "SIMILE_DENSE" })

        val mono = (1..8).joinToString("") { "陈青推开木门走了进去。" }
        assertTrue(CoreLint.analyze(mono).hits.any { it.rule == "MONOTONE" })
        val varied = "停。陈青推开吱呀作响的旧木门，把雨伞靠在墙角。没人。灶台还温着，锅里剩半碗粥，勺子横在碗沿上。他端起来喝了一口。冷了。窗外闪过一道人影，脚印一直延伸到后院菜地边。他抓起柴刀追了出去。"
        assertFalse(CoreLint.analyze(varied).hits.any { it.rule == "MONOTONE" })

        assertTrue(CoreLint.analyze("林舟推开门。\n林舟放下包。\n林舟坐到桌边。").hits.any { it.rule == "PARA_START" })
        assertFalse(CoreLint.analyze("林舟推开门。\n屋里没人。\n桌上有张纸条。").hits.any { it.rule == "PARA_START" })

        assertTrue(CoreLint.analyze("她轻声地说道：“走吧。”").hits.any { it.rule == "ADVERB_TAG" })
        assertFalse(CoreLint.analyze("“走吧。”她把钥匙扔在桌上。").hits.any { it.rule == "ADVERB_TAG" })

        assertTrue(CoreLint.analyze("一丝风、一抹笑、一股寒意、一缕烟、一阵脚步声。").hits.any { it.rule == "TRACE" })
        assertFalse(CoreLint.analyze("一阵风吹过巷口。").hits.any { it.rule == "TRACE" })

        assertTrue(CoreLint.analyze("他——停住了……然后——转身……又——走了。").hits.any { it.rule == "DASH_ELLIPSIS" })
        assertFalse(CoreLint.analyze("他停住了，转身就走。").hits.any { it.rule == "DASH_ELLIPSIS" })

        val deHeavy = "他的手里的红色的旧的木头的箱子的盖子的锁坏了。"
        assertTrue((CoreLint.analyze(deHeavy).stats["deRatio"] ?: 0.0) > 0.055)
    }

    @Test
    fun cleanProseLowScoreAndAiClichéHighScore() {
        val clean = """
            陈青把湿透的外套搭在椅背上，拧了一把袖口，水滴在水泥地上啪嗒作响。
            “账本呢？”老周没抬头，手指在算盘珠子上拨了两下。
            “丢了。”
            老周停住手，抬眼看他：“丢在哪儿？”
            “码头三号仓。姓赵的人堵门，我从后窗跳下去，包挂在铁丝网上扯破了。”
            老周合上算盘，起身去关门。门栓插上的声音很响。
        """.trimIndent()
        val cleanReport = CoreLint.analyze(clean)
        assertTrue("Clean prose should score < 3, got ${cleanReport.scorePer1k}", cleanReport.scorePer1k < 3.0)

        val aiText = """
            他不禁深吸一口气，心中感到一阵难以言喻的紧张，五味杂陈。
            她微微一笑，嘴角勾起一丝不易察觉的弧度，轻声地说道：“一切早有安排。”
            空气仿佛凝固了，时间仿佛静止了，他瞳孔骤缩，心跳漏了一拍。
            他不仅明白了真相，而且看清了前路。或许，这就是命运的齿轮开始转动的意义。
        """.trimIndent()
        val aiReport = CoreLint.analyze(aiText)
        assertTrue("AI cliché prose should score > 10, got ${aiReport.scorePer1k}", aiReport.scorePer1k > 10.0)
    }

    @Test
    fun coreEditsHandlesZeroOneAndMultipleOccurrences() {
        val text = "甲走到门口。乙说你好。乙说你好。"
        val res = CoreEdits.apply(
            text,
            listOf(
                Edit("甲走到门口", "甲推开门", "具体动作"),
                Edit("不存在的句子", "替换", "测试0次"),
                Edit("乙说你好", "乙点头", "测试多次")
            )
        )
        assertEquals("甲推开门。乙说你好。乙说你好。", res.newText)
        assertEquals(1, res.applied.size)
        assertEquals(2, res.skipped.size)
    }
}
