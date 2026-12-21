package cn.moye.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class EngineKeyStore(private val context: Context) {

    private val vault = Vault(context.applicationContext)
    private val pricePrefs = context.applicationContext.getSharedPreferences("engine_prices", Context.MODE_PRIVATE)

    fun saveDeepSeekKey(key: String) {
        vault.save(KEY_DEEPSEEK, key.trim())
    }

    fun loadDeepSeekKey(): String {
        val v3 = safeRead(KEY_DEEPSEEK)
        if (v3.isNotEmpty()) return v3
        return findLegacyKeyByHost("api.deepseek.com")
    }

    fun saveGeminiKey(key: String) {
        vault.save(KEY_GEMINI, key.trim())
    }

    fun loadGeminiKey(): String {
        val v3 = safeRead(KEY_GEMINI)
        if (v3.isNotEmpty()) return v3
        return findLegacyKeyByHost("generativelanguage.googleapis.com")
    }

    fun saveCustomEndpoints(endpoints: List<ModelEndpoint>) {
        val arr = JSONArray()
        endpoints.forEach { arr.put(it.toJson()) }
        vault.save(KEY_CUSTOM, arr.toString())
    }

    fun loadCustomEndpoints(): List<ModelEndpoint> {
        val raw = safeRead(KEY_CUSTOM)
        if (raw.isEmpty()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<ModelEndpoint>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val ep = ModelEndpoint.fromJson(obj)
                if (ep.isConfigured) list += ep
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveModelPrices(model: String, inputPerMillion: Double, outputPerMillion: Double) {
        val key = model.trim()
        if (key.isEmpty()) return
        pricePrefs.edit()
            .putString(key, JSONObject().put("in", inputPerMillion).put("out", outputPerMillion).toString())
            .apply()
    }

    fun loadModelPrices(model: String): Pair<Double, Double> {
        val raw = pricePrefs.getString(model.trim(), "") ?: ""
        if (raw.isBlank()) return defaultPrices(model)
        return try {
            val obj = JSONObject(raw)
            obj.optDouble("in", 0.0) to obj.optDouble("out", 0.0)
        } catch (_: Exception) {
            defaultPrices(model)
        }
    }

    private fun defaultPrices(model: String): Pair<Double, Double> {
        val m = model.trim().lowercase(java.util.Locale.US)
        return when {
            m.contains("deepseek-v4-pro") -> 4.0 to 16.0
            m.contains("deepseek-flash") -> 1.0 to 2.0
            m.contains("gemini") -> 0.0 to 0.0
            else -> 0.0 to 0.0
        }
    }

    private fun safeRead(key: String): String = try {
        vault.read(key).trim()
    } catch (_: Exception) {
        ""
    }

    private fun findLegacyKeyByHost(hostSubstring: String): String {
        val legacySlots = listOf(
            "__primary__",
            "Writer",
            "override:Architect",
            "override:Planner",
            "override:Writer",
            "override:Context",
            "override:Critic"
        )
        for (slot in legacySlots) {
            val raw = safeRead(slot)
            if (raw.isEmpty()) continue
            try {
                val obj = JSONObject(raw)
                val url = obj.optString("url", "")
                val key = obj.optString("key", "").trim()
                if (url.contains(hostSubstring, ignoreCase = true) && key.isNotEmpty()) {
                    return key
                }
            } catch (_: Exception) {
                // Ignore malformed legacy entry
            }
        }
        return ""
    }

    companion object {
        private const val KEY_DEEPSEEK = "v3key:deepseek"
        private const val KEY_GEMINI = "v3key:gemini"
        private const val KEY_CUSTOM = "v3key:custom"

        fun maskKey(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return "未配置"
            if (trimmed.length <= 4) return "••••"
            return "••••" + trimmed.takeLast(4)
        }
    }
}
