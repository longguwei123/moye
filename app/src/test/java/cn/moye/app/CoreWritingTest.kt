package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreWritingTest {

    @Test
    fun precheckDetectsAllFourRules() {
        val ledger = LedgerSnapshot(
            bookId = "b1",
            characters = listOf(
                LedgerCharacterState("character:老王", "老王", status = "已死"),
                LedgerCharacterState("character:林舟", "林舟", status = "在世")
            ),
            threads = listOf(
                LedgerThreadState("thread:秘钥下落", "秘钥下落", "第三章必须回收", openedChapter = 1, dueChapter = 3, status = "未回收")
            )
        )
        val cards = listOf(
            CoreSceneCard(
                no = 1,
                location = "码头",
                cast = listOf("林舟", "老王"),
                goal = "寻找线索",
                reveal = listOf("凶手是赵四"),
                forbid = listOf("凶手是赵四")
            ),
            CoreSceneCard(
                no = 2,
                location = "城南客栈",
                cast = listOf("林舟"),
                causeFrom = "继续调查",
                beats = listOf("林舟坐下喝茶")
            )
        )

        val issues = CorePrecheck.check(cards, ledger, currentChapterNo = 3)
        assertTrue(issues.any { it.kind == "状态矛盾" && it.detail.contains("老王") })
        assertTrue(issues.any { it.kind == "因果断裂" && it.detail.contains("城南客栈") })
        assertTrue(issues.any { it.kind == "知情越界" })
        assertTrue(issues.any { it.kind == "伏笔到期" && it.detail.contains("秘钥下落") })
    }

    @Test
    fun sceneCardRoundTripsThroughSceneBeat() {
        val card = CoreSceneCard(
            no = 2,
            type = "对话交锋",
            pov = "林舟",
            location = "茶楼二层",
            time = "申时",
            cast = listOf("林舟", "沈青"),
            causeFrom = "拿到半枚铜钱",
            goal = "逼问账本去向",
            obstacle = "沈青装傻",
            beats = listOf("拍出铜钱", "点破日期"),
            turn = "沈青反咬林舟师父",
            outcome = "两人约定子时码头见",
            reveal = listOf("账本在城外"),
            forbid = listOf("幕后黑手身份"),
            words = 1100
        )
        val beat = CoreSceneCardCodec.toSceneBeat(card, id = "b-2")
        assertEquals("场景2 · 对话交锋 · 茶楼二层", beat.title)
        val restored = CoreSceneCardCodec.fromSceneBeat(beat)
        assertEquals(card, restored)
    }

    @Test
    fun continueRouteUsesSceneBeatWhenUndoneExists() {
        val beats = listOf(
            SceneBeat("1", "场景1", "d1", done = true),
            SceneBeat("2", "场景2", "d2", done = false)
        )
        val route1 = CoreWritingRouter.decideContinueAction(beats, replacePrevious = false)
        assertTrue(route1 is ContinueRoute.WriteSceneBeat)
        assertEquals("2", (route1 as ContinueRoute.WriteSceneBeat).beat.id)

        val routeReplace = CoreWritingRouter.decideContinueAction(beats, replacePrevious = true)
        assertTrue(routeReplace is ContinueRoute.WriteSegment)
        assertTrue((routeReplace as ContinueRoute.WriteSegment).replacePrevious)

        val allDone = beats.map { it.copy(done = true) }
        val routeDone = CoreWritingRouter.decideContinueAction(allDone, replacePrevious = false)
        assertTrue(routeDone is ContinueRoute.WriteSegment)
    }
}
