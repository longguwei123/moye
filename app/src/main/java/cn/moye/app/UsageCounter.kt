package cn.moye.app

import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

interface KeyValueStore {
    fun getString(key: String, defaultValue: String = ""): String
    fun putString(key: String, value: String)
    fun remove(key: String)
    fun allKeys(): Set<String>
}

class SharedPrefsKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun getString(key: String, defaultValue: String): String =
        prefs.getString(key, defaultValue) ?: defaultValue

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    override fun allKeys(): Set<String> = prefs.all.keys
}

class InMemoryKeyValueStore : KeyValueStore {
    private val map = LinkedHashMap<String, String>()
    override fun getString(key: String, defaultValue: String): String = map[key] ?: defaultValue
    override fun putString(key: String, value: String) {
        map[key] = value
    }

    override fun remove(key: String) {
        map.remove(key)
    }

    override fun allKeys(): Set<String> = map.keys.toSet()
}

enum class UsageLimitStatus {
    OK,
    WARNING_80,
    REACHED_100
}

@Immutable
data class ModelUsageSummary(
    val datePt: String,
    val model: String,
    val requests: Int,
    val promptTokens: Long,
    val completionTokens: Long,
    val totalTokens: Long,
    val rateLimitHits: Int,
    val estimatedCostCny: Double,
    val dailyLimit: Int?,
    val limitStatus: UsageLimitStatus
)

/**
 * Local daily usage counter aggregated by Pacific Time date + model ID.
 * Stores data under SharedPreferences keys prefixed with "usage:" (Redline 5 compliant).
 */
class UsageCounter(
    private val store: KeyValueStore,
    private val clock: () -> Long = System::currentTimeMillis
) {
    companion object {
        private const val USAGE_PREFIX = "usage:day:"
        private const val LIMIT_PREFIX = "usage:limit:"
        private val PACIFIC_ZONE: ZoneId = ZoneId.of("America/Los_Angeles")
        private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

        fun pacificDateKey(nowMs: Long): String =
            Instant.ofEpochMilli(nowMs).atZone(PACIFIC_ZONE).toLocalDate().format(DATE_FMT)

        fun nextPacificMidnightMs(nowMs: Long): Long {
            val zdt = Instant.ofEpochMilli(nowMs).atZone(PACIFIC_ZONE)
            return zdt.toLocalDate().plusDays(1).atStartOfDay(PACIFIC_ZONE).toInstant().toEpochMilli()
        }

        fun estimateCostCny(
            model: String,
            promptTokens: Int?,
            completionTokens: Int?,
            inputPricePerMillion: String,
            outputPricePerMillion: String
        ): Double {
            if (model.contains("gemini", ignoreCase = true) && inputPricePerMillion.isBlank() && outputPricePerMillion.isBlank()) {
                return 0.0
            }
            val inPrice = inputPricePerMillion.trim().toDoubleOrNull() ?: 0.0
            val outPrice = outputPricePerMillion.trim().toDoubleOrNull() ?: 0.0
            if (inPrice <= 0.0 && outPrice <= 0.0) return 0.0
            val inCost = (promptTokens ?: 0).coerceAtLeast(0) * inPrice / 1_000_000.0
            val outCost = (completionTokens ?: 0).coerceAtLeast(0) * outPrice / 1_000_000.0
            return inCost + outCost
        }

        fun computeLimitStatus(requests: Int, dailyLimit: Int?): UsageLimitStatus {
            if (dailyLimit == null || dailyLimit <= 0) return UsageLimitStatus.OK
            if (requests >= dailyLimit) return UsageLimitStatus.REACHED_100
            if (requests * 100 >= dailyLimit * 80) return UsageLimitStatus.WARNING_80
            return UsageLimitStatus.OK
        }
    }

    @Synchronized
    fun recordCall(
        model: String,
        promptTokens: Int? = null,
        completionTokens: Int? = null,
        totalTokens: Int? = null,
        inputPricePerMillion: String = "",
        outputPricePerMillion: String = "",
        isRateLimit429: Boolean = false,
        nowMs: Long = clock()
    ): ModelUsageSummary {
        val cleanModel = model.trim().ifEmpty { "unknown" }
        val dateKey = pacificDateKey(nowMs)
        val storageKey = "$USAGE_PREFIX$dateKey:$cleanModel"
        val current = parseRecord(store.getString(storageKey))

        val addPrompt = (promptTokens ?: 0).coerceAtLeast(0).toLong()
        val addCompletion = (completionTokens ?: 0).coerceAtLeast(0).toLong()
        val addTotal = (totalTokens ?: (addPrompt + addCompletion).toInt()).coerceAtLeast(0).toLong()
        val addCost = estimateCostCny(
            model = cleanModel,
            promptTokens = promptTokens,
            completionTokens = completionTokens,
            inputPricePerMillion = inputPricePerMillion,
            outputPricePerMillion = outputPricePerMillion
        )

        val nextRequests = current.optInt("requests", 0) + if (isRateLimit429) 0 else 1
        val nextPrompt = current.optLong("promptTokens", 0L) + addPrompt
        val nextCompletion = current.optLong("completionTokens", 0L) + addCompletion
        val nextTotal = current.optLong("totalTokens", 0L) + addTotal
        val next429 = current.optInt("rateLimitHits", 0) + if (isRateLimit429) 1 else 0
        val nextCost = current.optDouble("costCny", 0.0) + addCost

        val updated = JSONObject()
            .put("model", cleanModel)
            .put("datePt", dateKey)
            .put("requests", nextRequests)
            .put("promptTokens", nextPrompt)
            .put("completionTokens", nextCompletion)
            .put("totalTokens", nextTotal)
            .put("rateLimitHits", next429)
            .put("costCny", nextCost)
        store.putString(storageKey, updated.toString())

        val limit = getDailyLimit(cleanModel)
        return ModelUsageSummary(
            datePt = dateKey,
            model = cleanModel,
            requests = nextRequests,
            promptTokens = nextPrompt,
            completionTokens = nextCompletion,
            totalTokens = nextTotal,
            rateLimitHits = next429,
            estimatedCostCny = nextCost,
            dailyLimit = limit,
            limitStatus = computeLimitStatus(nextRequests, limit)
        )
    }

    @Synchronized
    fun setDailyLimit(model: String, limit: Int?) {
        val cleanModel = model.trim()
        if (cleanModel.isEmpty()) return
        val key = "$LIMIT_PREFIX$cleanModel"
        if (limit == null || limit <= 0) {
            store.remove(key)
        } else {
            store.putString(key, limit.toString())
        }
    }

    @Synchronized
    fun getDailyLimit(model: String): Int? {
        val cleanModel = model.trim()
        if (cleanModel.isEmpty()) return null
        return store.getString("$LIMIT_PREFIX$cleanModel").trim().toIntOrNull()?.takeIf { it > 0 }
    }

    @Synchronized
    fun limitStatus(model: String, nowMs: Long = clock()): UsageLimitStatus {
        val cleanModel = model.trim()
        val limit = getDailyLimit(cleanModel) ?: return UsageLimitStatus.OK
        val dateKey = pacificDateKey(nowMs)
        val rec = parseRecord(store.getString("$USAGE_PREFIX$dateKey:$cleanModel"))
        return computeLimitStatus(rec.optInt("requests", 0), limit)
    }

    fun isLimitReached(model: String, nowMs: Long = clock()): Boolean =
        limitStatus(model, nowMs) == UsageLimitStatus.REACHED_100

    @Synchronized
    fun todaySummaries(nowMs: Long = clock()): List<ModelUsageSummary> {
        val dateKey = pacificDateKey(nowMs)
        val prefix = "$USAGE_PREFIX$dateKey:"
        return store.allKeys()
            .filter { it.startsWith(prefix) }
            .mapNotNull { key ->
                val raw = store.getString(key)
                if (raw.isBlank()) return@mapNotNull null
                val obj = parseRecord(raw)
                val model = obj.optString("model").ifBlank { key.removePrefix(prefix) }
                val requests = obj.optInt("requests", 0)
                val limit = getDailyLimit(model)
                ModelUsageSummary(
                    datePt = dateKey,
                    model = model,
                    requests = requests,
                    promptTokens = obj.optLong("promptTokens", 0L),
                    completionTokens = obj.optLong("completionTokens", 0L),
                    totalTokens = obj.optLong("totalTokens", 0L),
                    rateLimitHits = obj.optInt("rateLimitHits", 0),
                    estimatedCostCny = obj.optDouble("costCny", 0.0),
                    dailyLimit = limit,
                    limitStatus = computeLimitStatus(requests, limit)
                )
            }
            .sortedByDescending { it.requests }
    }

    private fun parseRecord(raw: String): JSONObject =
        if (raw.isBlank()) JSONObject()
        else try {
            JSONObject(raw)
        } catch (_: Exception) {
            JSONObject()
        }
}
