package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CommercialLoopTest {

    @Test
    fun stockpileCalculatorComputesDaysStreakAndLowStockpileWarning() {
        val zone = ZoneId.of("Asia/Shanghai")
        val today = LocalDate.of(2026, 12, 2)
        val msToday = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val msYesterday = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val msTwoDaysAgo = today.minusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()

        val pubMap = mapOf(
            0 to msTwoDaysAgo,
            1 to msYesterday,
            2 to msToday
        )
        // 5 confirmed chapters, 3 published -> 2 unpublished -> at 2 chapters/day = 1.0 day (< 2.0 warning)
        val low = StockpileCalculator.calculate(5, pubMap, dailyTargetChapters = 2, zoneId = zone, today = today)
        assertEquals(2, low.unpublishedStockpile)
        assertEquals(1.0, low.stockpileDays, 0.01)
        assertEquals(3, low.consecutivePublishDays)
        assertTrue(low.lowStockpileWarning)

        // 9 confirmed chapters, 3 published -> 6 unpublished -> 3.0 days (safe)
        val safe = StockpileCalculator.calculate(9, pubMap, dailyTargetChapters = 2, zoneId = zone, today = today)
        assertEquals(3.0, safe.stockpileDays, 0.01)
        assertFalse(safe.lowStockpileWarning)
    }

    @Test
    fun ngramSimilarityDetectsVerbatimCopyingAndAllowsOriginalText() {
        val ref = "暴雨停电夜，一具无名女尸送进停尸间，表盖内侧刻着主角的乳名，陈默盯着那枚旧表陷入沉思。"
        val copied = "暴雨停电夜，一具无名女尸送进停尸间，表盖内侧刻着主角的乳名，他转身倒了杯热水。"
        val original = "深夜十二点，解剖室的冷白灯光忽明忽暗，老法医摘下手套叹了口气。"

        val highOverlap = BenchmarkAnalyzer.computeNgramOverlap(copied, ref, n = 8)
        val lowOverlap = BenchmarkAnalyzer.computeNgramOverlap(original, ref, n = 8)

        assertTrue(highOverlap > 0.30)
        assertEquals(0.0, lowOverlap, 0.001)
    }

    @Test
    fun retentionAnalyzerParsesPastedTableAndFlagsDropOffChapters() {
        val pasted = """
            章节	阅读人数	读完率	追读	评论
            1	10000	72%	1200	45
            2	9200	69%	1150	30
            3	8800	68%	1100	28
            4	6100	41%	980	12
            5	5900	65%	960	19
        """.trimIndent()

        val rows = RetentionAnalyzer.parsePastedMetrics(pasted)
        assertEquals(5, rows.size)
        assertEquals(6100, rows[3].readers)
        assertEquals(41.0, rows[3].completionRate!!, 0.01)

        val diag = RetentionAnalyzer.analyze(rows)
        assertTrue(diag.dropOffChapters.contains(4))
        assertTrue(diag.lowCompletionChapters.contains(4))
    }

    @Test
    fun adoptionAdvisorRequiresMinimumSamplesBeforeRecommending() {
        val fewRows = (1..15).map { ModelOutcomeRow("chapter.continue", "gemini-3.5-flash", false, 0.0) } +
            (1..15).map { ModelOutcomeRow("chapter.continue", "DeepSeek-V4.1-Flash-1017", true, 0.3) }
        assertTrue(AdoptionAdvisor.evaluate(fewRows).isEmpty())

        val enoughRows = (1..25).map { ModelOutcomeRow("chapter.continue", "gemini-3.5-flash", it <= 10, 0.1) } +
            (1..25).map { ModelOutcomeRow("chapter.continue", "DeepSeek-V4.1-Flash-1017", it <= 20, 0.3) }
        val suggestions = AdoptionAdvisor.evaluate(enoughRows)
        assertEquals(1, suggestions.size)
        assertEquals("DeepSeek-V4.1-Flash-1017", suggestions[0].betterModel)

        // When the better model is already the active preferred model, suppress redundant suggestion
        val suppressed = AdoptionAdvisor.evaluate(
            enoughRows,
            currentPreferredByTask = mapOf("chapter.continue" to "DeepSeek-V4.1-Flash-1017")
        )
        assertTrue(suppressed.isEmpty())
    }
}
