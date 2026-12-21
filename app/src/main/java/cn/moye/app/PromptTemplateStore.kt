package cn.moye.app

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

@Immutable
data class PromptTemplate(
    val id: String,
    val version: Int,
    val system: String,
    val user: String,
    val placeholders: List<String>,
    val isOverridden: Boolean = false
)

@Immutable
data class PromptPackStatus(
    val packVersion: Int = 1,
    val builtInCount: Int = 0,
    val overriddenIds: List<String> = emptyList(),
    val templateSummaries: List<PromptTemplateSummary> = emptyList()
)

@Immutable
data class PromptTemplateSummary(
    val id: String,
    val version: Int,
    val isOverridden: Boolean
)

/**
 * Externalized prompt template store (Redline 5 compliant):
 * - Built-in templates loaded from assets/prompts/prompt_pack.json
 * - User overrides persisted in app-private files/prompt_overrides.json
 * - Strict placeholder validation before importing any override
 */
class PromptTemplateStore(
    private val loadBuiltInJson: () -> String,
    private val readOverridesJson: () -> String,
    private val writeOverridesJson: (String) -> Unit
) {
    companion object {
        const val ASSET_PATH = "prompts/prompt_pack.json"
        const val OVERRIDE_FILE_NAME = "prompt_overrides.json"
        private val PLACEHOLDER_REGEX = Regex("\\{\\{([a-zA-Z0-9_.]+)\\}\\}")

        fun fromContext(context: Context): PromptTemplateStore {
            val appCtx = context.applicationContext
            val overrideFile = File(appCtx.filesDir, OVERRIDE_FILE_NAME)
            return PromptTemplateStore(
                loadBuiltInJson = {
                    try {
                        appCtx.assets.open(ASSET_PATH).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
                    } catch (_: Exception) {
                        """{"packVersion":1,"templates":{}}"""
                    }
                },
                readOverridesJson = {
                    if (overrideFile.exists()) {
                        overrideFile.readText(StandardCharsets.UTF_8)
                    } else ""
                },
                writeOverridesJson = { json ->
                    if (json.isBlank()) {
                        if (overrideFile.exists()) overrideFile.delete()
                    } else {
                        overrideFile.writeText(json, StandardCharsets.UTF_8)
                    }
                }
            )
        }

        fun extractPlaceholders(text: String): Set<String> =
            PLACEHOLDER_REGEX.findAll(text).map { it.groupValues[1] }.toSet()

        fun validateTemplate(
            template: PromptTemplate,
            requiredPlaceholders: Set<String> = emptySet()
        ) {
            if (template.id.isBlank()) {
                throw IllegalArgumentException("模板 ID 不能为空")
            }
            if (template.system.isBlank() && template.user.isBlank()) {
                throw IllegalArgumentException("模板「${template.id}」的 system 与 user 不能同时为空")
            }
            val declared = template.placeholders.toSet()
            val usedInSystem = extractPlaceholders(template.system)
            val usedInUser = extractPlaceholders(template.user)
            val allUsed = usedInSystem + usedInUser
            val undeclared = allUsed - declared
            if (undeclared.isNotEmpty()) {
                throw IllegalArgumentException(
                    "模板「${template.id}」包含未声明的占位符：${undeclared.sorted().joinToString(", ")}"
                )
            }
            val missingRequired = requiredPlaceholders - allUsed
            if (missingRequired.isNotEmpty()) {
                throw IllegalArgumentException(
                    "模板「${template.id}」缺少必需占位符：${missingRequired.sorted().joinToString(", ")}"
                )
            }
        }

        fun renderText(templateText: String, values: Map<String, String>): String {
            return PLACEHOLDER_REGEX.replace(templateText) { match ->
                val key = match.groupValues[1]
                values[key] ?: ""
            }
        }

        fun parsePack(rawJson: String, isOverride: Boolean): Pair<Int, Map<String, PromptTemplate>> {
            if (rawJson.isBlank()) return 1 to emptyMap()
            val obj = JSONObject(rawJson)
            val packVersion = obj.optInt("packVersion", 1)
            val templatesObj = obj.optJSONObject("templates") ?: return packVersion to emptyMap()
            val result = LinkedHashMap<String, PromptTemplate>()
            val keys = templatesObj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val item = templatesObj.optJSONObject(id) ?: continue
                val phArr = item.optJSONArray("placeholders") ?: JSONArray()
                val phList = mutableListOf<String>()
                for (i in 0 until phArr.length()) {
                    val v = phArr.optString(i).trim()
                    if (v.isNotEmpty()) phList += v
                }
                result[id] = PromptTemplate(
                    id = id,
                    version = item.optInt("version", 1),
                    system = item.optString("system"),
                    user = item.optString("user"),
                    placeholders = phList,
                    isOverridden = isOverride
                )
            }
            return packVersion to result
        }

        private fun serializeOverrides(packVersion: Int, map: Map<String, PromptTemplate>): String {
            if (map.isEmpty()) return ""
            val templatesObj = JSONObject()
            for ((id, tpl) in map) {
                val phArr = JSONArray()
                tpl.placeholders.forEach { phArr.put(it) }
                templatesObj.put(
                    id,
                    JSONObject()
                        .put("version", tpl.version)
                        .put("system", tpl.system)
                        .put("user", tpl.user)
                        .put("placeholders", phArr)
                )
            }
            return JSONObject()
                .put("packVersion", packVersion)
                .put("templates", templatesObj)
                .toString(2)
        }
    }

    private val lock = Any()

    fun getTemplate(id: String): PromptTemplate? = synchronized(lock) {
        val (_, builtIn) = parsePack(loadBuiltInJson(), isOverride = false)
        val (_, overrides) = parsePack(readOverridesJson(), isOverride = true)
        overrides[id] ?: builtIn[id]
    }

    fun render(id: String, values: Map<String, String>): Pair<String, String> {
        val tpl = getTemplate(id) ?: throw IllegalArgumentException("未找到提示词模板：$id")
        return renderText(tpl.system, values) to renderText(tpl.user, values)
    }

    fun status(): PromptPackStatus = synchronized(lock) {
        val (builtInVer, builtIn) = parsePack(loadBuiltInJson(), isOverride = false)
        val (_, overrides) = parsePack(readOverridesJson(), isOverride = true)
        val allIds = (builtIn.keys + overrides.keys).distinct().sorted()
        val summaries = allIds.map { id ->
            val eff = overrides[id] ?: builtIn[id]!!
            PromptTemplateSummary(
                id = id,
                version = eff.version,
                isOverridden = overrides.containsKey(id)
            )
        }
        PromptPackStatus(
            packVersion = builtInVer,
            builtInCount = builtIn.size,
            overriddenIds = overrides.keys.sorted(),
            templateSummaries = summaries
        )
    }

    /**
     * Imports a full prompt_pack.json (or partial override pack).
     * Validates every template's placeholder declarations against built-in required placeholders before saving.
     */
    fun importOverridePack(rawJson: String): Int = synchronized(lock) {
        val clean = rawJson.trim()
        if (clean.isEmpty()) throw IllegalArgumentException("请先粘贴或选择提示词包 JSON")
        val (_, builtIn) = parsePack(loadBuiltInJson(), isOverride = false)
        val (importVer, imported) = try {
            parsePack(clean, isOverride = true)
        } catch (e: Exception) {
            throw IllegalArgumentException("提示词包 JSON 格式无效：${e.message}")
        }
        if (imported.isEmpty()) {
            throw IllegalArgumentException("提示词包中未包含任何 templates 项")
        }

        val (_, existingOverrides) = parsePack(readOverridesJson(), isOverride = true)
        val merged = LinkedHashMap<String, PromptTemplate>(existingOverrides)
        for ((id, tpl) in imported) {
            val required = builtIn[id]?.placeholders?.toSet() ?: emptySet()
            validateTemplate(tpl, requiredPlaceholders = required)
            merged[id] = tpl
        }
        writeOverridesJson(serializeOverrides(importVer, merged))
        imported.size
    }

    fun resetTemplate(id: String): Boolean = synchronized(lock) {
        val (ver, overrides) = parsePack(readOverridesJson(), isOverride = true)
        if (!overrides.containsKey(id)) return false
        val next = LinkedHashMap(overrides)
        next.remove(id)
        writeOverridesJson(serializeOverrides(ver, next))
        true
    }

    fun resetAllOverrides() = synchronized(lock) {
        writeOverridesJson("")
    }
}
