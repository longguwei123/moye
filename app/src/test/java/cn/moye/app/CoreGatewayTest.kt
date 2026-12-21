package cn.moye.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreGatewayTest {

    private class FakeCoreLlm(private val responses: List<String>) : CoreLlm {
        var runCount = 0
        var repairCount = 0
        override fun run(
            task: CoreTask,
            system: String,
            user: String,
            roleOverride: Int?,
            onDelta: (String) -> Unit,
            onNotice: (String) -> Unit
        ): CoreResult {
            val idx = runCount.coerceAtMost(responses.lastIndex)
            runCount++
            if (task == CoreTask.REPAIR) repairCount++
            return CoreResult(text = responses[idx], model = "fake-model", cancelled = false)
        }

        override fun chat(
            task: CoreTask,
            system: String,
            turns: List<ChatTurn>,
            roleOverride: Int?,
            onDelta: (String) -> Unit,
            onNotice: (String) -> Unit
        ): CoreResult = CoreResult(text = responses.firstOrNull().orEmpty(), model = "fake-model", cancelled = false)

        override fun cancel() {}
    }

    @Test
    fun buildPayloadOmitsTemperatureWhenNullAndIncludesWhenSet() {
        val defaultPayload = StreamingApi.buildPayload("deepseek-flash", "sys", "usr", 1200, true)
        assertFalse(defaultPayload.has("temperature"))
        assertEquals(1200, defaultPayload.getInt("max_tokens"))

        val withTemp = StreamingApi.buildPayload("deepseek-flash", "sys", "usr", 1200, true, temperature = 0.8)
        assertTrue(withTemp.has("temperature"))
        assertEquals(0.8, withTemp.getDouble("temperature"), 0.0001)
    }

    @Test
    fun presetsNeverContainLiteModels() {
        val presets = listOf("gemini_free", "hybrid", "privacy", "custom")
        for (preset in presets) {
            for (role in 0..4) {
                val effective = when (preset) {
                    "gemini_free" -> ModelConfig(MoyeRepository.DEFAULT_GEMINI_URL, "k", "gemini-3.6-flash")
                    "hybrid", "privacy" -> ModelConfig(
                        MoyeRepository.DEFAULT_DEEPSEEK_URL,
                        "k",
                        if (role <= 1) "deepseek-v4-pro" else "deepseek-flash"
                    )
                    else -> ModelConfig(MoyeRepository.DEFAULT_GEMINI_URL, "k", "gemini-3.5-flash")
                }
                val candidates = ModelRoutePresets.buildDefaultCandidates(preset, role, effective, "gkey")
                assertTrue("preset=$preset role=$role must have >=1 candidate", candidates.isNotEmpty())
                candidates.forEach { ep ->
                    assertFalse(
                        "Found forbidden lite model ${ep.model} in preset=$preset role=$role",
                        ep.model.contains("lite", ignoreCase = true)
                    )
                }
            }
        }
    }

    @Test
    fun coreJsonHandlesCodeFenceAndExtraText() {
        val llm1 = FakeCoreLlm(listOf("```json\n{\"ok\":true,\"n\":7}\n```"))
        val res1 = CoreJson.run(llm1, CoreTask.TITLES, "s", "u", { it.getInt("n") })
        assertTrue(res1 is CoreJsonResult.Ok)
        assertEquals(7, (res1 as CoreJsonResult.Ok).value)
        assertEquals(0, llm1.repairCount)

        val llm2 = FakeCoreLlm(listOf("好的，下面是结果：\n{\"ok\":true,\"n\":9}\n请查收！"))
        val res2 = CoreJson.run(llm2, CoreTask.TITLES, "s", "u", { it.getInt("n") })
        assertTrue(res2 is CoreJsonResult.Ok)
        assertEquals(9, (res2 as CoreJsonResult.Ok).value)
        assertEquals(0, llm2.repairCount)
    }

    @Test
    fun coreJsonRepairsExactlyOnceWhenBroken() {
        val llmRepaired = FakeCoreLlm(listOf("not json at all", "{\"n\":42}"))
        val okRes = CoreJson.run(llmRepaired, CoreTask.TITLES, "s", "u", { it.getInt("n") })
        assertTrue(okRes is CoreJsonResult.Ok)
        assertEquals(42, (okRes as CoreJsonResult.Ok).value)
        assertTrue(okRes.repaired)
        assertEquals(1, llmRepaired.repairCount)

        val llmAlwaysBroken = FakeCoreLlm(listOf("broken 1", "still broken 2", "{\"n\":99}"))
        val failRes = CoreJson.run(llmAlwaysBroken, CoreTask.TITLES, "s", "u", { it.getInt("n") })
        assertTrue(failRes is CoreJsonResult.Failed)
        assertEquals(1, llmAlwaysBroken.repairCount)
        assertEquals(2, llmAlwaysBroken.runCount)
    }

    @Test
    fun redactSecretsMasksApiKeys() {
        val key = "sk-secret-1234567890"
        val masked = CoreRequestLogStore.redactSecrets("Bearer $key and $key", listOf(key))
        assertFalse(masked.contains(key))
        assertTrue(masked.contains("***"))
    }
}
