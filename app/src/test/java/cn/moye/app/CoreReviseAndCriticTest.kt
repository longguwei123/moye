package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreReviseAndCriticTest {

    @Test
    fun revisePipelineOnlyReplacesFlaggedSentences() {
        val original = "林舟推开门坐下。他不禁深吸一口气，心中感到一阵愤怒。窗外下着雨。"
        val report = CoreLint.analyze(original)
        val severe = report.hits.filter { it.severity >= 2 }
        assertTrue(severe.isNotEmpty())

        val fakeLlm = object : CoreLlm {
            override fun run(
                task: CoreTask,
                system: String,
                user: String,
                roleOverride: Int?,
                onDelta: (String) -> Unit,
                onNotice: (String) -> Unit
            ): CoreResult = CoreResult(
                text = """{"edits":[{"find":"他不禁深吸一口气，心中感到一阵愤怒。","replace":"他捏紧茶杯，指节发白。","why":"去套话与情绪标签"}]}""",
                model = "fake",
                cancelled = false
            )
            override fun chat(
                task: CoreTask,
                system: String,
                turns: List<ChatTurn>,
                roleOverride: Int?,
                onDelta: (String) -> Unit,
                onNotice: (String) -> Unit
            ): CoreResult = CoreResult("", "fake", false)
            override fun cancel() {}
        }

        val outcome = CoreJson.run(fakeLlm, CoreTask.REVISE, "sys", "usr", { obj ->
            val arr = obj.getJSONArray("edits")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Edit(o.getString("find"), o.getString("replace"), o.optString("why"))
            }
        })
        assertTrue(outcome is CoreJsonResult.Ok)
        val applied = CoreEdits.apply(original, (outcome as CoreJsonResult.Ok).value)
        assertEquals("林舟推开门坐下。他捏紧茶杯，指节发白。窗外下着雨。", applied.newText)
        assertEquals(1, applied.applied.size)
        assertEquals(0, applied.skipped.size)
    }

    @Test
    fun criticOutputMatchesExistingSchema() {
        val raw = """{"issues":[{"level":"hard","quote":"老王走了进来","problem":"老王上一章已死","suggestion":"改成老王的徒弟进门"}]}"""
        val parsed = CoreJson.parse(raw) { it }
        assertTrue(parsed != null)
        val arr = parsed!!.getJSONArray("issues")
        assertEquals(1, arr.length())
        assertEquals("hard", arr.getJSONObject(0).getString("level"))
        assertEquals("老王走了进来", arr.getJSONObject(0).getString("quote"))
    }
}
