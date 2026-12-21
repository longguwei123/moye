package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.time.Instant

class ModelRoutingAndUsageTest {

    private class FakeStreamClient(
        private val handler: (model: String, reasoningEffort: String?, jsonMode: Boolean, onDelta: (String, String) -> Unit) -> StreamingApi.StreamResult
    ) : StreamClient {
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
            onDelta: (chunk: String, accumulated: String) -> Unit
        ): StreamingApi.StreamResult {
            return handler(model, reasoningEffort, jsonMode) { piece, acc ->
                partialText = acc
                onDelta(piece, acc)
            }
        }
    }

    private fun ep(model: String, url: String = MoyeRepository.DEFAULT_GEMINI_URL): ModelEndpoint =
        ModelEndpoint(url = url, apiKey = "test-key", model = model)

    @Test
    fun switchesOn429BeforeFirstTokenAndEmitsNotice() {
        val notices = mutableListOf<String>()
        val started = mutableListOf<String>()
        val cooldowns = ModelCooldownTracker { 1_000_000L }
        val router = ModelRouter(
            clientFactory = {
                FakeStreamClient { model, _, _, onDelta ->
                    if (model == "gemini-3.6-flash") {
                        throw ApiHttpException(429, "RESOURCE_EXHAUSTED", retryAfterSec = 30L)
                    }
                    onDelta("你好", "你好")
                    StreamingApi.StreamResult("你好", false, "stop", "req-2", 10, 5, 15, 100L, true)
                }
            },
            cooldowns = cooldowns,
            clock = { 1_000_000L }
        )

        val res = router.execute(
            candidates = listOf(ep("gemini-3.6-flash"), ep("gemini-3.5-flash")),
            autoSwitch = true,
            systemPrompt = "sys",
            userPrompt = "usr",
            outputLimit = 1000,
            onAttemptStart = { started += it.model },
            onNotice = { notices += it },
            onDelta = { _, _ -> }
        )

        assertEquals("gemini-3.5-flash", res.endpoint.model)
        assertEquals("gemini-3.6-flash", res.switchedFrom)
        assertEquals(listOf("gemini-3.6-flash", "gemini-3.5-flash"), started)
        assertTrue(notices.any { it.contains("3.6-flash") && it.contains("3.5-flash") })
        assertTrue(cooldowns.isCoolingDown(ep("gemini-3.6-flash"), 1_000_000L))
        assertEquals(30L, cooldowns.remainingSeconds(ep("gemini-3.6-flash"), 1_000_000L))
    }

    @Test
    fun doesNotSwitchOn401AuthError() {
        val started = mutableListOf<String>()
        val router = ModelRouter(
            clientFactory = {
                FakeStreamClient { _, _, _, _ ->
                    throw ApiHttpException(401, "Invalid API key")
                }
            }
        )

        try {
            router.execute(
                candidates = listOf(ep("gemini-3.6-flash"), ep("gemini-3.5-flash")),
                autoSwitch = true,
                systemPrompt = "sys",
                userPrompt = "usr",
                outputLimit = 1000,
                onAttemptStart = { started += it.model },
                onDelta = { _, _ -> }
            )
            fail("Expected ApiHttpException")
        } catch (e: ApiHttpException) {
            assertEquals(401, e.code)
            assertEquals(listOf("gemini-3.6-flash"), started)
        }
    }

    @Test
    fun doesNotSwitchAfterFirstTokenReceivedOnTimeout() {
        val started = mutableListOf<String>()
        val router = ModelRouter(
            clientFactory = {
                FakeStreamClient { _, _, _, onDelta ->
                    onDelta("已经写了一半", "已经写了一半")
                    throw ApiTimeoutException(beforeFirstToken = false, message = "中途超时")
                }
            }
        )

        try {
            router.execute(
                candidates = listOf(ep("gemini-3.6-flash"), ep("gemini-3.5-flash")),
                autoSwitch = true,
                systemPrompt = "sys",
                userPrompt = "usr",
                outputLimit = 1000,
                onAttemptStart = { started += it.model },
                onDelta = { _, _ -> }
            )
            fail("Expected ApiTimeoutException")
        } catch (e: ApiTimeoutException) {
            assertFalse(e.beforeFirstToken)
            assertEquals(listOf("gemini-3.6-flash"), started)
        }
    }

    @Test
    fun respectsAutoSwitchDisabled() {
        val started = mutableListOf<String>()
        val router = ModelRouter(
            clientFactory = {
                FakeStreamClient { _, _, _, _ ->
                    throw ApiHttpException(429, "limit")
                }
            }
        )

        try {
            router.execute(
                candidates = listOf(ep("gemini-3.6-flash"), ep("gemini-3.5-flash")),
                autoSwitch = false,
                systemPrompt = "sys",
                userPrompt = "usr",
                outputLimit = 1000,
                onAttemptStart = { started += it.model },
                onDelta = { _, _ -> }
            )
            fail("Expected ApiHttpException")
        } catch (e: ApiHttpException) {
            assertEquals(429, e.code)
            assertEquals(listOf("gemini-3.6-flash"), started)
        }
    }

    @Test
    fun skipsCoolingDownCandidateAndDemotesOverLimitModel() {
        val store = InMemoryKeyValueStore()
        val fixedNow = Instant.parse("2026-11-30T18:00:00Z").toEpochMilli()
        val usage = UsageCounter(store) { fixedNow }
        usage.setDailyLimit("gemini-3.6-flash", 2)
        usage.recordCall("gemini-3.6-flash", promptTokens = 100, completionTokens = 50, nowMs = fixedNow)
        assertEquals(UsageLimitStatus.OK, usage.limitStatus("gemini-3.6-flash", fixedNow))
        usage.recordCall("gemini-3.6-flash", promptTokens = 100, completionTokens = 50, nowMs = fixedNow)
        assertEquals(UsageLimitStatus.REACHED_100, usage.limitStatus("gemini-3.6-flash", fixedNow))

        val started = mutableListOf<String>()
        val router = ModelRouter(
            clientFactory = {
                FakeStreamClient { model, _, _, onDelta ->
                    onDelta("ok-$model", "ok-$model")
                    StreamingApi.StreamResult("ok-$model", false, "stop", "id", 10, 10, 20, 50L, true)
                }
            },
            usageCounter = usage,
            clock = { fixedNow }
        )

        val res = router.execute(
            candidates = listOf(ep("gemini-3.6-flash"), ep("gemini-3.5-flash")),
            autoSwitch = true,
            systemPrompt = "sys",
            userPrompt = "usr",
            outputLimit = 1000,
            onAttemptStart = { started += it.model },
            onDelta = { _, _ -> }
        )
        assertEquals("gemini-3.5-flash", res.endpoint.model)
        assertEquals(listOf("gemini-3.5-flash"), started)
    }

    @Test
    fun allCandidatesFailSummarizesReasons() {
        val router = ModelRouter(
            clientFactory = {
                FakeStreamClient { model, _, _, _ ->
                    throw ApiHttpException(503, "busy $model")
                }
            }
        )
        try {
            router.execute(
                candidates = listOf(ep("m1"), ep("m2")),
                autoSwitch = true,
                systemPrompt = "sys",
                userPrompt = "usr",
                outputLimit = 1000,
                onDelta = { _, _ -> }
            )
            fail("Expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains("m1"))
            assertTrue(e.message.orEmpty().contains("m2"))
        }
    }

    @Test
    fun usageCounterTracksPacificDateRolloverAndCost() {
        val store = InMemoryKeyValueStore()
        // 2026-11-30 23:30 PST = 2026-12-01 07:30 UTC
        val beforeMidnight = Instant.parse("2026-12-01T07:30:00Z").toEpochMilli()
        // 2026-12-01 00:30 PST = 2026-12-01 08:30 UTC
        val afterMidnight = Instant.parse("2026-12-01T08:30:00Z").toEpochMilli()

        val usage = UsageCounter(store) { beforeMidnight }
        val s1 = usage.recordCall(
            model = "DeepSeek-V4.1-Flash-1017",
            promptTokens = 500_000,
            completionTokens = 100_000,
            inputPricePerMillion = "2.0",
            outputPricePerMillion = "8.0",
            nowMs = beforeMidnight
        )
        assertEquals("2026-11-30", s1.datePt)
        assertEquals(1.8, s1.estimatedCostCny, 0.001)

        val day1List = usage.todaySummaries(beforeMidnight)
        assertEquals(1, day1List.size)
        val day2List = usage.todaySummaries(afterMidnight)
        assertEquals(0, day2List.size)
    }

    @Test
    fun buildPayloadIncludesReasoningEffortAndJsonModeWhenRequested() {
        val payload = StreamingApi.buildPayload(
            model = "gemini-3.6-flash",
            systemPrompt = "sys",
            userPrompt = "usr",
            outputLimit = 2000,
            stream = true,
            reasoningEffort = "none",
            jsonMode = true
        )
        assertEquals("none", payload.optString("reasoning_effort"))
        assertNotNull(payload.optJSONObject("response_format"))
        assertEquals("json_object", payload.getJSONObject("response_format").optString("type"))
    }

    @Test
    fun rateLimit429IncrementsHitsWithoutInflatingValidRequestCount() {
        val store = InMemoryKeyValueStore()
        val fixedNow = Instant.parse("2026-12-01T18:00:00Z").toEpochMilli()
        val usage = UsageCounter(store) { fixedNow }
        usage.setDailyLimit("gemini-3.6-flash", 2)

        val hitSummary = usage.recordCall("gemini-3.6-flash", isRateLimit429 = true, nowMs = fixedNow)
        assertEquals(0, hitSummary.requests)
        assertEquals(1, hitSummary.rateLimitHits)
        assertFalse(usage.isLimitReached("gemini-3.6-flash", fixedNow))
    }

    @Test
    fun recordsCoolingDownFallbackInFailureSummaryAndSupportsCancelException() {
        val cooldowns = ModelCooldownTracker { 1_000_000L }
        cooldowns.recordRateLimit(ep("m2"), retryAfterSec = 45L, bodySnippet = "429", nowMs = 1_000_000L)

        val router = ModelRouter(
            clientFactory = {
                FakeStreamClient { _, _, _, _ ->
                    throw ApiHttpException(429, "limit")
                }
            },
            cooldowns = cooldowns,
            clock = { 1_000_000L }
        )

        try {
            router.execute(
                candidates = listOf(ep("m1"), ep("m2")),
                autoSwitch = true,
                systemPrompt = "sys",
                userPrompt = "usr",
                outputLimit = 1000,
                onDelta = { _, _ -> }
            )
            fail("Expected IOException")
        } catch (e: IOException) {
            val msg = e.message.orEmpty()
            assertTrue(msg.contains("m1: HTTP 429"))
            assertTrue(msg.contains("m2: 冷却中"))
        }

        val cancelRouter = ModelRouter()
        cancelRouter.cancel()
        try {
            cancelRouter.execute(
                candidates = listOf(ep("m1")),
                autoSwitch = true,
                systemPrompt = "sys",
                userPrompt = "usr",
                outputLimit = 1000,
                onDelta = { _, _ -> }
            )
            fail("Expected StreamCancelledException")
        } catch (_: StreamCancelledException) {
            assertTrue(cancelRouter.isCancelled)
        }
    }

    @Test
    fun deepSeekHybridThinkingLimitElevationKeySanitizationAndConnectionDropFailover() {
        assertEquals(16000, StreamingApi.effectiveOutputLimitForModel("deepseek-v4-pro", 3200))
        assertEquals(16000, StreamingApi.effectiveOutputLimitForModel("deepseek-flash", 900))
        assertEquals(16000, StreamingApi.effectiveOutputLimitForModel("deepseek-reasoner", 2000))
        assertEquals(8000, StreamingApi.effectiveOutputLimitForModel("deepseek-chat", 900))
        assertEquals(1024, StreamingApi.effectiveOutputLimitForModel("deepseek-v4-pro", 1024, connectionTest = true))
        assertEquals(3200, StreamingApi.effectiveOutputLimitForModel("gemini-3.5-flash", 3200))
        assertEquals("sk-test123", StreamingApi.sanitizeApiKey("  Bearer sk-test\n 123\t "))

        val observedLimits = mutableMapOf<String, Int>()
        val notices = mutableListOf<String>()
        val router = ModelRouter(
            clientFactory = {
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
                        onDelta: (chunk: String, accumulated: String) -> Unit
                    ): StreamingApi.StreamResult {
                        observedLimits[model] = outputLimit
                        if (model == "deepseek-v4-pro") {
                            throw ApiTimeoutException(
                                beforeFirstToken = true,
                                message = "网络连接中断（connection closed），移动网络或远端网关关闭了空闲连接，请直接重试"
                            )
                        }
                        onDelta("{\"title\":\"测试\"}", "{\"title\":\"测试\"}")
                        return StreamingApi.StreamResult("{\"title\":\"测试\"}", false, "stop", "req-ok", 50, 20, 70, 80L, true)
                    }
                }
            }
        )

        val res = router.execute(
            candidates = listOf(
                ep("deepseek-v4-pro", "https://api.deepseek.com/v1"),
                ep("gemini-3.6-flash")
            ),
            autoSwitch = true,
            systemPrompt = "sys",
            userPrompt = "usr",
            outputLimit = 3200,
            onNotice = { notices += it },
            onDelta = { _, _ -> }
        )

        assertEquals(16000, observedLimits["deepseek-v4-pro"])
        assertEquals(3200, observedLimits["gemini-3.6-flash"])
        assertEquals("gemini-3.6-flash", res.endpoint.model)
        assertTrue(notices.any { it.contains("连接中断") && it.contains("gemini-3.6-flash") })

        // Verify reference-counted AiKeepAliveManager lifecycle
        AiKeepAliveManager.forceClearAll()
        assertFalse(AiKeepAliveManager.hasActiveWork())
        val t1 = AiKeepAliveManager.acquire(null, "AI 现捏全新开局包")
        val t2 = AiKeepAliveManager.acquire(null, "续写一段")
        assertTrue(AiKeepAliveManager.hasActiveWork())
        assertTrue(AiKeepAliveManager.currentSummary().orEmpty().contains("共 2 项"))
        AiKeepAliveManager.release(null, t1)
        assertTrue(AiKeepAliveManager.hasActiveWork())
        AiKeepAliveManager.release(null, t2)
        assertFalse(AiKeepAliveManager.hasActiveWork())
    }
}
