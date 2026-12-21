package cn.moye.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoyeModernToolkitTest {

    @Test
    fun textDiffHandlesChineseInlineEdits() {
        val original = "他推开门，心里五味杂陈，淡淡地说了一句没事。"
        val revised = "他推开门，指节在门把上停了两秒，只吐出两个字：没事。"
        val diff = TextDiff.compute(original, revised)

        assertTrue(diff.hasChanges)
        assertTrue(diff.addedChars > 0)
        assertTrue(diff.removedChars > 0)

        // Reconstructing original (EQUAL + REMOVED) and revised (EQUAL + ADDED) must be lossless!
        val rebuiltOld = diff.segments.filter { it.op != DiffOp.ADDED }.joinToString("") { it.text }
        val rebuiltNew = diff.segments.filter { it.op != DiffOp.REMOVED }.joinToString("") { it.text }
        assertEquals(original, rebuiltOld)
        assertEquals(revised, rebuiltNew)
    }

    @Test
    fun textDiffHandlesLongChaptersLosslessly() {
        val base = buildString {
            repeat(40) { i -> append("第${i + 1}句：夜色落进巷口，路灯滋滋响着。\n") }
        }
        val edited = base.replace("第18句：夜色落进巷口，路灯滋滋响着。", "第18句：雨丝斜敲窗沿，铁门咔哒一声开了。")
        val diff = TextDiff.compute(base, edited)

        assertTrue(diff.hasChanges)
        val rebuiltOld = diff.segments.filter { it.op != DiffOp.ADDED }.joinToString("") { it.text }
        val rebuiltNew = diff.segments.filter { it.op != DiffOp.REMOVED }.joinToString("") { it.text }
        assertEquals(base, rebuiltOld)
        assertEquals(edited, rebuiltNew)
    }

    @Test
    fun undoStackCoalescesTypingBurstsAndSupportsRedo() {
        val stack = TextUndoStack(maxSteps = 10, coalesceWindowMs = 500L)
        stack.reset("开头", 2)
        assertFalse(stack.canUndo)

        // Burst typing within window coalesces into a single step
        stack.recordTyping("开头一", 3, nowMs = 1000L)
        stack.recordTyping("开头一句", 4, nowMs = 1150L)
        assertTrue(stack.canUndo)

        // Forced step (e.g., AI insert or formatting) creates a distinct checkpoint
        stack.recordTyping("开头一句\n\n新段", 8, nowMs = 1200L, forceNewStep = true)

        val undo1 = stack.undo()
        assertNotNull(undo1)
        assertEquals("开头一句", undo1!!.text)
        assertTrue(stack.canRedo)

        val undo2 = stack.undo()
        assertNotNull(undo2)
        assertEquals("开头", undo2!!.text)
        assertFalse(stack.canUndo)

        val redo1 = stack.redo()
        assertNotNull(redo1)
        assertEquals("开头一句", redo1!!.text)

        // New edit clears redo branch
        stack.recordTyping("开头一句改", 5, nowMs = 3000L)
        assertFalse(stack.canRedo)
    }

    @Test
    fun smartPunctuationCentersCursorAndWrapsSelection() {
        // Empty selection puts cursor inside pair
        val emptyIns = SmartPunctuation.insert("他说：", 3, 3, "“”")
        assertEquals("他说：“”", emptyIns.text)
        assertEquals(4, emptyIns.selectionStart)
        assertEquals(4, emptyIns.selectionEnd)

        // Selected text gets wrapped cleanly
        val wrapped = SmartPunctuation.insert("他说别动了", 2, 4, "“”")
        assertEquals("他说“别动”了", wrapped.text)
        assertEquals(6, wrapped.selectionStart)

        // Non-paired punctuation advances cursor
        val dash = SmartPunctuation.insert("停住", 2, 2, "——")
        assertEquals("停住——", dash.text)
        assertEquals(4, dash.selectionStart)
    }

    @Test
    fun proseFormatterNormalizesChineseManuscriptAndCountsWords() {
        val messy = "  第一段...   \n\n\n　第二段--完  \n"
        val formatted = ProseFormatter.formatChineseProse(messy, indentFirstLine = true)
        assertEquals("\u3000\u3000第一段……\n\n\u3000\u3000第二段——完", formatted)
        assertEquals(11, ProseFormatter.countWords(formatted))
    }

    @Test
    fun findReplaceFindsAndReplacesAllMatches() {
        val text = "陈默看了看手表，陈默转身就走。"
        val matches = FindReplace.findAll(text, "陈默")
        assertEquals(2, matches.size)
        val (replaced, count) = FindReplace.replaceAll(text, "陈默", "沈言")
        assertEquals(2, count)
        assertEquals("沈言看了看手表，沈言转身就走。", replaced)
    }

    @Test
    fun plotDirectionsParserHandlesFencedJsonAndNumberedFallback() {
        val fenced = """
            ```json
            {"directions":[
              {"tag":"冲突推进","title":"门外敲门","summary":"房东带人来锁门。","prompt":"让房东突然敲门催租"},
              {"tag":"细节反转","title":"旧照片背面","summary":"发现写着十年前的日期。","prompt":"翻照片背面发现旧字迹"},
              {"tag":"人物张力","title":"老周沉默","summary":"老周避开眼神不肯回答。","prompt":"让老周避而不答"}
            ]}
            ```
        """.trimIndent()
        val parsed = PlotDirectionsHelper.parse(fenced)
        assertEquals(3, parsed.size)
        assertEquals("冲突推进", parsed[0].tag)
        assertEquals("旧照片背面", parsed[1].title)

        val plainFallback = "1. 突然停电，窗外传来刹车声。\n2. 手机收到匿名短信。\n3. 搭档忽然提出散伙。"
        val fallback = PlotDirectionsHelper.parse(plainFallback)
        assertEquals(3, fallback.size)
    }

    @Test
    fun ideaBootstrapParserExtractsStarterKit() {
        val raw = """
            ```json
            {
              "title": "修机铺的旧照片",
              "genre": "悬疑",
              "cast": [
                {"name":"陈默","faction":"修理铺","relations":"主角","voice":"短句，不爱多解释，习惯先看物件细节","details":"县城修手机的年轻人"}
              ],
              "rules": [
                {"name":"无超自然","details":"所有悬疑线索必须符合现实逻辑"}
              ],
              "chapters": [
                {"title":"碎屏里的底片","goal":"引出旧照片","details":"客户遗落旧机","place":"旧城修机铺","hook":"照片里出现陈默的妹妹"}
              ],
              "openings": ["陈默把热风枪放下时，屏幕裂纹底下渗出一角发黄的合影。"],
              "seeds": ["松香焊锡的焦苦味"]
            }
            ```
        """.trimIndent()
        val kit = IdeaBootstrapHelper.parse(raw, "默认", "都市", "修手机发现失踪案线索")
        assertEquals("修机铺的旧照片", kit.title)
        assertEquals("悬疑", kit.genre)
        assertEquals(1, kit.cast.size)
        assertEquals("短句，不爱多解释，习惯先看物件细节", kit.cast[0].voice)
        assertEquals(1, kit.rules.size)
        assertEquals(1, kit.chapters.size)
        assertEquals(1, kit.openings.size)
    }

    @Test
    fun streamingApiValidatesHttpsAndBuildsStreamPayload() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            StreamingApi.normalizeEndpoint("https://api.deepseek.com/v1/")
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            StreamingApi.normalizeEndpoint("https://api.openai.com/v1/chat/completions")
        )

        var rejectedHttp = false
        try {
            StreamingApi.normalizeEndpoint("http://api.example.com/v1")
        } catch (_: IllegalArgumentException) {
            rejectedHttp = true
        }
        assertTrue(rejectedHttp)

        val payload = StreamingApi.buildPayload("deepseek-chat", "sys", "usr", 1200, stream = true)
        assertTrue(payload.getBoolean("stream"))
        assertTrue(payload.getJSONObject("stream_options").getBoolean("include_usage"))
        assertEquals(1200, payload.getInt("max_tokens"))
        assertTrue(StreamingApi.friendlyHttpError(401, "").contains("密钥无效"))
        assertTrue(StreamingApi.friendlyHttpError(429, "").contains("429"))
    }

    @Test
    fun smartContextEnginePrioritizesOnStageCastByAliasAndRanksWithBm25() {
        val entries = JSONArray()
        // Add 8 characters where the 8th (beyond legacy 6-person truncation!) appears in the scene by alias.
        for (i in 1..7) {
            entries.put(
                JSONObject()
                    .put("id", "c$i")
                    .put("kind", "character")
                    .put("enabled", true)
                    .put("name", "配角$i")
                    .put("voice", "配角${i}平时慢条斯理，习惯叹气")
                    .put("details", "背景人物$i")
            )
        }
        entries.put(
            JSONObject()
                .put("id", "c8")
                .put("kind", "character")
                .put("enabled", true)
                .put("name", "沈青崖")
                .put("aliases", JSONArray().put("老沈").put("沈掌柜"))
                .put("voice", "从不说废话，句句带刺，爱用短反问")
                .put("details", "当铺老板")
        )

        val chapters = JSONArray()
            .put(JSONObject().put("title", "当铺旧账").put("text", "沈青崖在柜台后翻出青铜钥匙，提醒陈默钥匙缺口里藏着密文。"))
            .put(JSONObject().put("title", "日常过场").put("text", "这一整天都在下雨，街上行人撑着伞买菜回家，非常平淡。".repeat(20)))
            .put(JSONObject().put("title", "近期一章").put("text", "最近发生的事1"))
            .put(JSONObject().put("title", "近期二章").put("text", "最近发生的事2"))

        val threads = JSONArray()
            .put(
                JSONObject()
                    .put("id", "t1")
                    .put("name", "青铜钥匙密文")
                    .put("details", "钥匙缺口刻着三组数字")
                    .put("confirmed", true)
                    .put("stale", false)
                    .put("status", "")
                    .put("sourceChapterIndex", 0)
            )
            .put(
                JSONObject()
                    .put("id", "t2")
                    .put("name", "已解决的房租纠纷")
                    .put("details", "房东已经收回欠条")
                    .put("confirmed", true)
                    .put("stale", false)
                    .put("status", "已回收 · 第3章")
                    .put("sourceChapterIndex", 0)
            )

        val book = JSONObject()
            .put("knowledge", JSONObject().put("entries", entries))
            .put("chapters", chapters)
            .put("storyState", JSONObject().put("threads", threads))

        // Scene mentions "老沈" (alias of character #8)
        val voiceSheet = SmartContextEngine.buildSceneVoiceSheet(book, "老沈把算盘往柜台上一磕，冷笑一声。")
        assertTrue(voiceSheet.contains("★在场"))
        assertTrue(voiceSheet.contains("沈青崖"))
        assertTrue(voiceSheet.indexOf("沈青崖") < voiceSheet.indexOf("配角1"))

        // Alias query expansion connects "老沈" -> "沈青崖"
        val expanded = SmartContextEngine.expandQueryWithAliases(book, "老沈手里那把青铜钥匙")
        assertTrue(expanded.contains("沈青崖"))

        // BM25 ranks concise matching chapter #0 above bloated chapter #1
        val docs = listOf(
            "当铺旧账" to "沈青崖在柜台后翻出青铜钥匙，提醒陈默钥匙缺口里藏着密文。",
            "日常过场" to ("下雨街巷买菜回家日常。".repeat(30) + "青铜")
        )
        val hits = SmartContextEngine.bm25SearchChapters(docs, expanded, limit = 2)
        assertTrue(hits.isNotEmpty())
        assertEquals(0, hits.first().chapterIndex)

        // Smart supplement includes hanging foreshadowing ("已悬置3章") and excludes resolved ("已回收")
        val supplement = SmartContextEngine.buildSmartSupplement(book, "老沈拿出青铜钥匙")
        assertTrue(supplement.contains("青铜钥匙密文"))
        assertTrue(supplement.contains("已悬置3章"))
        assertFalse(supplement.contains("已解决的房租纠纷"))
    }

    @Test
    fun proseRadarDetectsClichesWallsFlatRhythmAndVoiceIssues() {
        val wall = "他推开厚重的铁门走进潮湿昏暗的走廊里面空气中弥漫着陈年铁锈的味道脚下的木板发出吱呀吱呀的脆响远处的楼梯口隐约传来低沉的脚步声".repeat(3)
        val draft = "他不禁微微一笑，心里五味杂陈，淡淡地说仿佛一切早有定数。\n\n$wall"
        val cast = listOf(
            CharacterModel("1", "甲", "主角", "短句居多、习惯反问、说话带冷笑", emptyList(), "", "", null, "", "active", true, "", ""),
            CharacterModel("2", "乙", "配角", "短句居多、习惯反问、说话带冷笑", emptyList(), "", "", null, "", "active", true, "", ""),
            CharacterModel("3", "丙", "路人", "", emptyList(), "", "", null, "", "active", true, "", "")
        )

        val report = ProseRadar.analyze(draft, cast)
        assertTrue(report.totalCliches >= 4) // 不禁, 微微一笑, 五味杂陈, 淡淡地, 仿佛
        assertEquals(1, report.longParagraphs.size)
        assertTrue(report.voiceAlerts.any { it.title.contains("还没填") })
        assertTrue(report.voiceAlerts.any { it.title.contains("口吻偏接近") })
    }

    @Test
    fun abVariantAndSceneBeatParsersSupportStructuredAndFallbackOutputs() {
        val abRaw = """
            <<<版本A>>>
            他没接茶杯，只把指节抵在桌沿轻轻敲了两下。
            <<<版本B>>>
            茶杯砸在青砖上裂成两半，老周猛地站起身。
        """.trimIndent()
        val pair = AbVariantHelper.parse(abRaw)
        assertNotNull(pair)
        assertTrue(pair!!.textA.contains("指节"))
        assertTrue(pair.textB.contains("青砖"))

        val fallbackAb = "版本A：第一版细腻。\n版本B：第二版激烈。"
        val pairFallback = AbVariantHelper.parse(fallbackAb)
        assertNotNull(pairFallback)
        assertTrue(pairFallback!!.textB.contains("第二版激烈"))

        val beatsJson = """
            ```json
            {"beats":[
              {"title":"茶馆试探","detail":"老周甩出旧照片试探反应"},
              {"title":"停电突袭","detail":"楼道突然断电，门外有人撬锁"}
            ]}
            ```
        """.trimIndent()
        val beats = SceneBeatHelper.parse(beatsJson)
        assertEquals(2, beats.size)
        assertEquals("茶馆试探", beats[0].title)

        val beatsFallback = "1. 先在巷口撞见旧相识。\n2. 回屋发现抽屉被人翻动过。\n3. 门缝塞进一张匿名纸条。"
        assertEquals(3, SceneBeatHelper.parse(beatsFallback).size)
    }

    @Test
    fun proseSpeakerChunksLongManuscriptsWithinLimit() {
        val longPara = "雨点密集地敲打在铁皮屋檐上。".repeat(40)
        val text = "第一段很短。\n\n$longPara\n\n尾声。"
        val chunks = ProseSpeaker.chunkForTts(text, maxChunkLen = 300)
        assertTrue(chunks.size >= 3)
        assertTrue(chunks.all { it.length <= 300 })
    }

    @Test
    fun smartDialogueAndParagraphKeysStepOutOfClosingQuotesAndDeckDrawsCleanly() {
        // Cursor sitting right before closing quote “你好|” -> tapping “” steps out past ”
        val skipOut = SmartPunctuation.insert("他说：“你好”", 6, 6, "“”")
        assertEquals("他说：“你好”", skipOut.text)
        assertEquals(7, skipOut.selectionEnd)

        // Tapping ↵对白 right before closing quote steps out and starts a new indented dialogue line
        val nextDlg = SmartPunctuation.insertNewDialogue("他说：“走吧。”", 7, 7, indent = true)
        assertEquals("他说：“走吧。”\n\n\u3000\u3000“”", nextDlg.text)
        // Cursor sits right between “ and ”
        assertEquals(nextDlg.text.length - 1, nextDlg.selectionStart)

        // Tapping ↵新段 on empty draft inserts two full-width spaces
        val firstPara = SmartPunctuation.insertNewParagraph("", 0, 0, indent = true)
        assertEquals("\u3000\u3000", firstPara.text)
        assertEquals(2, firstPara.selectionEnd)

        // Offline Inspiration Deck provides non-empty twists, actions, and sensory anchors
        val drawn = InspirationDeck.drawRandomTwists(3, seed = 42)
        assertEquals(3, drawn.size)
        assertTrue(InspirationDeck.MICRO_ACTIONS.all { it.items.size >= 5 })
        assertTrue(InspirationDeck.SENSORY_ANCHORS.all { it.items.size >= 5 })
    }
}
