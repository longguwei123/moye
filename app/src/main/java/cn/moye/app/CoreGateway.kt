package cn.moye.app

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class CoreResult(
    val text: String,
    val model: String,
    val cancelled: Boolean,
    val requestId: String = "",
    val ttftMs: Long? = null,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val totalTokens: Int? = null
)

interface CoreLlm {
    fun run(
        task: CoreTask,
        system: String,
        user: String,
        roleOverride: Int? = null,
        onDelta: (String) -> Unit = {},
        onNotice: (String) -> Unit = {}
    ): CoreResult

    fun chat(
        task: CoreTask,
        system: String,
        turns: List<ChatTurn>,
        roleOverride: Int? = null,
        onDelta: (String) -> Unit = {},
        onNotice: (String) -> Unit = {}
    ): CoreResult

    fun cancel()
}

data class CoreRequestLogEntry(
    val time: Long,
    val task: String,
    val model: String,
    val system: String,
    val user: String,
    val output: String,
    val promptTokens: Int?,
    val completionTokens: Int?,
    val ttftMs: Long?,
    val error: String
)

object CoreRequestLogStore {
    private const val DIR_NAME = "core_requests"
    private const val RETENTION_DAYS = 7L

    private fun dir(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private fun dateStamp(nowMs: Long): String {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        fmt.timeZone = TimeZone.getDefault()
        return fmt.format(Date(nowMs))
    }

    fun redactSecrets(text: String, secrets: Collection<String>): String {
        if (text.isEmpty() || secrets.isEmpty()) return text
        var out = text
        for (raw in secrets) {
            val clean = raw.trim()
            if (clean.length >= 6) {
                out = out.replace(clean, "***")
            }
            val sanitized = StreamingApi.sanitizeApiKey(clean)
            if (sanitized.length >= 6 && sanitized != clean) {
                out = out.replace(sanitized, "***")
            }
        }
        return out
    }

    fun append(
        context: Context,
        entry: CoreRequestLogEntry,
        secretsToRedact: Collection<String> = emptyList()
    ) {
        try {
            val folder = dir(context)
            val file = File(folder, "${dateStamp(entry.time)}.jsonl")
            val obj = JSONObject()
                .put("time", entry.time)
                .put("task", entry.task)
                .put("model", entry.model)
                .put("system", redactSecrets(entry.system, secretsToRedact))
                .put("user", redactSecrets(entry.user, secretsToRedact))
                .put("output", redactSecrets(entry.output, secretsToRedact))
                .put("promptTokens", entry.promptTokens ?: JSONObject.NULL)
                .put("completionTokens", entry.completionTokens ?: JSONObject.NULL)
                .put("ttftMs", entry.ttftMs ?: JSONObject.NULL)
                .put("error", redactSecrets(entry.error, secretsToRedact))
            synchronized(this) {
                file.appendText(obj.toString() + "\n", Charsets.UTF_8)
                pruneOldFiles(folder, entry.time)
            }
        } catch (_: Exception) {
            // Never fail the AI request due to diagnostic logging.
        }
    }

    fun listRecent(context: Context, limit: Int = 120): List<CoreRequestLogEntry> {
        val folder = dir(context)
        val files = folder.listFiles { f -> f.isFile && f.name.endsWith(".jsonl") }
            ?.sortedByDescending { it.name }
            ?: return emptyList()
        val entries = mutableListOf<CoreRequestLogEntry>()
        for (file in files) {
            val lines = try {
                file.readLines(Charsets.UTF_8)
            } catch (_: Exception) {
                continue
            }
            for (i in lines.indices.reversed()) {
                val line = lines[i].trim()
                if (line.isEmpty()) continue
                try {
                    val o = JSONObject(line)
                    entries += CoreRequestLogEntry(
                        time = o.optLong("time", 0L),
                        task = o.optString("task"),
                        model = o.optString("model"),
                        system = o.optString("system"),
                        user = o.optString("user"),
                        output = o.optString("output"),
                        promptTokens = if (o.isNull("promptTokens")) null else o.optInt("promptTokens"),
                        completionTokens = if (o.isNull("completionTokens")) null else o.optInt("completionTokens"),
                        ttftMs = if (o.isNull("ttftMs")) null else o.optLong("ttftMs"),
                        error = o.optString("error")
                    )
                    if (entries.size >= limit) return entries
                } catch (_: Exception) {
                }
            }
        }
        return entries
    }

    private fun pruneOldFiles(folder: File, nowMs: Long) {
        val cutoff = nowMs - RETENTION_DAYS * 24L * 60L * 60L * 1000L
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = TimeZone.getDefault() }
        folder.listFiles { f -> f.isFile && f.name.endsWith(".jsonl") }?.forEach { file ->
            val stem = file.name.removeSuffix(".jsonl")
            val parsed = try { fmt.parse(stem)?.time } catch (_: Exception) { null }
            if (parsed != null && parsed < cutoff) {
                file.delete()
            }
        }
    }
}

class CoreGateway(
    private val context: Context,
    private val repository: MoyeRepository,
    private val bookIdProvider: () -> String? = { null },
    private val autoSwitchProvider: () -> Boolean = { repository.loadEditorPrefs().autoSwitchModel }
) : CoreLlm {

    @Volatile
    private var activeRouter: ModelRouter? = null

    val partialText: String
        get() = activeRouter?.partialText.orEmpty()

    override fun cancel() {
        activeRouter?.cancel()
    }

    fun runWithOptions(
        task: CoreTask,
        system: String,
        user: String,
        roleOverride: Int? = null,
        temperatureOverride: Double? = null,
        bookId: String? = bookIdProvider(),
        taskLabel: String = task.label,
        onReasoningProgress: (Int) -> Unit = {},
        onAttemptModel: (String, String) -> Unit = { _, _ -> },
        onDelta: (String) -> Unit = {},
        onNotice: (String) -> Unit = {}
    ): CoreResult {
        val effectiveRole = roleOverride ?: task.roleIndex
        val candidates = repository.candidatesForRole(effectiveRole)
        val lease = AiKeepAliveManager.acquire(context, taskLabel)
        val router = ModelRouter(
            cooldowns = repository.cooldownTracker,
            usageCounter = repository.usageCounter
        )
        activeRouter = router
        var currentPrepared: MoyeRepository.PreparedAiCall? = null
        var lastRequestId = ""
        val secrets = candidates.map { it.apiKey }.filter { it.isNotBlank() }
        try {
            val routed = router.execute(
                candidates = candidates,
                autoSwitch = autoSwitchProvider(),
                systemPrompt = system,
                userPrompt = user,
                outputLimit = task.outputLimit,
                reasoningLevel = task.reasoning,
                jsonMode = task.jsonMode,
                temperature = temperatureOverride ?: task.temperature,
                prepareAttempt = { ep ->
                    val prep = repository.prepareTemplatedAiCall(
                        bookId = bookId,
                        roleIndex = effectiveRole,
                        taskLabel = taskLabel,
                        systemPrompt = system,
                        userPrompt = user,
                        outputLimit = task.outputLimit,
                        endpoint = ep
                    )
                    currentPrepared = prep
                    lastRequestId = prep.requestId
                    onAttemptModel(ep.model, prep.requestId)
                    PreparedAttemptPrompt(prep.systemPrompt, prep.userPrompt, prep.outputLimit)
                },
                onAttemptFinish = { ep, res, err ->
                    currentPrepared?.let { repository.finishAiCall(it, res, err) }
                    currentPrepared = null
                    CoreRequestLogStore.append(
                        context = context,
                        entry = CoreRequestLogEntry(
                            time = System.currentTimeMillis(),
                            task = task.name,
                            model = ep.model,
                            system = system,
                            user = user,
                            output = res?.text.orEmpty(),
                            promptTokens = res?.promptTokens,
                            completionTokens = res?.completionTokens,
                            ttftMs = res?.ttftMs,
                            error = err?.message.orEmpty()
                        ),
                        secretsToRedact = secrets + listOf(ep.apiKey)
                    )
                },
                onNotice = onNotice,
                onReasoningProgress = onReasoningProgress,
                onDelta = { _, accumulated -> onDelta(accumulated) }
            )
            val r = routed.result
            return CoreResult(
                text = r.text,
                model = routed.endpoint.model,
                cancelled = r.cancelled,
                requestId = lastRequestId,
                ttftMs = r.ttftMs,
                promptTokens = r.promptTokens,
                completionTokens = r.completionTokens,
                totalTokens = r.totalTokens
            )
        } finally {
            activeRouter = null
            AiKeepAliveManager.release(context, lease)
        }
    }

    override fun run(
        task: CoreTask,
        system: String,
        user: String,
        roleOverride: Int?,
        onDelta: (String) -> Unit,
        onNotice: (String) -> Unit
    ): CoreResult = runWithOptions(
        task = task,
        system = system,
        user = user,
        roleOverride = roleOverride,
        onDelta = onDelta,
        onNotice = onNotice
    )

    fun chatWithOptions(
        task: CoreTask,
        system: String,
        turns: List<ChatTurn>,
        roleOverride: Int? = null,
        bookId: String? = bookIdProvider(),
        taskLabel: String = task.label,
        onReasoningProgress: (Int) -> Unit = {},
        onAttemptModel: (String) -> Unit = {},
        onDelta: (String) -> Unit = {},
        onNotice: (String) -> Unit = {}
    ): CoreResult {
        val effectiveRole = roleOverride ?: task.roleIndex
        val candidates = repository.candidatesForRole(effectiveRole)
        val lease = AiKeepAliveManager.acquire(context, taskLabel)
        val router = ModelRouter(
            cooldowns = repository.cooldownTracker,
            usageCounter = repository.usageCounter
        )
        activeRouter = router
        var currentPrepared: MoyeRepository.PreparedAiCall? = null
        var lastRequestId = ""
        val secrets = candidates.map { it.apiKey }.filter { it.isNotBlank() }
        val userSummary = turns.joinToString("\n\n") { "[${it.role}] ${it.content}" }
        try {
            val routed = router.executeChat(
                candidates = candidates,
                autoSwitch = autoSwitchProvider(),
                systemPrompt = system,
                turns = turns,
                outputLimit = task.outputLimit,
                reasoningLevel = task.reasoning,
                jsonMode = task.jsonMode,
                temperature = task.temperature,
                onAttemptStart = { ep ->
                    val prep = repository.prepareTemplatedAiCall(
                        bookId = bookId,
                        roleIndex = effectiveRole,
                        taskLabel = taskLabel,
                        systemPrompt = system,
                        userPrompt = userSummary.takeLast(4000),
                        outputLimit = task.outputLimit,
                        endpoint = ep
                    )
                    currentPrepared = prep
                    lastRequestId = prep.requestId
                    onAttemptModel(ep.model)
                },
                onAttemptFinish = { ep, res, err ->
                    currentPrepared?.let { repository.finishAiCall(it, res, err) }
                    currentPrepared = null
                    CoreRequestLogStore.append(
                        context = context,
                        entry = CoreRequestLogEntry(
                            time = System.currentTimeMillis(),
                            task = task.name,
                            model = ep.model,
                            system = system,
                            user = userSummary,
                            output = res?.text.orEmpty(),
                            promptTokens = res?.promptTokens,
                            completionTokens = res?.completionTokens,
                            ttftMs = res?.ttftMs,
                            error = err?.message.orEmpty()
                        ),
                        secretsToRedact = secrets + listOf(ep.apiKey)
                    )
                },
                onNotice = onNotice,
                onReasoningProgress = onReasoningProgress,
                onDelta = { _, accumulated -> onDelta(accumulated) }
            )
            val r = routed.result
            return CoreResult(
                text = r.text,
                model = routed.endpoint.model,
                cancelled = r.cancelled,
                requestId = lastRequestId,
                ttftMs = r.ttftMs,
                promptTokens = r.promptTokens,
                completionTokens = r.completionTokens,
                totalTokens = r.totalTokens
            )
        } finally {
            activeRouter = null
            AiKeepAliveManager.release(context, lease)
        }
    }

    override fun chat(
        task: CoreTask,
        system: String,
        turns: List<ChatTurn>,
        roleOverride: Int?,
        onDelta: (String) -> Unit,
        onNotice: (String) -> Unit
    ): CoreResult = chatWithOptions(
        task = task,
        system = system,
        turns = turns,
        roleOverride = roleOverride,
        onDelta = onDelta,
        onNotice = onNotice
    )
}

sealed class CoreJsonResult<out T> {
    data class Ok<T>(
        val value: T,
        val raw: String,
        val model: String,
        val repaired: Boolean = false,
        val requestId: String = ""
    ) : CoreJsonResult<T>()

    data class Failed(
        val raw: String,
        val error: String = ""
    ) : CoreJsonResult<Nothing>()
}

object CoreJson {
    private const val FALLBACK_REPAIR_SYSTEM =
        "你是 JSON 修复工具。把内容修成合法 JSON：保留原有数据，补全括号和引号，删掉 JSON 之外的文字。只输出 JSON。"

    fun extractJsonObject(raw: String): String? {
        var text = raw.trim()
        if (text.isEmpty()) return null
        if (text.contains("```")) {
            text = text
                .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("```\\s*$"), "")
                .trim()
        }
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }

    fun <T> parse(raw: String, parser: (JSONObject) -> T): T? {
        val cleaned = extractJsonObject(raw) ?: return null
        return try {
            parser(JSONObject(cleaned))
        } catch (_: Exception) {
            null
        }
    }

    fun <T> run(
        llm: CoreLlm,
        task: CoreTask,
        system: String,
        user: String,
        parser: (JSONObject) -> T,
        roleOverride: Int? = null,
        schemaHint: String = "",
        repairPromptProvider: ((schema: String, raw: String) -> Pair<String, String>)? = null,
        onNotice: (String) -> Unit = {}
    ): CoreJsonResult<T> {
        val first = llm.run(
            task = task,
            system = system,
            user = user,
            roleOverride = roleOverride,
            onNotice = onNotice
        )
        val parsedFirst = parse(first.text, parser)
        if (parsedFirst != null) {
            return CoreJsonResult.Ok(
                value = parsedFirst,
                raw = first.text,
                model = first.model,
                repaired = false,
                requestId = first.requestId
            )
        }
        if (first.cancelled) {
            return CoreJsonResult.Failed(first.text, "已取消生成")
        }

        onNotice("${task.label} 返回格式有偏差，正在尝试修复 1 次…")
        val (repairSys, repairUser) = if (repairPromptProvider != null) {
            repairPromptProvider(schemaHint, first.text)
        } else {
            FALLBACK_REPAIR_SYSTEM to
                "期望的结构：\n${schemaHint.ifBlank { "（无）" }}\n\n需要修复的内容：\n${first.text}"
        }
        val repaired = llm.run(
            task = CoreTask.REPAIR,
            system = repairSys,
            user = repairUser,
            onNotice = onNotice
        )
        val parsedRepaired = parse(repaired.text, parser)
        return if (parsedRepaired != null) {
            CoreJsonResult.Ok(
                value = parsedRepaired,
                raw = repaired.text,
                model = repaired.model,
                repaired = true,
                requestId = repaired.requestId
            )
        } else {
            CoreJsonResult.Failed(
                raw = repaired.text.ifBlank { first.text },
                error = "JSON 解析失败（已尝试修复 1 次仍无法解析）"
            )
        }
    }
}
