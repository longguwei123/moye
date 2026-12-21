package cn.moye.app

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets

/**
 * Thread-safe repository bridging Moye's verified Java storage/domain core
 * (SQLite Revisions, BranchLifecycle, Vault, Knowledge, PlanTree, StoryState, StoryPack)
 * with immutable Kotlin state snapshots for Jetpack Compose.
 */
class MoyeRepository(context: Context) {

    private val appContext = context.applicationContext
    private val store = Store(appContext)
    private val vault = Vault(appContext)
    private val database = MoyeDatabase(appContext)
    private val storage = StorageCoordinator(database, store)
    private val chaptersRepo = ChapterRepository(database)
    private val sqlJournal = SqlRequestJournal(database)
    private val generationResults = GenerationResults(database)
    private val externalBackup = ExternalBackup(appContext)
    private val prefs = appContext.getSharedPreferences("moye_studio_prefs", Context.MODE_PRIVATE)
    private val persistence = PersistenceQueue.SHARED
    val usageCounter = UsageCounter(SharedPrefsKeyValueStore(prefs))
    val cooldownTracker = ModelCooldownTracker()
    val promptTemplates = PromptTemplateStore.fromContext(appContext)
    val corePrompts = CorePrompts.loadFromAssets(appContext)
    val ledgerDb = LedgerDatabase(appContext)

    private val lock = Any()
    private var root: JSONObject = JSONObject().put("schema", 1).put("books", JSONArray())

    @Volatile
    private var stagedImportResult: ManuscriptImport.Result? = null

    @Volatile
    var readFailed: Boolean = false
        private set

    @Volatile
    var startupError: String = ""
        private set

    @Volatile
    var revision: Long = 0L
        private set

    companion object {
        private const val PRIMARY_VAULT_KEY = "__primary__"
        private const val ROLE_OVERRIDE_PREFIX = "override:"
        private const val ROUTE_PREFIX = "route:"
        const val DEFAULT_GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/openai"
        const val DEFAULT_DEEPSEEK_URL = "https://api.deepseek.com/v1"
        const val GEMINI_ARCHITECT_MODEL = "gemini-3.6-flash"
        const val GEMINI_PLANNER_MODEL = "gemini-3.6-flash"
        const val GEMINI_CONTEXT_MODEL = "gemini-3.5-flash"
        const val GEMINI_WRITER_MODEL = "gemini-3.6-flash"
        const val GEMINI_CRITIC_MODEL = "gemini-3.5-flash"
        const val DEEPSEEK_WRITER_MODEL = "deepseek-flash"
        const val DEEPSEEK_BRAIN_MODEL = "deepseek-v4-pro"
    }

    init {
        initializeStorage()
    }

    private fun initializeStorage() {
        synchronized(lock) {
            try {
                persistence.barrier()
                sqlJournal.recoverRunningAsUnknown(System.currentTimeMillis())
                val disk = store.read()
                root = if (storage.phase() == StorageModels.MigrationPhase.SWITCHED_TO_SQLITE) {
                    val hydrated = storage.hydrateForUse(disk)
                    Store.validate(hydrated)
                    hydrated
                } else {
                    Store.validate(disk)
                    val migrated = JSONObject(disk.toString())
                    StoryHistory.migrateRoot(migrated)
                    RequestJournal.interrupted(migrated)
                    Store.validate(migrated)
                    storage.migrateAndLoad(migrated)
                }
                root.remove("aiRuns")
                root.remove("generationResults")
                root.remove("requestRuns")
                val pending = SaveRecovery.PROCESS.snapshot()
                if (pending != null) {
                    Store.validate(pending)
                    root = pending
                }
                readFailed = false
                startupError = ""
            } catch (e: Exception) {
                readFailed = true
                startupError = "${e.javaClass.simpleName}: ${e.message}"
                root = JSONObject().put("schema", 1).put("books", JSONArray())
            }
        }
    }

    /* ---------- Editor & UI Preferences ---------- */

    fun loadEditorPrefs(): EditorPrefs {
        val themeName = prefs.getString("theme", ReaderTheme.PAPER.name) ?: ReaderTheme.PAPER.name
        val theme = ReaderTheme.entries.firstOrNull { it.name == themeName } ?: ReaderTheme.PAPER
        return EditorPrefs(
            theme = theme,
            fontSizeSp = prefs.getFloat("fontSizeSp", 18f).coerceIn(14f, 26f),
            lineHeightMultiplier = prefs.getFloat("lineHeight", 1.75f).coerceIn(1.35f, 2.2f),
            useSerif = prefs.getBoolean("useSerif", true),
            firstLineIndent = prefs.getBoolean("firstLineIndent", true),
            dailyWordGoal = prefs.getInt("dailyWordGoal", 2000).coerceIn(200, 50000),
            segmentModeDefault = prefs.getBoolean("segmentModeDefault", true),
            showWritingHint = prefs.getBoolean("showWritingHint", true),
            teamPreset = prefs.getString("teamPreset", "custom") ?: "custom",
            autoSwitchModel = prefs.getBoolean("autoSwitchModel", true),
            ledgerConfirmMode = when (val rawMode = prefs.getString("ledgerConfirmMode", "every_chapter") ?: "every_chapter") {
                "manual" -> "manual_only"
                else -> rawMode
            },
            noviceMode = prefs.getBoolean("noviceMode", true),
            directorTargetWords = prefs.getInt("directorTargetWords", 450).coerceIn(250, 900),
            authorshipThresholdPercent = prefs.getInt("authorshipThresholdPercent", 15).coerceIn(0, 60)
        )
    }

    fun saveEditorPrefs(editorPrefs: EditorPrefs) {
        prefs.edit()
            .putString("theme", editorPrefs.theme.name)
            .putFloat("fontSizeSp", editorPrefs.fontSizeSp)
            .putFloat("lineHeight", editorPrefs.lineHeightMultiplier)
            .putBoolean("useSerif", editorPrefs.useSerif)
            .putBoolean("firstLineIndent", editorPrefs.firstLineIndent)
            .putInt("dailyWordGoal", editorPrefs.dailyWordGoal)
            .putBoolean("segmentModeDefault", editorPrefs.segmentModeDefault)
            .putBoolean("showWritingHint", editorPrefs.showWritingHint)
            .putString("teamPreset", editorPrefs.teamPreset)
            .putBoolean("autoSwitchModel", editorPrefs.autoSwitchModel)
            .putString("ledgerConfirmMode", editorPrefs.ledgerConfirmMode)
            .putBoolean("noviceMode", editorPrefs.noviceMode)
            .putInt("directorTargetWords", editorPrefs.directorTargetWords)
            .putInt("authorshipThresholdPercent", editorPrefs.authorshipThresholdPercent)
            .apply()
    }

    private fun setTeamPreset(preset: String) {
        prefs.edit().putString("teamPreset", preset).apply()
    }

    fun lastBookId(): String = prefs.getString("lastBookId", "") ?: ""

    fun rememberBookId(bookId: String) {
        prefs.edit().putString("lastBookId", bookId).apply()
    }

    /* ---------- Vault / AI Model Configuration ---------- */

    private fun builtInGeminiApiKey(): String = ""

    private fun resolveGeminiApiKey(customGeminiKey: String? = null): String {
        val explicit = customGeminiKey?.trim().orEmpty()
        if (explicit.isNotEmpty()) return explicit
        val candidates = buildList {
            add(parseModelConfig(safeVaultRead(PRIMARY_VAULT_KEY), isOverride = false))
            for (spec in RoleSpecs.ALL) {
                add(parseModelConfig(safeVaultRead(ROLE_OVERRIDE_PREFIX + spec.key), isOverride = true))
            }
        }
        val existing = candidates.firstOrNull {
            it.url.contains("generativelanguage.googleapis.com", ignoreCase = true) && it.apiKey.isNotBlank()
        }?.apiKey?.trim().orEmpty()
        return existing.ifEmpty { builtInGeminiApiKey() }
    }

    fun seedAiTeamOnceIfNeeded() {
        val primaryRaw = safeVaultRead(PRIMARY_VAULT_KEY)
        val writerRaw = safeVaultRead("Writer")
        if (primaryRaw.isEmpty() && writerRaw.isEmpty() && builtInGeminiApiKey().isNotEmpty()) {
            if (!prefs.getBoolean("aiSeededWithBuiltInKey", false)) {
                try {
                    applyGeminiFreeTeamDefaults()
                    prefs.edit().putBoolean("aiSeededWithBuiltInKey", true).putBoolean("aiSeeded", true).apply()
                } catch (_: Exception) {
                    // Keep empty config if keystore/vault is unavailable in test environments.
                }
            }
            return
        }
        if (!prefs.getBoolean("aiSeeded", false) && (primaryRaw.isNotEmpty() || writerRaw.isNotEmpty())) {
            prefs.edit().putBoolean("aiSeeded", true).apply()
        }
        if (!prefs.getBoolean("cleanedOrphanCustomOverrides163", false)) {
            val ep = loadEditorPrefs()
            if (ep.teamPreset == "custom" && ep.noviceMode && primaryRaw.isNotEmpty()) {
                try {
                    clearAllRoleOverrides()
                } catch (_: Exception) {
                }
            }
            prefs.edit().putBoolean("cleanedOrphanCustomOverrides163", true).apply()
        }
    }

    fun loadAiTeamConfig(): AiTeamConfig {
        val primaryRaw = safeVaultRead(PRIMARY_VAULT_KEY)
        val writerRaw = safeVaultRead("Writer")
        val primary = parseModelConfig(primaryRaw.ifEmpty { writerRaw }, isOverride = false)

        val overrides = mutableMapOf<String, ModelConfig>()
        for (spec in RoleSpecs.ALL) {
            val explicit = safeVaultRead(ROLE_OVERRIDE_PREFIX + spec.key)
            if (explicit.isNotEmpty()) {
                val cfg = parseModelConfig(explicit, isOverride = true)
                if (cfg.isConfigured) overrides[spec.key] = cfg
            } else if (primaryRaw.isEmpty()) {
                val legacy = safeVaultRead(spec.key)
                if (legacy.isNotEmpty() && legacy != writerRaw) {
                    val cfg = parseModelConfig(legacy, isOverride = true)
                    if (cfg.isConfigured) overrides[spec.key] = cfg
                }
            }
        }
        return AiTeamConfig(primary = primary, roleOverrides = overrides)
    }

    fun clearAllRoleRoutes() {
        for (spec in RoleSpecs.ALL) {
            vault.save(ROUTE_PREFIX + spec.key, "")
        }
    }

    fun clearAllRoleOverrides() {
        for (spec in RoleSpecs.ALL) {
            vault.save(ROLE_OVERRIDE_PREFIX + spec.key, "")
            if (spec.key != "Writer") {
                vault.save(spec.key, "")
            }
        }
    }

    fun applyGeminiFreeTeamDefaults(customGeminiKey: String? = null) {
        val key = resolveGeminiApiKey(customGeminiKey)
        if (key.isEmpty()) {
            throw IllegalStateException("请先粘贴 Google AI Studio (Gemini) API 密钥")
        }
        clearAllRoleRoutes()
        savePrimaryModelConfig(
            ModelConfig(
                url = DEFAULT_GEMINI_URL,
                apiKey = key,
                model = GEMINI_WRITER_MODEL,
                outputLimit = 8000
            ),
            markCustom = false
        )
        saveRoleOverride(
            0,
            ModelConfig(url = DEFAULT_GEMINI_URL, apiKey = key, model = GEMINI_ARCHITECT_MODEL, outputLimit = 8000),
            markCustom = false
        )
        saveRoleOverride(
            1,
            ModelConfig(url = DEFAULT_GEMINI_URL, apiKey = key, model = GEMINI_PLANNER_MODEL, outputLimit = 8000),
            markCustom = false
        )
        saveRoleOverride(
            2,
            ModelConfig(url = DEFAULT_GEMINI_URL, apiKey = key, model = GEMINI_CONTEXT_MODEL, outputLimit = 6000),
            markCustom = false
        )
        saveRoleOverride(3, null, markCustom = false)
        saveRoleOverride(
            4,
            ModelConfig(url = DEFAULT_GEMINI_URL, apiKey = key, model = GEMINI_CRITIC_MODEL, outputLimit = 6000),
            markCustom = false
        )
        setTeamPreset("gemini_free")
    }

    fun applyDeepSeekGeminiHybrid(
        deepSeekUrl: String,
        deepSeekKey: String,
        writerModel: String = DEEPSEEK_WRITER_MODEL,
        brainModel: String = DEEPSEEK_BRAIN_MODEL,
        customGeminiKey: String? = null
    ) {
        val cleanDsKey = deepSeekKey.trim()
        if (cleanDsKey.isEmpty()) {
            throw IllegalArgumentException("请先粘贴 DeepSeek API 密钥")
        }
        val cleanDsUrl = deepSeekUrl.trim().ifBlank { DEFAULT_DEEPSEEK_URL }
        val cleanWriter = writerModel.trim().ifBlank { DEEPSEEK_WRITER_MODEL }
        val cleanBrain = brainModel.trim().ifBlank { DEEPSEEK_BRAIN_MODEL }
        val geminiKey = resolveGeminiApiKey(customGeminiKey)

        clearAllRoleRoutes()
        savePrimaryModelConfig(
            ModelConfig(
                url = cleanDsUrl,
                apiKey = cleanDsKey,
                model = cleanWriter,
                outputLimit = 16000
            ),
            markCustom = false
        )
        saveRoleOverride(
            0,
            ModelConfig(url = cleanDsUrl, apiKey = cleanDsKey, model = cleanBrain, outputLimit = 16000),
            markCustom = false
        )
        saveRoleOverride(
            1,
            ModelConfig(url = cleanDsUrl, apiKey = cleanDsKey, model = cleanBrain, outputLimit = 16000),
            markCustom = false
        )
        // Role 2 (memory), 3 (writer), 4 (critic) default to deepseek-flash (primary),
        // with Gemini fallback in ModelRoutePresets when hybrid preset is active.
        saveRoleOverride(2, null, markCustom = false)
        saveRoleOverride(3, null, markCustom = false)
        saveRoleOverride(4, null, markCustom = false)
        setTeamPreset("hybrid")
    }

    fun applyDeepSeekPrivacyTeam(
        deepSeekUrl: String,
        deepSeekKey: String,
        writerModel: String = DEEPSEEK_WRITER_MODEL,
        brainModel: String = DEEPSEEK_BRAIN_MODEL
    ) {
        val cleanDsKey = deepSeekKey.trim()
        if (cleanDsKey.isEmpty()) {
            throw IllegalArgumentException("请先粘贴 DeepSeek API 密钥")
        }
        val cleanDsUrl = deepSeekUrl.trim().ifBlank { DEFAULT_DEEPSEEK_URL }
        val cleanWriter = writerModel.trim().ifBlank { DEEPSEEK_WRITER_MODEL }
        val cleanBrain = brainModel.trim().ifBlank { DEEPSEEK_BRAIN_MODEL }

        clearAllRoleRoutes()
        savePrimaryModelConfig(
            ModelConfig(url = cleanDsUrl, apiKey = cleanDsKey, model = cleanWriter, outputLimit = 16000),
            markCustom = false
        )
        saveRoleOverride(
            0,
            ModelConfig(url = cleanDsUrl, apiKey = cleanDsKey, model = cleanBrain, outputLimit = 16000),
            markCustom = false
        )
        saveRoleOverride(
            1,
            ModelConfig(url = cleanDsUrl, apiKey = cleanDsKey, model = cleanBrain, outputLimit = 16000),
            markCustom = false
        )
        saveRoleOverride(2, null, markCustom = false)
        saveRoleOverride(3, null, markCustom = false)
        saveRoleOverride(4, null, markCustom = false)
        setTeamPreset("privacy")
    }

    fun savePrimaryModelConfig(config: ModelConfig, markCustom: Boolean = true) {
        // First-launch convenience (D2): if user has no role overrides yet and saves default Gemini Flash with a key,
        // automatically activate the full 5-role Gemini free team division instead of leaving all 5 roles on a single model.
        val currentPreset = loadEditorPrefs().teamPreset
        if (markCustom &&
            ModelEndpoint.isGeminiUrl(config.url) &&
            config.apiKey.isNotBlank() &&
            config.model.trim().equals(GEMINI_WRITER_MODEL, ignoreCase = true) &&
            loadAiTeamConfig().roleOverrides.isEmpty()
        ) {
            applyGeminiFreeTeamDefaults(config.apiKey)
            return
        }
        val safeLimit = StreamingApi.effectiveOutputLimitForModel(config.model, config.outputLimit)
        val validated = toConfigJson(config.copy(outputLimit = safeLimit), RoleSpecs.ALL[3].defaultPrompt)
        RequestComposer.prices(validated)
        RequestBudget.check(null, "", "", validated.getInt("outputLimit"))
        val raw = validated.toString()
        if (markCustom) {
            clearAllRoleRoutes()
            if (currentPreset != "custom" || loadEditorPrefs().noviceMode) {
                clearAllRoleOverrides()
            }
        }
        vault.save(PRIMARY_VAULT_KEY, raw)
        if (safeVaultRead(ROLE_OVERRIDE_PREFIX + "Writer").isEmpty()) {
            vault.save("Writer", raw)
        }
        if (markCustom) setTeamPreset("custom")
    }

    fun saveRoleOverride(roleIndex: Int, config: ModelConfig?, markCustom: Boolean = true) {
        val spec = RoleSpecs.ALL[roleIndex.coerceIn(0, RoleSpecs.ALL.lastIndex)]
        if (config == null) {
            vault.save(ROLE_OVERRIDE_PREFIX + spec.key, "")
            if (safeVaultRead(PRIMARY_VAULT_KEY).isEmpty() && spec.key != "Writer") {
                vault.save(spec.key, "")
            }
            if (markCustom) setTeamPreset("custom")
            return
        }
        val validated = toConfigJson(config, spec.defaultPrompt)
        RequestComposer.prices(validated)
        RequestBudget.check(null, "", "", validated.getInt("outputLimit"))
        val raw = validated.toString()
        vault.save(ROLE_OVERRIDE_PREFIX + spec.key, raw)
        vault.save(spec.key, raw)
        if (markCustom) setTeamPreset("custom")
    }

    fun effectiveConfigJson(roleIndex: Int): JSONObject {
        val spec = RoleSpecs.ALL[roleIndex.coerceIn(0, RoleSpecs.ALL.lastIndex)]
        val effective = loadAiTeamConfig().effectiveFor(roleIndex)
        if (!effective.isConfigured) {
            throw IllegalStateException("请先在「模型设置」里填写模型接口和 API 密钥")
        }
        return toConfigJson(effective, spec.defaultPrompt)
    }

    fun candidatesForRole(roleIndex: Int): List<ModelEndpoint> {
        val spec = RoleSpecs.ALL[roleIndex.coerceIn(0, RoleSpecs.ALL.lastIndex)]
        val rawRoute = safeVaultRead(ROUTE_PREFIX + spec.key)
        val parsed = ModelRoute.parseJson(spec.key, rawRoute)
        if (parsed != null && parsed.candidates.isNotEmpty()) {
            return parsed.candidates
        }
        val team = loadAiTeamConfig()
        val effective = team.effectiveFor(roleIndex)
        val preset = loadEditorPrefs().teamPreset
        return ModelRoutePresets.buildDefaultCandidates(
            teamPreset = preset,
            roleIndex = roleIndex,
            effective = effective,
            geminiKey = resolveGeminiApiKey()
        )
    }

    fun saveRoleRoute(roleIndex: Int, candidates: List<ModelEndpoint>?) {
        val spec = RoleSpecs.ALL[roleIndex.coerceIn(0, RoleSpecs.ALL.lastIndex)]
        if (candidates.isNullOrEmpty()) {
            vault.save(ROUTE_PREFIX + spec.key, "")
            return
        }
        vault.save(ROUTE_PREFIX + spec.key, ModelRoute(spec.key, candidates).toJsonString())
    }

    fun loadTodayUsage(): List<ModelUsageSummary> = usageCounter.todaySummaries()

    fun setModelDailyLimit(model: String, limit: Int?) {
        usageCounter.setDailyLimit(model, limit)
    }

    fun loadPromptPackStatus(): PromptPackStatus = corePrompts.status()

    fun importPromptPackJson(rawJson: String): Int = corePrompts.importOverridesJson(rawJson)

    fun resetPromptTemplate(templateId: String): Boolean {
        corePrompts.resetOverrides()
        return true
    }

    fun resetAllPromptOverrides() {
        corePrompts.resetOverrides()
    }

    private fun safeVaultRead(key: String): String = try {
        vault.read(key)
    } catch (_: Exception) {
        ""
    }

    private fun parseModelConfig(raw: String, isOverride: Boolean): ModelConfig {
        if (raw.isBlank()) return ModelConfig(isRoleOverride = isOverride)
        return try {
            val j = JSONObject(raw)
            ModelConfig(
                url = j.optString("url", ""),
                apiKey = j.optString("key", ""),
                model = j.optString("model", ""),
                prompt = j.optString("prompt", ""),
                outputLimit = j.optInt("outputLimit", RequestBudget.DEFAULT_OUTPUT).coerceIn(256, 16000),
                inputPricePerMillion = j.optString("inputPricePerMillion", ""),
                outputPricePerMillion = j.optString("outputPricePerMillion", ""),
                priceCurrency = j.optString("priceCurrency", "CNY"),
                isRoleOverride = isOverride
            )
        } catch (_: Exception) {
            ModelConfig(isRoleOverride = isOverride)
        }
    }

    private fun toConfigJson(config: ModelConfig, defaultPrompt: String): JSONObject {
        val url = StreamingApi.normalizeEndpoint(config.url.trim()).removeSuffix("/chat/completions")
        val model = config.model.trim()
        if (model.isEmpty()) throw IllegalArgumentException("请填写模型 ID")
        val cleanKey = config.apiKey.trim()
            .removePrefix("Bearer ")
            .removePrefix("bearer ")
            .replace(Regex("\\s+"), "")
        return JSONObject()
            .put("url", url)
            .put("key", cleanKey)
            .put("model", model)
            .put("prompt", config.prompt.ifBlank { defaultPrompt })
            .put("outputLimit", config.outputLimit.coerceIn(256, 16000))
            .put("inputPricePerMillion", config.inputPricePerMillion.trim())
            .put("outputPricePerMillion", config.outputPricePerMillion.trim())
            .put("priceCurrency", if (config.priceCurrency == "USD") "USD" else "CNY")
    }

    /* ---------- Books & Workspace Projections ---------- */

    fun listBooks(): List<BookSummary> = synchronized(lock) {
        val arr = root.optJSONArray("books") ?: return emptyList()
        val out = mutableListOf<BookSummary>()
        for (i in 0 until arr.length()) {
            val book = arr.optJSONObject(i) ?: continue
            out += toBookSummary(book)
        }
        out
    }

    fun loadWorkspace(bookId: String): BookWorkspaceData? = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: return null
        val draftObj = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
        val summary = toBookSummary(book)

        val chapters = mutableListOf<ChapterItem>()
        val chapArr = book.optJSONArray("chapters") ?: JSONArray()
        for (i in 0 until chapArr.length()) {
            val c = chapArr.optJSONObject(i) ?: continue
            val text = loadChapterBodyLocked(bookId, c)
            chapters += ChapterItem(
                index = i,
                id = c.optString("id"),
                title = c.optString("title", "第${i + 1}章"),
                wordCount = ProseFormatter.countWords(text),
                instruction = c.optString("instruction"),
                summary = c.optString("summary"),
                summaryStale = c.optBoolean("summaryStale", false),
                confirmedAt = c.optString("confirmedAt"),
                text = text
            )
        }

        val draftVersions = mutableListOf<DraftVersionItem>()
        val verArr = draftObj.optJSONArray("versions") ?: JSONArray()
        for (i in verArr.length() - 1 downTo 0) {
            val v = verArr.optJSONObject(i) ?: continue
            val snapText = v.optJSONObject("snapshot")?.optString("text") ?: v.optString("text")
            draftVersions += DraftVersionItem(
                id = v.optString("id"),
                time = v.optString("time"),
                reason = v.optString("reason", "历史快照"),
                wordCount = ProseFormatter.countWords(snapText),
                preview = snapText.replace('\n', ' ').take(90),
                fullText = snapText
            )
        }

        val lastSeg = SegmentWriter.last(draftObj)
        val pacingObj = draftObj.optJSONObject("pacing")
        val pacing = if (pacingObj != null) {
            PacingModel(
                enabled = true,
                beat = pacingObj.optString("beat", "setup"),
                tension = pacingObj.optInt("tension", 2),
                expectation = pacingObj.optInt("expectation", 3),
                hookType = pacingObj.optString("hookType", "mystery"),
                payoff = pacingObj.optString("payoff"),
                emotionalGoal = pacingObj.optString("emotionalGoal")
            )
        } else {
            PacingModel()
        }

        val draftModel = DraftModel(
            id = draftObj.optString("id"),
            chapterNumber = chapArr.length() + 1,
            title = draftObj.optString("title", "第${chapArr.length() + 1}章"),
            text = draftObj.optString("text"),
            instruction = draftObj.optString("instruction"),
            colloquial = draftObj.optString("colloquial"),
            parts = draftObj.optInt("parts", 0),
            segmenting = SegmentWriter.enabled(draftObj),
            canReplaceLastSegment = SegmentWriter.replaceable(draftObj),
            lastSegmentStart = lastSeg?.optInt("start", -1) ?: -1,
            lastSegmentLength = lastSeg?.optInt("length", 0) ?: 0,
            review = draftObj.optString("review"),
            reviewCurrent = WritingRequests.reviewCurrent(book, draftObj),
            pacing = pacing,
            versions = draftVersions,
            sceneBeats = parseSceneBeats(draftObj)
        )

        val characters = mutableListOf<CharacterModel>()
        val worldRules = mutableListOf<WorldRuleModel>()
        val loreEntries = book.optJSONObject("knowledge")?.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until loreEntries.length()) {
            val r = loreEntries.optJSONObject(i) ?: continue
            val kind = r.optString("kind")
            val staleReason = Knowledge.validityReason(book, r)
            if (kind == "character") {
                val aliases = mutableListOf<String>()
                val aliasArr = r.optJSONArray("aliases")
                if (aliasArr != null) {
                    for (j in 0 until aliasArr.length()) aliases += aliasArr.optString(j)
                }
                characters += CharacterModel(
                    id = r.optString("id"),
                    name = r.optString("name"),
                    details = r.optString("details"),
                    voice = r.optString("voice"),
                    aliases = aliases,
                    faction = r.optString("faction"),
                    powerTier = r.optString("powerTier"),
                    powerRank = if (r.has("powerRank")) r.optInt("powerRank") else null,
                    relations = r.optString("relations"),
                    dynamicStatus = r.optString("dynamicStatus", "active"),
                    enabled = r.optBoolean("enabled", true),
                    staleReason = staleReason,
                    updatedAt = r.optString("updatedAt")
                )
            } else {
                worldRules += WorldRuleModel(
                    id = r.optString("id"),
                    kind = kind,
                    name = r.optString("name"),
                    details = r.optString("details"),
                    enabled = r.optBoolean("enabled", true),
                    staleReason = staleReason,
                    updatedAt = r.optString("updatedAt")
                )
            }
        }

        val planNodes = buildOrderedPlanNodes(book)
        val facts = buildStoryFacts(book)
        val branches = buildBranches(book)
        val backups = buildBackups(book)

        val starterObj = book.optJSONObject("starter")
        val starter = if (starterObj != null) {
            val openings = jsonStringList(starterObj.optJSONArray("openings"))
            val seeds = jsonStringList(starterObj.optJSONArray("seeds"))
            if (openings.isNotEmpty() || seeds.isNotEmpty()) {
                StarterBank(starterObj.optString("name", "开局素材"), openings, seeds)
            } else null
        } else null

        val styleJson = try {
            WritingStyle.config(book)
        } catch (_: Exception) {
            WritingStyle.defaults()
        }
        val styleModel = StyleConfigModel(
            defaultStyle = styleJson.optString("defaultStyle", "humor"),
            note = styleJson.optString("note", ""),
            languageScale = styleJson.optString("languageScale", "mild"),
            stagesEnabled = styleJson.optBoolean("stagesEnabled", false),
            penLevel = HumanStyle.level(book),
            genre = HumanStyle.genre(book)
        )

        val skeletonMap = linkedMapOf<String, String>()
        val skObj = book.optJSONObject("guided")?.optJSONObject("skeleton")
        if (skObj != null) {
            for (key in GuidedStory.KEYS) {
                skeletonMap[key] = skObj.optString(key)
            }
        }

        val contextPreview = try {
            val assembled = ContextAssembler.build(book, "writing", draftObj.optString("instruction"))
            "预计上下文：约 ${assembled.optInt("estimatedTokens")} Token · ${assembled.optInt("chars")} 字\n\n" +
                assembled.optString("text").take(2400)
        } catch (e: Exception) {
            "上下文预览暂不可用：${e.message}"
        }

        BookWorkspaceData(
            summary = summary,
            draft = draftModel,
            chapters = chapters,
            characters = characters,
            worldRules = worldRules,
            planNodes = planNodes,
            facts = facts,
            branches = branches,
            backups = backups,
            starter = starter,
            style = styleModel,
            skeleton = skeletonMap,
            skeletonConfirmed = GuidedStory.confirmed(book),
            outlineText = book.optString("outline"),
            contextPreview = contextPreview,
            chatHistory = parseChatHistory(book),
            scratchpad = parseScratchpad(book)
        )
    }

    /* ---------- Fast In-Memory Draft Mutations & Background Persistence ---------- */

    fun updateDraftTextInMemory(bookId: String, newText: String, newTitle: String? = null) {
        synchronized(lock) {
            if (readFailed) return
            val book = findBookLocked(root, bookId) ?: return
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            val prevLen = ProseFormatter.countWords(draft.optString("text"))
            val nextLen = ProseFormatter.countWords(newText)
            draft.put("text", newText)
            if (newTitle != null) {
                draft.put("title", newTitle)
                draft.put("titleLocked", true)
            }
            if (nextLen != prevLen) {
                recordDailyWordsLocked(book, nextLen - prevLen)
            }
            revision++
        }
    }

    private fun recordDailyWordsLocked(book: JSONObject, delta: Int) {
        WriteLog.record(book, delta)
        try {
            val log = book.optJSONObject("writeLog") ?: return
            val today = java.time.LocalDate.now().toString()
            val todayTotal = log.optInt("today", 0).coerceAtLeast(0)
            val days = log.optJSONObject("days") ?: JSONObject().also { log.put("days", it) }
            days.put(today, todayTotal)
            if (days.length() > 35) {
                val cutoff = java.time.LocalDate.now().minusDays(32).toString()
                val staleKeys = mutableListOf<String>()
                val it = days.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    if (k < cutoff) staleKeys += k
                }
                staleKeys.forEach { days.remove(it) }
            }
        } catch (_: Exception) {
        }
    }

    fun loadRecentDailyHistory(dayCount: Int = 14): List<Pair<String, Int>> = synchronized(lock) {
        val books = root.optJSONArray("books") ?: JSONArray()
        val today = java.time.LocalDate.now()
        val dates = (dayCount - 1 downTo 0).map { offset -> today.minusDays(offset.toLong()) }
        dates.map { d ->
            val key = d.toString()
            var sum = 0
            for (i in 0 until books.length()) {
                val log = books.optJSONObject(i)?.optJSONObject("writeLog") ?: continue
                val daysObj = log.optJSONObject("days")
                sum += when {
                    daysObj != null && daysObj.has(key) -> daysObj.optInt(key, 0).coerceAtLeast(0)
                    log.optString("date") == key -> log.optInt("today", 0).coerceAtLeast(0)
                    else -> 0
                }
            }
            key.substring(5) to sum
        }
    }

    fun updateDraftMeta(
        bookId: String,
        instruction: String? = null,
        colloquial: String? = null,
        segmenting: Boolean? = null,
        pacing: PacingModel? = null
    ) {
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            if (instruction != null) draft.put("instruction", instruction)
            if (colloquial != null) draft.put("colloquial", colloquial)
            if (segmenting != null) SegmentWriter.setEnabled(draft, segmenting)
            if (pacing != null) {
                if (pacing.enabled) {
                    val pObj = JSONObject()
                        .put("beat", pacing.beat)
                        .put("tension", pacing.tension.coerceIn(0, 5))
                        .put("expectation", pacing.expectation.coerceIn(0, 5))
                        .put("hookType", pacing.hookType)
                        .put("payoff", pacing.payoff.take(500))
                        .put("emotionalGoal", pacing.emotionalGoal.take(500))
                    draft.put("pacing", pObj)
                    Pacing.validate(draft)
                } else {
                    draft.remove("pacing")
                }
            }
        }
    }

    fun persistCurrentSnapshot(selectedBookId: String): Long {
        if (readFailed) throw IllegalStateException("资料处于只读保护状态")
        val (snapshot, rev) = synchronized(lock) {
            JSONObject(root.toString()) to revision
        }
        persistence.call {
            try {
                val selected = findBookLocked(snapshot, selectedBookId)
                if (selected != null) StoryHistory.sync(selected)
                Store.validate(snapshot)
                storage.persist(snapshot)
                SaveRecovery.PROCESS.succeeded()
            } catch (e: Exception) {
                SaveRecovery.PROCESS.failed(snapshot, e)
                throw e
            }
            null
        }
        if (externalBackup.shouldBackup()) {
            try {
                val exported = storage.fullExport(snapshot)
                externalBackup.writeSnapshot(exported)
            } catch (e: Exception) {
                externalBackup.recordFailure(e)
            }
        }
        return rev
    }

    /* ---------- Atomic Transactional Book Operations ---------- */

    fun mutateRoot(action: (JSONObject) -> Unit) {
        if (readFailed) throw IllegalStateException("资料处于只读保护状态，请先恢复有效备份")
        val candidate = synchronized(lock) {
            LibraryTransaction.commit(
                root,
                { r -> action(r) },
                { committed ->
                    persistence.call {
                        storage.persist(committed)
                        SaveRecovery.PROCESS.succeeded()
                        EmergencyResults.pruneMissingBooks(appContext.filesDir, committed)
                        null
                    }
                }
            )
        }
        synchronized(lock) {
            root = candidate
            revision++
        }
    }

    fun mutateBook(bookId: String, action: (JSONObject) -> Unit) {
        mutateRoot { r ->
            val book = findBookLocked(r, bookId) ?: throw IllegalStateException("作品不存在或已被删除")
            StoryHistory.initialize(book)
            action(book)
            if (findBookLocked(r, bookId) != null) {
                StoryHistory.sync(book)
            }
        }
    }

    fun createBlankBook(title: String, genre: String, idea: String, styleId: String, scale: String): String {
        val cleanTitle = title.trim().ifEmpty { "未命名故事" }
        val newId = StoryHistory.id()
        val segDefault = loadEditorPrefs().segmentModeDefault
        mutateRoot { r ->
            val styleCfg = WritingStyle.defaults()
                .put("defaultStyle", styleId)
                .put("languageScale", scale)
            val book = JSONObject()
                .put("id", newId)
                .put("title", cleanTitle)
                .put("genre", genre.trim())
                .put("intent", idea.trim())
                .put("chapters", JSONArray())
            WritingStyle.save(book, styleCfg)
            StoryHistory.initialize(book)
            StoryState.initialize(book)
            val draft = ensureDraftLocked(book, segDefault)
            draft.put("title", "第1章")
            if (idea.isNotBlank()) draft.put("instruction", "开篇引入主角与核心冲突：${idea.trim().take(240)}")
            StoryHistory.sync(book)
            r.getJSONArray("books").put(book)
        }
        rememberBookId(newId)
        return newId
    }

    fun createBookFromPack(packId: String, customTitle: String?, customIdea: String?): String {
        val pack = StoryPack.load(appContext).firstOrNull { it.id == packId }
            ?: throw IllegalArgumentException("找不到该开局包：$packId")
        val newId = StoryHistory.id()
        val segDefault = loadEditorPrefs().segmentModeDefault
        mutateRoot { r ->
            val book = JSONObject()
                .put("id", newId)
                .put("title", customTitle?.trim()?.ifEmpty { pack.title } ?: pack.title)
                .put("chapters", JSONArray())
            WritingStyle.save(book, WritingStyle.defaults())
            StoryHistory.initialize(book)
            StoryState.initialize(book)
            StoryPack.apply(book, pack)
            if (!customIdea.isNullOrBlank()) {
                book.put("intent", customIdea.trim())
            }
            val draft = ensureDraftLocked(book, segDefault)
            val firstChapterNode = findPlanChapterNode(book, 1)
            if (firstChapterNode != null) {
                val nodeId = firstChapterNode.optString("id")
                draft.put("title", "第1章 · ${firstChapterNode.optString("title")}")
                draft.put("instruction", PlanTree.instruction(book, nodeId))
                draft.put("planNodeId", nodeId)
                draft.put("titleLocked", true)
            }
            StoryHistory.sync(book)
            r.getJSONArray("books").put(book)
        }
        rememberBookId(newId)
        return newId
    }

    fun importUserStoryPack(rawJson: String): PackItem {
        val parsed = StoryPack.importFrom(rawJson)
        StoryPack.saveUser(appContext, parsed)
        return toPackItem(parsed)
    }

    fun listStoryPacks(): List<PackItem> = StoryPack.load(appContext).map { toPackItem(it) }

    fun renameBook(bookId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) throw IllegalArgumentException("书名不能为空")
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "修改书名前")
            book.put("title", clean)
        }
    }

    fun deleteBookToTrash(bookId: String) {
        mutateRoot { r ->
            val books = r.getJSONArray("books")
            for (i in 0 until books.length()) {
                val b = books.getJSONObject(i)
                if (b.optString("id") == bookId) {
                    StoryHistory.array(r, "deletedBooks").put(
                        JSONObject()
                            .put("id", StoryHistory.id())
                            .put("deletedAt", StoryHistory.now())
                            .put("book", StoryHistory.copy(b))
                    )
                    books.remove(i)
                    return@mutateRoot
                }
            }
            throw IllegalStateException("作品不存在")
        }
    }

    fun listTrash(): List<TrashBookModel> = synchronized(lock) {
        val arr = root.optJSONArray("deletedBooks") ?: return emptyList()
        val out = mutableListOf<TrashBookModel>()
        for (i in arr.length() - 1 downTo 0) {
            val rec = arr.optJSONObject(i) ?: continue
            val b = rec.optJSONObject("book") ?: continue
            out += TrashBookModel(
                recordId = rec.optString("id"),
                bookId = b.optString("id"),
                title = b.optString("title", "未命名"),
                deletedAt = rec.optString("deletedAt"),
                chapterCount = b.optJSONArray("chapters")?.length() ?: 0
            )
        }
        out
    }

    fun restoreFromTrash(recordId: String) {
        mutateRoot { r ->
            val trash = StoryHistory.array(r, "deletedBooks")
            val record = StoryHistory.record(trash, recordId)
            val book = StoryHistory.copy(record.getJSONObject("book"))
            StoryHistory.initialize(book)
            r.getJSONArray("books").put(book)
            StoryHistory.remove(trash, recordId)
        }
    }

    fun permanentlyDeleteTrash(recordId: String) {
        var deletedBookId = ""
        mutateRoot { r ->
            val trash = StoryHistory.array(r, "deletedBooks")
            val rec = StoryHistory.record(trash, recordId)
            deletedBookId = rec.optJSONObject("book")?.optString("id").orEmpty()
            StoryHistory.remove(trash, recordId)
        }
        if (deletedBookId.isNotEmpty()) {
            try {
                ledgerDb.deleteBookLedger(deletedBookId)
            } catch (_: Exception) {
            }
        }
    }

    /* ---------- Draft Segment, Polish, Review & Confirm ---------- */

    fun applyGeneratedSegment(bookId: String, generated: String, replacePrevious: Boolean): String {
        var resultText = ""
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, true)
            StoryHistory.checkpoint(book, if (replacePrevious) "换一版前" else "分段写作前")
            StoryHistory.draftVersion(draft, if (replacePrevious) "换一版前" else "分段写作前")
            val currentText = draft.optString("text")
            val prevWords = ProseFormatter.countWords(currentText)
            var start = 0
            var length = 0
            if (replacePrevious) {
                val last = SegmentWriter.last(draft)
                if (last != null && SegmentWriter.replaceable(draft)) {
                    start = last.optInt("start", 0)
                    length = last.optInt("length", 0)
                }
            }
            val cleanSegment = generated.trim()
            val next = SegmentWriter.apply(currentText, start, length, cleanSegment)
            draft.put("text", next)
            SegmentWriter.remember(draft, next.length - cleanSegment.length, cleanSegment)
            val delta = ProseFormatter.countWords(next) - prevWords
            if (delta > 0) recordDailyWordsLocked(book, delta)
            resultText = next
        }
        return resultText
    }

    fun applySelectionReplacement(bookId: String, start: Int, end: Int, replacement: String, label: String): String {
        var resultText = ""
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            StoryHistory.checkpoint(book, "局部润色前 · $label")
            StoryHistory.draftVersion(draft, "局部润色前 · $label")
            EditorTools.applyEdit(draft, start, end, replacement, label)
            SegmentWriter.clear(draft)
            resultText = draft.optString("text")
        }
        return resultText
    }

    fun replaceWholeDraftText(bookId: String, newText: String, reason: String) {
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            StoryHistory.checkpoint(book, reason)
            StoryHistory.draftVersion(draft, reason)
            val prevWords = ProseFormatter.countWords(draft.optString("text"))
            draft.put("text", newText)
            SegmentWriter.clear(draft)
            val delta = ProseFormatter.countWords(newText) - prevWords
            if (delta > 0) recordDailyWordsLocked(book, delta)
        }
    }

    fun applyDraftTitle(bookId: String, newTitle: String) {
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            StoryHistory.draftVersion(draft, "修改章名前")
            draft.put("title", newTitle.trim()).put("titleLocked", true)
        }
    }

    fun saveReviewResult(bookId: String, reviewText: String) {
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            draft.put("review", reviewText)
            draft.put("reviewedText", draft.optString("text"))
            draft.put("reviewedContextFingerprint", WritingRequests.reviewFingerprint(book, draft))
        }
    }

    fun restoreDraftVersion(bookId: String, versionId: String) {
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            StoryHistory.checkpoint(book, "恢复草稿历史前")
            StoryHistory.restoreDraft(draft, versionId)
        }
    }

    fun confirmDraftChapter(bookId: String): ChapterFinishState {
        var finish: ChapterFinishState? = null
        mutateBook(bookId) { book ->
            val draft = book.optJSONObject("draft") ?: throw IllegalStateException("当前没有草稿")
            val text = draft.optString("text")
            if (text.trim().isEmpty()) throw IllegalStateException("正文不能为空")
            StoryHistory.confirmDraft(book)
            val chapters = book.getJSONArray("chapters")
            val idx = chapters.length() - 1
            val confirmed = chapters.getJSONObject(idx)
            val nextChapterNum = chapters.length() + 1
            val nextPlan = findPlanChapterNode(book, nextChapterNum)
            finish = ChapterFinishState(
                chapterIndex = idx,
                chapterId = confirmed.optString("id"),
                chapterTitle = confirmed.optString("title"),
                chapterText = confirmed.optString("text"),
                chapterWords = ProseFormatter.countWords(confirmed.optString("text")),
                todayWords = WriteLog.today(book),
                streakDays = WriteLog.streak(book),
                nextPlannedNodeId = nextPlan?.optString("id"),
                nextPlannedTitle = nextPlan?.optString("title")
            )
        }
        return finish!!
    }

    fun editConfirmedChapter(bookId: String, chapterIndex: Int, title: String, text: String, instruction: String, delete: Boolean = false): String {
        var note = ""
        mutateBook(bookId) { book ->
            note = StoryHistory.editChapter(book, chapterIndex, title, text, instruction, delete)
        }
        return note
    }

    fun saveChapterSummary(bookId: String, chapterIndex: Int, summary: String) {
        mutateBook(bookId) { book ->
            val chapter = book.getJSONArray("chapters").getJSONObject(chapterIndex)
            ChapterMemory.save(chapter, summary)
        }
    }

    /* ---------- Knowledge, PlanTree, StoryState, Style, Skeleton & Branches ---------- */

    fun saveStorySkeleton(bookId: String, skeletonMap: Map<String, String>, confirm: Boolean = true) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "保存立项六要素画布前")
            val proposal = JSONObject()
            for (i in GuidedStory.KEYS.indices) {
                val key = GuidedStory.KEYS[i]
                val value = skeletonMap[key]?.trim().orEmpty()
                proposal.put(key, value)
            }
            GuidedStory.propose(book, proposal, "author")
            if (confirm) {
                GuidedStory.confirm(book)
            }
            val core = proposal.optString("core").trim()
            if (core.isNotEmpty() && book.optString("intent").isBlank()) {
                book.put("intent", core)
            }
        }
    }

    fun upsertCharacter(
        bookId: String,
        existingId: String?,
        name: String,
        details: String,
        voice: String,
        aliasesRaw: String,
        faction: String,
        powerTier: String,
        powerRank: Int?,
        relations: String,
        dynamicStatus: String,
        enabled: Boolean
    ) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "保存人物卡前")
            val aliasArray = JSONArray()
            if (aliasesRaw.isNotBlank()) {
                aliasesRaw.split(Regex("[、,，\\n]"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(8)
                    .forEach { aliasArray.put(it) }
            }
            val input = JSONObject()
                .put("kind", "character")
                .put("name", name.trim())
                .put("details", details.trim())
                .put("voice", voice.trim())
                .put("aliases", aliasArray)
                .put("faction", faction.trim())
                .put("powerTier", powerTier.trim())
                .put("relations", relations.trim())
                .put("dynamicStatus", dynamicStatus)
                .put("enabled", enabled)
            if (powerRank != null) input.put("powerRank", powerRank.coerceIn(0, 100))
            Knowledge.upsert(book, existingId, input)
        }
    }

    fun upsertWorldRule(
        bookId: String,
        existingId: String?,
        kind: String,
        name: String,
        details: String,
        enabled: Boolean
    ) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "保存世界设定前")
            val input = JSONObject()
                .put("kind", kind)
                .put("name", name.trim())
                .put("details", details.trim())
                .put("enabled", enabled)
            Knowledge.upsert(book, existingId, input)
        }
    }

    fun toggleKnowledgeEnabled(bookId: String, entryId: String, enabled: Boolean) {
        mutateBook(bookId) { book ->
            Knowledge.setEnabled(book, entryId, enabled)
        }
    }

    fun deleteKnowledge(bookId: String, entryId: String) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "删除设定前")
            Knowledge.remove(book, entryId)
        }
    }

    fun upsertPlanNode(
        bookId: String,
        existingId: String?,
        parentId: String,
        kind: String,
        title: String,
        goal: String,
        details: String,
        pov: String,
        place: String,
        hook: String,
        avoid: String,
        chapterNumber: Int?,
        targetWords: Int
    ) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "编辑大纲规划前")
            val node = JSONObject()
                .put("id", existingId?.ifBlank { null } ?: StoryHistory.id())
                .put("parentId", parentId)
                .put("kind", kind)
                .put("title", title.trim())
                .put("goal", goal.trim())
                .put("details", details.trim())
                .put("pov", pov.trim())
                .put("place", place.trim())
                .put("hook", hook.trim())
                .put("avoid", avoid.trim())
                .put("targetWords", targetWords.coerceIn(0, 100000))
                .put("stale", false)
                .put("updatedAt", StoryHistory.now())
            if (kind == "chapter" && chapterNumber != null) {
                node.put("chapterNumber", chapterNumber)
            }
            PlanTree.upsert(book, node)
            book.put("plan", PlanTree.render(PlanTree.nodes(book)))
        }
    }

    fun deletePlanNode(bookId: String, nodeId: String) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "删除规划节点前")
            PlanTree.remove(book, nodeId)
            book.put("plan", PlanTree.render(PlanTree.nodes(book)))
        }
    }

    fun applyPlanNodeToDraft(bookId: String, nodeId: String) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "采用章节规划前")
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            StoryHistory.draftVersion(draft, "采用章节规划前")
            val node = PlanTree.find(PlanTree.nodes(book), nodeId)
            val instruction = PlanTree.instruction(book, nodeId)
            Pacing.copyTarget(node, draft)
            draft.put("title", "第${node.optInt("chapterNumber", book.getJSONArray("chapters").length() + 1)}章 · ${node.optString("title")}")
            draft.put("titleLocked", true)
            draft.put("instruction", instruction)
            draft.put("planNodeId", nodeId)
            book.put("planStale", false)
        }
    }

    fun mergeGeneratedUpcomingPlan(bookId: String, rawJson: String, count: Int = 3): Int {
        var total = 0
        mutateBook(bookId) { book ->
            val proposed = PlanTree.parse(rawJson)
            StoryHistory.checkpoint(book, "合并未来${count}章规划前")
            PlanTree.mergeUpcoming(book, proposed, count)
            val rendered = PlanTree.render(PlanTree.nodes(book))
            book.put("plan", rendered).put("planStale", false)
            total = proposed.length()
        }
        return total
    }

    fun addManualStoryFact(
        bookId: String,
        kind: String,
        name: String,
        details: String,
        location: String,
        status: String,
        payoff: String
    ) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "添加故事事实前")
            val input = JSONObject()
                .put("kind", kind)
                .put("name", name.trim())
                .put("details", details.trim())
                .put("location", location.trim())
                .put("status", status.trim())
                .put("payoff", payoff.trim())
            StoryState.saveManual(book, null, input)
        }
    }

    fun addCandidateFactsFromModel(bookId: String, chapterIndex: Int, rawOutput: String): Int {
        var added = 0
        mutateBook(bookId) { book ->
            added = StoryState.addCandidates(book, chapterIndex, rawOutput)
        }
        return added
    }

    fun adoptPendingFact(bookId: String, factId: String) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "采纳候选事实前")
            StoryState.adopt(book, factId)
        }
    }

    fun adoptAllPendingFacts(bookId: String) {
        mutateBook(bookId) { book ->
            val pending = book.optJSONObject("storyState")?.optJSONArray("pending") ?: return@mutateBook
            val ids = mutableListOf<String>()
            for (i in 0 until pending.length()) {
                val r = pending.optJSONObject(i) ?: continue
                if (StoryState.validityReason(book, r).isEmpty()) {
                    ids += r.optString("id")
                }
            }
            if (ids.isNotEmpty()) {
                StoryHistory.checkpoint(book, "批量采纳候选事实前")
                StoryState.adoptMany(book, ids)
            }
        }
    }

    fun deleteStoryFact(bookId: String, factId: String) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "删除故事事实前")
            StoryState.remove(book, factId)
        }
    }

    fun updateStyleAndPen(
        bookId: String,
        defaultStyle: String,
        note: String,
        languageScale: String,
        penLevel: String,
        genre: String
    ) {
        mutateBook(bookId) { book ->
            val current = try { WritingStyle.config(book) } catch (_: Exception) { WritingStyle.defaults() }
            current.put("defaultStyle", defaultStyle)
                .put("note", note.trim())
                .put("languageScale", languageScale)
            WritingStyle.save(book, current)
            HumanStyle.save(book, penLevel)
            book.put("genre", genre.trim())
        }
    }

    fun updateBookIntentAndOutline(bookId: String, intent: String, outline: String) {
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "更新想法与总纲前")
            book.put("intent", intent.trim())
            book.put("outline", outline)
            book.put("outlineStale", false)
        }
    }

    fun switchBranch(bookId: String, branchId: String) {
        var prevBranchId = "main"
        var targetChCount = 0
        mutateBook(bookId) { book ->
            prevBranchId = book.optString("branchId", "main").ifBlank { "main" }
            if (storage.phase() == StorageModels.MigrationPhase.SWITCHED_TO_SQLITE) {
                storage.hydrateBranch(book, branchId)
            }
            StoryHistory.switchBranch(book, branchId)
            targetChCount = book.optJSONArray("chapters")?.length() ?: 0
        }
        try {
            ledgerDb.inheritBranchChangesIfEmpty(bookId, prevBranchId, branchId, targetChCount)
        } catch (_: Exception) {
        }
    }

    fun promoteBranch(bookId: String, branchId: String) {
        mutateBook(bookId) { book -> BranchLifecycle.promote(book, branchId) }
    }

    fun pruneBranch(bookId: String, branchId: String) {
        mutateBook(bookId) { book -> BranchLifecycle.prune(book, branchId) }
    }

    fun restoreBranch(bookId: String, branchId: String) {
        mutateBook(bookId) { book -> BranchLifecycle.restorePruned(book, branchId) }
    }

    fun restoreBookCheckpoint(bookId: String, checkpointId: String) {
        mutateBook(bookId) { book ->
            if (storage.phase() == StorageModels.MigrationPhase.SWITCHED_TO_SQLITE) {
                storage.hydrateCheckpoint(book, checkpointId)
            }
            StoryHistory.restore(book, checkpointId)
        }
    }

    /* ---------- Prompt & Audit Preparation for Streaming AI ---------- */

    data class PreparedAiCall(
        val requestId: String,
        val config: JSONObject,
        val systemPrompt: String,
        val userPrompt: String,
        val outputLimit: Int,
        val estimatedInputTokens: Int,
        val bookId: String,
        val keepAliveToken: String = ""
    )

    fun prepareAiCall(
        bookId: String?,
        roleIndex: Int,
        taskLabel: String,
        userPayload: String,
        connectionTest: Boolean = false,
        customConfigOverride: ModelConfig? = null
    ): PreparedAiCall {
        val spec = RoleSpecs.ALL[roleIndex.coerceIn(0, RoleSpecs.ALL.lastIndex)]
        val cfg = if (customConfigOverride != null) {
            toConfigJson(customConfigOverride, spec.defaultPrompt)
        } else {
            effectiveConfigJson(roleIndex)
        }
        val (envelope, branchId, chapterId, sourceHash, baseFp) = synchronized(lock) {
            val book = if (bookId.isNullOrBlank()) null else findBookLocked(root, bookId)
            val draft = book?.optJSONObject("draft")
            val prepared = if (connectionTest) {
                RequestComposer.connection()
            } else {
                RequestComposer.prepare(
                    book,
                    cfg,
                    spec.defaultPrompt,
                    userPayload,
                    WritingStyle.currentChapter(book),
                    draft?.optString("colloquial").orEmpty()
                )
            }
            val bId = if (connectionTest || book == null) "" else book.optString("branchId")
            val cId = if (connectionTest || book == null) null else draft?.optString("id")
            val sHash = if (draft == null) "" else StorageModels.sha256(draft.optString("text"))
            val fp = if (book == null) "" else GuidedStory.fingerprint(book)
            Quintuple(prepared, bId, cId, sHash, fp)
        }

        val budget = envelope.getJSONObject("budget")
        val systemPrompt = envelope.getString("system")
        val sentInput = envelope.getString("input")
        val outputLimit = budget.getInt("outputLimit")
        val estTokens = budget.optInt("estimatedInputTokens")
        val now = System.currentTimeMillis()
        val effectiveBookId = if (connectionTest || bookId == null) "" else bookId

        val requestId = sqlJournal.start(
            effectiveBookId,
            branchId,
            chapterId,
            null,
            if (connectionTest) "接口连通测试" else taskLabel,
            cfg.optString("model"),
            "输入 ${sentInput.length} 字：${sentInput.take(360)}",
            "角色：${spec.title}；system ${systemPrompt.length} 字；估算 $estTokens Token",
            estTokens,
            now
        )
        generationResults.prepare(requestId, effectiveBookId, branchId, chapterId, null, sourceHash, baseFp, now)
        val leaseToken = AiKeepAliveManager.acquire(appContext, if (connectionTest) "接口连通测试" else taskLabel)
        return PreparedAiCall(requestId, cfg, systemPrompt, sentInput, outputLimit, estTokens, effectiveBookId, leaseToken)
    }

    /**
     * Prepares and journals an AI call rendered directly by `PromptTemplateStore` / `AiTaskRunner`
     * without letting `RequestComposer.prepare` overwrite `systemPrompt` or reorder prefix-cached blocks.
     */
    fun prepareTemplatedAiCall(
        bookId: String?,
        roleIndex: Int,
        taskLabel: String,
        systemPrompt: String,
        userPrompt: String,
        outputLimit: Int,
        endpoint: ModelEndpoint
    ): PreparedAiCall {
        val spec = RoleSpecs.ALL[roleIndex.coerceIn(0, RoleSpecs.ALL.lastIndex)]
        val safeLimit = StreamingApi.effectiveOutputLimitForModel(endpoint.model, outputLimit)
        val cfg = toConfigJson(endpoint.toModelConfig(systemPrompt).copy(outputLimit = safeLimit), spec.defaultPrompt)
        val (budget, branchId, chapterId, sourceHash, baseFp) = synchronized(lock) {
            val book = if (bookId.isNullOrBlank()) null else findBookLocked(root, bookId)
            val draft = book?.optJSONObject("draft")
            val checkedBudget = RequestBudget.check(book, systemPrompt, userPrompt, safeLimit)
            val bId = if (book == null) "" else book.optString("branchId")
            val cId = if (book == null) null else draft?.optString("id")
            val sHash = if (draft == null) "" else StorageModels.sha256(draft.optString("text"))
            val fp = if (book == null) "" else GuidedStory.fingerprint(book)
            Quintuple(checkedBudget, bId, cId, sHash, fp)
        }
        val estTokens = budget.optInt("estimatedInputTokens")
        val now = System.currentTimeMillis()
        val effectiveBookId = bookId?.takeIf { it.isNotBlank() }.orEmpty()

        val requestId = sqlJournal.start(
            effectiveBookId,
            branchId,
            chapterId,
            null,
            taskLabel,
            cfg.optString("model"),
            "输入 ${userPrompt.length} 字：${userPrompt.take(360)}",
            "角色：${spec.title}（模板引擎）；system ${systemPrompt.length} 字；估算 $estTokens Token",
            estTokens,
            now
        )
        generationResults.prepare(requestId, effectiveBookId, branchId, chapterId, null, sourceHash, baseFp, now)
        val leaseToken = AiKeepAliveManager.acquire(appContext, taskLabel)
        return PreparedAiCall(requestId, cfg, systemPrompt, userPrompt, safeLimit, estTokens, effectiveBookId, leaseToken)
    }

    /* ---------- Prompt Pack Template Value Builders (Phase 1c Closed-Loop) ---------- */

    private fun buildStyleRulesLocked(book: JSONObject, chapterNumber: Int, colloquial: String): String {
        val stylePrompt = try { WritingStyle.prompt(book, chapterNumber, colloquial) } catch (_: Exception) { "" }
        val penPrompt = try { HumanStyle.directive(book) } catch (_: Exception) { "" }
        val platformDirective = loadPlatformConfig().pacingDirective.trim()
        val platformBlock = if (platformDirective.isNotEmpty()) "【目标平台节奏要求】\n$platformDirective" else ""
        return listOf(stylePrompt, penPrompt, platformBlock).filter { it.isNotBlank() }.joinToString("\n\n")
            .ifBlank { "延续自然克制的中文网文叙事语感，不堆套话。" }
    }

    private fun buildBookBibleLocked(book: JSONObject): String {
        val title = book.optString("title", "未命名作品")
        val genre = HumanStyle.genre(book).ifBlank { "未指定" }
        val intent = book.optString("intent").trim()
        val outline = book.optString("outline").trim().take(2400)
        val staticRules = try { RequestComposer.systemRules(book).trim().take(2000) } catch (_: Exception) { "" }
        return buildString {
            append("书名：《").append(title).append("》（题材：").append(genre).append("）\n")
            if (intent.isNotEmpty()) append("核心想法/卖点：").append(intent.take(500)).append("\n")
            if (outline.isNotEmpty()) append("全书总纲：\n").append(outline).append("\n")
            if (staticRules.isNotEmpty()) append("\n静态世界规则与硬设定：\n").append(staticRules)
        }.trim()
    }

    private fun buildCharactersBlockLocked(book: JSONObject, sceneHint: String): String {
        val sceneSheet = try { SmartContextEngine.buildSceneVoiceSheet(book, sceneHint) } catch (_: Exception) { "" }
        val fallbackSheet = if (sceneSheet.isBlank()) {
            try { HumanStyle.voiceSheet(book) } catch (_: Exception) { "" }
        } else ""
        return (sceneSheet.ifBlank { fallbackSheet }).trim().take(2400).ifBlank { "（暂未录入独立人物卡）" }
    }

    private fun buildFactsBlockLocked(book: JSONObject, sceneQueryText: String, activeBeatText: String = ""): String {
        val smart = try {
            SmartContextEngine.buildSmartSupplement(
                book = book,
                sceneQueryText = sceneQueryText,
                activeBeatText = activeBeatText,
                deduplicateSystemVoices = true
            )
        } catch (_: Exception) { "" }
        val confirmedState = try {
            val cur = StoryState.current(book)
            val lines = mutableListOf<String>()
            for (g in arrayOf("entities", "threads", "events")) {
                val arr = cur.optJSONArray(g) ?: continue
                val startIdx = if (g == "events") (arr.length() - 10).coerceAtLeast(0) else 0
                for (i in startIdx until arr.length()) {
                    val r = arr.optJSONObject(i) ?: continue
                    val status = r.optString("status").let { if (it.isNotBlank()) "（$it）" else "" }
                    lines += "- [${StoryState.kindLabel(r.optString("kind"))}] ${StoryState.name(r)}$status：${r.optString("details").take(120)}"
                }
            }
            lines.joinToString("\n")
        } catch (_: Exception) { "" }
        return listOf(confirmedState, smart).filter { it.isNotBlank() }.joinToString("\n\n")
            .take(2800)
            .ifBlank { "（尚无已确认历史事实与未解伏笔）" }
    }

    fun buildContinueTemplateValues(bookId: String, extraUserHint: String): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val chapterNum = WritingStyle.currentChapter(book)
        val segmentMode = SegmentWriter.enabled(draft)
        val goal = draft.optString("instruction").trim()
        val body = draft.optString("text")
        val tail = SegmentWriter.tail(body)
        val pacing = try { Pacing.instructions(draft).trim() } catch (_: Exception) { "" }
        val planText = buildString {
            append(if (goal.isEmpty()) "（本章尚未设定细纲，请紧扣本书题材、人物性格与最近前文自然推进）" else goal.take(1500))
            if (pacing.isNotEmpty()) append("\n").append(pacing)
        }
        val targetInstruction = buildString {
            if (extraUserHint.isNotBlank()) {
                append("作者本段指定方向（优先落实）：").append(extraUserHint.trim()).append("\n")
            }
            if (segmentMode) {
                if (body.isBlank()) {
                    append("写这一章的第一段，约 ${SegmentWriter.TARGET_CHARS} 个中文字，直接切入具体场景和动作，不要概述背景，不要写标题，写完就停。")
                } else {
                    append("紧接着最近正文继续写下一段，约 ${SegmentWriter.TARGET_CHARS} 个中文字，只推进一个连续动作或对话单元，不要收束整章，不要复述前文。")
                }
            } else {
                if (body.isBlank()) {
                    append("写本章前半部分正文，约 1300 个中文字，扎实展开具体场景与人物互动，不要写标题，不要提前草草收尾。")
                } else {
                    append("从最近正文最后一句自然续写约 1300 个中文字，推进本章核心冲突，不要复述前文，不要写标题。")
                }
            }
        }
        val ledgerBlock = buildCompactLedgerBlockLocked(book, "$goal\n$extraUserHint\n${tail.takeLast(800)}")
        val baseFacts = buildFactsBlockLocked(book, "$goal\n$tail", extraUserHint)
        val mergedFacts = if (ledgerBlock.isNotBlank()) "【结构化故事账本】\n$ledgerBlock\n\n$baseFacts" else baseFacts
        mapOf(
            "style.rules" to buildStyleRulesLocked(book, chapterNum, draft.optString("colloquial")),
            "book.bible" to buildBookBibleLocked(book),
            "context.characters" to buildCharactersBlockLocked(book, "$goal\n$extraUserHint\n${tail.takeLast(500)}"),
            "context.facts" to mergedFacts,
            "chapter.plan" to planText,
            "context.recentText" to tail.ifBlank { "（本章刚开篇，尚无已写正文）" },
            "input.instruction" to targetInstruction
        )
    }

    fun buildPolishTemplateValues(bookId: String, start: Int, end: Int, instruction: String): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val body = draft.optString("text")
        val s = start.coerceIn(0, body.length)
        val e = end.coerceIn(s, body.length)
        val selected = body.substring(s, e)
        val before = body.substring((s - 450).coerceAtLeast(0), s)
        val after = body.substring(e, (e + 450).coerceAtMost(body.length))
        val chapterNum = WritingStyle.currentChapter(book)
        val surrounding = buildString {
            val goal = draft.optString("instruction").trim()
            if (goal.isNotEmpty()) append("本章目标：").append(goal.take(400)).append("\n\n")
            if (before.isNotEmpty()) append("【前文衔接】\n").append(before).append("\n\n")
            if (after.isNotEmpty()) append("【后文衔接】\n").append(after)
        }.trim().ifBlank { "（无额外前后文）" }
        val effInstruction = instruction.trim().ifEmpty {
            "去除机器腔与冗余解释，用具体动作、微表情与自然对白增强画面感，保持原剧情事实与字数规模不变。"
        }
        mapOf(
            "style.rules" to buildStyleRulesLocked(book, chapterNum, draft.optString("colloquial")),
            "book.bible" to buildBookBibleLocked(book),
            "context.surrounding" to surrounding,
            "input.selectedText" to selected,
            "input.instruction" to effInstruction
        )
    }

    fun buildFactExtractTemplateValues(bookId: String, chapterIndex: Int): Triple<String, String, Map<String, String>> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val chapter = book.getJSONArray("chapters").getJSONObject(chapterIndex)
        val chapterId = chapter.getString("id")
        val chapterText = chapter.getString("text")
        val values = mapOf(
            "book.bible" to buildBookBibleLocked(book),
            "context.existingFacts" to buildFactsBlockLocked(book, chapterText.takeLast(1000)),
            "chapter.meta" to "第${chapterIndex + 1}章《${chapter.optString("title")}》（chapterId=$chapterId）",
            "input.chapterText" to chapterText.take(15000)
        )
        Triple(chapterId, chapterText, values)
    }

    private fun buildCompactLedgerBlockLocked(book: JSONObject, hintText: String): String {
        return try {
            val bookId = book.optString("id")
            if (bookId.isBlank()) return ""
            val branchId = book.optString("branchId", "main").ifBlank { "main" }
            val currentCh = WritingStyle.currentChapter(book)
            val snap = LedgerFolder.fold(
                bookId = bookId,
                branchId = branchId,
                entities = ledgerDb.listEntities(bookId),
                changes = ledgerDb.listChanges(bookId, branchId),
                ladders = ledgerDb.listLadders(bookId),
                upToChapter = (currentCh - 1).coerceAtLeast(0)
            )
            if (snap.characters.isEmpty() && snap.threads.isEmpty() && snap.items.isEmpty()) return ""
            val present = snap.characters
                .filter { c -> c.allNamesForMatch().any { hintText.contains(it) } }
                .map { it.name }
                .toSet()
            LedgerSnapshotFormatter.formatCompact(snap, present, currentCh)
        } catch (_: Exception) {
            ""
        }
    }

    private fun LedgerCharacterState.allNamesForMatch(): List<String> =
        (listOf(name) + aliases).map { it.trim() }.filter { it.length >= 2 }

    /* ---------- Story State Ledger Operations (Phase 2) ---------- */

    fun loadLedgerSnapshot(bookId: String, upToChapter: Int = Int.MAX_VALUE): LedgerSnapshot {
        val branchId = synchronized(lock) {
            findBookLocked(root, bookId)?.optString("branchId", "main")?.ifBlank { "main" } ?: "main"
        }
        return LedgerFolder.fold(
            bookId = bookId,
            branchId = branchId,
            entities = ledgerDb.listEntities(bookId),
            changes = ledgerDb.listChanges(bookId, branchId),
            ladders = ledgerDb.listLadders(bookId),
            upToChapter = upToChapter
        )
    }

    fun importLegacyIntoLedger(bookId: String): Pair<Int, Int> {
        val bookCopy = synchronized(lock) {
            val b = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
            JSONObject(b.toString())
        }
        val extracted = LedgerLegacyImporter.extractFromBookJson(bookId, bookCopy)
        var charCount = 0
        var threadCount = 0
        for (entity in extracted) {
            ledgerDb.upsertEntity(entity)
            if (entity.type == LedgerEntityType.CHARACTER) charCount++
            if (entity.type == LedgerEntityType.THREAD) threadCount++
        }
        return charCount to threadCount
    }

    fun auditDraftAgainstLedger(bookId: String): List<LedgerAuditIssue> {
        val (branchId, chapterNum, draftText) = synchronized(lock) {
            val book = findBookLocked(root, bookId) ?: return emptyList()
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            val bId = book.optString("branchId", "main").ifBlank { "main" }
            val chNum = WritingStyle.currentChapter(book)
            Triple(bId, chNum, draft.optString("text"))
        }
        if (draftText.isBlank()) return emptyList()
        val snapBefore = LedgerFolder.fold(
            bookId = bookId,
            branchId = branchId,
            entities = ledgerDb.listEntities(bookId),
            changes = ledgerDb.listChanges(bookId, branchId),
            ladders = ledgerDb.listLadders(bookId),
            upToChapter = (chapterNum - 1).coerceAtLeast(0)
        )
        return LedgerRules.auditChapter(chapterNum, draftText, snapBefore)
    }

    fun addLedgerLadder(bookId: String, name: String, levels: List<String>) {
        val cleanLevels = levels.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (name.isBlank() || cleanLevels.size < 2) {
            throw IllegalArgumentException("请填写体系名称并至少输入 2 个等级")
        }
        val id = "ladder_${StoryHistory.id()}"
        ledgerDb.upsertLadder(LedgerLadder(bookId = bookId, ladderId = id, name = name.trim(), levels = cleanLevels))
    }

    fun addLedgerEntity(bookId: String, type: LedgerEntityType, name: String, detail: String, chapterIndex: Int) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        val attrs = LinkedHashMap<String, String>()
        when (type) {
            LedgerEntityType.SECRET -> attrs["keywords"] = detail.ifBlank { cleanName }
            LedgerEntityType.ITEM -> if (detail.isNotBlank()) attrs["holder"] = detail.trim()
            LedgerEntityType.THREAD -> {
                attrs["detail"] = detail.trim()
                attrs["status"] = "未回收"
            }
            else -> if (detail.isNotBlank()) attrs["note"] = detail.trim()
        }
        ledgerDb.upsertEntity(
            LedgerEntity(
                bookId = bookId,
                entityId = "${type.wire}:$cleanName",
                type = type,
                name = cleanName,
                attrs = attrs,
                createdChapter = chapterIndex.coerceAtLeast(1)
            )
        )
    }

    fun addLedgerChanges(changes: List<LedgerChange>, replaceChapterAiExtract: Boolean = false) {
        ledgerDb.insertChanges(changes, replaceChapterAiExtract)
    }

    fun buildLedgerExtractTemplateValues(bookId: String, chapterIndex: Int): Map<String, String> {
        val (branchId, chapterTitle, chapterText) = synchronized(lock) {
            val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
            val ch = book.getJSONArray("chapters").getJSONObject(chapterIndex)
            val bId = book.optString("branchId", "main").ifBlank { "main" }
            Triple(bId, ch.optString("title", "第${chapterIndex + 1}章"), loadChapterBodyLocked(bookId, ch))
        }
        val snapBefore = LedgerFolder.fold(
            bookId = bookId,
            branchId = branchId,
            entities = ledgerDb.listEntities(bookId),
            changes = ledgerDb.listChanges(bookId, branchId),
            ladders = ledgerDb.listLadders(bookId),
            upToChapter = chapterIndex
        )
        val present = snapBefore.characters
            .filter { c -> c.allNamesForMatch().any { chapterText.contains(it) } }
            .map { it.name }
            .toSet()
        val snapText = LedgerSnapshotFormatter.formatCompact(snapBefore, present, chapterIndex + 1)
            .ifBlank { "（当前账本尚无历史记录，请直接从本章提取核心人物、物品与线索变化）" }
        return mapOf(
            "ledger.snapshot" to snapText,
            "chapter.meta" to "第${chapterIndex + 1}章《$chapterTitle》",
            "input.chapterText" to chapterText.take(15000)
        )
    }

    fun buildLedgerProposalFromJson(
        bookId: String,
        chapterIndex: Int,
        chapterTitle: String,
        validatedJson: JSONObject?,
        rawFallbackText: String?
    ): LedgerPendingProposal {
        val branchId = synchronized(lock) {
            findBookLocked(root, bookId)?.optString("branchId", "main")?.ifBlank { "main" } ?: "main"
        }
        return LedgerExtractAdapter.parseProposal(
            bookId = bookId,
            branchId = branchId,
            chapterIndex = chapterIndex + 1,
            chapterTitle = chapterTitle,
            validatedJson = validatedJson,
            rawFallbackText = rawFallbackText,
            existingEntities = ledgerDb.listEntities(bookId)
        )
    }

    fun buildCritiqueTemplateValues(bookId: String): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val body = draft.optString("text")
        val goal = draft.optString("instruction").trim()
        val ledgerBlock = buildCompactLedgerBlockLocked(book, body.takeLast(1500))
        val baseFacts = buildFactsBlockLocked(book, body.takeLast(1500))
        val mergedFacts = if (ledgerBlock.isNotBlank()) "【结构化故事账本】\n$ledgerBlock\n\n$baseFacts" else baseFacts
        mapOf(
            "book.bible" to buildBookBibleLocked(book),
            "context.characters" to buildCharactersBlockLocked(book, "$goal\n${body.takeLast(1200)}"),
            "context.facts" to mergedFacts,
            "chapter.plan" to goal.ifBlank { "（未单独填写本章细纲）" },
            "input.chapterText" to body.take(14000)
        )
    }

    /* ---------- Phase 3: Six-Stage Pipeline, Director Mode & Authorship ---------- */

    fun loadBookPipelineState(bookId: String): BookPipelineState {
        val ledger = loadLedgerSnapshot(bookId)
        val auditIssues = auditDraftAgainstLedger(bookId)
        val manualOverrides = ledgerDb.getPipelineManualOverrides(bookId)
        val latestAuthorship = ledgerDb.getLatestChapterAuthorship(bookId)
        val threshold = loadEditorPrefs().authorshipThresholdPercent / 100.0

        return synchronized(lock) {
            val book = findBookLocked(root, bookId) ?: return BookPipelineState(bookId = bookId)
            val draft = ensureDraftLocked(book, true)
            val entries = book.optJSONObject("knowledge")?.optJSONArray("entries") ?: JSONArray()
            var charCount = 0
            var ruleCount = 0
            for (i in 0 until entries.length()) {
                val e = entries.optJSONObject(i) ?: continue
                if (e.optString("kind") == "character") charCount++ else ruleCount++
            }
            val skObj = book.optJSONObject("guided")?.optJSONObject("skeleton")
            val skMap = linkedMapOf<String, String>()
            if (skObj != null) {
                for (k in GuidedStory.KEYS) skMap[k] = skObj.optString(k)
            }
            PipelineEvaluator.evaluate(
                bookId = bookId,
                title = book.optString("title"),
                genre = HumanStyle.genre(book),
                intent = book.optString("intent"),
                outline = book.optString("outline"),
                skeleton = skMap,
                characterCount = charCount,
                worldRuleCount = ruleCount,
                confirmedChapterCount = book.optJSONArray("chapters")?.length() ?: 0,
                draftWords = ProseFormatter.countWords(draft.optString("text")),
                ledger = ledger,
                auditIssues = auditIssues,
                manualOverrides = manualOverrides,
                latestAuthorshipRatio = latestAuthorship?.ratio,
                authorshipThreshold = threshold
            )
        }
    }

    fun togglePipelineChecklistItem(bookId: String, itemId: String, done: Boolean) {
        val currentStage = loadBookPipelineState(bookId).activeStage.name
        ledgerDb.setPipelineManualItem(bookId, itemId, done, currentStage)
    }

    fun saveChapterAuthorshipStats(stats: ChapterAuthorshipStats) {
        ledgerDb.saveChapterAuthorship(stats)
    }

    private fun currentDraftId(bookId: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: return ""
        book.optJSONObject("draft")?.optString("id").orEmpty()
    }

    fun loadDraftAiSegments(bookId: String): List<String> {
        val raw = prefs.getString("ai_seg:$bookId", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return try {
            val obj = JSONObject(raw)
            val curId = currentDraftId(bookId)
            if (curId.isNotEmpty() && obj.optString("draftId") != curId) {
                prefs.edit().remove("ai_seg:$bookId").apply()
                return emptyList()
            }
            val arr = obj.optJSONArray("segments") ?: return emptyList()
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotEmpty() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordDraftAiSegment(bookId: String, segment: String, replaceLast: Boolean) {
        val clean = segment.trim()
        if (clean.isEmpty()) return
        val current = loadDraftAiSegments(bookId).toMutableList()
        if (replaceLast && current.isNotEmpty()) {
            current[current.lastIndex] = clean
        } else {
            current += clean
        }
        val arr = JSONArray().apply { current.forEach { put(it) } }
        val payload = JSONObject()
            .put("draftId", currentDraftId(bookId))
            .put("segments", arr)
        prefs.edit().putString("ai_seg:$bookId", payload.toString()).apply()
    }

    fun clearDraftAiSegments(bookId: String) {
        prefs.edit().remove("ai_seg:$bookId").apply()
    }

    fun buildDirectorCardsTemplateValues(bookId: String, extraHint: String): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val goal = draft.optString("instruction").trim()
        val body = draft.optString("text")
        val tail = SegmentWriter.tail(body)
        val ledgerBlock = buildCompactLedgerBlockLocked(book, "$goal\n$extraHint\n${tail.takeLast(800)}")
        val baseFacts = buildFactsBlockLocked(book, "$goal\n$tail", extraHint)
        val mergedFacts = if (ledgerBlock.isNotBlank()) "【结构化故事账本】\n$ledgerBlock\n\n$baseFacts" else baseFacts
        mapOf(
            "book.bible" to buildBookBibleLocked(book),
            "context.characters" to buildCharactersBlockLocked(book, "$goal\n$extraHint\n${tail.takeLast(500)}"),
            "context.facts" to mergedFacts,
            "chapter.plan" to goal.ifBlank { "（本章尚未单独填细纲，请紧扣全书主线与当前前文推进）" },
            "context.recentText" to tail.ifBlank { "（本章刚开篇，请设计 3 种不同的开篇切入方向）" },
            "input.instruction" to extraHint.ifBlank { "给出 3 张差异化明显的下一步剧情推进卡" }
        )
    }

    fun buildDirectorWriteTemplateValues(
        bookId: String,
        card: DirectorPlotCard,
        tone: DirectorTone,
        extraNote: String,
        targetWords: Int
    ): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val chapterNum = WritingStyle.currentChapter(book)
        val goal = draft.optString("instruction").trim()
        val body = draft.optString("text")
        val tail = SegmentWriter.tail(body)
        val ledgerBlock = buildCompactLedgerBlockLocked(book, "$goal\n${card.direction}\n${tail.takeLast(800)}")
        val baseFacts = buildFactsBlockLocked(book, "$goal\n$tail", card.direction)
        val mergedFacts = if (ledgerBlock.isNotBlank()) "【结构化故事账本】\n$ledgerBlock\n\n$baseFacts" else baseFacts
        val directorInstruction = buildString {
            append("【本段拍板剧情卡】").append(card.title).append("：").append(card.direction).append("\n")
            append("【目标爽点/情绪回报】").append(card.payoff).append("\n")
            append("【段末小钩子】").append(card.hook).append("\n")
            append("【情绪基调】").append(tone.label).append("（").append(tone.directive).append("）\n")
            if (extraNote.isNotBlank()) append("【导演补充要求】").append(extraNote.trim()).append("\n")
            append("请紧接最近正文起草本段，约 ").append(targetWords).append(" 个中文字，写完本段钩子即停，不要写标题或总结。")
        }
        mapOf(
            "style.rules" to buildStyleRulesLocked(book, chapterNum, draft.optString("colloquial")),
            "book.bible" to buildBookBibleLocked(book),
            "context.characters" to buildCharactersBlockLocked(book, "$goal\n${card.direction}\n${tail.takeLast(500)}"),
            "context.facts" to mergedFacts,
            "chapter.plan" to goal.ifBlank { "（围绕选定剧情卡推进本章核心矛盾）" },
            "context.recentText" to tail.ifBlank { "（本章刚开篇，请直接进入画面动作开场）" },
            "input.instruction" to directorInstruction
        )
    }

    fun buildRollNext3TemplateValues(bookId: String, directionHint: String = ""): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val chapters = book.optJSONArray("chapters") ?: JSONArray()
        val nextNum = chapters.length() + 1
        val recentSummaries = buildString {
            val from = (chapters.length() - 2).coerceAtLeast(0)
            for (i in from until chapters.length()) {
                val c = chapters.optJSONObject(i) ?: continue
                val sum = c.optString("summary").trim().ifEmpty { c.optString("text").trim().takeLast(350) }
                append("第").append(i + 1).append("章《").append(c.optString("title")).append("》：").append(sum).append("\n")
            }
        }.trim().ifBlank { "（当前尚无已定稿章节，将从第 1 章开局规划）" }
        val direction = buildString {
            append("请从第 ").append(nextNum).append(" 章开始，连续规划第 ")
                .append(nextNum).append("、").append(nextNum + 1).append("、").append(nextNum + 2).append(" 共 3 章。")
            if (directionHint.isNotBlank()) {
                append("\n作者补充方向：").append(directionHint.trim())
            }
        }
        mapOf(
            "book.bible" to buildBookBibleLocked(book),
            "context.characters" to buildCharactersBlockLocked(book, book.optString("intent")),
            "context.facts" to buildFactsBlockLocked(book, recentSummaries),
            "context.recentSummaries" to recentSummaries,
            "input.direction" to direction
        )
    }

    fun mergeTemplatedRolledPlan(bookId: String, rawOrJsonText: String, count: Int = 3, adaptiveCount: Boolean = false): Int {
        val (normalizedNodesJson, effectiveCount) = synchronized(lock) {
            val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
            val nextNum = (book.optJSONArray("chapters")?.length() ?: 0) + 1
            val existingNodes = PlanTree.nodes(book)
            var activeVol: JSONObject? = null
            var activeArc: JSONObject? = null
            for (i in 0 until existingNodes.length()) {
                val n = existingNodes.optJSONObject(i) ?: continue
                if (n.optBoolean("stale", false)) continue
                when (n.optString("kind")) {
                    "volume" -> activeVol = n
                    "arc" -> if (activeVol == null || n.optString("parentId") == activeVol.optString("id")) {
                        activeArc = n
                    }
                }
            }
            val parsedObj = try {
                JSONObject(JsonShape.stripCodeFence(rawOrJsonText))
            } catch (e: Exception) {
                throw IllegalArgumentException("无法解析规划 JSON：${e.message}")
            }
            val actualChapCount = if (adaptiveCount) {
                parsedObj.optJSONArray("chapters")?.length()?.coerceIn(1, 30) ?: count
            } else {
                count
            }
            val nodesStr = TemplatedTaskAdapters.adaptRolledChaptersToPlanNodes(
                startChapterNumber = nextNum,
                count = actualChapCount,
                parentVolumeNode = activeVol,
                parentArcNode = activeArc,
                validatedJson = parsedObj,
                adaptiveCount = adaptiveCount
            )
            nodesStr to actualChapCount
        }
        return mergeGeneratedUpcomingPlan(bookId, normalizedNodesJson, effectiveCount)
    }

    fun loadPlatformConfig(): PlatformConfig = PlatformConfig(
        modeName = prefs.getString("platform_modeName", "免费阅读快节奏") ?: "免费阅读快节奏",
        minChapterWords = prefs.getInt("platform_minWords", 1800).coerceIn(500, 10000),
        maxChapterWords = prefs.getInt("platform_maxWords", 2600).coerceIn(800, 20000),
        dailyTargetChapters = prefs.getInt("platform_dailyChapters", 2).coerceIn(1, 20),
        contractMilestoneWords = prefs.getInt("platform_milestoneWords", 30_000).coerceIn(1000, 1_000_000),
        pacingDirective = prefs.getString(
            "platform_pacingDirective",
            "免费平台节奏：前3章必须立住金手指与核心冲突，每章结尾留明确钩子，每2~3章给一次小爽点或打脸回报。"
        ).orEmpty(),
        rulesMemo = prefs.getString("platform_rulesMemo", "").orEmpty()
    )

    fun savePlatformConfig(cfg: PlatformConfig) {
        prefs.edit()
            .putString("platform_modeName", cfg.modeName)
            .putInt("platform_minWords", cfg.minChapterWords)
            .putInt("platform_maxWords", cfg.maxChapterWords)
            .putInt("platform_dailyChapters", cfg.dailyTargetChapters)
            .putInt("platform_milestoneWords", cfg.contractMilestoneWords)
            .putString("platform_pacingDirective", cfg.pacingDirective)
            .putString("platform_rulesMemo", cfg.rulesMemo)
            .apply()
    }

    fun setChapterPublished(bookId: String, chapterIndex: Int, published: Boolean) {
        ledgerDb.setChapterPublished(bookId, chapterIndex, published)
    }

    fun loadPublishedChapters(bookId: String): Map<Int, Long> = ledgerDb.listPublishedChapters(bookId)

    fun loadStockpileStats(bookId: String): StockpileStats {
        val confirmedCount = synchronized(lock) {
            findBookLocked(root, bookId)?.optJSONArray("chapters")?.length() ?: 0
        }
        val pubMap = ledgerDb.listPublishedChapters(bookId)
        val dailyTarget = loadPlatformConfig().dailyTargetChapters
        return StockpileCalculator.calculate(confirmedCount, pubMap, dailyTarget)
    }

    fun saveBenchmarkAnalysis(bookId: String, label: String, rows: List<BenchmarkBeatRow>, retainSource: Boolean, sourceText: String): BenchmarkRhythmSummary {
        val stats = BenchmarkAnalyzer.summarizeRhythm(rows)
        val summary = BenchmarkRhythmSummary(
            bookLabel = label,
            rows = rows,
            summaryStats = stats,
            sourceTextRetained = retainSource && sourceText.isNotBlank()
        )
        ledgerDb.saveBenchmarkRhythm(bookId, summary, sourceText)
        return summary
    }

    fun loadBenchmarkRhythm(bookId: String): Pair<BenchmarkRhythmSummary, String> =
        ledgerDb.loadBenchmarkRhythm(bookId) ?: (BenchmarkRhythmSummary() to "")

    fun checkDraftSimilarityAgainstBenchmark(bookId: String): Double? {
        val draftText = synchronized(lock) {
            val b = findBookLocked(root, bookId) ?: return null
            ensureDraftLocked(b, true).optString("text")
        }
        return checkTextSimilarityAgainstBenchmark(bookId, draftText)
    }

    fun checkTextSimilarityAgainstBenchmark(bookId: String, candidateText: String): Double? {
        val pair = ledgerDb.loadBenchmarkRhythm(bookId) ?: return null
        val (summary, source) = pair
        if (!summary.sourceTextRetained || source.isBlank()) return null
        return BenchmarkAnalyzer.computeNgramOverlap(candidateText, source, n = 8)
    }

    fun saveMetricsPaste(bookId: String, pastedRaw: String): List<ChapterMetricRow> {
        val parsed = RetentionAnalyzer.parsePastedMetrics(pastedRaw)
        if (parsed.isEmpty()) {
            throw IllegalArgumentException("未识别到有效章节数据，请按「章号 阅读人数 读完率%」格式粘贴")
        }
        ledgerDb.upsertChapterMetrics(bookId, parsed)
        return ledgerDb.listChapterMetrics(bookId)
    }

    fun loadChapterMetrics(bookId: String): List<ChapterMetricRow> = ledgerDb.listChapterMetrics(bookId)

    fun recordAiOutcome(taskId: String, model: String, adopted: Boolean, editRatio: Double = 0.0) {
        ledgerDb.recordAiOutcome(taskId, model, adopted, editRatio)
    }

    fun loadModelAdoptionSuggestions(): List<ModelAdoptionSuggestion> {
        val writerFirst = candidatesForRole(3).firstOrNull()?.model.orEmpty()
        val plannerFirst = candidatesForRole(1).firstOrNull()?.model.orEmpty()
        val criticFirst = candidatesForRole(4).firstOrNull()?.model.orEmpty()
        val currentMap = mapOf(
            "chapter.continue" to writerFirst,
            "director.write" to writerFirst,
            "text.polish" to writerFirst,
            "plan.rollNext3" to plannerFirst,
            "benchmark.map" to plannerFirst,
            "chapter.critique" to criticFirst
        )
        return AdoptionAdvisor.evaluate(ledgerDb.listAiOutcomes(), currentMap)
    }

    fun promoteModelInRoleRoute(taskId: String, betterModel: String) {
        val roleIndex = when (taskId) {
            "chapter.continue", "director.write", "text.polish" -> 3
            "plan.rollNext3", "benchmark.map" -> 1
            "chapter.critique", "benchmark.beats", "data.diagnose" -> 4
            else -> 3
        }
        val current = candidatesForRole(roleIndex)
        val idx = current.indexOfFirst { it.model.equals(betterModel, ignoreCase = true) }
        if (idx >= 0) {
            val reordered = listOf(current[idx]) + current.filterIndexed { i, _ -> i != idx }
            saveRoleRoute(roleIndex, reordered)
            return
        }
        // Fallback: locate endpoint credentials from primary/overrides/built-in Gemini key if not in current chain.
        val team = loadAiTeamConfig()
        val allKnown = listOf(team.primary) + team.roleOverrides.values
        val matchedCfg = allKnown.firstOrNull { it.model.equals(betterModel, ignoreCase = true) && it.isConfigured }
        val synthesized = when {
            matchedCfg != null -> ModelEndpoint.fromModelConfig(matchedCfg)
            betterModel.contains("gemini", ignoreCase = true) && resolveGeminiApiKey().isNotBlank() ->
                ModelEndpoint(url = DEFAULT_GEMINI_URL, apiKey = resolveGeminiApiKey(), model = betterModel, outputLimit = 8000)
            else -> null
        }
        if (synthesized != null) {
            saveRoleRoute(roleIndex, listOf(synthesized) + current)
        }
    }

    fun buildBenchmarkMapTemplateValues(bookId: String, rhythmTable: String, directionHint: String): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val bible = buildBookBibleLocked(book) + "\n\n【核心人物】\n" + buildCharactersBlockLocked(book, book.optString("intent"))
        mapOf(
            "book.bible" to bible,
            "benchmark.rhythmTable" to rhythmTable,
            "input.direction" to directionHint.ifBlank { "严格借鉴对标节奏分布，为本书生成前 10 章细纲骨架" }
        )
    }

    fun buildDataDiagnoseTemplateValues(bookId: String, diagnosis: RetentionDiagnosis): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val chapters = book.optJSONArray("chapters") ?: JSONArray()
        val targetChapters = (diagnosis.dropOffChapters + diagnosis.lowCompletionChapters).distinct().sorted()
        val excerpts = buildString {
            for (chNum in targetChapters.take(4)) {
                val idx = chNum - 1
                if (idx in 0 until chapters.length()) {
                    val c = chapters.getJSONObject(idx)
                    val text = loadChapterBodyLocked(bookId, c)
                    append("【第").append(chNum).append("章《").append(c.optString("title")).append("》结尾片段】\n")
                    append(text.takeLast(700)).append("\n\n")
                }
            }
        }.trim().ifBlank { "（尚未在本地导入对应章节正文，请结合数据特征给出通用节奏建议）" }

        mapOf(
            "book.bible" to buildBookBibleLocked(book),
            "data.summary" to diagnosis.summaryText,
            "context.chapterExcerpts" to excerpts,
            "ledger.snapshot" to buildCompactLedgerBlockLocked(book, excerpts).ifBlank { "（暂无账本线索）" }
        )
    }

    fun finishAiCall(
        call: PreparedAiCall,
        result: StreamingApi.StreamResult?,
        error: Throwable?
    ) {
        AiKeepAliveManager.release(appContext, call.keepAliveToken)
        val now = System.currentTimeMillis()
        val status = when {
            error != null -> StorageModels.RequestStatus.UNKNOWN
            result == null -> StorageModels.RequestStatus.UNKNOWN
            result.cancelled -> StorageModels.RequestStatus.CANCELLED
            else -> StorageModels.RequestStatus.SUCCEEDED
        }
        val output = result?.text.orEmpty()
        val errorSummary = error?.message ?: if (result?.cancelled == true) "作者提前停止生成，已保留部分正文" else ""
        try {
            sqlJournal.finish(
                call.requestId,
                status,
                result?.providerRequestId,
                output,
                errorSummary,
                result?.promptTokens,
                result?.completionTokens,
                result?.totalTokens,
                now
            )
        } catch (_: Exception) {
            if (output.isNotEmpty()) {
                writeEmergencyFile(call.requestId, output, call.bookId)
            }
        }
    }

    private fun writeEmergencyFile(id: String, text: String, bookId: String) {
        try {
            val payload = JSONObject()
                .put("requestId", id)
                .put("bookId", bookId)
                .put("content", text)
                .put("sha256", StorageModels.sha256(text))
            val atomic = AtomicFile(File(appContext.filesDir, "generation-emergency-$id.json"))
            var out: FileOutputStream? = null
            try {
                out = atomic.startWrite()
                out.write(payload.toString().toByteArray(StandardCharsets.UTF_8))
                atomic.finishWrite(out)
            } catch (e: Exception) {
                if (out != null) atomic.failWrite(out)
            }
        } catch (_: Exception) {
        }
    }

    /* ---------- Prompt Builders Utilizing Verified Java Domain Logic ---------- */

    fun buildSegmentPrompt(bookId: String, extraUserHint: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val segmentMode = SegmentWriter.enabled(draft)
        val goal = draft.optString("instruction").trim()
        val body = draft.optString("text")
        val expandedLookup = SmartContextEngine.expandQueryWithAliases(book, "${goal}\n${extraUserHint}\n${SegmentWriter.tail(body).takeLast(400)}")
        val context = ContextAssembler.build(book, "writing", expandedLookup).getString("text")
        val smartBlock = SmartContextEngine.buildSmartSupplement(
            book = book,
            sceneQueryText = "${goal}\n${SegmentWriter.tail(body)}",
            activeBeatText = extraUserHint,
            deduplicateSystemVoices = true
        )
        val pacingBlock = Pacing.instructions(draft)
        val goalLine = if (goal.isEmpty()) "（本章尚未设定细纲，请紧扣本书题材、人物性格与最近前文自然推进）" else goal
        val hintLine = if (extraUserHint.isBlank()) "" else "\n【作者本段指定方向 · 必须优先落实】\n${extraUserHint.trim()}\n"
        val smartSection = if (smartBlock.isBlank()) "" else "\n$smartBlock\n"
        val bodySection = if (segmentMode) {
            if (body.isBlank()) {
                "任务：写这一章的第一段，约 ${SegmentWriter.TARGET_CHARS} 个中文字，直接切入具体场景和动作，不要概述背景，不要写标题，写完就停。"
            } else {
                "任务：紧接着下文继续写这一段，约 ${SegmentWriter.TARGET_CHARS} 个中文字，写完就停。只写一个场景或一个连续的动作单元；不要收束整章，不要总结、抒情、点题，不要跳到下一段，不要复述已有内容。\n\n最近的前文：\n${SegmentWriter.tail(body)}"
            }
        } else {
            if (body.isBlank()) {
                "任务：写本章前半部分正文，约 1300 个中文字，扎实展开具体场景与人物互动，不要写标题，不要提前草草收尾。"
            } else {
                "任务：从下文最后一句自然续写约 1300 个中文字，推进本章剩余核心场景。不要复述前文，不要写标题，不要总结升华。\n\n最近的前文：\n${SegmentWriter.tail(body)}"
            }
        }
        "$context$smartSection\n本章目标：$goalLine$pacingBlock$hintLine\n$bodySection"
    }

    fun buildAbSegmentPrompt(bookId: String, extraUserHint: String): String {
        val base = buildSegmentPrompt(bookId, extraUserHint)
        return AbVariantHelper.wrapPrompt(base)
    }

    fun buildBeatCoachPrompt(bookId: String, extraHint: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        ArchitectHelper.buildBeatCoachPrompt(
            bookTitle = book.optString("title"),
            chapterTitle = draft.optString("title"),
            goal = draft.optString("instruction"),
            tailText = draft.optString("text"),
            extraHint = extraHint
        )
    }

    fun buildDeriveSkeletonPrompt(bookId: String, coreInput: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val core = coreInput.trim().ifEmpty { book.optString("intent").trim() }
        if (core.isEmpty()) throw IllegalArgumentException("请先在第一格写一句核心卖点或故事想法")
        ArchitectHelper.buildDeriveSkeletonPrompt(
            bookTitle = book.optString("title"),
            genre = HumanStyle.genre(book),
            coreInput = core,
            intent = book.optString("intent")
        )
    }

    fun buildArchitectOutlinePrompt(bookId: String, templateName: String, skeletonDraft: Map<String, String>, currentOutline: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val skLines = MoyeDomainBridge.skeletonSpecs.mapNotNull { spec ->
            val v = skeletonDraft[spec.key]?.trim().orEmpty()
            if (v.isNotEmpty()) "- ${spec.title}：$v" else null
        }.joinToString("\n")
        val existingBlock = if (currentOutline.isBlank()) "（作者暂未写总纲正文，请直接起草一份扎实可落地的分卷总纲）" else "【作者已有总纲草稿（请在其基础上扩写深化，保留核心创意）】\n${currentOutline.take(3500)}"
        val templateHint = if (templateName.isBlank()) "" else "\n参考结构风格：$templateName"
        """
请为小说《${book.optString("title")}》（题材：${HumanStyle.genre(book).ifBlank { "未指定" }}）策划或扩写【全书总纲】$templateHint。
要求：
1. 明确区分「已确认设定」与「未来分卷计划」，不要代写小说正文；
2. 包含：核心主线与终极悬念、第一卷（开篇破局与卷末高潮）、第二卷（中期升级/反转）、第三卷（终局清算），以及 3～5 条贯穿全书的关键伏笔；
3. 语言紧凑有画面感，直接输出可编辑中文总纲文本（不要代码块包裹）。

【立项六要素】
${skLines.ifBlank { book.optString("intent").ifBlank { "暂未填" } }}

$existingBlock
        """.trimIndent()
    }

    fun buildCritiqueOutlinePrompt(bookId: String, outlineText: String, skeletonDraft: Map<String, String>): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val target = outlineText.trim()
        if (target.isEmpty()) throw IllegalArgumentException("请先写下或生成一份全书总纲，再让策划挑漏洞")
        val skLines = MoyeDomainBridge.skeletonSpecs.mapNotNull { spec ->
            val v = skeletonDraft[spec.key]?.trim().orEmpty()
            if (v.isNotEmpty()) "- ${spec.title}：$v" else null
        }.joinToString("\n")
        """
你是资深网文主编，请严格审阅《${book.optString("title")}》的立项画布与全书总纲，找出真正会导致“扑街、断更或中后期崩盘”的硬伤：
1. 主角动机够不够硬？前 3 章压迫源出场会不会太慢？
2. 金手指/核心设定有没有缺少代价或战力崩坏风险？
3. 分卷节奏有没有中段水字数或反派工具人化的问题？
4. 给出 3～5 条具体可落地的修改建议（直击痛点，不客套，不重写整篇总纲）。

【立项六要素】
${skLines.ifBlank { book.optString("intent") }}

【当前全书总纲】
${target.take(5000)}
        """.trimIndent()
    }

    fun buildCharacterFillPrompt(bookId: String, name: String, faction: String, existingDetails: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        if (name.trim().isEmpty()) throw IllegalArgumentException("请先输入人物姓名，再让 AI 补全小传与口吻")
        ArchitectHelper.buildCharacterFillPrompt(
            bookTitle = book.optString("title"),
            genre = HumanStyle.genre(book),
            intent = book.optString("intent"),
            name = name.trim(),
            faction = faction.trim(),
            existingDetails = existingDetails.trim()
        )
    }

    fun buildSceneBreakdownPrompt(bookId: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val context = ContextAssembler.build(book, "writing", draft.optString("instruction")).getString("text")
        val prompt = SceneBeatHelper.buildPrompt(
            chapterTitle = draft.optString("title"),
            goal = draft.optString("instruction"),
            existingText = draft.optString("text")
        )
        "$context\n\n$prompt"
    }

    fun buildCoWriterChatPrompt(bookId: String, userMessage: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val smartBlock = SmartContextEngine.buildSmartSupplement(
            book = book,
            sceneQueryText = userMessage + "\n" + SegmentWriter.tail(draft.optString("text")).takeLast(500),
            deduplicateSystemVoices = true
        )
        val allHist = parseChatHistory(book)
        val trimmedUserMsg = userMessage.trim()
        val prevHist = if (allHist.lastOrNull()?.let { it.role == "user" && it.content == trimmedUserMsg } == true) {
            allHist.dropLast(1)
        } else {
            allHist
        }
        val history = prevHist.takeLast(8)
        val historyBlock = if (history.isEmpty()) "" else {
            "【最近讨论记录】\n" + history.joinToString("\n") {
                "${if (it.role == "user") "作者" else "编剧搭子"}：${it.content.take(400)}"
            } + "\n\n"
        }
        """
你是作者的随身长篇小说编剧搭子。直接给具体、犀利、可落地的剧情点子、人物反应或排坑建议，不客套、不灌鸡汤、不代写长篇正文（除非作者明确让你写两句台词示范）。
作品：《${book.optString("title")}》（题材：${HumanStyle.genre(book).ifBlank { "未指定" }}）
核心想法：${book.optString("intent").take(400)}
当前正在写：${draft.optString("title")}（已写 ${ProseFormatter.countWords(draft.optString("text"))} 字）
本章目标：${draft.optString("instruction").ifBlank { "暂未填" }.take(500)}
$smartBlock
最近正文末尾：
${SegmentWriter.tail(draft.optString("text")).takeLast(700)}

$historyBlock【作者刚刚问你】
$userMessage
        """.trimIndent()
    }

    /* ---------- Scene Beats, Co-Writer Chat, Scratchpad & Foreshadowing ---------- */

    fun saveSceneBeats(bookId: String, beats: List<SceneBeat>) {
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            val arr = JSONArray()
            for (b in beats.take(12)) {
                arr.put(
                    JSONObject()
                        .put("id", b.id.ifBlank { StoryHistory.id() })
                        .put("title", b.title.trim().take(60))
                        .put("detail", b.detail.trim().take(1200))
                        .put("done", b.done)
                        .put("card", b.card)
                )
            }
            draft.put("sceneBeats", arr)
        }
    }

    fun markSceneBeatDone(bookId: String, beatId: String, done: Boolean) {
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            val arr = draft.optJSONArray("sceneBeats") ?: return@mutateBook
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                if (o.optString("id") == beatId) {
                    o.put("done", done)
                    break
                }
            }
        }
    }

    fun appendChatMessage(bookId: String, role: String, content: String) {
        if (content.isBlank()) return
        mutateBook(bookId) { book ->
            val arr = book.optJSONArray("coWriterChat") ?: JSONArray().also { book.put("coWriterChat", it) }
            arr.put(
                JSONObject()
                    .put("id", StoryHistory.id())
                    .put("role", role)
                    .put("content", content.trim().take(4000))
                    .put("time", StoryHistory.now())
            )
            while (arr.length() > 40) arr.remove(0)
        }
    }

    fun clearChatHistory(bookId: String) {
        mutateBook(bookId) { book -> book.put("coWriterChat", JSONArray()) }
    }

    fun addScratchpadNote(bookId: String, text: String, tag: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        mutateBook(bookId) { book ->
            val arr = book.optJSONArray("scratchpad") ?: JSONArray().also { book.put("scratchpad", it) }
            arr.put(
                JSONObject()
                    .put("id", StoryHistory.id())
                    .put("text", clean.take(1200))
                    .put("tag", tag.trim().ifBlank { "灵感" }.take(20))
                    .put("createdAt", StoryHistory.now())
            )
            while (arr.length() > 80) arr.remove(0)
        }
    }

    fun deleteScratchpadNote(bookId: String, noteId: String) {
        mutateBook(bookId) { book ->
            val arr = book.optJSONArray("scratchpad") ?: return@mutateBook
            for (i in 0 until arr.length()) {
                if (arr.optJSONObject(i)?.optString("id") == noteId) {
                    arr.remove(i)
                    break
                }
            }
        }
    }

    fun toggleFactResolved(bookId: String, factId: String, resolved: Boolean) {
        mutateBook(bookId) { book ->
            val fact = StoryState.find(book, factId)
            val nextChap = (book.optJSONArray("chapters")?.length() ?: 0) + 1
            fact.put("status", if (resolved) "已回收 · 第${nextChap}章" else "埋设中")
            fact.put("updatedAt", StoryHistory.now())
            StoryState.validate(book)
        }
    }

    fun appendToChapterGoal(bookId: String, addition: String) {
        val clean = addition.trim()
        if (clean.isEmpty()) return
        mutateBook(bookId) { book ->
            val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
            val cur = draft.optString("instruction").trim()
            val next = if (cur.isEmpty()) clean else "$cur\n$clean"
            draft.put("instruction", next.take(2000))
        }
    }

    fun buildIdeaBootstrapPrompt(bookId: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val title = book.optString("title")
        val genre = HumanStyle.genre(book)
        val idea = book.optString("intent").trim()
        if (idea.isEmpty()) throw IllegalArgumentException("请先在故事想法里写一两句话，再让 AI 帮你铺开局")
        IdeaBootstrapHelper.buildPrompt(title, genre, idea)
    }

    fun applyIdeaBootstrapKit(bookId: String, rawJson: String): String {
        var summaryMsg = ""
        mutateBook(bookId) { book ->
            StoryHistory.checkpoint(book, "套用 AI 开局设定前")
            val kit = IdeaBootstrapHelper.parse(
                raw = rawJson,
                fallbackTitle = book.optString("title"),
                fallbackGenre = HumanStyle.genre(book),
                fallbackIdea = book.optString("intent")
            )
            if (kit.genre.isNotBlank()) book.put("genre", kit.genre)
            if (book.optString("title").startsWith("未命名") && kit.title.isNotBlank()) {
                book.put("title", kit.title)
            }
            for (c in kit.cast) {
                val input = JSONObject()
                    .put("kind", "character")
                    .put("name", c.name)
                    .put("details", c.details)
                    .put("voice", c.voice)
                    .put("aliases", JSONArray())
                    .put("faction", c.faction)
                    .put("relations", c.relations)
                    .put("dynamicStatus", "active")
                    .put("enabled", true)
                Knowledge.upsert(book, null, input)
            }
            for (r in kit.rules) {
                val input = JSONObject()
                    .put("kind", "static")
                    .put("name", r.name)
                    .put("details", r.details)
                    .put("enabled", true)
                Knowledge.upsert(book, null, input)
            }
            if (kit.chapters.isNotEmpty() && PlanTree.nodes(book).length() == 0) {
                val nodes = JSONArray()
                val volId = "ai-vol-${StoryHistory.id().take(6)}"
                val arcId = "ai-arc-${StoryHistory.id().take(6)}"
                nodes.put(JSONObject().put("id", volId).put("kind", "volume").put("title", "第一卷").put("parentId", ""))
                nodes.put(JSONObject().put("id", arcId).put("kind", "arc").put("title", "开篇主线").put("parentId", volId))
                val startChap = book.optJSONArray("chapters")?.length()?.plus(1) ?: 1
                kit.chapters.forEachIndexed { idx, ch ->
                    nodes.put(
                        JSONObject()
                            .put("id", "ai-ch-${idx + 1}-${StoryHistory.id().take(4)}")
                            .put("kind", "chapter")
                            .put("title", ch.title)
                            .put("parentId", arcId)
                            .put("chapterNumber", startChap + idx)
                            .put("goal", ch.goal)
                            .put("details", ch.details)
                            .put("place", ch.place)
                            .put("hook", ch.hook)
                            .put("targetWords", 2600)
                    )
                }
                book.put("planTree", nodes).put("plan", PlanTree.render(nodes)).put("planStale", false)
                PlanTree.validate(book)
                val draft = ensureDraftLocked(book, loadEditorPrefs().segmentModeDefault)
                val firstNode = findPlanChapterNode(book, startChap)
                if (firstNode != null && draft.optString("text").isBlank()) {
                    val nid = firstNode.optString("id")
                    draft.put("title", "第${startChap}章 · ${firstNode.optString("title")}")
                    draft.put("instruction", PlanTree.instruction(book, nid))
                    draft.put("planNodeId", nid)
                }
            }
            if (kit.openings.isNotEmpty() || kit.seeds.isNotEmpty()) {
                val openingsArr = JSONArray().apply { kit.openings.forEach { put(it) } }
                val seedsArr = JSONArray().apply { kit.seeds.forEach { put(it) } }
                book.put(
                    "starter",
                    JSONObject()
                        .put("pack", "ai-bootstrap")
                        .put("name", "AI 原创开局")
                        .put("openings", openingsArr)
                        .put("seeds", seedsArr)
                        .put("appliedAt", StoryHistory.now())
                )
            }
            summaryMsg = "已装入 ${kit.cast.size} 位人物(含口吻)、${kit.rules.size} 条铁律、${kit.chapters.size} 章细纲与 ${kit.openings.size} 句开场"
        }
        return summaryMsg
    }

    fun searchBook(bookId: String, query: String): List<BookSearchHit> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: return emptyList()
        if (query.isBlank()) return emptyList()
        val result = EditorTools.search(book, query.trim(), 80)
        result.hits.map { hit ->
            BookSearchHit(
                title = hit.title,
                snippet = hit.snippet,
                chapterIndex = hit.chapterIndex,
                isDraft = hit.draft
            )
        }
    }

    fun buildPlotDirectionsPrompt(bookId: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val sceneText = draft.optString("instruction") + "\n" + SegmentWriter.tail(draft.optString("text"))
        val cast = SmartContextEngine.buildSceneVoiceSheet(book, sceneText).ifBlank { HumanStyle.voiceSheet(book) }
        PlotDirectionsHelper.buildPrompt(
            bookTitle = book.optString("title"),
            genre = HumanStyle.genre(book),
            chapterGoal = draft.optString("instruction"),
            tailText = draft.optString("text"),
            charactersSummary = cast
        )
    }

    fun buildSelectionPolishPrompt(bookId: String, start: Int, end: Int, instruction: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val base = FocusedPrompts.selection(draft.optString("text"), start, end, draft.optString("instruction"), instruction)
        PolishCoachHelper.wrapPrompt(base)
    }

    fun buildNaturalizeDraftPrompt(bookId: String, instruction: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        val body = draft.optString("text")
        val base = ProseRevision.prompt(body, instruction, instruction.isBlank(), draft.optString("instruction"))
        PolishCoachHelper.wrapPrompt(base)
    }

    fun buildReviewDraftPrompt(bookId: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        WritingRequests.build(book, draft, "review")
    }

    fun buildTitlesPrompt(bookId: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        FocusedPrompts.titles(draft.optString("text"), draft.optString("instruction"))
    }

    fun buildChapterSummaryPrompt(bookId: String, chapterIndex: Int): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val chapter = book.getJSONArray("chapters").getJSONObject(chapterIndex)
        ChapterMemory.summaryPrompt(chapter)
    }

    fun buildExtractFactsPrompt(bookId: String, chapterIndex: Int): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val chapter = book.getJSONArray("chapters").getJSONObject(chapterIndex)
        val chapterId = chapter.getString("id")
        val text = chapter.getString("text")
        """
从以下已定稿章节中提取【已发生事实、人物状态变化与新埋伏笔】。
严格规则：
1. 每条事实必须包含 sourceChapterId="$chapterId" 和 sourceQuote（必须逐字复制自下方原文的短句证据，不得改写一字）。
2. kind 只能是：character / place / rule / item / event / thread（伏笔线索用 thread）。
3. 只记录原文明确发生的内容，不要把推测或未来计划写成事实。
4. 严格输出纯 JSON：
{"facts":[{"kind":"event","name":"简短名称","details":"发生了什么","location":"地点(可选)","status":"状态(可选)","payoff":"伏笔回收预期(可选)","sourceChapterId":"$chapterId","sourceQuote":"原文原句"}]}

章节：第${chapterIndex + 1}章 ${chapter.optString("title")}
原文：
$text
        """.trimIndent()
    }

    fun buildRollNextThreeChaptersPrompt(bookId: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val nextNum = book.getJSONArray("chapters").length() + 1
        val context = ContextAssembler.build(book, "planning", book.optString("intent")).getString("text")
        "$context\n请只规划从第${nextNum}章开始的未来3章。先给所属分卷及剧情弧，然后章节和场景。" +
            "输出纯JSON：{\"nodes\":[{\"id\":\"v1\",\"parentId\":\"\",\"kind\":\"volume\",\"title\":\"卷名\",\"goal\":\"卷目标\"}, ...]}。" +
            "层级严格为volume→arc→chapter→scene，id唯一，子节点parentId引用父节点id。chapter须有唯一正整数chapterNumber。" +
            "各节点可含goal、details、pov、place、hook、avoid、targetWords(整数)。每章至少一个scene。" +
            "未来计划不是已发生事实，禁止引用其他分支。\n${Pacing.schemaHint()}"
    }

    /* ---------- Generation Inbox, Audit Runs, Backup, Import & Export ---------- */

    fun listGenerationInbox(bookId: String? = null): List<GenerationInboxModel> = try {
        generationResults.list(bookId ?: "", 80).map { j ->
            GenerationInboxModel(
                requestId = j.optString("request_id"),
                bookId = j.optString("book_id"),
                requestType = j.optString("request_type"),
                model = j.optString("model"),
                status = j.optString("status"),
                contentLength = j.optInt("content_length"),
                totalTokens = if (j.isNull("total_tokens")) null else j.optInt("total_tokens"),
                complete = j.optInt("complete") == 1,
                handled = j.optInt("handled") == 1,
                createdAt = j.optLong("created_at")
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun readGenerationContent(requestId: String): String = generationResults.content(requestId)
    fun markGenerationHandled(requestId: String) = generationResults.markHandled(requestId)
    fun deleteGenerationResult(requestId: String) = generationResults.delete(requestId)

    fun listRequestRuns(): List<RequestRunModel> = try {
        sqlJournal.list(60).map { r ->
            RequestRunModel(
                id = r.id,
                type = r.type,
                model = r.model,
                status = r.status,
                totalTokens = r.totalTokens,
                errorSummary = r.errorSummary,
                outputExcerpt = r.outputExcerpt,
                createdAt = r.createdAt
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun loadExternalBackupState(): ExternalBackupModel {
        val s = externalBackup.status()
        return ExternalBackupModel(
            directoryName = s.directoryName,
            hasPermission = externalBackup.hasDirectoryPermission(),
            enabled = s.enabled,
            writing = s.writing,
            lastSuccessAt = s.lastSuccessAt,
            lastFileName = s.lastFileName,
            lastError = s.lastError
        )
    }

    fun selectBackupDirectory(uri: Uri, flags: Int) {
        externalBackup.selectDirectory(uri, flags)
    }

    fun setExternalBackupEnabled(enabled: Boolean) {
        externalBackup.setEnabled(enabled)
    }

    fun runExternalBackupNow(): BackupResultInfo {
        val snapshot = synchronized(lock) { JSONObject(root.toString()) }
        val exported = persistence.call { storage.fullExport(snapshot) }
        val r = externalBackup.writeSnapshot(exported)
        writeCompanionLedgerSafSnapshot(r.fileName)
        return BackupResultInfo(r.fileName, r.sha256, r.createdAt)
    }

    private fun writeCompanionLedgerSafSnapshot(mainFileName: String) {
        try {
            if (!externalBackup.hasDirectoryPermission()) return
            val treeStr = externalBackup.status().treeUri
            if (treeStr.isBlank()) return
            val tree = Uri.parse(treeStr)
            val dir = android.provider.DocumentsContract.buildDocumentUriUsingTree(
                tree,
                android.provider.DocumentsContract.getTreeDocumentId(tree)
            )
            val ledgerPayload = ledgerDb.exportAllJson().toString()
            val ledgerSha = BackupPolicy.sha256(ledgerPayload.toByteArray(StandardCharsets.UTF_8))
            val wrapper = JSONObject()
                .put("format", "moye-ledger-envelope")
                .put("version", 1)
                .put("sha256", ledgerSha)
                .put("payload", ledgerPayload)
                .toString()
            val bytes = wrapper.toByteArray(StandardCharsets.UTF_8)
            val wrapperHash = BackupPolicy.sha256(bytes)
            val companionName = mainFileName.removeSuffix(".json") + "-ledger.json"
            val target = android.provider.DocumentsContract.createDocument(
                appContext.contentResolver,
                dir,
                "application/json",
                companionName
            ) ?: return
            appContext.contentResolver.openOutputStream(target, "w")?.use { out ->
                out.write(bytes)
                out.flush()
            }
            val reread = appContext.contentResolver.openInputStream(target)?.use { it.readBytes() } ?: return
            if (wrapperHash != BackupPolicy.sha256(reread)) {
                android.provider.DocumentsContract.deleteDocument(appContext.contentResolver, target)
            }
        } catch (_: Exception) {
            // Companion ledger SAF write is best-effort so primary manuscript backup never fails.
        }
    }

    fun exportFullBackupJson(): String {
        val snapshot = synchronized(lock) { JSONObject(root.toString()) }
        val exported = persistence.call { storage.fullExport(snapshot) }
        val baseEncoded = BackupPolicy.encode(exported, System.currentTimeMillis())
        val outer = JSONObject(baseEncoded)
        val ledgerPayload = ledgerDb.exportAllJson().toString()
        val ledgerSha = BackupPolicy.sha256(ledgerPayload.toByteArray(StandardCharsets.UTF_8))
        outer.put("ledgerBackup", ledgerPayload)
        outer.put("ledgerSha256", ledgerSha)
        return outer.toString()
    }

    data class StagedBackupRestore(
        val root: JSONObject,
        val ledgerBackup: JSONObject?,
        val counts: RestoreCounts
    )

    fun previewRestoreBackup(uri: Uri): StagedBackupRestore {
        val bytes = readUriBounded(uri, BackupPolicy.MAX_BYTES)
        val raw = String(bytes, StandardCharsets.UTF_8)
        val decoded = BackupPolicy.decode(raw)
        Store.validate(decoded)
        StoryHistory.migrateRoot(decoded)
        Store.validate(decoded)
        val counts = BackupPolicy.preview(decoded)
        val ledgerJson = extractVerifiedLedgerFromEnvelope(raw)
        return StagedBackupRestore(
            root = decoded,
            ledgerBackup = ledgerJson,
            counts = RestoreCounts(counts.books, counts.chapters, counts.characters, counts.deletedBooks)
        )
    }

    internal fun extractVerifiedLedgerFromEnvelope(rawEnvelope: String): JSONObject? {
        return try {
            val outer = JSONObject(rawEnvelope)
            if (!outer.has("ledgerBackup")) return null
            val ledgerStr = outer.getString("ledgerBackup")
            val expectedSha = outer.optString("ledgerSha256")
            if (expectedSha.isNotBlank()) {
                val actualSha = BackupPolicy.sha256(ledgerStr.toByteArray(StandardCharsets.UTF_8))
                if (expectedSha != actualSha) {
                    throw IOException("账本备份哈希校验不匹配（LEDGER_HASH_MISMATCH）")
                }
            }
            JSONObject(ledgerStr)
        } catch (e: IOException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun commitRestoreBackup(restored: JSONObject, ledgerBackup: JSONObject? = null) {
        if (!readFailed) {
            val current = synchronized(lock) { JSONObject(root.toString()) }
            store.recoveryCopy(persistence.call { storage.fullExport(current) })
        } else {
            store.recoveryRaw()
        }
        persistence.call {
            storage.replace(restored)
            SaveRecovery.PROCESS.succeeded()
            null
        }
        if (ledgerBackup != null) {
            ledgerDb.importAllJson(ledgerBackup, replaceExisting = true)
        }
        synchronized(lock) {
            restored.remove("aiRuns")
            restored.remove("generationResults")
            restored.remove("requestRuns")
            root = restored
            readFailed = false
            startupError = ""
            revision++
        }
    }

    fun exportBookText(bookId: String, markdown: Boolean): Pair<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("作品不存在")
        val title = book.optString("title", "未命名作品")
        val sb = StringBuilder()
        sb.append(if (markdown) "# $title\n\n" else "$title\n\n")
        val chapters = book.optJSONArray("chapters") ?: JSONArray()
        for (i in 0 until chapters.length()) {
            val c = chapters.getJSONObject(i)
            val body = loadChapterBodyLocked(bookId, c)
            sb.append(if (markdown) "## ${c.optString("title")}\n\n" else "${c.optString("title")}\n\n")
            if (markdown && c.optString("instruction").isNotBlank()) {
                sb.append("> 细纲：${c.optString("instruction").replace("\n", " ")}\n\n")
            }
            sb.append(body).append("\n\n")
        }
        val draft = book.optJSONObject("draft")
        if (draft != null && draft.optString("text").isNotBlank()) {
            val dTitle = draft.optString("title", "草稿")
            sb.append(if (markdown) "## $dTitle（草稿）\n\n" else "$dTitle（草稿）\n\n")
            sb.append(draft.optString("text")).append("\n\n")
        }
        val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(40)
        val fileName = if (markdown) "$safeName.md" else "$safeName.txt"
        fileName to sb.toString()
    }

    fun previewManuscriptImport(
        uri: Uri,
        bookTitle: String,
        encoding: ImportEncoding,
        splitChapters: Boolean
    ): ImportPreviewModel {
        val javaEncoding = when (encoding) {
            ImportEncoding.AUTO -> ManuscriptImport.Encoding.AUTO
            ImportEncoding.UTF8 -> ManuscriptImport.Encoding.UTF8
            ImportEncoding.UTF16LE -> ManuscriptImport.Encoding.UTF16LE
            ImportEncoding.UTF16BE -> ManuscriptImport.Encoding.UTF16BE
            ImportEncoding.GB18030 -> ManuscriptImport.Encoding.GB18030
        }
        val bytes = appContext.contentResolver.openInputStream(uri)?.use { ManuscriptImport.read(it) }
            ?: throw IOException("无法读取所选文件")
        val decoded = ManuscriptImport.decode(bytes, javaEncoding)
        val parsed = ManuscriptImport.parse(decoded, splitChapters)
        stagedImportResult = parsed
        return ImportPreviewModel(
            uriString = uri.toString(),
            bookTitle = bookTitle.ifBlank { "导入作品" },
            encoding = encoding,
            splitChapters = splitChapters,
            detectedEncoding = decoded.encoding.name,
            chapterCount = parsed.chapters.size,
            totalCharacters = parsed.characters,
            emptyChapters = parsed.emptyChapters,
            duplicateTitles = parsed.duplicateTitles,
            sampleChapters = parsed.chapters.take(8).mapIndexed { idx, ch ->
                (ch.title.ifBlank { if (ch.kind == ManuscriptImport.Kind.PREAMBLE) "前言" else "第${idx + 1}章" }) to ch.characters
            }
        )
    }

    fun clearStagedImport() {
        stagedImportResult = null
    }

    fun commitStagedManuscriptImport(title: String): Pair<String, Int> {
        val parsed = stagedImportResult ?: throw IllegalStateException("请重新选择需要导入的文件")
        stagedImportResult = null
        val cleanTitle = title.trim().ifEmpty { "导入作品" }
        val newId = StoryHistory.id()
        mutateRoot { r ->
            val book = ManuscriptImportUi.book(
                parsed,
                cleanTitle,
                "$cleanTitle.txt",
                newId,
                StoryHistory.now(),
                "前言",
                "正文"
            )
            r.getJSONArray("books").put(book)
        }
        rememberBookId(newId)
        return newId to parsed.chapters.size
    }

    fun writeUriText(uri: Uri, content: String) {
        appContext.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(StandardCharsets.UTF_8))
            out.flush()
        } ?: throw IOException("无法写入目标文件")
    }

    /* ---------- Internal Helpers ---------- */

    private fun readUriBounded(uri: Uri, maxBytes: Int): ByteArray {
        return appContext.contentResolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (out.size() + n > maxBytes) throw IOException("文件超过大小上限")
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: throw IOException("无法打开所选文件")
    }

    private fun findBookLocked(container: JSONObject, bookId: String): JSONObject? {
        val books = container.optJSONArray("books") ?: return null
        for (i in 0 until books.length()) {
            val b = books.optJSONObject(i) ?: continue
            if (b.optString("id") == bookId) return b
        }
        return null
    }

    private fun ensureDraftLocked(book: JSONObject, segmentDefault: Boolean): JSONObject {
        var draft = book.optJSONObject("draft")
        if (draft == null) {
            val nextNum = (book.optJSONArray("chapters")?.length() ?: 0) + 1
            val planned = findPlanChapterNode(book, nextNum)
            draft = JSONObject()
                .put("id", StoryHistory.id())
                .put("title", if (planned != null) "第${nextNum}章 · ${planned.optString("title")}" else "第${nextNum}章")
                .put("text", "")
                .put("parts", 0)
                .put("segmenting", segmentDefault)
                .put("versions", JSONArray())
            if (planned != null) {
                try {
                    draft.put("instruction", PlanTree.instruction(book, planned.optString("id")))
                    draft.put("planNodeId", planned.optString("id"))
                } catch (_: Exception) {
                }
            }
            book.put("draft", draft)
        }
        return draft
    }

    private fun findPlanChapterNode(book: JSONObject, chapterNumber: Int): JSONObject? {
        val nodes = PlanTree.nodes(book)
        for (i in 0 until nodes.length()) {
            val n = nodes.optJSONObject(i) ?: continue
            if (n.optString("kind") == "chapter" && n.optInt("chapterNumber") == chapterNumber) {
                return n
            }
        }
        return null
    }

    private fun loadChapterBodyLocked(bookId: String, chapter: JSONObject): String {
        if (chapter.has("text")) return chapter.optString("text")
        if (storage.phase() == StorageModels.MigrationPhase.SWITCHED_TO_SQLITE) {
            return try {
                val text = chaptersRepo.loadCurrent(bookId, chapter.getString("id"), true).content
                chapter.put("text", text)
                text
            } catch (_: Exception) {
                ""
            }
        }
        return ""
    }

    private fun toBookSummary(book: JSONObject): BookSummary {
        val chapters = book.optJSONArray("chapters") ?: JSONArray()
        var totalWords = 0L
        for (i in 0 until chapters.length()) {
            val c = chapters.optJSONObject(i) ?: continue
            val text = c.optString("text")
            totalWords += if (text.isNotEmpty()) ProseFormatter.countWords(text) else c.optInt("wordCount", 0)
        }
        val draft = book.optJSONObject("draft")
        val draftText = draft?.optString("text").orEmpty()
        val draftWords = ProseFormatter.countWords(draftText)
        totalWords += draftWords

        val nextNode = findPlanChapterNode(book, chapters.length() + 1)
        val loreEntries = book.optJSONObject("knowledge")?.optJSONArray("entries")
        var charCount = 0
        if (loreEntries != null) {
            for (i in 0 until loreEntries.length()) {
                if (loreEntries.optJSONObject(i)?.optString("kind") == "character") charCount++
            }
        }
        val pendingCount = book.optJSONObject("storyState")?.optJSONArray("pending")?.length() ?: 0
        val branchId = book.optString("branchId")

        return BookSummary(
            id = book.optString("id"),
            title = book.optString("title", "未命名作品"),
            genre = HumanStyle.genre(book),
            intent = book.optString("intent"),
            chapterCount = chapters.length(),
            totalWords = totalWords,
            todayWords = WriteLog.today(book),
            streakDays = WriteLog.streak(book),
            branchId = branchId,
            branchName = book.optString("branchName", "主线"),
            isCanonicalBranch = BranchLifecycle.isCanonical(book, branchId),
            draftTitle = draft?.optString("title").orEmpty().ifBlank { "第${chapters.length() + 1}章" },
            draftWords = draftWords,
            draftPreview = draftText.trim().replace(Regex("\\s+"), " ").take(80),
            nextPlannedTitle = nextNode?.optString("title").orEmpty(),
            characterCount = charCount,
            pendingFactsCount = pendingCount,
            planStale = book.optBoolean("planStale", false),
            penLevel = HumanStyle.level(book)
        )
    }

    private fun buildOrderedPlanNodes(book: JSONObject): List<PlanNodeModel> {
        val raw = PlanTree.nodes(book)
        val byParent = mutableMapOf<String, MutableList<JSONObject>>()
        for (i in 0 until raw.length()) {
            val n = raw.optJSONObject(i) ?: continue
            byParent.getOrPut(n.optString("parentId")) { mutableListOf() }.add(n)
        }
        val out = mutableListOf<PlanNodeModel>()
        val visited = mutableSetOf<String>()
        fun dfs(parentId: String, depth: Int) {
            val kids = byParent[parentId] ?: return
            for (n in kids) {
                val id = n.optString("id")
                if (!visited.add(id)) continue
                out += PlanNodeModel(
                    id = id,
                    parentId = parentId,
                    kind = n.optString("kind"),
                    title = n.optString("title"),
                    goal = n.optString("goal"),
                    details = n.optString("details"),
                    pov = n.optString("pov"),
                    place = n.optString("place"),
                    hook = n.optString("hook"),
                    avoid = n.optString("avoid"),
                    chapterNumber = n.optInt("chapterNumber", 0),
                    targetWords = n.optInt("targetWords", 0),
                    stale = n.optBoolean("stale", false),
                    depth = depth
                )
                dfs(id, depth + 1)
            }
        }
        dfs("", 0)
        return out
    }

    private fun buildStoryFacts(book: JSONObject): List<StoryFactModel> {
        val state = book.optJSONObject("storyState") ?: return emptyList()
        val totalChapters = book.optJSONArray("chapters")?.length() ?: 0
        val out = mutableListOf<StoryFactModel>()
        for (group in listOf("pending", "threads", "entities", "events")) {
            val arr = state.optJSONArray(group) ?: continue
            for (i in arr.length() - 1 downTo 0) {
                val r = arr.optJSONObject(i) ?: continue
                val reason = StoryState.validityReason(book, r)
                val statusStr = r.optString("status")
                val resolved = statusStr.contains("已回收")
                val srcIdx = r.optInt("sourceChapterIndex", -1)
                val hanging = if (!resolved && srcIdx >= 0) (totalChapters - srcIdx - 1).coerceAtLeast(0) else 0
                out += StoryFactModel(
                    id = r.optString("id"),
                    group = group,
                    kind = r.optString("kind"),
                    name = StoryState.name(r),
                    details = r.optString("details"),
                    location = r.optString("location"),
                    status = statusStr,
                    knows = r.optString("knows"),
                    goal = r.optString("goal"),
                    relations = r.optString("relations"),
                    storyTime = r.optString("storyTime"),
                    payoff = r.optString("payoff"),
                    sourceChapterIndex = srcIdx,
                    sourceQuote = r.optString("sourceQuote"),
                    origin = r.optString("origin", "manual"),
                    confirmed = r.optBoolean("confirmed", false),
                    stale = r.optBoolean("stale", false) || reason.isNotEmpty(),
                    staleReason = reason.ifEmpty { r.optString("staleReason") },
                    resolved = resolved,
                    hangingChapters = hanging
                )
            }
        }
        return out
    }

    private fun parseSceneBeats(draft: JSONObject): List<SceneBeat> {
        val arr = draft.optJSONArray("sceneBeats") ?: return emptyList()
        val out = mutableListOf<SceneBeat>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            if (title.isEmpty()) continue
            out += SceneBeat(
                id = o.optString("id").ifBlank { "beat-$i" },
                title = title,
                detail = o.optString("detail").trim(),
                done = o.optBoolean("done", false),
                card = o.optString("card")
            )
        }
        return out
    }

    private fun parseChatHistory(book: JSONObject): List<ChatMessage> {
        val arr = book.optJSONArray("coWriterChat") ?: return emptyList()
        val out = mutableListOf<ChatMessage>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val content = o.optString("content").trim()
            if (content.isEmpty()) continue
            out += ChatMessage(
                id = o.optString("id").ifBlank { "msg-$i" },
                role = o.optString("role", "assistant"),
                content = content,
                time = o.optString("time")
            )
        }
        return out
    }

    private fun parseScratchpad(book: JSONObject): List<ScratchpadNote> {
        val arr = book.optJSONArray("scratchpad") ?: return emptyList()
        val out = mutableListOf<ScratchpadNote>()
        for (i in arr.length() - 1 downTo 0) {
            val o = arr.optJSONObject(i) ?: continue
            val text = o.optString("text").trim()
            if (text.isEmpty()) continue
            out += ScratchpadNote(
                id = o.optString("id").ifBlank { "note-$i" },
                text = text,
                tag = o.optString("tag", "灵感"),
                createdAt = o.optString("createdAt")
            )
        }
        return out
    }

    private fun buildBranches(book: JSONObject): List<BranchModel> {
        val arr = book.optJSONArray("branches") ?: return emptyList()
        val currentId = book.optString("branchId")
        val out = mutableListOf<BranchModel>()
        for (i in 0 until arr.length()) {
            val br = arr.optJSONObject(i) ?: continue
            val id = br.optString("id")
            val state = br.optJSONObject("state")
            out += BranchModel(
                id = id,
                name = br.optString("name", "主线"),
                time = br.optString("time"),
                isCurrent = id == currentId,
                isCanonical = BranchLifecycle.isCanonical(book, id),
                isPruned = BranchLifecycle.isPruned(br),
                chapterCount = state?.optJSONArray("chapters")?.length() ?: 0
            )
        }
        return out
    }

    private fun buildBackups(book: JSONObject): List<BackupCheckpointModel> {
        val arr = book.optJSONArray("backups") ?: return emptyList()
        val out = mutableListOf<BackupCheckpointModel>()
        for (i in arr.length() - 1 downTo 0) {
            val rec = arr.optJSONObject(i) ?: continue
            val snap = rec.optJSONObject("book")
            out += BackupCheckpointModel(
                id = rec.optString("id"),
                time = rec.optString("time"),
                reason = rec.optString("reason", "备份"),
                branchName = snap?.optString("branchName", "主线") ?: "主线",
                chapterCount = snap?.optJSONArray("chapters")?.length() ?: 0
            )
        }
        return out
    }

    private fun toPackItem(p: StoryPack.Pack): PackItem = PackItem(
        id = p.id,
        name = p.name,
        note = p.note,
        title = p.title,
        idea = p.idea,
        genre = p.genre,
        volume = p.volume,
        arc = p.arc,
        isUserImported = p.imported(),
        characterCount = p.cast.size,
        chapterCount = p.chapters.size,
        preview = p.preview(),
        openings = p.openings.toList(),
        seeds = p.seeds.toList()
    )

    private fun jsonStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) out += s
        }
        return out
    }

    /* ---------- Core v2.0 Kernel Bridge ---------- */

    val coreContext: CoreContext by lazy {
        CoreContext(
            ledgerReader = CoreLedgerReader { bookId, _ -> loadLedgerSnapshot(bookId) },
            globalStyleSamplesProvider = { loadGlobalStyleSamples() }
        )
    }

    fun buildCoreWriteContext(bookId: String, sceneCard: CoreSceneCard? = null): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        coreContext.forWrite(book, draft, sceneCard)
    }

    fun buildCorePlanContext(bookId: String): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        coreContext.forPlan(book, draft)
    }

    fun buildCoreCheckContext(bookId: String): Map<String, String> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: throw IllegalStateException("未打开作品")
        val draft = ensureDraftLocked(book, true)
        coreContext.forCheck(book, draft)
    }

    fun loadBookStylePortrait(bookId: String): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: return@synchronized ""
        book.optString("stylePortrait").trim()
    }

    fun loadBookStyleSamples(bookId: String): List<CoreStyleSample> = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: return@synchronized emptyList()
        CoreContext.parseStyleSamplesFromBook(book)
    }

    fun saveBookStyleProfile(bookId: String, portrait: String, samples: List<CoreStyleSample>) {
        mutateBook(bookId) { book ->
            book.put("stylePortrait", portrait.trim())
            val arr = JSONArray()
            samples.takeLast(30).forEach { arr.put(it.toJson()) }
            book.put("styleSamples", arr)
        }
    }

    fun appendEditedStyleSample(bookId: String, text: String, type: String = "其他") {
        val clean = text.trim()
        if (clean.length < 120) return
        mutateBook(bookId) { book ->
            val current = CoreContext.parseStyleSamplesFromBook(book).toMutableList()
            current += CoreStyleSample(
                id = "edit_${System.currentTimeMillis()}",
                type = type.ifBlank { "其他" },
                text = clean.take(1200),
                source = "edited"
            )
            val trimmed = if (current.size > 30) current.takeLast(30) else current
            val arr = JSONArray()
            trimmed.forEach { arr.put(it.toJson()) }
            book.put("styleSamples", arr)
        }
    }

    fun loadGlobalStyleSamples(): List<CoreStyleSample> {
        val raw = prefs.getString("core_style_global", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = mutableListOf<CoreStyleSample>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val s = CoreStyleSample.fromJson(o)
                if (s.text.isNotBlank()) out += s
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveGlobalStyleSamples(samples: List<CoreStyleSample>) {
        val arr = JSONArray()
        samples.takeLast(30).forEach { arr.put(it.toJson()) }
        prefs.edit().putString("core_style_global", arr.toString()).apply()
    }

    fun loadChapterSummariesRange(bookId: String, fromNo: Int, toNo: Int): String = synchronized(lock) {
        val book = findBookLocked(root, bookId) ?: return@synchronized ""
        val chapters = book.optJSONArray("chapters") ?: return@synchronized ""
        val lines = mutableListOf<String>()
        for (no in fromNo..toNo) {
            val idx = no - 1
            if (idx !in 0 until chapters.length()) continue
            val ch = chapters.optJSONObject(idx) ?: continue
            val sum = ch.optString("summary").trim().ifBlank { ch.optString("text").trim().take(120) }
            if (sum.isNotEmpty()) lines += "第${no}章《${ch.optString("title")}》：$sum"
        }
        lines.joinToString("\n")
    }

    fun saveArcSummary(bookId: String, fromNo: Int, toNo: Int, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        mutateBook(bookId) { book ->
            val arr = book.optJSONArray("arcSummaries") ?: JSONArray().also { book.put("arcSummaries", it) }
            arr.put(JSONObject().put("fromNo", fromNo).put("toNo", toNo).put("text", clean))
        }
    }

    fun loadChapterJobState(bookId: String, markInterrupted: Boolean = false): CoreChapterJobState? =
        CoreChapterJobStore.load(prefs, bookId, markInterrupted)

    fun saveChapterJobState(state: CoreChapterJobState) {
        CoreChapterJobStore.save(prefs, state)
    }

    fun clearChapterJobState(bookId: String) {
        CoreChapterJobStore.clear(prefs, bookId)
    }

    private data class Quintuple<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)
}
