package cn.moye.app

import org.json.JSONArray
import org.json.JSONObject

data class JsonFieldRule(
    val name: String,
    val expectedType: JsonValueType,
    val required: Boolean = true
)

enum class JsonValueType {
    STRING, NUMBER, BOOLEAN, OBJECT, ARRAY
}

data class JsonShape(
    val fields: List<JsonFieldRule>
) {
    fun validate(rawText: String): JsonValidationResult {
        val defenced = stripMarkdownFenceOnly(rawText)
        val obj = try {
            JSONObject(defenced)
        } catch (firstErr: Exception) {
            val extracted = extractOuterJsonObject(defenced)
            if (extracted != defenced) {
                try {
                    JSONObject(extracted)
                } catch (_: Exception) {
                    return JsonValidationResult(valid = false, json = null, error = "不是合法的 JSON 对象：${firstErr.message}")
                }
            } else {
                return JsonValidationResult(valid = false, json = null, error = "不是合法的 JSON 对象：${firstErr.message}")
            }
        }
        for (rule in fields) {
            if (!obj.has(rule.name) || obj.isNull(rule.name)) {
                if (rule.required) {
                    return JsonValidationResult(valid = false, json = null, error = "缺少必需字段「${rule.name}」")
                }
                continue
            }
            val value = obj.get(rule.name)
            val ok = when (rule.expectedType) {
                JsonValueType.STRING -> value is String
                JsonValueType.NUMBER -> value is Number
                JsonValueType.BOOLEAN -> value is Boolean
                JsonValueType.OBJECT -> value is JSONObject
                JsonValueType.ARRAY -> value is JSONArray
            }
            if (!ok) {
                return JsonValidationResult(
                    valid = false,
                    json = null,
                    error = "字段「${rule.name}」类型错误，期望 ${rule.expectedType.name}"
                )
            }
        }
        return JsonValidationResult(valid = true, json = obj, error = null)
    }

    companion object {
        fun stripMarkdownFenceOnly(raw: String): String {
            var s = raw.trim()
            if (s.startsWith("```")) {
                val firstNewLine = s.indexOf('\n')
                if (firstNewLine > 0) {
                    s = s.substring(firstNewLine + 1)
                }
                if (s.endsWith("```")) {
                    s = s.substring(0, s.length - 3)
                }
                s = s.trim()
            }
            return s
        }

        fun extractOuterJsonObject(s: String): String {
            val start = s.indexOf('{')
            val end = s.lastIndexOf('}')
            return if (start >= 0 && end > start) s.substring(start, end + 1) else s
        }

        fun stripCodeFence(raw: String): String = extractOuterJsonObject(stripMarkdownFenceOnly(raw))
    }
}

data class JsonValidationResult(
    val valid: Boolean,
    val json: JSONObject?,
    val error: String?
)

sealed interface OutputMode {
    data object Prose : OutputMode
    data class Json(val schema: JsonShape) : OutputMode
}

data class AiTaskSpec(
    val id: String,
    val title: String,
    val roleIndex: Int,
    val templateId: String,
    val output: OutputMode,
    val reasoning: ReasoningLevel = ReasoningLevel.DEFAULT,
    val outputLimit: Int = 4000
)

data class AiTaskResult(
    val spec: AiTaskSpec,
    val rawText: String,
    val validatedJson: JSONObject?,
    val jsonError: String?,
    val repairedOnce: Boolean,
    val endpoint: ModelEndpoint,
    val streamResult: StreamingApi.StreamResult,
    val attempts: List<RouteAttemptRecord>,
    val switchedFrom: String?
)

/**
 * Built-in catalog for Phase 1 sample tasks (01_第1期_AI任务引擎与模型路由.md §4.3).
 */
object AiTaskCatalog {
    val CHAPTER_CONTINUE = AiTaskSpec(
        id = "chapter.continue",
        title = "续写",
        roleIndex = 3,
        templateId = "chapter.continue",
        output = OutputMode.Prose,
        reasoning = ReasoningLevel.DEFAULT,
        outputLimit = 4000
    )

    val TEXT_POLISH = AiTaskSpec(
        id = "text.polish",
        title = "局部润色",
        roleIndex = 3,
        templateId = "text.polish",
        output = OutputMode.Prose,
        reasoning = ReasoningLevel.DEFAULT,
        outputLimit = 3000
    )

    val FACT_EXTRACT = AiTaskSpec(
        id = "fact.extract",
        title = "提取事实与伏笔",
        roleIndex = 2,
        templateId = "fact.extract",
        output = OutputMode.Json(
            JsonShape(
                listOf(
                    JsonFieldRule("summary", JsonValueType.STRING, required = true),
                    JsonFieldRule("facts", JsonValueType.ARRAY, required = true),
                    JsonFieldRule("foreshadows", JsonValueType.ARRAY, required = false)
                )
            )
        ),
        reasoning = ReasoningLevel.NONE,
        outputLimit = 2500
    )

    val CHAPTER_CRITIQUE = AiTaskSpec(
        id = "chapter.critique",
        title = "审稿编辑评阅",
        roleIndex = 4,
        templateId = "chapter.critique",
        output = OutputMode.Json(
            JsonShape(
                listOf(
                    JsonFieldRule("issues", JsonValueType.ARRAY, required = true)
                )
            )
        ),
        reasoning = ReasoningLevel.HIGH,
        outputLimit = 3000
    )

    val PLAN_ROLL_NEXT_3 = AiTaskSpec(
        id = "plan.rollNext3",
        title = "滚动规划未来 3 章",
        roleIndex = 1,
        templateId = "plan.rollNext3",
        output = OutputMode.Json(
            JsonShape(
                listOf(
                    JsonFieldRule("chapters", JsonValueType.ARRAY, required = true)
                )
            )
        ),
        reasoning = ReasoningLevel.MEDIUM,
        outputLimit = 3500
    )

    val LEDGER_EXTRACT = AiTaskSpec(
        id = "ledger.extract",
        title = "提取本章账本变化",
        roleIndex = 2,
        templateId = "ledger.extract",
        output = OutputMode.Json(
            JsonShape(
                listOf(
                    JsonFieldRule("changes", JsonValueType.ARRAY, required = true),
                    JsonFieldRule("newEntities", JsonValueType.ARRAY, required = false)
                )
            )
        ),
        reasoning = ReasoningLevel.NONE,
        outputLimit = 2500
    )

    val DIRECTOR_CARDS = AiTaskSpec(
        id = "director.cards",
        title = "导演模式剧情卡",
        roleIndex = 1,
        templateId = "director.cards",
        output = OutputMode.Json(
            JsonShape(
                listOf(
                    JsonFieldRule("cards", JsonValueType.ARRAY, required = true)
                )
            )
        ),
        reasoning = ReasoningLevel.MEDIUM,
        outputLimit = 2000
    )

    val DIRECTOR_WRITE = AiTaskSpec(
        id = "director.write",
        title = "导演模式起草",
        roleIndex = 3,
        templateId = "director.write",
        output = OutputMode.Prose,
        reasoning = ReasoningLevel.DEFAULT,
        outputLimit = 2200
    )

    val BENCHMARK_BEATS = AiTaskSpec(
        id = "benchmark.beats",
        title = "对标书拆节奏表",
        roleIndex = 4,
        templateId = "benchmark.beats",
        output = OutputMode.Json(
            JsonShape(
                listOf(
                    JsonFieldRule("chapters", JsonValueType.ARRAY, required = true)
                )
            )
        ),
        reasoning = ReasoningLevel.MEDIUM,
        outputLimit = 3500
    )

    val BENCHMARK_MAP = AiTaskSpec(
        id = "benchmark.map",
        title = "映射节奏为细纲骨架",
        roleIndex = 1,
        templateId = "benchmark.map",
        output = OutputMode.Json(
            JsonShape(
                listOf(
                    JsonFieldRule("chapters", JsonValueType.ARRAY, required = true)
                )
            )
        ),
        reasoning = ReasoningLevel.MEDIUM,
        outputLimit = 6000
    )

    val MARKET_TOPICS = AiTaskSpec(
        id = "market.topics",
        title = "榜单选题归纳",
        roleIndex = 0,
        templateId = "market.topics",
        output = OutputMode.Json(
            JsonShape(
                listOf(
                    JsonFieldRule("topics", JsonValueType.ARRAY, required = true)
                )
            )
        ),
        reasoning = ReasoningLevel.MEDIUM,
        outputLimit = 2500
    )

    val DATA_DIAGNOSE = AiTaskSpec(
        id = "data.diagnose",
        title = "读者留存与流失诊断",
        roleIndex = 4,
        templateId = "data.diagnose",
        output = OutputMode.Prose,
        reasoning = ReasoningLevel.HIGH,
        outputLimit = 2500
    )
}

/**
 * Unified AI Task Runner implementing Redline 6:
 * - Renders prompts via PromptTemplateStore
 * - Executes via ModelRouter (visible failover + usage tracking + reasoning effort)
 * - For OutputMode.Json: validates locally; on failure performs at most ONE visible repair request;
 *   if still invalid, returns rawText + jsonError so UI can show it to the user (never silently drops).
 */
class AiTaskRunner(
    private val router: ModelRouter,
    private val templates: PromptTemplateStore
) {
    fun run(
        spec: AiTaskSpec,
        candidates: List<ModelEndpoint>,
        autoSwitch: Boolean,
        templateValues: Map<String, String>,
        prepareAttempt: ((ModelEndpoint, String, String, Int) -> PreparedAttemptPrompt)? = null,
        onAttemptStart: (ModelEndpoint) -> Unit = {},
        onAttemptFinish: (ModelEndpoint, StreamingApi.StreamResult?, Throwable?) -> Unit = { _, _, _ -> },
        onNotice: (String) -> Unit = {},
        onReasoningProgress: (Int) -> Unit = {},
        onDelta: (piece: String, full: String) -> Unit
    ): AiTaskResult {
        val (systemPrompt, userPrompt) = templates.render(spec.templateId, templateValues)
        val isJson = spec.output is OutputMode.Json

        val firstPass = router.execute(
            candidates = candidates,
            autoSwitch = autoSwitch,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            outputLimit = spec.outputLimit,
            reasoningLevel = spec.reasoning,
            jsonMode = isJson,
            prepareAttempt = if (prepareAttempt != null) {
                { ep -> prepareAttempt(ep, systemPrompt, userPrompt, spec.outputLimit) }
            } else null,
            onAttemptStart = onAttemptStart,
            onAttemptFinish = onAttemptFinish,
            onNotice = onNotice,
            onReasoningProgress = onReasoningProgress,
            onDelta = onDelta
        )

        if (spec.output !is OutputMode.Json || firstPass.result.cancelled) {
            return AiTaskResult(
                spec = spec,
                rawText = firstPass.result.text,
                validatedJson = null,
                jsonError = null,
                repairedOnce = false,
                endpoint = firstPass.endpoint,
                streamResult = firstPass.result,
                attempts = firstPass.attempts,
                switchedFrom = firstPass.switchedFrom
            )
        }

        val check1 = spec.output.schema.validate(firstPass.result.text)
        if (check1.valid) {
            return AiTaskResult(
                spec = spec,
                rawText = firstPass.result.text,
                validatedJson = check1.json,
                jsonError = null,
                repairedOnce = false,
                endpoint = firstPass.endpoint,
                streamResult = firstPass.result,
                attempts = firstPass.attempts,
                switchedFrom = firstPass.switchedFrom
            )
        }

        // Redline 6: At most ONE visible repair request.
        onNotice("结构化输出格式校验未通过（${check1.error}），正在发起一次自动格式修复…")
        val repairUserPrompt = buildString {
            append("上次输出不是合法的 JSON（原因：").append(check1.error).append("）。\n")
            append("请仅输出修正后的纯 JSON 对象，不要包含任何解释或 Markdown 代码块标记。\n\n")
            append("【上次原始输出】\n")
            append(firstPass.result.text.take(6000))
        }

        val repairPass = try {
            router.execute(
                candidates = listOf(firstPass.endpoint),
                autoSwitch = false,
                systemPrompt = systemPrompt,
                userPrompt = repairUserPrompt,
                outputLimit = spec.outputLimit,
                reasoningLevel = ReasoningLevel.NONE,
                jsonMode = true,
                prepareAttempt = if (prepareAttempt != null) {
                    { ep -> prepareAttempt(ep, systemPrompt, repairUserPrompt, spec.outputLimit) }
                } else null,
                onAttemptStart = onAttemptStart,
                onAttemptFinish = onAttemptFinish,
                onNotice = onNotice,
                onDelta = { _, _ -> }
            )
        } catch (e: Exception) {
            return AiTaskResult(
                spec = spec,
                rawText = firstPass.result.text,
                validatedJson = null,
                jsonError = "JSON 校验失败且修复请求出错：${e.message}",
                repairedOnce = true,
                endpoint = firstPass.endpoint,
                streamResult = firstPass.result,
                attempts = firstPass.attempts,
                switchedFrom = firstPass.switchedFrom
            )
        }

        val check2 = spec.output.schema.validate(repairPass.result.text)
        return if (check2.valid) {
            AiTaskResult(
                spec = spec,
                rawText = repairPass.result.text,
                validatedJson = check2.json,
                jsonError = null,
                repairedOnce = true,
                endpoint = repairPass.endpoint,
                streamResult = repairPass.result,
                attempts = firstPass.attempts + repairPass.attempts,
                switchedFrom = firstPass.switchedFrom
            )
        } else {
            AiTaskResult(
                spec = spec,
                rawText = firstPass.result.text,
                validatedJson = null,
                jsonError = "修复后仍未通过校验：${check2.error}",
                repairedOnce = true,
                endpoint = firstPass.endpoint,
                streamResult = firstPass.result,
                attempts = firstPass.attempts + repairPass.attempts,
                switchedFrom = firstPass.switchedFrom
            )
        }
    }
}

/**
 * Schema adapters bridging prompt_pack.json's LLM-friendly structured outputs
 * with Moye's strict Java domain validators (StoryState, PlanTree) and UI sheets.
 */
object TemplatedTaskAdapters {

    private val ALLOWED_FACT_KINDS = setOf("character", "place", "rule", "item", "event", "thread")

    fun formatCritiqueIssues(validatedJson: JSONObject?, rawText: String, jsonError: String? = null): String {
        if (validatedJson == null) {
            val cleanRaw = rawText.trim()
            if (cleanRaw.isEmpty()) return jsonError ?: "审稿未返回有效意见"
            return if (!jsonError.isNullOrBlank()) {
                "⚠️ 结构化审稿格式未完全对齐，以下展示审稿原文：\n\n$cleanRaw"
            } else {
                cleanRaw
            }
        }
        val arr = validatedJson.optJSONArray("issues") ?: JSONArray()
        if (arr.length() == 0) {
            return "✅ 本章连续性、知情边界与叙事节奏良好，未检出明显硬伤或重复拖沓。"
        }
        val hardList = mutableListOf<JSONObject>()
        val softList = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (item.optString("level").equals("hard", ignoreCase = true)) {
                hardList += item
            } else {
                softList += item
            }
        }
        return buildString {
            if (hardList.isNotEmpty()) {
                append("【🔴 硬性矛盾与设定越界（").append(hardList.size).append(" 处）】\n")
                hardList.forEachIndexed { idx, obj ->
                    appendIssueLine(idx + 1, obj)
                }
                if (softList.isNotEmpty()) append("\n")
            }
            if (softList.isNotEmpty()) {
                append("【🟡 节奏与文笔打磨建议（").append(softList.size).append(" 处）】\n")
                softList.forEachIndexed { idx, obj ->
                    appendIssueLine(idx + 1, obj)
                }
            }
        }.trim()
    }

    private fun StringBuilder.appendIssueLine(num: Int, obj: JSONObject) {
        val quote = obj.optString("quote").trim()
        val problem = obj.optString("problem").trim()
        val suggestion = obj.optString("suggestion").trim()
        append(num).append(". ")
        if (problem.isNotEmpty()) append(problem) else append("待优化细节")
        if (quote.isNotEmpty()) append("\n   原文：「").append(quote).append("」")
        if (suggestion.isNotEmpty()) append("\n   建议：").append(suggestion)
        append("\n")
    }

    /**
     * Extracts (summary, storyStateCandidatesJson) from `fact.extract` JSON output.
     * Filters/repairs `sourceQuote` against `chapterText` so `StoryState.addCandidates` never rejects the whole batch
     * due to a single slightly misquoted item.
     */
    fun adaptFactExtractToStoryState(
        chapterId: String,
        chapterText: String,
        validatedJson: JSONObject?
    ): Pair<String, String?> {
        if (validatedJson == null) return "" to null
        val summary = validatedJson.optString("summary").trim()
        val stagedFacts = JSONArray()

        val factsArr = validatedJson.optJSONArray("facts")
        if (factsArr != null) {
            for (i in 0 until factsArr.length()) {
                val item = factsArr.optJSONObject(i) ?: continue
                // Compatible with both prompt_pack.json {entity, statement, evidence} and legacy {kind, name, details, sourceQuote}
                val rawKind = item.optString("kind").trim().lowercase()
                val kind = if (rawKind in ALLOWED_FACT_KINDS) rawKind else "event"
                val name = item.optString("name").ifBlank { item.optString("entity") }.ifBlank { item.optString("title") }.trim()
                val details = item.optString("details").ifBlank { item.optString("statement") }.trim()
                val rawQuote = item.optString("sourceQuote").ifBlank { item.optString("evidence") }.trim()
                val validQuote = matchExactQuoteInChapter(chapterText, rawQuote)
                if (name.isEmpty() || details.isEmpty() || validQuote == null) continue

                val out = JSONObject()
                    .put("kind", kind)
                    .put("name", name.take(80))
                    .put("details", details.take(2000))
                    .put("sourceChapterId", chapterId)
                    .put("sourceQuote", validQuote)
                val loc = item.optString("location").trim()
                if (loc.isNotEmpty()) out.put("location", loc.take(120))
                val status = item.optString("status").trim()
                if (status.isNotEmpty()) out.put("status", status.take(120))
                stagedFacts.put(out)
                if (stagedFacts.length() >= 55) break
            }
        }

        val foreArr = validatedJson.optJSONArray("foreshadows")
        if (foreArr != null && stagedFacts.length() < 55) {
            for (i in 0 until foreArr.length()) {
                val item = foreArr.optJSONObject(i) ?: continue
                val title = item.optString("title").ifBlank { item.optString("name") }.trim()
                val detail = item.optString("detail").ifBlank { item.optString("details") }.trim()
                val statusRaw = item.optString("status").trim()
                val rawQuote = item.optString("evidence").ifBlank { item.optString("sourceQuote") }.trim()
                val validQuote = matchExactQuoteInChapter(chapterText, rawQuote)
                if (title.isEmpty() || detail.isEmpty() || validQuote == null) continue

                val out = JSONObject()
                    .put("kind", "thread")
                    .put("name", title.take(80))
                    .put("details", detail.take(2000))
                    .put("status", if (statusRaw.contains("已回收")) "已回收" else "埋设中")
                    .put("sourceChapterId", chapterId)
                    .put("sourceQuote", validQuote)
                stagedFacts.put(out)
                if (stagedFacts.length() >= 55) break
            }
        }

        val candidatesJson = if (stagedFacts.length() > 0) {
            JSONObject().put("facts", stagedFacts).toString()
        } else {
            null
        }
        return summary to candidatesJson
    }

    internal fun matchExactQuoteInChapter(chapterText: String, rawQuote: String): String? {
        if (rawQuote.isBlank() || chapterText.isBlank()) return null
        if (chapterText.contains(rawQuote)) return rawQuote
        val stripped = rawQuote.trim('"', '“', '”', '「', '」', '『', '』', '\'', ' ', '\n', '\r')
        if (stripped.length >= 4 && chapterText.contains(stripped)) return stripped
        // If LLM joined two clauses with "...", try matching the longest contiguous clause (>= 6 chars).
        val parts = stripped.split(Regex("(?:…+|\\.{2,}|\\s+)"))
            .map { it.trim() }
            .filter { it.length >= 6 }
            .sortedByDescending { it.length }
        return parts.firstOrNull { chapterText.contains(it) }
    }

    /**
     * Converts flat `{"chapters": [...]}` from `plan.rollNext3` into the strict 4-level
     * `{"nodes": [volume, arc, chapter, scene...]}` structure required by `PlanTree.mergeUpcoming`.
     */
    fun adaptRolledChaptersToPlanNodes(
        startChapterNumber: Int,
        count: Int = 3,
        parentVolumeNode: JSONObject? = null,
        parentArcNode: JSONObject? = null,
        validatedJson: JSONObject?,
        adaptiveCount: Boolean = false
    ): String {
        if (validatedJson == null) {
            throw IllegalArgumentException("模型未返回合法的细纲 JSON，请重试或检查提示词模板")
        }
        if (validatedJson.optJSONArray("nodes") != null) {
            return validatedJson.toString()
        }
        val chaptersArr = validatedJson.optJSONArray("chapters")
            ?: throw IllegalArgumentException("细纲 JSON 缺少 chapters 数组")
        if (chaptersArr.length() == 0) {
            throw IllegalArgumentException("细纲 chapters 数组为空")
        }
        val effectiveCount = if (adaptiveCount) {
            chaptersArr.length().coerceIn(1, 30)
        } else {
            if (chaptersArr.length() < count) {
                throw IllegalArgumentException("模型仅返回了 ${chaptersArr.length()} 章细纲（需要连续 $count 章）")
            }
            count
        }

        val nodes = JSONArray()
        val volNode = if (parentVolumeNode != null && !parentVolumeNode.optBoolean("stale", false)) {
            JSONObject(parentVolumeNode.toString()).put("parentId", "")
        } else {
            JSONObject()
                .put("id", "vol-roll-$startChapterNumber")
                .put("parentId", "")
                .put("kind", "volume")
                .put("title", parentVolumeNode?.optString("title")?.takeIf { it.isNotBlank() } ?: "当前分卷")
                .put("goal", parentVolumeNode?.optString("goal").orEmpty())
        }
        val volId = volNode.getString("id")
        nodes.put(volNode)

        val arcNode = if (parentArcNode != null &&
            !parentArcNode.optBoolean("stale", false) &&
            parentArcNode.optString("parentId") == volId
        ) {
            JSONObject(parentArcNode.toString())
        } else {
            JSONObject()
                .put("id", "arc-roll-$startChapterNumber")
                .put("parentId", volId)
                .put("kind", "arc")
                .put("title", parentArcNode?.optString("title")?.takeIf { it.isNotBlank() } ?: "近期剧情推进")
                .put("goal", parentArcNode?.optString("goal").orEmpty())
        }
        val arcId = arcNode.getString("id")
        nodes.put(arcNode)

        for (i in 0 until effectiveCount) {
            val ch = chaptersArr.optJSONObject(i)
                ?: throw IllegalArgumentException("第 ${i + 1} 章细纲项格式无效")
            val chapNum = startChapterNumber + i
            val chapId = "ch-roll-$chapNum"
            val title = ch.optString("title").trim().ifEmpty { "推进章节" }
            val goal = ch.optString("goal").trim()
            val conflict = ch.optString("conflict").trim()
            val hook = ch.optString("hook").trim()
            val foreshadow = ch.optString("foreshadow").trim()
            val forbidReveal = ch.optString("forbidReveal").trim()

            val combinedHook = listOf(hook, if (foreshadow.isNotEmpty()) "伏笔：$foreshadow" else "")
                .filter { it.isNotEmpty() }
                .joinToString("；")

            val chNode = JSONObject()
                .put("id", chapId)
                .put("parentId", arcId)
                .put("kind", "chapter")
                .put("chapterNumber", chapNum)
                .put("title", title)
                .put("goal", goal)
                .put("details", conflict)
                .put("hook", combinedHook)
                .put("avoid", forbidReveal)
                .put("targetWords", ch.optInt("targetWords", 2400).coerceIn(500, 20000))
            nodes.put(chNode)

            val beatsArr = ch.optJSONArray("beats")
            var sceneAdded = 0
            if (beatsArr != null) {
                for (bIdx in 0 until beatsArr.length()) {
                    val beatItem = beatsArr.opt(bIdx)
                    val (sTitle, sDetails) = when (beatItem) {
                        is JSONObject -> {
                            val t = beatItem.optString("title").trim().ifEmpty { "节拍 ${bIdx + 1}" }
                            val d = beatItem.optString("detail", beatItem.optString("details")).trim()
                            t to d
                        }
                        is String -> {
                            val clean = beatItem.trim()
                            if (clean.isEmpty()) continue
                            val colonIdx = clean.indexOfFirst { it == '：' || it == ':' }
                            if (colonIdx in 1..18) {
                                clean.substring(0, colonIdx).trim() to clean.substring(colonIdx + 1).trim()
                            } else {
                                clean.take(24) to clean
                            }
                        }
                        else -> continue
                    }
                    nodes.put(
                        JSONObject()
                            .put("id", "$chapId-sc-${bIdx + 1}")
                            .put("parentId", chapId)
                            .put("kind", "scene")
                            .put("title", sTitle.ifEmpty { "节拍 ${bIdx + 1}" })
                            .put("goal", sDetails)
                            .put("details", sDetails)
                    )
                    sceneAdded++
                }
            }
            if (sceneAdded == 0) {
                val fallbackScene = goal.ifEmpty { conflict.ifEmpty { title } }
                nodes.put(
                    JSONObject()
                        .put("id", "$chapId-sc-1")
                        .put("parentId", chapId)
                        .put("kind", "scene")
                        .put("title", "核心场景")
                        .put("goal", fallbackScene)
                        .put("details", fallbackScene)
                )
            }
        }
        return JSONObject().put("nodes", nodes).toString()
    }
}
