package cn.moye.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreContextTest {

    private fun sampleBook(outline: String = "第一卷 起势\n主角查案。\n第二卷 反转\n幕后现身。"): JSONObject {
        val knowledge = JSONArray()
            .put(JSONObject().put("kind", "character").put("name", "林舟").put("faction", "捕快").put("voice", "短句冷静").put("details", "右肩旧伤").put("enabled", true))
            .put(JSONObject().put("kind", "character").put("name", "沈青").put("faction", "账房").put("voice", "反问多").put("details", "藏着秘籍").put("enabled", true))
            .put(JSONObject().put("kind", "character").put("name", "路人甲").put("faction", "商户").put("voice", "啰嗦").put("details", "不在场").put("enabled", true))
            .put(JSONObject().put("kind", "rule").put("name", "代价").put("details", "每次动用秘术折寿一年").put("enabled", true))

        val chapters = JSONArray()
            .put(JSONObject().put("title", "雨夜码头").put("text", "上一章正文结尾：雨停了，林舟拾起半枚铜钱。").put("summary", "林舟在码头捡到铜钱。"))

        return JSONObject()
            .put("id", "b1")
            .put("branchId", "main")
            .put("title", "青灯录")
            .put("genre", "悬疑")
            .put("intent", "一桩旧案牵出朝堂阴谋")
            .put("outline", outline)
            .put("knowledge", knowledge)
            .put("chapters", chapters)
    }

    private fun sampleLedger(): LedgerSnapshot = LedgerSnapshot(
        bookId = "b1",
        branchId = "main",
        characters = listOf(
            LedgerCharacterState("character:林舟", "林舟", status = "轻伤", location = "码头", knownSecrets = listOf("铜钱来历")),
            LedgerCharacterState("character:沈青", "沈青", status = "在世", location = "茶楼")
        ),
        secrets = listOf(
            LedgerSecretState("secret:铜钱来历", "铜钱来历", knowers = setOf("林舟"))
        ),
        threads = listOf(
            LedgerThreadState("thread:账本失踪", "账本失踪", "三号仓账本被盗", openedChapter = 1, dueChapter = 2, status = "未回收")
        )
    )

    @Test
    fun excludesCharactersNotInSceneCastAndUsesPrevChapterWhenDraftEmpty() {
        val ctx = CoreContext(CoreLedgerReader { _, _ -> sampleLedger() })
        val book = sampleBook()
        val emptyDraft = JSONObject().put("text", "").put("instruction", "查清铜钱线索")
        val card = CoreSceneCard(no = 1, type = "悬疑", location = "茶楼", cast = listOf("林舟", "沈青"))

        val map = ctx.forWrite(book, emptyDraft, card)
        assertTrue(map["scene.cast"]!!.contains("林舟"))
        assertTrue(map["scene.cast"]!!.contains("沈青"))
        assertFalse("Character not in cast should be excluded", map["scene.cast"]!!.contains("路人甲"))
        assertTrue("Empty draft must fall back to previous chapter ending", map["prev.text"]!!.contains("拾起半枚铜钱"))
        assertTrue("Due thread must be marked 已到期", map["scene.facts"]!!.contains("已到期"))
    }

    @Test
    fun shrinksBookCoreFirstWhenOverBudget() {
        val hugeOutline = "第一卷 起势\n" + "卷内设定内容。".repeat(400)
        val book = sampleBook(outline = hugeOutline)
        val hugeDraft = JSONObject().put("text", "正文内容。".repeat(800)).put("instruction", "推进冲突")
        val ctx = CoreContext(CoreLedgerReader { _, _ -> sampleLedger() })

        val map = ctx.forWrite(book, hugeDraft, null)
        val total = listOf("prev.text", "style.samples", "scene.cast", "scene.facts", "story.recap", "book.core")
            .sumOf { map[it]?.length ?: 0 }
        assertTrue("Total context length $total should not exceed WRITE_BUDGET", total <= CoreContext.WRITE_BUDGET)
        assertTrue("book.core should be capped at <= 1500", (map["book.core"]?.length ?: 0) <= 1500)
    }
}
