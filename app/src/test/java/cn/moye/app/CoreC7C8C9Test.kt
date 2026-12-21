package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreC7C8C9Test {

    @Test
    fun directorCardMapsToSceneCardCleanly() {
        val card = DirectorPlotCard(
            title = "反杀埋伏",
            direction = "林舟识破茶楼暗哨，假意中计把对方引进后巷。",
            payoff = "智斗反制爽感",
            hook = "暗哨袖口露出一枚宫中腰牌",
            risk = "容易写得反派降智"
        )
        val scene = CoreSceneCardCodec.directorCardToSceneCard(card, DirectorTone.SUSPENSE, "强调雨声")
        assertEquals("悬疑", scene.type)
        assertTrue(scene.goal.contains("林舟识破茶楼暗哨"))
        assertEquals("暗哨袖口露出一枚宫中腰牌", scene.outcome)
        assertTrue(scene.beats.any { it.contains("雨声") })
    }

    @Test
    fun arcSummaryTriggersEveryTenChapters() {
        assertFalse(CoreStyle.shouldGenerateArcSummary(0))
        assertFalse(CoreStyle.shouldGenerateArcSummary(9))
        assertTrue(CoreStyle.shouldGenerateArcSummary(10))
        assertFalse(CoreStyle.shouldGenerateArcSummary(11))
        assertTrue(CoreStyle.shouldGenerateArcSummary(20))
    }

    @Test
    fun styleSampleSplittingAndAutoCaptureThreshold() {
        val para = "林舟推开木门，屋里没人，灶台还温着，锅里剩半碗粥，勺子横在碗沿上。".repeat(6) // ~200 chars
        val raw = "$para\n\n$para\n\n$para\n\n$para"
        val chunks = CoreStyle.splitSamples(raw, minChars = 300, maxChars = 800)
        assertTrue("Expected >= 2 chunks, got ${chunks.size}", chunks.size >= 2)
        chunks.forEach { c ->
            assertTrue("Chunk too long: ${c.length}", c.length <= 820)
        }

        val original = "林舟走到门口停下，看了一眼窗外雨幕，转身把账本塞进衣襟里，没有说话，直接迈步跨过门槛。".repeat(4)
        val slightEdit = original.replaceFirst("没有说话", "沉默片刻")
        assertFalse(CoreStyle.shouldCaptureEditedSample(original, slightEdit))

        val heavyEdit = "沈青冷笑一声，抬脚踹开柜门，把里头藏着的半截断刀和发黄的信纸全扫在地上，抓起火折子吹亮，火苗映着他半张脸。".repeat(3)
        assertTrue(CoreStyle.shouldCaptureEditedSample(original, heavyEdit))
    }
}
