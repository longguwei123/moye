package cn.moye.app

import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class ApiHttpException(
    val code: Int,
    val bodySnippet: String,
    val retryAfterSec: Long? = null,
    message: String = StreamingApi.friendlyHttpError(code, bodySnippet)
) : IOException(message)

class ApiTimeoutException(
    val beforeFirstToken: Boolean,
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

data class ChatTurn(
    val role: String, // "user" or "assistant"
    val content: String
)

interface StreamClient {
    val partialText: String
    val reasoningChars: Int get() = 0
    fun setReasoningListener(listener: ((Int) -> Unit)?) {}
    fun cancel()
    fun streamComplete(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        outputLimit: Int = RequestBudget.DEFAULT_OUTPUT,
        reasoningEffort: String? = null,
        jsonMode: Boolean = false,
        onDelta: (chunk: String, accumulated: String) -> Unit
    ): StreamingApi.StreamResult

    fun streamComplete(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        outputLimit: Int = RequestBudget.DEFAULT_OUTPUT,
        reasoningEffort: String? = null,
        jsonMode: Boolean = false,
        temperature: Double? = null,
        onDelta: (chunk: String, accumulated: String) -> Unit
    ): StreamingApi.StreamResult = streamComplete(
        baseUrl = baseUrl,
        apiKey = apiKey,
        model = model,
        systemPrompt = systemPrompt,
        userPrompt = userPrompt,
        outputLimit = outputLimit,
        reasoningEffort = reasoningEffort,
        jsonMode = jsonMode,
        onDelta = onDelta
    )

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        outputLimit: Int = RequestBudget.DEFAULT_OUTPUT,
        reasoningEffort: String? = null,
        jsonMode: Boolean = false,
        onDelta: (chunk: String, accumulated: String) -> Unit
    ): StreamingApi.StreamResult {
        val flattened = turns.joinToString("\n\n") { t ->
            val tag = if (t.role == "assistant") "助手" else "作者"
            "【$tag】\n${t.content}"
        }
        return streamComplete(
            baseUrl = baseUrl,
            apiKey = apiKey,
            model = model,
            systemPrompt = systemPrompt,
            userPrompt = flattened,
            outputLimit = outputLimit,
            reasoningEffort = reasoningEffort,
            jsonMode = jsonMode,
            onDelta = onDelta
        )
    }

    fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        outputLimit: Int = RequestBudget.DEFAULT_OUTPUT,
        reasoningEffort: String? = null,
        jsonMode: Boolean = false,
        temperature: Double? = null,
        onDelta: (chunk: String, accumulated: String) -> Unit
    ): StreamingApi.StreamResult = streamChat(
        baseUrl = baseUrl,
        apiKey = apiKey,
        model = model,
        systemPrompt = systemPrompt,
        turns = turns,
        outputLimit = outputLimit,
        reasoningEffort = reasoningEffort,
        jsonMode = jsonMode,
        onDelta = onDelta
    )
}

/**
 * Modern OkHttp SSE streaming client for OpenAI-compatible Chat Completions endpoints.
 *
 * Security & billing invariants preserved from Moye's core design:
 * - HTTPS only, no embedded URL credentials
 * - No automatic HTTP redirects and NO automatic connection retries (prevents double billing)
 * - Instant cancellation preserves partial text already streamed so no words or tokens are wasted
 * - Reads only delta.content (never leaks reasoning_content into novel prose)
 * - Records Time-To-First-Token (ttftMs) and supports GET /models discovery
 */
class StreamingApi : StreamClient {

    data class StreamResult(
        val text: String,
        val cancelled: Boolean,
        val finishReason: String,
        val providerRequestId: String?,
        val promptTokens: Int?,
        val completionTokens: Int?,
        val totalTokens: Int?,
        val ttftMs: Long? = null,
        val receivedAnyToken: Boolean = text.isNotEmpty()
    )

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val MAX_OUTPUT_CHARS = 350_000

        private val SHARED_POOL = ConnectionPool(5, 20, TimeUnit.SECONDS)

        private val SHARED_CLIENT: OkHttpClient = OkHttpClient.Builder()
            .connectionPool(SHARED_POOL)
            .pingInterval(30, TimeUnit.SECONDS)
            .connectTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()

        fun sanitizeApiKey(raw: String): String = raw.trim()
            .removePrefix("Bearer ")
            .removePrefix("bearer ")
            .replace(Regex("\\s+"), "")

        /**
         * Ensures hybrid/reasoning models (where max_tokens includes internal thinking chain)
         * receive a generous safety ceiling within RequestBudget's [256, 16000] range.
         */
        fun effectiveOutputLimitForModel(
            model: String,
            requestedLimit: Int,
            connectionTest: Boolean = false
        ): Int {
            if (connectionTest) return requestedLimit.coerceIn(256, 16000)
            val m = model.trim().lowercase(Locale.US)
            return when {
                m.contains("deepseek-v4") ||
                    m.contains("deepseek-flash") ||
                    m.contains("deepseek-reasoner") ||
                    m.contains("-r1") ||
                    m.endsWith("/r1") -> maxOf(requestedLimit, 16000).coerceIn(256, 16000)
                m.contains("deepseek-chat") ||
                    m.contains("deepseek-v3") -> maxOf(requestedLimit, 8000).coerceIn(256, 8192)
                else -> requestedLimit.coerceIn(256, 16000)
            }
        }

        fun normalizeEndpoint(baseUrl: String): String {
            val trimmed = baseUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) throw IllegalArgumentException("请先填写模型接口地址")
            val full = if (trimmed.endsWith("/chat/completions")) trimmed else "$trimmed/chat/completions"
            validateHttpsUri(full)
            return full
        }

        fun normalizeModelsEndpoint(baseUrl: String): String {
            val trimmed = baseUrl.trim().trimEnd('/')
            if (trimmed.isEmpty()) throw IllegalArgumentException("请先填写模型接口地址")
            val base = trimmed.removeSuffix("/chat/completions").trimEnd('/')
            val full = if (base.endsWith("/models")) base else "$base/models"
            validateHttpsUri(full)
            return full
        }

        private fun validateHttpsUri(full: String) {
            val uri = try {
                URI(full)
            } catch (e: Exception) {
                throw IllegalArgumentException("接口地址格式无效：$full")
            }
            if (uri.scheme != "https" || uri.host.isNullOrBlank()) {
                throw IllegalArgumentException("接口地址必须使用 https:// 并包含有效域名")
            }
            if (!uri.userInfo.isNullOrEmpty()) {
                throw IllegalArgumentException("接口地址中不能包含账号密码")
            }
        }

        /**
         * Fetches available model IDs via OpenAI-compatible GET /models.
         * Strictly HTTPS, no redirects, no silent retries.
         */
        fun fetchModels(baseUrl: String, apiKey: String): List<String> {
            val endpoint = normalizeModelsEndpoint(baseUrl)
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .get()
            if (apiKey.isNotBlank()) {
                val cleanKey = sanitizeApiKey(apiKey)
                if (cleanKey.isNotEmpty()) {
                    reqBuilder.header("Authorization", "Bearer $cleanKey")
                }
            }
            SHARED_CLIENT.newCall(reqBuilder.build()).execute().use { response ->
                val status = response.code
                val body = response.body?.string().orEmpty()
                if (status !in 200..299) {
                    throw IOException(friendlyHttpError(status, body))
                }
                val ids = mutableListOf<String>()
                val trimmed = body.trim()
                if (trimmed.startsWith("{")) {
                    val obj = JSONObject(trimmed)
                    val arr = obj.optJSONArray("data") ?: obj.optJSONArray("models")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val item = arr.opt(i)
                            val id = when (item) {
                                is JSONObject -> item.optString("id").ifBlank { item.optString("name") }
                                is String -> item
                                else -> ""
                            }.trim()
                            if (id.isNotEmpty()) ids += id
                        }
                    }
                } else if (trimmed.startsWith("[")) {
                    val arr = JSONArray(trimmed)
                    for (i in 0 until arr.length()) {
                        val item = arr.opt(i)
                        val id = when (item) {
                            is JSONObject -> item.optString("id").ifBlank { item.optString("name") }
                            is String -> item
                            else -> ""
                        }.trim()
                        if (id.isNotEmpty()) ids += id
                    }
                }
                val distinct = ids.distinct().sorted()
                if (distinct.isEmpty()) {
                    throw IOException("接口未返回可用模型列表，请直接手动输入模型 ID")
                }
                return distinct
            }
        }

        @JvmOverloads
        fun buildPayload(
            model: String,
            systemPrompt: String,
            userPrompt: String,
            outputLimit: Int,
            stream: Boolean,
            reasoningEffort: String? = null,
            jsonMode: Boolean = false,
            temperature: Double? = null
        ): JSONObject = buildChatPayload(
            model = model,
            systemPrompt = systemPrompt,
            turns = listOf(ChatTurn("user", userPrompt)),
            outputLimit = outputLimit,
            stream = stream,
            reasoningEffort = reasoningEffort,
            jsonMode = jsonMode,
            temperature = temperature
        )

        @JvmOverloads
        fun buildChatPayload(
            model: String,
            systemPrompt: String,
            turns: List<ChatTurn>,
            outputLimit: Int,
            stream: Boolean,
            reasoningEffort: String? = null,
            jsonMode: Boolean = false,
            temperature: Double? = null
        ): JSONObject {
            if (model.trim().isEmpty()) throw IllegalArgumentException("请填写模型 ID")
            val safeLimit = outputLimit.coerceIn(256, 16000)
            val messages = JSONArray()
            if (systemPrompt.isNotBlank()) {
                messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
            }
            val cleanTurns = turns.filter { it.content.isNotBlank() }
            if (cleanTurns.isEmpty()) {
                messages.put(JSONObject().put("role", "user").put("content", "请开始。"))
            } else {
                cleanTurns.forEach { t ->
                    val safeRole = if (t.role == "assistant") "assistant" else "user"
                    messages.put(JSONObject().put("role", safeRole).put("content", t.content))
                }
            }
            return JSONObject().apply {
                put("model", model.trim())
                put("messages", messages)
                put("max_tokens", safeLimit)
                put("stream", stream)
                if (stream) {
                    put("stream_options", JSONObject().put("include_usage", true))
                }
                val cleanEffort = reasoningEffort?.trim()?.lowercase(Locale.US).orEmpty()
                if (cleanEffort.isNotEmpty()) {
                    put("reasoning_effort", cleanEffort)
                }
                if (jsonMode) {
                    put("response_format", JSONObject().put("type", "json_object"))
                }
                if (temperature != null) {
                    put("temperature", temperature)
                }
            }
        }

        fun parseRetryAfterSeconds(headerValue: String?): Long? {
            val raw = headerValue?.trim().orEmpty()
            if (raw.isEmpty()) return null
            return raw.toLongOrNull()?.takeIf { it > 0L }
        }

        fun friendlyHttpError(code: Int, bodySnippet: String): String {
            val hint = when (code) {
                401, 403 -> "密钥无效、过期或没有该模型权限（HTTP $code）"
                404 -> "接口地址或模型 ID 不存在（HTTP 404），请检查地址末尾是否需要 /v1"
                429 -> "请求过于频繁或账户余额不足（HTTP 429）"
                in 500..599 -> "模型服务暂时不可用（HTTP $code），请稍后再试"
                else -> "接口返回异常（HTTP $code）"
            }
            val cleaned = bodySnippet.trim().take(180)
            return if (cleaned.isEmpty()) "$hint。未自动重试。" else "$hint：$cleaned（未自动重试）"
        }
    }

    @Volatile
    private var activeCall: Call? = null
    private val cancelled = AtomicBoolean(false)

    @Volatile
    override var partialText: String = ""
        private set

    @Volatile
    override var reasoningChars: Int = 0
        private set

    @Volatile
    private var reasoningListener: ((Int) -> Unit)? = null

    override fun setReasoningListener(listener: ((Int) -> Unit)?) {
        reasoningListener = listener
    }

    override fun cancel() {
        cancelled.set(true)
        activeCall?.cancel()
    }

    fun isCancelled(): Boolean = cancelled.get()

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
    ): StreamResult = streamComplete(
        baseUrl = baseUrl,
        apiKey = apiKey,
        model = model,
        systemPrompt = systemPrompt,
        userPrompt = userPrompt,
        outputLimit = outputLimit,
        reasoningEffort = reasoningEffort,
        jsonMode = jsonMode,
        temperature = null,
        onDelta = onDelta
    )

    override fun streamComplete(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        outputLimit: Int,
        reasoningEffort: String?,
        jsonMode: Boolean,
        temperature: Double?,
        onDelta: (chunk: String, accumulated: String) -> Unit
    ): StreamResult = streamChat(
        baseUrl = baseUrl,
        apiKey = apiKey,
        model = model,
        systemPrompt = systemPrompt,
        turns = listOf(ChatTurn("user", userPrompt)),
        outputLimit = outputLimit,
        reasoningEffort = reasoningEffort,
        jsonMode = jsonMode,
        temperature = temperature,
        onDelta = onDelta
    )

    override fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        outputLimit: Int,
        reasoningEffort: String?,
        jsonMode: Boolean,
        onDelta: (chunk: String, accumulated: String) -> Unit
    ): StreamResult = streamChat(
        baseUrl = baseUrl,
        apiKey = apiKey,
        model = model,
        systemPrompt = systemPrompt,
        turns = turns,
        outputLimit = outputLimit,
        reasoningEffort = reasoningEffort,
        jsonMode = jsonMode,
        temperature = null,
        onDelta = onDelta
    )

    override fun streamChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        turns: List<ChatTurn>,
        outputLimit: Int,
        reasoningEffort: String?,
        jsonMode: Boolean,
        temperature: Double?,
        onDelta: (chunk: String, accumulated: String) -> Unit
    ): StreamResult {
        if (cancelled.get()) {
            return StreamResult("", cancelled = true, finishReason = "cancelled", null, null, null, null, null, false)
        }
        val endpoint = normalizeEndpoint(baseUrl)
        val payload = buildChatPayload(
            model = model,
            systemPrompt = systemPrompt,
            turns = turns,
            outputLimit = outputLimit,
            stream = true,
            reasoningEffort = reasoningEffort,
            jsonMode = jsonMode,
            temperature = temperature
        )

        val requestBuilder = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Accept", "text/event-stream, application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
        if (apiKey.isNotBlank()) {
            val cleanKey = sanitizeApiKey(apiKey)
            if (cleanKey.isNotEmpty()) {
                requestBuilder.header("Authorization", "Bearer $cleanKey")
            }
        }

        val requestStartMs = System.currentTimeMillis()
        val call = SHARED_CLIENT.newCall(requestBuilder.build())
        activeCall = call

        val accumulated = StringBuilder()
        var finishReason = ""
        var providerId: String? = null
        var promptTokens: Int? = null
        var completionTokens: Int? = null
        var totalTokens: Int? = null
        var ttftMs: Long? = null
        reasoningChars = 0

        try {
            call.execute().use { response ->
                val status = response.code
                val responseBody = response.body
                if (status !in 200..299) {
                    val errorBody = responseBody?.string().orEmpty()
                    val retryAfter = parseRetryAfterSeconds(response.header("Retry-After"))
                    throw ApiHttpException(status, errorBody, retryAfter)
                }
                if (responseBody == null) {
                    throw IOException("接口未返回任何内容")
                }

                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val source = responseBody.source()

                // Fallback: if provider returned standard JSON instead of SSE stream.
                if (contentType.contains("application/json") && !contentType.contains("text/event-stream")) {
                    val raw = responseBody.string()
                    val json = JSONObject(raw)
                    providerId = json.optString("id").ifBlank { null }
                    val usage = json.optJSONObject("usage")
                    if (usage != null) {
                        promptTokens = usage.optIntOrNull("prompt_tokens")
                        completionTokens = usage.optIntOrNull("completion_tokens")
                        totalTokens = usage.optIntOrNull("total_tokens")
                    }
                    val choice = json.optJSONArray("choices")?.optJSONObject(0)
                    finishReason = choice?.optString("finish_reason").orEmpty()
                    val content = choice?.optJSONObject("message")?.optString("content").orEmpty()
                    if (content.isBlank() || content == "null") {
                        throw IOException("模型返回内容为空，请检查接口兼容性")
                    }
                    ttftMs = (System.currentTimeMillis() - requestStartMs).coerceAtLeast(1L)
                    partialText = content
                    onDelta(content, content)
                    return StreamResult(
                        text = content,
                        cancelled = cancelled.get(),
                        finishReason = finishReason,
                        providerRequestId = providerId,
                        promptTokens = promptTokens,
                        completionTokens = completionTokens,
                        totalTokens = totalTokens,
                        ttftMs = ttftMs
                    )
                }

                // True SSE parsing loop.
                while (!source.exhausted()) {
                    if (cancelled.get()) break
                    val line = source.readUtf8Line() ?: break
                    val trimmed = line.trim()
                    if (trimmed.isEmpty() || trimmed.startsWith(":")) continue
                    if (!trimmed.startsWith("data:")) continue
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break

                    val chunk = try {
                        JSONObject(data)
                    } catch (_: Exception) {
                        continue
                    }

                    // Surface provider-side mid-stream error object if present.
                    val err = chunk.optJSONObject("error")
                    if (err != null) {
                        val msg = err.optString("message", err.toString())
                        throw IOException("模型服务中断：$msg")
                    }

                    if (providerId == null) {
                        providerId = chunk.optString("id").ifBlank { null }
                    }
                    val usage = chunk.optJSONObject("usage")
                    if (usage != null) {
                        usage.optIntOrNull("prompt_tokens")?.let { promptTokens = it }
                        usage.optIntOrNull("completion_tokens")?.let { completionTokens = it }
                        usage.optIntOrNull("total_tokens")?.let { totalTokens = it }
                    }

                    val choice = chunk.optJSONArray("choices")?.optJSONObject(0) ?: continue
                    val reason = choice.optString("finish_reason")
                    if (reason.isNotEmpty() && reason != "null") finishReason = reason

                    val delta = choice.optJSONObject("delta")
                    val reasoningPiece = (delta?.opt("reasoning_content") as? String).orEmpty()
                    if (reasoningPiece.isNotEmpty()) {
                        reasoningChars += reasoningPiece.length
                        reasoningListener?.invoke(reasoningChars)
                    }
                    val isGoogleThought = delta?.optJSONObject("extra_content")
                        ?.optJSONObject("google")
                        ?.optBoolean("thought", false) == true
                    if (isGoogleThought) {
                        val thoughtPiece = (delta?.opt("content") as? String).orEmpty()
                        if (thoughtPiece.isNotEmpty()) {
                            reasoningChars += thoughtPiece.length
                            reasoningListener?.invoke(reasoningChars)
                        }
                        continue
                    }
                    val piece = delta?.opt("content") as? String ?: continue
                    if (piece.isNotEmpty()) {
                        if (ttftMs == null) {
                            ttftMs = (System.currentTimeMillis() - requestStartMs).coerceAtLeast(1L)
                        }
                        if (accumulated.length + piece.length > MAX_OUTPUT_CHARS) {
                            finishReason = "max_local_limit"
                            break
                        }
                        accumulated.append(piece)
                        val current = accumulated.toString()
                        partialText = current
                        onDelta(piece, current)
                    }
                }
            }
        } catch (e: IOException) {
            if (cancelled.get() || Thread.currentThread().isInterrupted) {
                return StreamResult(
                    text = accumulated.toString(),
                    cancelled = true,
                    finishReason = "cancelled",
                    providerRequestId = providerId,
                    promptTokens = promptTokens,
                    completionTokens = completionTokens,
                    totalTokens = totalTokens,
                    ttftMs = ttftMs,
                    receivedAnyToken = accumulated.isNotEmpty()
                )
            }
            if (e !is ApiHttpException) {
                // Evict stale/half-open mobile sockets from pool so subsequent calls get a fresh TLS handshake.
                SHARED_POOL.evictAll()
            }
            if (e is SocketTimeoutException || e is InterruptedIOException) {
                val beforeFirst = accumulated.isEmpty() && reasoningChars == 0
                val msg = when {
                    accumulated.isNotEmpty() -> "生成中途读取超时，已保留部分正文"
                    reasoningChars > 0 -> "深度推演期间网络读取超时（已推演 $reasoningChars 字），请检查网络信号后重试"
                    else -> "连接或等待首字响应超时（${e.message ?: "timeout"}）"
                }
                throw ApiTimeoutException(beforeFirstToken = beforeFirst, message = msg, cause = e)
            }
            if (e !is ApiHttpException) {
                val rawMsg = e.message.orEmpty()
                val isConnectionDrop = e is EOFException ||
                    e is SocketException ||
                    rawMsg.contains("connection closed", ignoreCase = true) ||
                    rawMsg.contains("stream was reset", ignoreCase = true) ||
                    rawMsg.contains("connection shutdown", ignoreCase = true) ||
                    rawMsg.contains("unexpected end of stream", ignoreCase = true)
                if (isConnectionDrop) {
                    val beforeFirst = accumulated.isEmpty() && reasoningChars == 0
                    val detail = rawMsg.ifBlank { e.javaClass.simpleName }
                    if (beforeFirst) {
                        throw ApiTimeoutException(
                            beforeFirstToken = true,
                            message = "网络连接中断（$detail），移动网络或远端网关关闭了空闲连接，请直接重试",
                            cause = e
                        )
                    } else {
                        throw IOException("生成中途网络连接中断（$detail），未自动重试", e)
                    }
                }
            }
            throw e
        } finally {
            activeCall = null
        }

        val finalText = accumulated.toString()
        if (!cancelled.get() && finalText.trim().isEmpty()) {
            if (reasoningChars > 0) {
                throw IOException("推理模型思考链较长（已推演 $reasoningChars 字），耗尽了当次输出上限而未输出正文，请重试或精简指令")
            }
            throw IOException("模型未返回有效正文，请检查模型 ID 或接口是否支持流式输出")
        }
        return StreamResult(
            text = finalText,
            cancelled = cancelled.get(),
            finishReason = finishReason,
            providerRequestId = providerId,
            promptTokens = promptTokens,
            completionTokens = completionTokens,
            totalTokens = totalTokens,
            ttftMs = ttftMs
        )
    }

    private fun JSONObject.optIntOrNull(key: String): Int? =
        if (has(key) && !isNull(key)) optInt(key) else null
}
