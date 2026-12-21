package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PromptAndTaskEngineTest {

    private val builtInJson = """
        {
          "packVersion": 1,
          "templates": {
            "chapter.critique": {
              "version": 1,
              "system": "你是审稿编辑",
              "user": "设定：{{book.bible}}\n正文：{{input.chapterText}}",
              "placeholders": ["book.bible", "input.chapterText"]
            }
          }
        }
    """.trimIndent()

    @Test
    fun rendersTemplateAndOverrideTakesPrecedenceAndResetsCleanly() {
        var overrideStorage = ""
        val store = PromptTemplateStore(
            loadBuiltInJson = { builtInJson },
            readOverridesJson = { overrideStorage },
            writeOverridesJson = { overrideStorage = it }
        )

        val (sys1, usr1) = store.render(
            "chapter.critique",
            mapOf("book.bible" to "修仙世界", "input.chapterText" to "第一章内容")
        )
        assertEquals("你是审稿编辑", sys1)
        assertTrue(usr1.contains("修仙世界"))
        assertTrue(usr1.contains("第一章内容"))

        val overridePack = """
            {
              "packVersion": 2,
              "templates": {
                "chapter.critique": {
                  "version": 2,
                  "system": "你是毒舌审稿编辑",
                  "user": "B={{book.bible}} T={{input.chapterText}}",
                  "placeholders": ["book.bible", "input.chapterText"]
                }
              }
            }
        """.trimIndent()
        val importedCount = store.importOverridePack(overridePack)
        assertEquals(1, importedCount)
        assertTrue(store.status().overriddenIds.contains("chapter.critique"))

        val (sys2, usr2) = store.render(
            "chapter.critique",
            mapOf("book.bible" to "都市", "input.chapterText" to "正文")
        )
        assertEquals("你是毒舌审稿编辑", sys2)
        assertEquals("B=都市 T=正文", usr2)

        assertTrue(store.resetTemplate("chapter.critique"))
        assertTrue(store.status().overriddenIds.isEmpty())
        assertEquals("你是审稿编辑", store.getTemplate("chapter.critique")?.system)
    }

    @Test
    fun rejectsUndeclaredPlaceholderOnImport() {
        var overrideStorage = ""
        val store = PromptTemplateStore(
            loadBuiltInJson = { builtInJson },
            readOverridesJson = { overrideStorage },
            writeOverridesJson = { overrideStorage = it }
        )

        val badPack = """
            {
              "packVersion": 1,
              "templates": {
                "chapter.critique": {
                  "version": 2,
                  "system": "审稿",
                  "user": "{{book.bible}} {{input.chapterText}} {{secret.unknown}}",
                  "placeholders": ["book.bible", "input.chapterText"]
                }
              }
            }
        """.trimIndent()

        try {
            store.importOverridePack(badPack)
            fail("Expected IllegalArgumentException for undeclared placeholder")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message.orEmpty().contains("secret.unknown"))
            assertEquals("", overrideStorage)
        }
    }

    @Test
    fun jsonShapeValidatesAndRepairsAtMostOnce() {
        var callCount = 0
        val fakeFactory: () -> StreamClient = {
            object : StreamClient {
                override var partialText: String = ""
                override fun cancel() {}
                override fun streamComplete(
                    baseUrl: String,
                    apiKey: String,
                    model: String,
                    systemPrompt: String,
                    userPrompt: String,
                    outputLimit: Int,
                    reasoningEffort: String?,
                    jsonMode: Boolean,
                    onDelta: (String, String) -> Unit
                ): StreamingApi.StreamResult {
                    callCount++
                    val out = if (callCount == 1) {
                        "不好意思，忘记输出JSON了"
                    } else {
                        """{"issues":[{"level":"hard","quote":"王长老走了进来","problem":"死者出场","suggestion":"删除或改为回忆"}]}"""
                    }
                    partialText = out
                    onDelta(out, out)
                    return StreamingApi.StreamResult(out, false, "stop", "id-$callCount", 10, 20, 30, 50L, true)
                }
            }
        }

        val store = PromptTemplateStore({ builtInJson }, { "" }, {})
        val runner = AiTaskRunner(ModelRouter(clientFactory = fakeFactory), store)
        val notices = mutableListOf<String>()

        val result = runner.run(
            spec = AiTaskCatalog.CHAPTER_CRITIQUE,
            candidates = listOf(ModelEndpoint(MoyeRepository.DEFAULT_GEMINI_URL, "k", "gemini-3.6-flash")),
            autoSwitch = true,
            templateValues = mapOf("book.bible" to "设定", "input.chapterText" to "王长老走了进来"),
            onNotice = { notices += it },
            onDelta = { _, _ -> }
        )

        assertEquals(2, callCount)
        assertTrue(result.repairedOnce)
        assertNotNull(result.validatedJson)
        assertNull(result.jsonError)
        assertEquals(1, result.validatedJson!!.getJSONArray("issues").length())
        assertTrue(notices.any { it.contains("修复") })
    }

    @Test
    fun jsonRepairFailurePreservesRawTextWithoutSilentDrop() {
        var callCount = 0
        val fakeFactory: () -> StreamClient = {
            object : StreamClient {
                override var partialText: String = ""
                override fun cancel() {}
                override fun streamComplete(
                    baseUrl: String,
                    apiKey: String,
                    model: String,
                    systemPrompt: String,
                    userPrompt: String,
                    outputLimit: Int,
                    reasoningEffort: String?,
                    jsonMode: Boolean,
                    onDelta: (String, String) -> Unit
                ): StreamingApi.StreamResult {
                    callCount++
                    val out = if (callCount == 1) "原始自由文本审稿意见" else "还是不是JSON"
                    partialText = out
                    onDelta(out, out)
                    return StreamingApi.StreamResult(out, false, "stop", "id-$callCount", 10, 20, 30, 50L, true)
                }
            }
        }

        val store = PromptTemplateStore({ builtInJson }, { "" }, {})
        val runner = AiTaskRunner(ModelRouter(clientFactory = fakeFactory), store)

        val result = runner.run(
            spec = AiTaskCatalog.CHAPTER_CRITIQUE,
            candidates = listOf(ModelEndpoint(MoyeRepository.DEFAULT_GEMINI_URL, "k", "gemini-3.6-flash")),
            autoSwitch = true,
            templateValues = mapOf("book.bible" to "设定", "input.chapterText" to "正文"),
            onDelta = { _, _ -> }
        )

        assertEquals(2, callCount)
        assertTrue(result.repairedOnce)
        assertNull(result.validatedJson)
        assertNotNull(result.jsonError)
        assertEquals("原始自由文本审稿意见", result.rawText)
    }

    @Test
    fun jsonShapeDetectsMissingRequiredFieldAndWrongType() {
        val shape = JsonShape(
            listOf(
                JsonFieldRule("issues", JsonValueType.ARRAY, required = true)
            )
        )
        val missing = shape.validate("{}")
        assertFalse(missing.valid)
        assertTrue(missing.error.orEmpty().contains("issues"))

        val wrongType = shape.validate("""{"issues":"not-an-array"}""")
        assertFalse(wrongType.valid)
        assertTrue(wrongType.error.orEmpty().contains("类型错误"))

        val fenced = shape.validate("```json\n{\"issues\":[]}\n```")
        assertTrue(fenced.valid)
    }

    @Test
    fun builtInAssetPromptPackPassesValidationAndAdaptersBridgeJavaDomainSchemas() {
        val candidates = listOf(
            java.io.File("src/main/assets/prompts/prompt_pack.json"),
            java.io.File("app/src/main/assets/prompts/prompt_pack.json")
        )
        val assetFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected prompt_pack.json in assets", assetFile)
        val rawAsset = assetFile!!.readText(Charsets.UTF_8)
        val (_, parsedTemplates) = PromptTemplateStore.parsePack(rawAsset, isOverride = false)
        assertTrue(parsedTemplates.size >= 6)
        assertTrue(parsedTemplates.containsKey("ledger.extract"))
        for ((_, tpl) in parsedTemplates) {
            PromptTemplateStore.validateTemplate(tpl, tpl.placeholders.toSet())
        }

        // 1. Verify fact.extract adapter -> StoryState.addCandidates compatibility
        val chapterText = "林凡推开青铜古门，拾起地上温润的血玉佩，苏瑶却在门外毫不知情。"
        val book = org.json.JSONObject()
            .put("id", "b1")
            .put("title", "测试书")
            .put(
                "chapters",
                org.json.JSONArray().put(
                    org.json.JSONObject()
                        .put("id", "ch-1")
                        .put("title", "第一章")
                        .put("text", chapterText)
                )
            )
        val modelFactJson = org.json.JSONObject(
            """
            {
              "summary": "林凡推门拾得血玉佩，苏瑶在门外不知情。",
              "facts": [
                {"entity": "血玉佩", "statement": "林凡拾起血玉佩", "evidence": "「拾起地上温润的血玉佩」"},
                {"entity": "捏造项", "statement": "不存在的内容", "evidence": "原文根本没有这句话"}
              ],
              "foreshadows": [
                {"title": "血玉佩来历", "detail": "青铜古门内的神秘玉佩", "status": "未回收", "evidence": "推开青铜古门"}
              ]
            }
            """.trimIndent()
        )
        val (sum, candidatesJson) = TemplatedTaskAdapters.adaptFactExtractToStoryState("ch-1", chapterText, modelFactJson)
        assertEquals("林凡推门拾得血玉佩，苏瑶在门外不知情。", sum)
        assertNotNull(candidatesJson)
        val addedCount = StoryState.addCandidates(book, 0, candidatesJson!!)
        assertEquals(2, addedCount)

        // 2. Verify plan.rollNext3 adapter -> PlanTree.parse & PlanTree.mergedUpcoming compatibility
        val modelPlanJson = org.json.JSONObject(
            """
            {
              "chapters": [
                {"offset": 1, "title": "暗流涌动", "goal": "试探玉佩秘密", "conflict": "执事盘问", "beats": ["回房滴血：玉佩生出异象", "执事敲门盘查"], "hook": "门外竟站着内门长老", "foreshadow": "玉佩器灵", "forbidReveal": "长老真实身份"},
                {"offset": 2, "title": "后山夜探", "goal": "寻找灵药", "conflict": "妖兽守卫", "beats": ["潜入后山", "智取灵草"], "hook": "洞底传出锁链声", "foreshadow": "", "forbidReveal": ""},
                {"offset": 3, "title": "比试惊变", "goal": "外门小比立威", "conflict": "宿敌偷袭", "beats": ["上台迎战", "一剑破敌"], "hook": "宗主亲自传召", "foreshadow": "", "forbidReveal": ""}
              ]
            }
            """.trimIndent()
        )
        val nodesJson = TemplatedTaskAdapters.adaptRolledChaptersToPlanNodes(
            startChapterNumber = 2,
            count = 3,
            validatedJson = modelPlanJson
        )
        val proposedNodes = PlanTree.parse(nodesJson)
        val mergedNodes = PlanTree.mergedUpcoming(book, proposedNodes, 3)
        assertTrue(mergedNodes.length() >= 8)

        // 3. Verify chapter.critique formatter & Redline 6 fallback
        val critiqueJson = org.json.JSONObject(
            """{"issues":[{"level":"hard","quote":"苏瑶掏出血玉佩","problem":"物品错位","suggestion":"血玉佩在林凡手中"}]}"""
        )
        val formatted = TemplatedTaskAdapters.formatCritiqueIssues(critiqueJson, "", null)
        assertTrue(formatted.contains("硬性矛盾"))
        assertTrue(formatted.contains("物品错位"))
        val fallback = TemplatedTaskAdapters.formatCritiqueIssues(null, "自由文本审稿原文", "JSON parse error")
        assertTrue(fallback.contains("自由文本审稿原文"))
    }
}
