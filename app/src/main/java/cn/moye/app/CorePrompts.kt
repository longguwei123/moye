package cn.moye.app

import android.content.Context
import org.json.JSONObject
import java.io.File

data class CorePromptTemplate(
    val id: String,
    val system: String,
    val user: String
)

class CorePrompts(
    private val templates: Map<String, CorePromptTemplate>,
    private val context: Context? = null
) {
    @Volatile
    private var current: Map<String, CorePromptTemplate> = templates

    fun hasTemplate(id: String): Boolean = current.containsKey(id)

    fun templateIds(): Set<String> = current.keys

    fun get(id: String): CorePromptTemplate =
        current[id] ?: throw IllegalArgumentException("未找到提示词模板：$id")

    fun placeholders(id: String): Set<String> {
        val tpl = get(id)
        val result = LinkedHashSet<String>()
        PLACEHOLDER_REGEX.findAll(tpl.system).forEach { result += it.groupValues[1] }
        PLACEHOLDER_REGEX.findAll(tpl.user).forEach { result += it.groupValues[1] }
        return result
    }

    fun render(id: String, values: Map<String, String>): Pair<String, String> {
        val tpl = get(id)
        val required = placeholders(id)
        val missing = required.filter { !values.containsKey(it) }
        if (missing.isNotEmpty()) {
            throw IllegalArgumentException("模板 [$id] 缺少占位符：${missing.joinToString(", ")}")
        }
        val sys = replacePlaceholders(tpl.system, values)
        val usr = replacePlaceholders(tpl.user, values)
        return sys to usr
    }

    fun overriddenIds(): List<String> {
        val ctx = context ?: return emptyList()
        val file = File(ctx.filesDir, OVERRIDE_FILE)
        if (!file.exists()) return emptyList()
        return try {
            val map = LinkedHashMap<String, CorePromptTemplate>()
            parseInto(file.readText(Charsets.UTF_8), map)
            map.keys.toList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun status(): PromptPackStatus {
        val overridden = overriddenIds()
        val overriddenSet = overridden.toSet()
        val summaries = current.keys.map { id ->
            PromptTemplateSummary(id = id, version = 1, isOverridden = id in overriddenSet)
        }
        return PromptPackStatus(
            packVersion = 1,
            builtInCount = current.size,
            overriddenIds = overridden,
            templateSummaries = summaries
        )
    }

    fun overrideCount(): Int = overriddenIds().size

    fun importOverridesJson(rawJson: String): Int {
        val parsed = LinkedHashMap<String, CorePromptTemplate>()
        parseInto(rawJson, parsed)
        if (parsed.isEmpty()) throw IllegalArgumentException("未在 JSON 中找到有效的 templates 模板项")
        val ctx = context
        if (ctx != null) {
            val file = File(ctx.filesDir, OVERRIDE_FILE)
            file.writeText(rawJson, Charsets.UTF_8)
            reloadFromContext(ctx)
        } else {
            val merged = LinkedHashMap(templates)
            merged.putAll(parsed)
            current = merged
        }
        return parsed.size
    }

    fun resetOverrides() {
        val ctx = context
        if (ctx != null) {
            val file = File(ctx.filesDir, OVERRIDE_FILE)
            if (file.exists()) file.delete()
            reloadFromContext(ctx)
        } else {
            current = templates
        }
    }

    private fun reloadFromContext(ctx: Context) {
        val baseJson = ctx.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
        val overrideFile = File(ctx.filesDir, OVERRIDE_FILE)
        val overrideJson = if (overrideFile.exists()) overrideFile.readText(Charsets.UTF_8) else null
        val merged = LinkedHashMap<String, CorePromptTemplate>()
        parseInto(baseJson, merged)
        if (!overrideJson.isNullOrBlank()) {
            parseInto(overrideJson, merged)
        }
        current = merged
    }

    private fun replacePlaceholders(text: String, values: Map<String, String>): String {
        return PLACEHOLDER_REGEX.replace(text) { match ->
            val key = match.groupValues[1]
            val raw = values[key] ?: throw IllegalArgumentException("缺少占位符：$key")
            if (raw.isBlank()) fallbackFor(key) else raw
        }
    }

    companion object {
        const val ASSET_PATH = "prompts/core_v3.json"
        const val OVERRIDE_FILE = "core_prompt_overrides.json"
        private val PLACEHOLDER_REGEX = Regex("\\{\\{([a-zA-Z0-9_.]+)\\}\\}")

        const val FALLBACK_STYLE_SAMPLES =
            "（暂无样本。默认文风：白描为主，口语化，短句多，长短句交错；靠动作和对话推进；少用形容词和比喻；不解释人物心理，让读者从行为里看出来。）"
        const val FALLBACK_STYLE_PORTRAIT =
            "白描、口语化、克制，靠动作和对话推进剧情。"
        const val FALLBACK_DEFAULT = "（无）"

        fun fallbackFor(key: String): String = when (key) {
            "style.samples" -> FALLBACK_STYLE_SAMPLES
            "style.portrait" -> FALLBACK_STYLE_PORTRAIT
            else -> FALLBACK_DEFAULT
        }

        fun formatBullets(items: List<String>): String =
            items.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n") { "- $it" }

        fun fromJsonString(baseJson: String, overrideJson: String? = null): CorePrompts {
            val map = LinkedHashMap<String, CorePromptTemplate>()
            parseInto(baseJson, map)
            if (!overrideJson.isNullOrBlank()) {
                parseInto(overrideJson, map)
            }
            return CorePrompts(map)
        }

        fun loadFromAssets(context: Context): CorePrompts {
            val appCtx = context.applicationContext
            val baseJson = appCtx.assets.open(ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val overrideFile = File(appCtx.filesDir, OVERRIDE_FILE)
            val overrideJson = if (overrideFile.exists()) overrideFile.readText(Charsets.UTF_8) else null
            val map = LinkedHashMap<String, CorePromptTemplate>()
            parseInto(baseJson, map)
            if (!overrideJson.isNullOrBlank()) {
                parseInto(overrideJson, map)
            }
            return CorePrompts(map, appCtx)
        }

        fun loadFromFile(file: File, overrideFile: File? = null): CorePrompts {
            val baseJson = file.readText(Charsets.UTF_8)
            val overrideJson = if (overrideFile != null && overrideFile.exists()) overrideFile.readText(Charsets.UTF_8) else null
            return fromJsonString(baseJson, overrideJson)
        }

        private fun parseInto(raw: String, out: MutableMap<String, CorePromptTemplate>) {
            val root = JSONObject(raw)
            val templatesObj = root.optJSONObject("templates") ?: root
            val keys = templatesObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val item = templatesObj.optJSONObject(id) ?: continue
                out[id] = CorePromptTemplate(
                    id = id,
                    system = item.optString("system", ""),
                    user = item.optString("user", "")
                )
            }
        }
    }
}
