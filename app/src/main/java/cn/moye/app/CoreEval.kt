package cn.moye.app

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class CoreEvalVariant(
    val id: String,
    val modelName: String,
    val promptVersion: String // "v3" | "v3_no_samples"
)

data class CoreEvalOutput(
    val variantId: String,
    val modelName: String,
    val promptVersion: String,
    val text: String,
    val lintScore: Double,
    val latencyMs: Long,
    val totalTokens: Int
)

data class CoreEvalVote(
    val variantA: String,
    val variantB: String,
    val winner: String // "A" | "B" | "TIE"
)

data class CoreEvalStats(
    val variantId: String,
    val modelName: String,
    val promptVersion: String,
    val wins: Int,
    val matches: Int,
    val winRate: Double,
    val avgLintScore: Double,
    val avgLatencyMs: Long,
    val avgTokens: Int
)

data class CoreEvalSession(
    val id: String,
    val title: String,
    val frozenContext: Map<String, String>,
    val outputs: List<CoreEvalOutput> = emptyList(),
    val votes: List<CoreEvalVote> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("createdAt", createdAt)
        .put("frozenContext", JSONObject(frozenContext))
        .put("outputs", JSONArray().apply {
            outputs.forEach { o ->
                put(
                    JSONObject()
                        .put("variantId", o.variantId)
                        .put("modelName", o.modelName)
                        .put("promptVersion", o.promptVersion)
                        .put("text", o.text)
                        .put("lintScore", o.lintScore)
                        .put("latencyMs", o.latencyMs)
                        .put("totalTokens", o.totalTokens)
                )
            }
        })
        .put("votes", JSONArray().apply {
            votes.forEach { v ->
                put(
                    JSONObject()
                        .put("variantA", v.variantA)
                        .put("variantB", v.variantB)
                        .put("winner", v.winner)
                )
            }
        })

    companion object {
        fun fromJson(obj: JSONObject): CoreEvalSession {
            val ctxObj = obj.optJSONObject("frozenContext") ?: JSONObject()
            val ctx = LinkedHashMap<String, String>()
            ctxObj.keys().forEach { k -> ctx[k] = ctxObj.optString(k) }
            val outs = mutableListOf<CoreEvalOutput>()
            val outArr = obj.optJSONArray("outputs")
            if (outArr != null) {
                for (i in 0 until outArr.length()) {
                    val o = outArr.optJSONObject(i) ?: continue
                    outs += CoreEvalOutput(
                        variantId = o.optString("variantId"),
                        modelName = o.optString("modelName"),
                        promptVersion = o.optString("promptVersion", "v3"),
                        text = o.optString("text"),
                        lintScore = o.optDouble("lintScore", 0.0),
                        latencyMs = o.optLong("latencyMs", 0L),
                        totalTokens = o.optInt("totalTokens", 0)
                    )
                }
            }
            val vs = mutableListOf<CoreEvalVote>()
            val vArr = obj.optJSONArray("votes")
            if (vArr != null) {
                for (i in 0 until vArr.length()) {
                    val v = vArr.optJSONObject(i) ?: continue
                    vs += CoreEvalVote(v.optString("variantA"), v.optString("variantB"), v.optString("winner"))
                }
            }
            return CoreEvalSession(
                id = obj.optString("id"),
                title = obj.optString("title"),
                frozenContext = ctx,
                outputs = outs,
                votes = vs,
                createdAt = obj.optLong("createdAt", 0L)
            )
        }
    }
}

object CoreEvalEngine {

    fun computeStats(session: CoreEvalSession): List<CoreEvalStats> {
        val grouped = session.outputs.groupBy { it.variantId }
        return grouped.map { (variantId, outs) ->
            var wins = 0
            var matches = 0
            for (v in session.votes) {
                if (v.variantA == variantId || v.variantB == variantId) {
                    matches++
                    if ((v.variantA == variantId && v.winner == "A") ||
                        (v.variantB == variantId && v.winner == "B")
                    ) {
                        wins++
                    }
                }
            }
            val first = outs.first()
            CoreEvalStats(
                variantId = variantId,
                modelName = first.modelName,
                promptVersion = first.promptVersion,
                wins = wins,
                matches = matches,
                winRate = if (matches == 0) 0.0 else wins.toDouble() / matches.toDouble(),
                avgLintScore = outs.map { it.lintScore }.average(),
                avgLatencyMs = outs.map { it.latencyMs }.average().toLong(),
                avgTokens = outs.map { it.totalTokens }.average().toInt()
            )
        }.sortedByDescending { it.winRate }
    }

    fun saveSession(dir: File, session: CoreEvalSession) {
        dir.mkdirs()
        File(dir, "${session.id}.json").writeText(session.toJson().toString(2), Charsets.UTF_8)
    }

    fun loadSessions(dir: File): List<CoreEvalSession> {
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { file ->
                try {
                    CoreEvalSession.fromJson(JSONObject(file.readText(Charsets.UTF_8)))
                } catch (_: Exception) {
                    null
                }
            } ?: emptyList()
    }
}
