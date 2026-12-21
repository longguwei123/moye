package cn.moye.app

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale

@Immutable
data class CoCreateMessage(
    val id: String,
    val role: String, // "user" or "assistant"
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val modelName: String = ""
)

/**
 * Independent local storage for Co-Create conversation histories.
 * Strictly isolated under `files/cocreate_chats/` (Redline 2 & Redline 5: zero touch to SQLite v2 or LibrarySchema).
 */
class CoCreateChatStore(private val baseDir: File) {

    constructor(context: Context) : this(File(context.filesDir, "cocreate_chats"))

    companion object {
        private const val MAX_STORED_MESSAGES = 48
        const val MAX_HISTORY_TURNS_FOR_PROMPT = 20 // 10 user/assistant rounds
    }

    private fun fileForKey(sessionKey: String): File {
        if (!baseDir.exists()) baseDir.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sessionKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format(Locale.US, "%02x", it) }
            .take(24)
        val safePrefix = sessionKey.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28).ifEmpty { "chat" }
        return File(baseDir, "${safePrefix}_$digest.json")
    }

    fun load(sessionKey: String): List<CoCreateMessage> {
        val f = fileForKey(sessionKey)
        if (!f.exists()) return emptyList()
        return try {
            val raw = f.readText(Charsets.UTF_8)
            val root = JSONObject(raw)
            val arr = root.optJSONArray("messages") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val role = obj.optString("role")
                    val content = obj.optString("content")
                    if (content.isNotBlank() && (role == "user" || role == "assistant")) {
                        add(
                            CoCreateMessage(
                                id = obj.optString("id").ifBlank { "${i}_${obj.optLong("createdAt")}" },
                                role = role,
                                content = content,
                                createdAt = obj.optLong("createdAt", 0L),
                                modelName = obj.optString("modelName")
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(sessionKey: String, messages: List<CoCreateMessage>) {
        val f = fileForKey(sessionKey)
        val trimmed = messages.takeLast(MAX_STORED_MESSAGES)
        val arr = JSONArray()
        trimmed.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("role", m.role)
                    .put("content", m.content)
                    .put("createdAt", m.createdAt)
                    .put("modelName", m.modelName)
            )
        }
        val root = JSONObject()
            .put("sessionKey", sessionKey)
            .put("updatedAt", System.currentTimeMillis())
            .put("messages", arr)
        val tmp = File(f.parentFile, "${f.name}.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(f)) {
            f.writeText(root.toString(), Charsets.UTF_8)
            tmp.delete()
        }
    }

    fun clear(sessionKey: String) {
        val f = fileForKey(sessionKey)
        if (f.exists()) f.delete()
    }
}
