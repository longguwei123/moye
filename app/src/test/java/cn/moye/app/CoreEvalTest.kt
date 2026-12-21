package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreEvalTest {

    @Test
    fun computesWinRateAndRoundTripsSessionJson() {
        val session = CoreEvalSession(
            id = "eval-1",
            title = "场景1 · 悬疑 · 茶楼",
            frozenContext = mapOf("book.title" to "青灯录"),
            outputs = listOf(
                CoreEvalOutput("ds-v3", "deepseek-flash", "v3", "白描正文。", 1.5, 1200L, 400),
                CoreEvalOutput("gem-v3", "gemini-3.6-flash", "v3", "他不禁深吸一口气。", 15.0, 900L, 380)
            ),
            votes = listOf(
                CoreEvalVote("ds-v3", "gem-v3", "A"),
                CoreEvalVote("gem-v3", "ds-v3", "B"),
                CoreEvalVote("ds-v3", "gem-v3", "TIE")
            )
        )
        val restored = CoreEvalSession.fromJson(session.toJson())
        assertEquals(session.id, restored.id)
        assertEquals(2, restored.outputs.size)
        assertEquals(3, restored.votes.size)

        val stats = CoreEvalEngine.computeStats(restored)
        assertEquals("ds-v3", stats.first().variantId)
        assertEquals(2, stats.first().wins)
        assertEquals(3, stats.first().matches)
        assertTrue(stats.first().winRate > 0.6)
    }
}
