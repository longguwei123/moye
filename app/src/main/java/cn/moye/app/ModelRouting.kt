package cn.moye.app

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class ReasoningLevel(val wireValue: String?) {
    NONE("none"),
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
    DEFAULT(null)
}

@Immutable
data class ModelEndpoint(
    val url: String,
    val apiKey: String,
    val model: String,
    val supportsReasoningEffort: Boolean = isGeminiUrl(url),
    val supportsJsonMode: Boolean = true,
    val outputLimit: Int = 6000,
    val inputPricePerMillion: String = "",
    val outputPricePerMillion: String = "",
    val priceCurrency: String = "CNY"
) {
    val isConfigured: Boolean get() = url.startsWith("https://") && model.isNotBlank()
    val cooldownKey: String get() = "${url.trim().trimEnd('/')}|${model.trim()}"

    fun toModelConfig(prompt: String = ""): ModelConfig = ModelConfig(
        url = url,
        apiKey = apiKey,
        model = model,
        prompt = prompt,
        outputLimit = outputLimit,
        inputPricePerMillion = inputPricePerMillion,
        outputPricePerMillion = outputPricePerMillion,
        priceCurrency = priceCurrency,
        isRoleOverride = true
    )

    fun toJson(): JSONObject = JSONObject()
        .put("url", url)
        .put("key", apiKey)
        .put("model", model)
        .put("supportsReasoningEffort", supportsReasoningEffort)
        .put("supportsJsonMode", supportsJsonMode)
        .put("outputLimit", outputLimit)
        .put("inputPricePerMillion", inputPricePerMillion)
        .put("outputPricePerMillion", outputPricePerMillion)
        .put("priceCurrency", priceCurrency)

    companion object {
        fun isGeminiUrl(url: String): Boolean =
            url.contains("generativelanguage.googleapis.com", ignoreCase = true)

        fun fromModelConfig(cfg: ModelConfig): ModelEndpoint = ModelEndpoint(
            url = cfg.url,
            apiKey = cfg.apiKey,
            model = cfg.model,
            supportsReasoningEffort = isGeminiUrl(cfg.url),
            supportsJsonMode = true,
            outputLimit = cfg.outputLimit,
            inputPricePerMillion = cfg.inputPricePerMillion,
            outputPricePerMillion = cfg.outputPricePerMillion,
            priceCurrency = cfg.priceCurrency
        )

        fun fromJson(obj: JSONObject): ModelEndpoint {
            val url = obj.optString("url")
            return ModelEndpoint(
                url = url,
                apiKey = obj.optString("key"),
                model = obj.optString("model"),
                supportsReasoningEffort = obj.optBoolean("supportsReasoningEffort", isGeminiUrl(url)),
                supportsJsonMode = obj.optBoolean("supportsJsonMode", true),
                outputLimit = obj.optInt("outputLimit", 6000).coerceIn(256, 16000),
                inputPricePerMillion = obj.optString("inputPricePerMillion"),
                outputPricePerMillion = obj.optString("outputPricePerMillion"),
                priceCurrency = obj.optString("priceCurrency", "CNY")
            )
        }
    }
}

@Immutable
data class ModelRoute(
    val roleKey: String,
    val candidates: List<ModelEndpoint>
) {
    fun toJsonString(): String {
        val arr = JSONArray()
        candidates.forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    companion object {
        fun parseJson(roleKey: String, raw: String): ModelRoute? {
            if (raw.isBlank()) return null
            return try {
                val arr = JSONArray(raw)
                val list = mutableListOf<ModelEndpoint>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val ep = ModelEndpoint.fromJson(obj)
                    if (ep.isConfigured) list += ep
                }
                if (list.isEmpty()) null else ModelRoute(roleKey, list)
            } catch (_: Exception) {
                null
            }
        }
    }
}

object ModelRoutePresets {
    fun buildDefaultCandidates(
        teamPreset: String,
        roleIndex: Int,
        effective: ModelConfig,
        geminiKey: String
    ): List<ModelEndpoint> {
        val primaryEp = ModelEndpoint.fromModelConfig(effective)
        val list = mutableListOf<ModelEndpoint>()
        if (primaryEp.isConfigured) list += primaryEp

        fun addGemini(model: String, limit: Int) {
            if (geminiKey.isBlank()) return
            if (list.none { it.model.equals(model, ignoreCase = true) && ModelEndpoint.isGeminiUrl(it.url) }) {
                list += ModelEndpoint(
                    url = MoyeRepository.DEFAULT_GEMINI_URL,
                    apiKey = geminiKey,
                    model = model,
                    supportsReasoningEffort = true,
                    supportsJsonMode = true,
                    outputLimit = limit
                )
            }
        }

        when (teamPreset) {
            "gemini_free" -> {
                when (roleIndex) {
                    0, 1, 3 -> {
                        addGemini("gemini-3.6-flash", 8000)
                        addGemini("gemini-3.5-flash", 8000)
                    }
                    2, 4 -> {
                        addGemini("gemini-3.5-flash", 6000)
                        addGemini("gemini-3-flash-preview", 6000)
                    }
                    else -> {
                        addGemini("gemini-3.6-flash", 8000)
                        addGemini("gemini-3.5-flash", 8000)
                    }
                }
            }
            "hybrid" -> {
                when (roleIndex) {
                    0, 1 -> {
                        // Architect / Planner stay on deepseek-v4-pro (primaryEp)
                    }
                    2 -> {
                        addGemini("gemini-3.5-flash", 6000)
                    }
                    3 -> {
                        addGemini("gemini-3.6-flash", 8000)
                    }
                    4 -> {
                        addGemini("gemini-3.5-flash", 6000)
                    }
                }
            }
            "privacy" -> {
                // Privacy mode never falls back to Google free tier.
            }
            else -> {
                // Custom mode: if effective model is already Gemini, allow free Gemini fallback chain (no lite).
                if (ModelEndpoint.isGeminiUrl(effective.url) && effective.apiKey.isNotBlank()) {
                    val key = effective.apiKey
                    val fallbacks = listOf("gemini-3.6-flash", "gemini-3.5-flash", "gemini-3-flash-preview")
                    for (fb in fallbacks) {
                        if (list.none { it.model.equals(fb, ignoreCase = true) }) {
                            list += ModelEndpoint(
                                url = effective.url,
                                apiKey = key,
                                model = fb,
                                supportsReasoningEffort = true,
                                supportsJsonMode = true,
                                outputLimit = effective.outputLimit
                            )
                        }
                    }
                }
            }
        }
        return list
    }
}

/**
 * Process-local rate limit cooldown tracker.
 * - Prefers Retry-After header when present
 * - Detects daily quota exhaustion (RPD) and cools down until next Pacific midnight
 * - Defaults to 60 seconds for RPM 429
 */
class ModelCooldownTracker(
    private val clock: () -> Long = System::currentTimeMillis
) {
    private data class CooldownEntry(val untilMs: Long, val reason: String)
    private val map = ConcurrentHashMap<String, CooldownEntry>()

    companion object {
        const val DEFAULT_RPM_COOLDOWN_MS = 60_000L
        const val MAX_RETRY_AFTER_SEC = 3600L

        fun isDailyQuotaExhausted(bodySnippet: String): Boolean {
            val lower = bodySnippet.lowercase(Locale.US)
            return lower.contains("per day") ||
                lower.contains("daily") ||
                lower.contains("rpd") ||
                (lower.contains("quota") && lower.contains("day"))
        }
    }

    fun recordRateLimit(
        endpoint: ModelEndpoint,
        retryAfterSec: Long?,
        bodySnippet: String,
        nowMs: Long = clock()
    ): Long {
        val (until, reason) = when {
            isDailyQuotaExhausted(bodySnippet) -> {
                UsageCounter.nextPacificMidnightMs(nowMs) to "今日额度已耗尽（太平洋时间午夜重置）"
            }
            retryAfterSec != null && retryAfterSec > 0L -> {
                val safeSec = retryAfterSec.coerceAtMost(MAX_RETRY_AFTER_SEC)
                (nowMs + safeSec * 1000L) to "触发限流，按接口要求冷却 ${safeSec} 秒"
            }
            else -> {
                (nowMs + DEFAULT_RPM_COOLDOWN_MS) to "触发限流（429），冷却 60 秒"
            }
        }
        map[endpoint.cooldownKey] = CooldownEntry(until, reason)
        return until
    }

    fun isCoolingDown(endpoint: ModelEndpoint, nowMs: Long = clock()): Boolean {
        val entry = map[endpoint.cooldownKey] ?: return false
        if (nowMs >= entry.untilMs) {
            map.remove(endpoint.cooldownKey)
            return false
        }
        return true
    }

    fun remainingSeconds(endpoint: ModelEndpoint, nowMs: Long = clock()): Long {
        val entry = map[endpoint.cooldownKey] ?: return 0L
        val diff = entry.untilMs - nowMs
        if (diff <= 0L) {
            map.remove(endpoint.cooldownKey)
            return 0L
        }
        return ((diff + 999L) / 1000L)
    }

    fun reason(endpoint: ModelEndpoint, nowMs: Long = clock()): String {
        val entry = map[endpoint.cooldownKey] ?: return ""
        return if (nowMs >= entry.untilMs) "" else entry.reason
    }

    fun clear() = map.clear()
}

data class PreparedAttemptPrompt(
    val systemPrompt: String,
    val userPrompt: String,
    val outputLimit: Int
)

data class RouteAttemptRecord(
    val endpoint: ModelEndpoint,
    val succeeded: Boolean,
    val errorMessage: String? = null,
    val skippedReason: String? = null
)

data class RoutedStreamResult(
    val endpoint: ModelEndpoint,
    val result: StreamingApi.StreamResult,
    val attempts: List<RouteAttemptRecord>,
    val switchedFrom: String? = null
)

class StreamCancelledException(message: String = "作者已停止生成") : IOException(message)

/**
 * Visible, non-silent model router implementing Redline 3 (revised):
 * - Only switches model BEFORE any prose token is received, on HTTP 429/503 or pre-first-token timeout.
 * - Never switches on HTTP 400/401/403/404 or mid-stream interruption.
 * - Every attempt invokes onAttemptStart / onAttemptFinish for independent request journaling.
 */
class ModelRouter(
    private val clientFactory: () -> StreamClient = { StreamingApi() },
    private val cooldowns: ModelCooldownTracker = ModelCooldownTracker(),
    private val usageCounter: UsageCounter? = null,
    private val clock: () -> Long = System::currentTimeMillis
) {
    @Volatile
    private var activeClient: StreamClient? = null

    @Volatile
    var isCancelled: Boolean = false
        private set

    val partialText: String
        get() = activeClient?.partialText.orEmpty()

    fun cancel() {
        isCancelled = true
        activeClient?.cancel()
    }

    fun execute(
        candidates: List<ModelEndpoint>,
        autoSwitch: Boolean,
        systemPrompt: String,
        userPrompt: String,
        outputLimit: Int,
        reasoningLevel: ReasoningLevel = ReasoningLevel.DEFAULT,
        jsonMode: Boolean = false,
        prepareAttempt: ((ModelEndpoint) -> PreparedAttemptPrompt)? = null,
        onAttemptStart: (ModelEndpoint) -> Unit = {},
        onAttemptFinish: (ModelEndpoint, StreamingApi.StreamResult?, Throwable?) -> Unit = { _, _, _ -> },
        onNotice: (String) -> Unit = {},
        onReasoningProgress: (Int) -> Unit = {},
        temperature: Double? = null,
        onDelta: (chunk: String, accumulated: String) -> Unit
    ): RoutedStreamResult {
        if (candidates.isEmpty()) {
            throw IllegalStateException("未配置可用模型，请先前往模型设置")
        }

        val now = clock()
        // Demote models that have reached 100% of user's soft daily limit to the end of the candidate list.
        val ordered = if (usageCounter != null && candidates.size > 1) {
            val underLimit = candidates.filter { !usageCounter.isLimitReached(it.model, now) }
            val overLimit = candidates.filter { usageCounter.isLimitReached(it.model, now) }
            underLimit + overLimit
        } else {
            candidates
        }

        val effectiveList = if (autoSwitch) ordered else listOf(ordered.first())
        val attempts = mutableListOf<RouteAttemptRecord>()
        var firstFailedModel: String? = null

        for (index in effectiveList.indices) {
            if (isCancelled) {
                throw StreamCancelledException()
            }
            val ep = effectiveList[index]
            val checkNow = clock()

            if (autoSwitch && cooldowns.isCoolingDown(ep, checkNow)) {
                val remSec = cooldowns.remainingSeconds(ep, checkNow)
                val skipMsg = "冷却中（剩余 ${remSec}s）"
                attempts += RouteAttemptRecord(ep, succeeded = false, skippedReason = skipMsg)
                if (firstFailedModel == null) firstFailedModel = ep.model
                val next = findNextUsable(effectiveList, index + 1, checkNow)
                if (next != null) {
                    onNotice("${ep.model} 仍在限流冷却中，已改用 ${next.model}")
                }
                continue
            }

            val client = clientFactory()
            activeClient = client
            client.setReasoningListener(onReasoningProgress)
            val attemptPrompt = prepareAttempt?.invoke(ep)
            onAttemptStart(ep)
            val effSystem = attemptPrompt?.systemPrompt ?: systemPrompt
            val effUser = attemptPrompt?.userPrompt ?: userPrompt
            val rawLimit = attemptPrompt?.outputLimit ?: outputLimit
            val effLimit = StreamingApi.effectiveOutputLimitForModel(ep.model, rawLimit)
            val effortWire = if (ep.supportsReasoningEffort) reasoningLevel.wireValue else null
            val useJsonMode = jsonMode && ep.supportsJsonMode

            try {
                val result = client.streamComplete(
                    baseUrl = ep.url,
                    apiKey = ep.apiKey,
                    model = ep.model,
                    systemPrompt = effSystem,
                    userPrompt = effUser,
                    outputLimit = effLimit,
                    reasoningEffort = effortWire,
                    jsonMode = useJsonMode,
                    temperature = temperature,
                    onDelta = onDelta
                )
                onAttemptFinish(ep, result, null)
                if (!result.cancelled) {
                    usageCounter?.recordCall(
                        model = ep.model,
                        promptTokens = result.promptTokens,
                        completionTokens = result.completionTokens,
                        totalTokens = result.totalTokens,
                        inputPricePerMillion = ep.inputPricePerMillion,
                        outputPricePerMillion = ep.outputPricePerMillion,
                        isRateLimit429 = false,
                        nowMs = clock()
                    )
                }
                attempts += RouteAttemptRecord(ep, succeeded = true)
                return RoutedStreamResult(
                    endpoint = ep,
                    result = result,
                    attempts = attempts,
                    switchedFrom = firstFailedModel
                )
            } catch (e: ApiHttpException) {
                onAttemptFinish(ep, null, e)
                if (e.code == 429) {
                    cooldowns.recordRateLimit(ep, e.retryAfterSec, e.bodySnippet, clock())
                    usageCounter?.recordCall(
                        model = ep.model,
                        isRateLimit429 = true,
                        nowMs = clock()
                    )
                }
                attempts += RouteAttemptRecord(ep, succeeded = false, errorMessage = "HTTP ${e.code}")
                val canSwitch = autoSwitch && !isCancelled && (e.code == 429 || e.code == 503) && client.partialText.isEmpty() && client.reasoningChars == 0
                if (!canSwitch || effectiveList.size == 1) {
                    throw e
                }
                if (firstFailedModel == null) firstFailedModel = ep.model
                val next = findNextUsable(effectiveList, index + 1, clock())
                if (next != null) {
                    val reasonLabel = if (e.code == 429) "额度受限(429)" else "服务拥挤(503)"
                    onNotice("${ep.model} $reasonLabel，已改用 ${next.model}")
                }
                continue
            } catch (e: ApiTimeoutException) {
                onAttemptFinish(ep, null, e)
                val isNetDrop = e.message?.contains("连接中断") == true
                attempts += RouteAttemptRecord(ep, succeeded = false, errorMessage = if (isNetDrop) "连接中断" else "超时")
                val canSwitch = autoSwitch && !isCancelled && e.beforeFirstToken && client.partialText.isEmpty() && client.reasoningChars == 0
                if (!canSwitch || effectiveList.size == 1) {
                    throw e
                }
                if (firstFailedModel == null) firstFailedModel = ep.model
                val next = findNextUsable(effectiveList, index + 1, clock())
                if (next != null) {
                    val label = if (isNetDrop) "连接中断" else "响应超时"
                    onNotice("${ep.model} $label，已改用 ${next.model}")
                }
                continue
            } catch (e: Exception) {
                onAttemptFinish(ep, null, e)
                attempts += RouteAttemptRecord(ep, succeeded = false, errorMessage = e.message ?: "失败")
                throw e
            } finally {
                client.setReasoningListener(null)
                activeClient = null
            }
        }

        val summary = attempts.joinToString("；") { rec ->
            val reason = rec.skippedReason ?: rec.errorMessage ?: "失败"
            "${rec.endpoint.model}: $reason"
        }
        throw IOException("所有候选模型均不可用（$summary）")
    }

    fun executeChat(
        candidates: List<ModelEndpoint>,
        autoSwitch: Boolean,
        systemPrompt: String,
        turns: List<ChatTurn>,
        outputLimit: Int,
        reasoningLevel: ReasoningLevel = ReasoningLevel.DEFAULT,
        jsonMode: Boolean = false,
        onAttemptStart: (ModelEndpoint) -> Unit = {},
        onAttemptFinish: (ModelEndpoint, StreamingApi.StreamResult?, Throwable?) -> Unit = { _, _, _ -> },
        onNotice: (String) -> Unit = {},
        onReasoningProgress: (Int) -> Unit = {},
        temperature: Double? = null,
        onDelta: (chunk: String, accumulated: String) -> Unit
    ): RoutedStreamResult {
        if (candidates.isEmpty()) {
            throw IllegalStateException("未配置可用模型，请先前往模型设置")
        }

        val now = clock()
        val ordered = if (usageCounter != null && candidates.size > 1) {
            val underLimit = candidates.filter { !usageCounter.isLimitReached(it.model, now) }
            val overLimit = candidates.filter { usageCounter.isLimitReached(it.model, now) }
            underLimit + overLimit
        } else {
            candidates
        }

        val effectiveList = if (autoSwitch) ordered else listOf(ordered.first())
        val attempts = mutableListOf<RouteAttemptRecord>()
        var firstFailedModel: String? = null

        for (index in effectiveList.indices) {
            if (isCancelled) {
                throw StreamCancelledException()
            }
            val ep = effectiveList[index]
            val checkNow = clock()

            if (autoSwitch && cooldowns.isCoolingDown(ep, checkNow)) {
                val remSec = cooldowns.remainingSeconds(ep, checkNow)
                val skipMsg = "冷却中（剩余 ${remSec}s）"
                attempts += RouteAttemptRecord(ep, succeeded = false, skippedReason = skipMsg)
                if (firstFailedModel == null) firstFailedModel = ep.model
                val next = findNextUsable(effectiveList, index + 1, checkNow)
                if (next != null) {
                    onNotice("${ep.model} 仍在限流冷却中，已改用 ${next.model}")
                }
                continue
            }

            val client = clientFactory()
            activeClient = client
            client.setReasoningListener(onReasoningProgress)
            onAttemptStart(ep)
            val effLimit = StreamingApi.effectiveOutputLimitForModel(ep.model, outputLimit)
            val effortWire = if (ep.supportsReasoningEffort) reasoningLevel.wireValue else null
            val useJsonMode = jsonMode && ep.supportsJsonMode

            try {
                val result = client.streamChat(
                    baseUrl = ep.url,
                    apiKey = ep.apiKey,
                    model = ep.model,
                    systemPrompt = systemPrompt,
                    turns = turns,
                    outputLimit = effLimit,
                    reasoningEffort = effortWire,
                    jsonMode = useJsonMode,
                    temperature = temperature,
                    onDelta = onDelta
                )
                onAttemptFinish(ep, result, null)
                if (!result.cancelled) {
                    usageCounter?.recordCall(
                        model = ep.model,
                        promptTokens = result.promptTokens,
                        completionTokens = result.completionTokens,
                        totalTokens = result.totalTokens,
                        inputPricePerMillion = ep.inputPricePerMillion,
                        outputPricePerMillion = ep.outputPricePerMillion,
                        isRateLimit429 = false,
                        nowMs = clock()
                    )
                }
                attempts += RouteAttemptRecord(ep, succeeded = true)
                return RoutedStreamResult(
                    endpoint = ep,
                    result = result,
                    attempts = attempts,
                    switchedFrom = firstFailedModel
                )
            } catch (e: ApiHttpException) {
                onAttemptFinish(ep, null, e)
                if (e.code == 429) {
                    cooldowns.recordRateLimit(ep, e.retryAfterSec, e.bodySnippet, clock())
                    usageCounter?.recordCall(
                        model = ep.model,
                        isRateLimit429 = true,
                        nowMs = clock()
                    )
                }
                attempts += RouteAttemptRecord(ep, succeeded = false, errorMessage = "HTTP ${e.code}")
                val canSwitch = autoSwitch && !isCancelled && (e.code == 429 || e.code == 503) && client.partialText.isEmpty() && client.reasoningChars == 0
                if (!canSwitch || effectiveList.size == 1) {
                    throw e
                }
                if (firstFailedModel == null) firstFailedModel = ep.model
                val next = findNextUsable(effectiveList, index + 1, clock())
                if (next != null) {
                    val reasonLabel = if (e.code == 429) "额度受限(429)" else "服务拥挤(503)"
                    onNotice("${ep.model} $reasonLabel，已改用 ${next.model}")
                }
                continue
            } catch (e: ApiTimeoutException) {
                onAttemptFinish(ep, null, e)
                val isNetDrop = e.message?.contains("连接中断") == true
                attempts += RouteAttemptRecord(ep, succeeded = false, errorMessage = if (isNetDrop) "连接中断" else "超时")
                val canSwitch = autoSwitch && !isCancelled && e.beforeFirstToken && client.partialText.isEmpty() && client.reasoningChars == 0
                if (!canSwitch || effectiveList.size == 1) {
                    throw e
                }
                if (firstFailedModel == null) firstFailedModel = ep.model
                val next = findNextUsable(effectiveList, index + 1, clock())
                if (next != null) {
                    val label = if (isNetDrop) "连接中断" else "响应超时"
                    onNotice("${ep.model} $label，已改用 ${next.model}")
                }
                continue
            } catch (e: Exception) {
                onAttemptFinish(ep, null, e)
                attempts += RouteAttemptRecord(ep, succeeded = false, errorMessage = e.message ?: "失败")
                throw e
            } finally {
                client.setReasoningListener(null)
                activeClient = null
            }
        }

        val summary = attempts.joinToString("；") { rec ->
            val reason = rec.skippedReason ?: rec.errorMessage ?: "失败"
            "${rec.endpoint.model}: $reason"
        }
        throw IOException("所有候选模型均不可用（$summary）")
    }

    private fun findNextUsable(list: List<ModelEndpoint>, startIndex: Int, nowMs: Long): ModelEndpoint? {
        for (i in startIndex until list.size) {
            if (!cooldowns.isCoolingDown(list[i], nowMs)) return list[i]
        }
        return null
    }
}
