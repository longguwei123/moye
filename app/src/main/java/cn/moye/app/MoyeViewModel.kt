package cn.moye.app

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class AppScreen {
    SHELF, EDITOR, STUDIO, CHAPTER_READER, SETTINGS, INBOX, TRASH, CO_CREATE
}

@Immutable
data class MoyeUiState(
    val screen: AppScreen = AppScreen.SHELF,
    val prefs: EditorPrefs = EditorPrefs(),
    val aiConfig: AiTeamConfig = AiTeamConfig(),
    val books: List<BookSummary> = emptyList(),
    val activeBookId: String? = null,
    val workspace: BookWorkspaceData? = null,
    val readingChapterIndex: Int = 0,
    val storyPacks: List<PackItem> = emptyList(),
    val trashBooks: List<TrashBookModel> = emptyList(),
    val inboxItems: List<GenerationInboxModel> = emptyList(),
    val requestRuns: List<RequestRunModel> = emptyList(),
    val externalBackup: ExternalBackupModel = ExternalBackupModel("", false, false, false, 0L, "", ""),
    val saveStatus: SaveStatus = SaveStatus.SAVED,
    val saveError: String = "",
    val readOnlyMode: Boolean = false,
    val startupError: String = "",
    val streamState: StreamState = StreamState.Idle,
    val finishState: ChapterFinishState? = null,
    val importPreview: ImportPreviewModel? = null,
    val pendingRestorePreview: Pair<Int, Long>? = null,
    val canUndoTyping: Boolean = false,
    val canRedoTyping: Boolean = false,
    val focusMode: Boolean = false,
    val snackbarMessage: String? = null,
    val modelTestStatus: String? = null,
    val modelTesting: Boolean = false,
    val fetchedModels: List<String> = emptyList(),
    val fetchingModels: Boolean = false,
    val fetchModelsError: String? = null,
    val lastModelTtftMs: Long? = null,
    val ideaProposals: List<IdeaProposal> = emptyList(),
    val loadingIdeaProposals: Boolean = false,
    val ideaProposalsError: String? = null,
    val aiSlotRoll: SlotMachineRoll? = null,
    val rollingAiSlot: Boolean = false,
    val aiSlotError: String? = null,
    val aiStarterPack: GeneratedStarterPack? = null,
    val generatingAiPack: Boolean = false,
    val aiPackError: String? = null,
    val backgroundReasoningChars: Int = 0,
    val busyBackup: Boolean = false,
    val sprintState: SprintState = SprintState(),
    val ttsState: TtsState = TtsState(),
    val dailyHistory: List<Pair<String, Int>> = emptyList(),
    val todayUsage: List<ModelUsageSummary> = emptyList(),
    val promptPackStatus: PromptPackStatus = PromptPackStatus(),
    val ledgerSnapshot: LedgerSnapshot = LedgerSnapshot(),
    val ledgerAuditIssues: List<LedgerAuditIssue> = emptyList(),
    val ledgerPendingProposal: LedgerPendingProposal? = null,
    val pipelineState: BookPipelineState = BookPipelineState(),
    val directorCards: List<DirectorPlotCard> = emptyList(),
    val loadingDirectorCards: Boolean = false,
    val directorCardsError: String? = null,
    val openDirectorOnEditorEnter: Boolean = false,
    val platformConfig: PlatformConfig = PlatformConfig(),
    val publishedChapters: Map<Int, Long> = emptyMap(),
    val stockpileStats: StockpileStats = StockpileStats(),
    val benchmarkSummary: BenchmarkRhythmSummary = BenchmarkRhythmSummary(),
    val benchmarkLoading: Boolean = false,
    val benchmarkError: String? = null,
    val ngramOverlapRatio: Double? = null,
    val marketTopics: List<MarketTopicCard> = emptyList(),
    val marketLoading: Boolean = false,
    val marketError: String? = null,
    val metricsRows: List<ChapterMetricRow> = emptyList(),
    val retentionDiagnosis: RetentionDiagnosis = RetentionDiagnosis(),
    val dataDiagnoseReport: String? = null,
    val dataDiagnoseLoading: Boolean = false,
    val adoptionSuggestions: List<ModelAdoptionSuggestion> = emptyList(),
    val coCreate: CoCreateUiState = CoCreateUiState(),
    val reopenNewBookSheetTab: Int? = null,
    val canUndoCoCreateApply: Boolean = false,
    val fullChapterJob: CoreChapterJobState? = null,
    val bookStylePortrait: String = "",
    val bookStyleSamples: List<CoreStyleSample> = emptyList(),
    val globalStyleSamples: List<CoreStyleSample> = emptyList(),
    val analyzingStyleSamples: Boolean = false,
    val draftLintScore: Double = 0.0,
    val lastCriticIssuesJson: String = ""
)

class MoyeViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = MoyeRepository(application)
    private val coreGateway by lazy {
        CoreGateway(
            context = getApplication(),
            repository = repo,
            bookIdProvider = { _state.value.activeBookId },
            autoSwitchProvider = { _state.value.prefs.autoSwitchModel }
        )
    }
    private val coCreateStore = CoCreateChatStore(application)
    private val undoStack = TextUndoStack()
    private val screenBackStack = ArrayDeque<AppScreen>()

    private val _state = MutableStateFlow(MoyeUiState())
    val state: StateFlow<MoyeUiState> = _state.asStateFlow()

    private var debounceSaveJob: Job? = null
    private var activeStreamJob: Job? = null
    private var activeStreamingApi: StreamingApi? = null
    private var activeModelRouter: ModelRouter? = null
    private var activeCoCreateJob: Job? = null
    private var activeCoCreateRouter: ModelRouter? = null
    private var pendingCoCreateMeta: CoCreateTargetMeta? = null
    private var lastCoCreateUndo: (() -> Unit)? = null
    private var sprintJob: Job? = null
    private var speaker: ProseSpeaker? = null

    private var pendingRestoreJson: JSONObject? = null
    private var pendingLedgerRestoreJson: JSONObject? = null
    var pendingExportPayload: Pair<String, String>? = null
    private val chapterAiRawSegments = mutableListOf<String>()
    @Volatile
    private var lastTemplatedTaskId: String = "chapter.continue"
    @Volatile
    private var lastTemplatedModelName: String = ""

    init {
        reloadAll(autoSelectLast = true, seedAiIfNeeded = true)
    }

    fun reloadAll(autoSelectLast: Boolean = false, seedAiIfNeeded: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            if (seedAiIfNeeded) {
                repo.seedAiTeamOnceIfNeeded()
            }
            val prefs = repo.loadEditorPrefs()
            val aiConfig = repo.loadAiTeamConfig()
            val books = repo.listBooks()
            val packs = repo.listStoryPacks()
            val extBackup = repo.loadExternalBackupState()
            val dailyHist = repo.loadRecentDailyHistory(14)
            val todayUsage = repo.loadTodayUsage()
            val promptPack = repo.loadPromptPackStatus()
            val targetId = when {
                _state.value.activeBookId != null && books.any { it.id == _state.value.activeBookId } -> _state.value.activeBookId
                autoSelectLast && repo.lastBookId().isNotEmpty() && books.any { it.id == repo.lastBookId() } -> repo.lastBookId()
                else -> books.firstOrNull()?.id
            }
            val ws = targetId?.let { repo.loadWorkspace(it) }
            val ledgerSnap = targetId?.let { repo.loadLedgerSnapshot(it) } ?: LedgerSnapshot()
            val auditIssues = targetId?.let { repo.auditDraftAgainstLedger(it) } ?: emptyList()
            val pipeline = targetId?.let { repo.loadBookPipelineState(it) } ?: BookPipelineState()
            val platformCfg = repo.loadPlatformConfig()
            val pubMap = targetId?.let { repo.loadPublishedChapters(it) } ?: emptyMap()
            val stockpile = targetId?.let { repo.loadStockpileStats(it) } ?: StockpileStats()
            val (benchSum, _) = targetId?.let { repo.loadBenchmarkRhythm(it) } ?: (BenchmarkRhythmSummary() to "")
            val metrics = targetId?.let { repo.loadChapterMetrics(it) } ?: emptyList()
            val retention = RetentionAnalyzer.analyze(metrics)
            val adoptions = repo.loadModelAdoptionSuggestions()
            chapterAiRawSegments.clear()
            if (targetId != null) {
                chapterAiRawSegments.addAll(repo.loadDraftAiSegments(targetId))
            }
            if (ws != null) {
                undoStack.reset(ws.draft.text, ws.draft.text.length)
            }
            _state.update {
                it.copy(
                    prefs = prefs,
                    aiConfig = aiConfig,
                    books = books,
                    activeBookId = targetId,
                    workspace = ws,
                    storyPacks = packs,
                    externalBackup = extBackup,
                    dailyHistory = dailyHist,
                    todayUsage = todayUsage,
                    promptPackStatus = promptPack,
                    ledgerSnapshot = ledgerSnap,
                    ledgerAuditIssues = auditIssues,
                    pipelineState = pipeline,
                    platformConfig = platformCfg,
                    publishedChapters = pubMap,
                    stockpileStats = stockpile,
                    benchmarkSummary = benchSum,
                    metricsRows = metrics,
                    retentionDiagnosis = retention,
                    adoptionSuggestions = adoptions,
                    readOnlyMode = repo.readFailed,
                    startupError = repo.startupError,
                    canUndoTyping = undoStack.canUndo,
                    canRedoTyping = undoStack.canRedo
                )
            }
        }
    }

    private fun refreshActiveWorkspace(resetUndo: Boolean = false) {
        val id = _state.value.activeBookId
        val books = repo.listBooks()
        val ws = id?.let { repo.loadWorkspace(it) }
        val dailyHist = repo.loadRecentDailyHistory(14)
        val ledgerSnap = id?.let { repo.loadLedgerSnapshot(it) } ?: LedgerSnapshot()
        val auditIssues = id?.let { repo.auditDraftAgainstLedger(it) } ?: emptyList()
        val pipeline = id?.let { repo.loadBookPipelineState(it) } ?: BookPipelineState()
        val pubMap = id?.let { repo.loadPublishedChapters(it) } ?: emptyMap()
        val stockpile = id?.let { repo.loadStockpileStats(it) } ?: StockpileStats()
        val stylePortrait = id?.let { repo.loadBookStylePortrait(it) }.orEmpty()
        val styleSamples = id?.let { repo.loadBookStyleSamples(it) } ?: emptyList()
        val globalSamples = repo.loadGlobalStyleSamples()
        val lintScore = ws?.draft?.text?.let { CoreLint.analyze(it).scorePer1k } ?: 0.0
        val savedJob = if (id != null && _state.value.fullChapterJob == null) {
            repo.loadChapterJobState(id, markInterrupted = true)
        } else _state.value.fullChapterJob
        if (resetUndo && ws != null) {
            undoStack.reset(ws.draft.text, ws.draft.text.length)
        }
        _state.update {
            it.copy(
                books = books,
                workspace = ws,
                externalBackup = repo.loadExternalBackupState(),
                dailyHistory = dailyHist,
                ledgerSnapshot = ledgerSnap,
                ledgerAuditIssues = auditIssues,
                pipelineState = pipeline,
                publishedChapters = pubMap,
                stockpileStats = stockpile,
                bookStylePortrait = stylePortrait,
                bookStyleSamples = styleSamples,
                globalStyleSamples = globalSamples,
                draftLintScore = lintScore,
                fullChapterJob = savedJob,
                canUndoTyping = undoStack.canUndo,
                canRedoTyping = undoStack.canRedo
            )
        }
    }

    /* ---------- Navigation with Back Stack ---------- */

    fun goTo(screen: AppScreen, pushHistory: Boolean = true) {
        val current = _state.value.screen
        if (current == AppScreen.EDITOR && screen != AppScreen.EDITOR) {
            flushSaveNow()
        }
        if (screen == AppScreen.SHELF) {
            screenBackStack.clear()
        } else if (pushHistory && current != screen) {
            if (screenBackStack.lastOrNull() != current) {
                screenBackStack.addLast(current)
                while (screenBackStack.size > 12) screenBackStack.removeFirst()
            }
        }
        _state.update { it.copy(screen = screen, focusMode = if (screen != AppScreen.EDITOR) false else it.focusMode) }
        when (screen) {
            AppScreen.INBOX -> refreshInboxAndRuns()
            AppScreen.TRASH -> refreshTrash()
            AppScreen.SETTINGS -> refreshSettings()
            AppScreen.SHELF -> viewModelScope.launch(Dispatchers.IO) {
                val books = repo.listBooks()
                val dailyHist = repo.loadRecentDailyHistory(14)
                _state.update { it.copy(books = books, dailyHistory = dailyHist) }
            }
            else -> Unit
        }
    }

    fun navigateBack() {
        val cur = _state.value
        if (cur.focusMode) {
            toggleFocusMode()
            return
        }
        while (screenBackStack.isNotEmpty()) {
            val prev = screenBackStack.removeLast()
            val needsWorkspace = prev in listOf(AppScreen.EDITOR, AppScreen.STUDIO, AppScreen.CHAPTER_READER)
            if (!needsWorkspace || cur.workspace != null) {
                goTo(prev, pushHistory = false)
                return
            }
        }
        val fallback = when (cur.screen) {
            AppScreen.CHAPTER_READER, AppScreen.STUDIO -> if (cur.workspace != null) AppScreen.EDITOR else AppScreen.SHELF
            AppScreen.TRASH -> AppScreen.SETTINGS
            AppScreen.CO_CREATE -> cur.coCreate.session?.returnScreen ?: AppScreen.SHELF
            else -> AppScreen.SHELF
        }
        goTo(fallback, pushHistory = false)
    }

    fun openBook(bookId: String, targetScreen: AppScreen = AppScreen.EDITOR, openDirector: Boolean = false) {
        flushSaveNow()
        val current = _state.value.screen
        if (current != targetScreen && targetScreen != AppScreen.SHELF) {
            if (screenBackStack.lastOrNull() != current) {
                screenBackStack.addLast(current)
                while (screenBackStack.size > 12) screenBackStack.removeFirst()
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            repo.rememberBookId(bookId)
            val ws = repo.loadWorkspace(bookId)
            val ledgerSnap = repo.loadLedgerSnapshot(bookId)
            val auditIssues = repo.auditDraftAgainstLedger(bookId)
            val pipeline = repo.loadBookPipelineState(bookId)
            val pubMap = repo.loadPublishedChapters(bookId)
            val stockpile = repo.loadStockpileStats(bookId)
            val (benchSum, _) = repo.loadBenchmarkRhythm(bookId)
            val metrics = repo.loadChapterMetrics(bookId)
            val retention = RetentionAnalyzer.analyze(metrics)
            chapterAiRawSegments.clear()
            chapterAiRawSegments.addAll(repo.loadDraftAiSegments(bookId))
            if (ws != null) {
                undoStack.reset(ws.draft.text, ws.draft.text.length)
            }
            _state.update {
                it.copy(
                    activeBookId = bookId,
                    workspace = ws,
                    ledgerSnapshot = ledgerSnap,
                    ledgerAuditIssues = auditIssues,
                    pipelineState = pipeline,
                    publishedChapters = pubMap,
                    stockpileStats = stockpile,
                    benchmarkSummary = benchSum,
                    ngramOverlapRatio = null,
                    metricsRows = metrics,
                    retentionDiagnosis = retention,
                    dataDiagnoseReport = null,
                    ledgerPendingProposal = null,
                    directorCards = emptyList(),
                    directorCardsError = null,
                    openDirectorOnEditorEnter = openDirector,
                    screen = targetScreen,
                    focusMode = false,
                    streamState = if (it.streamState is StreamState.Streaming) it.streamState else StreamState.Idle,
                    canUndoTyping = undoStack.canUndo,
                    canRedoTyping = undoStack.canRedo
                )
            }
        }
    }

    fun consumeOpenDirectorTrigger() {
        _state.update { it.copy(openDirectorOnEditorEnter = false) }
    }

    fun togglePipelineChecklistItem(itemId: String, done: Boolean) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.togglePipelineChecklistItem(bookId, itemId, done)
            val pipeline = repo.loadBookPipelineState(bookId)
            _state.update { it.copy(pipelineState = pipeline) }
        }
    }

    fun generateDirectorCards(extraHint: String = "") {
        val bookId = _state.value.activeBookId ?: return
        if (_state.value.loadingDirectorCards) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(directorCardsError = "尚未配置 AI 模型，请先配好模型再使用导演模式") }
            return
        }
        _state.update { it.copy(loadingDirectorCards = true, directorCardsError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val planCtx = repo.buildCorePlanContext(bookId)
                val writeCtx = repo.buildCoreWriteContext(bookId, null)
                val values = HashMap<String, String>()
                values.putAll(planCtx)
                values["prev.text"] = writeCtx["prev.text"].orEmpty()
                values["input.direction"] = extraHint.trim()
                val (sys, usr) = repo.corePrompts.render("director.cards", values)
                val outcome = CoreJson.run(
                    llm = coreGateway,
                    task = CoreTask.DIRECTOR_CARDS,
                    system = sys,
                    user = usr,
                    parser = { obj -> DirectorCardParser.parse(obj, obj.toString()) },
                    schemaHint = "{\"cards\":[{\"title\":\"\",\"direction\":\"\",\"payoff\":\"\",\"hook\":\"\",\"risk\":\"\"}]}",
                    repairPromptProvider = ::repairWithCorePrompts,
                    onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } }
                )
                when (outcome) {
                    is CoreJsonResult.Ok -> {
                        if (outcome.value.isEmpty()) {
                            _state.update {
                                it.copy(
                                    loadingDirectorCards = false,
                                    todayUsage = repo.loadTodayUsage(),
                                    directorCardsError = "剧情卡解析为空，请点击「换一批」重试。\n原始返回：${outcome.raw.take(320)}"
                                )
                            }
                        } else {
                            _state.update {
                                it.copy(
                                    loadingDirectorCards = false,
                                    directorCards = outcome.value,
                                    directorCardsError = null,
                                    todayUsage = repo.loadTodayUsage()
                                )
                            }
                        }
                    }
                    is CoreJsonResult.Failed -> {
                        _state.update {
                            it.copy(
                                loadingDirectorCards = false,
                                todayUsage = repo.loadTodayUsage(),
                                directorCardsError = "${outcome.error}\n原始返回：${outcome.raw.take(320)}"
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        loadingDirectorCards = false,
                        todayUsage = repo.loadTodayUsage(),
                        directorCardsError = e.message ?: "生成剧情卡失败"
                    )
                }
            }
        }
    }

    fun draftWithDirectorCard(card: DirectorPlotCard, tone: DirectorTone, extraNote: String) {
        val sceneCard = CoreSceneCardCodec.directorCardToSceneCard(card, tone, extraNote)
        val beat = CoreSceneCardCodec.toSceneBeat(sceneCard, id = "director-${StoryHistory.id()}")
        streamWriteSceneBeat(beat)
    }

    fun openChapterReader(chapterIndex: Int) {
        flushSaveNow()
        val current = _state.value.screen
        if (current != AppScreen.CHAPTER_READER && screenBackStack.lastOrNull() != current) {
            screenBackStack.addLast(current)
            while (screenBackStack.size > 12) screenBackStack.removeFirst()
        }
        _state.update {
            it.copy(readingChapterIndex = chapterIndex, screen = AppScreen.CHAPTER_READER)
        }
    }

    fun toggleFocusMode() {
        _state.update { it.copy(focusMode = !it.focusMode) }
    }

    fun clearSnackbar() {
        _state.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _state.update { it.copy(snackbarMessage = msg) }
    }

    /* ---------- Preferences & AI Model Settings ---------- */

    fun updatePrefs(transform: (EditorPrefs) -> EditorPrefs) {
        val next = transform(_state.value.prefs)
        repo.saveEditorPrefs(next)
        _state.update { it.copy(prefs = next) }
    }

    fun savePrimaryModel(config: ModelConfig, onSuccess: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.savePrimaryModelConfig(config)
                val refreshed = repo.loadAiTeamConfig()
                val refreshedPrefs = repo.loadEditorPrefs()
                _state.update { it.copy(aiConfig = refreshed, prefs = refreshedPrefs, snackbarMessage = "主力模型配置已加密保存") }
                withContext(Dispatchers.Main) { onSuccess() }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "保存失败：${e.message}") }
            }
        }
    }

    fun saveRoleModelOverride(roleIndex: Int, config: ModelConfig?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.saveRoleOverride(roleIndex, config)
                val refreshed = repo.loadAiTeamConfig()
                val refreshedPrefs = repo.loadEditorPrefs()
                val label = RoleSpecs.ALL[roleIndex].title
                _state.update {
                    it.copy(
                        aiConfig = refreshed,
                        prefs = refreshedPrefs,
                        snackbarMessage = if (config == null) "$label 已恢复跟随主力模型" else "$label 独立模型已保存"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "保存失败：${e.message}") }
            }
        }
    }

    fun applyGeminiFreeTeamPreset(customGeminiKey: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.applyGeminiFreeTeamDefaults(customGeminiKey)
                val refreshed = repo.loadAiTeamConfig()
                val refreshedPrefs = repo.loadEditorPrefs()
                _state.update {
                    it.copy(
                        aiConfig = refreshed,
                        prefs = refreshedPrefs,
                        snackbarMessage = "已启用 Gemini 免费全家桶分工（3.6-flash 谋篇审稿 + 3.5-flash 执笔 + 3.5-flash-lite 记忆）"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "切换失败：${e.message}") }
            }
        }
    }

    private fun normalizeDeepSeekModelId(raw: String, fallback: String): String {
        val m = raw.trim().ifBlank { fallback }
        return when {
            m.startsWith("DeepSeek-V4.1-Flash", ignoreCase = true) -> "deepseek-flash"
            m.startsWith("DeepSeek-V4-Pro", ignoreCase = true) -> "deepseek-v4-pro"
            else -> m
        }
    }

    private fun verifyDeepSeekModelsBeforePreset(
        cleanUrl: String,
        cleanKey: String,
        writerModel: String,
        brainModel: String
    ) {
        val modelsToTest = listOf(writerModel.trim(), brainModel.trim()).filter { it.isNotEmpty() }.distinct()
        for (modelName in modelsToTest) {
            var prepared: MoyeRepository.PreparedAiCall? = null
            val api = StreamingApi()
            try {
                val cfg = ModelConfig(url = cleanUrl, apiKey = cleanKey, model = modelName, outputLimit = 1024)
                prepared = repo.prepareAiCall(
                    bookId = null,
                    roleIndex = 3,
                    taskLabel = "预设模型连通验证",
                    userPayload = "这是接口连通测试，仅回复：OK",
                    connectionTest = true,
                    customConfigOverride = cfg
                )
                val res = api.streamComplete(
                    baseUrl = prepared.config.optString("url"),
                    apiKey = prepared.config.optString("key"),
                    model = prepared.config.optString("model"),
                    systemPrompt = prepared.systemPrompt,
                    userPrompt = prepared.userPrompt,
                    outputLimit = 1024
                ) { _, _ -> }
                repo.finishAiCall(prepared, res, null)
            } catch (e: Exception) {
                prepared?.let { repo.finishAiCall(it, null, e) }
                throw IllegalStateException("模型「$modelName」连通测试失败（${e.message}），请核对下方模型 ID 或先拉取模型列表")
            }
        }
    }

    fun applyDeepSeekGeminiHybridPreset(
        deepSeekUrl: String,
        deepSeekKey: String,
        writerModel: String = MoyeRepository.DEEPSEEK_WRITER_MODEL,
        brainModel: String = MoyeRepository.DEEPSEEK_BRAIN_MODEL,
        customGeminiKey: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleanWriter = normalizeDeepSeekModelId(writerModel, MoyeRepository.DEEPSEEK_WRITER_MODEL)
            val cleanBrain = normalizeDeepSeekModelId(brainModel, MoyeRepository.DEEPSEEK_BRAIN_MODEL)
            _state.update { it.copy(modelTesting = true, modelTestStatus = "正在验证 DeepSeek 模型（$cleanWriter / $cleanBrain）连通性…") }
            try {
                val cleanKey = deepSeekKey.trim()
                if (cleanKey.isEmpty()) throw IllegalArgumentException("请先粘贴 DeepSeek API 密钥")
                val cleanUrl = deepSeekUrl.trim().ifBlank { MoyeRepository.DEFAULT_DEEPSEEK_URL }
                verifyDeepSeekModelsBeforePreset(cleanUrl, cleanKey, cleanWriter, cleanBrain)
                repo.applyDeepSeekGeminiHybrid(
                    deepSeekUrl = cleanUrl,
                    deepSeekKey = cleanKey,
                    writerModel = cleanWriter,
                    brainModel = cleanBrain,
                    customGeminiKey = customGeminiKey
                )
                val refreshed = repo.loadAiTeamConfig()
                val refreshedPrefs = repo.loadEditorPrefs()
                _state.update {
                    it.copy(
                        modelTesting = false,
                        modelTestStatus = "连通验证通过，已启用双引擎黄金混编",
                        aiConfig = refreshed,
                        prefs = refreshedPrefs,
                        snackbarMessage = "双引擎黄金混编已生效：$cleanWriter 执笔 + $cleanBrain 谋篇 + Gemini 免费记忆/审稿"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        modelTesting = false,
                        modelTestStatus = "启用失败：${e.message}",
                        snackbarMessage = "启用失败：${e.message}"
                    )
                }
            }
        }
    }

    fun applyDeepSeekPrivacyPreset(
        deepSeekUrl: String,
        deepSeekKey: String,
        writerModel: String = MoyeRepository.DEEPSEEK_WRITER_MODEL,
        brainModel: String = MoyeRepository.DEEPSEEK_BRAIN_MODEL
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleanWriter = normalizeDeepSeekModelId(writerModel, MoyeRepository.DEEPSEEK_WRITER_MODEL)
            val cleanBrain = normalizeDeepSeekModelId(brainModel, MoyeRepository.DEEPSEEK_BRAIN_MODEL)
            _state.update { it.copy(modelTesting = true, modelTestStatus = "正在验证 DeepSeek 模型（$cleanWriter / $cleanBrain）连通性…") }
            try {
                val cleanKey = deepSeekKey.trim()
                if (cleanKey.isEmpty()) throw IllegalArgumentException("请先粘贴 DeepSeek API 密钥")
                val cleanUrl = deepSeekUrl.trim().ifBlank { MoyeRepository.DEFAULT_DEEPSEEK_URL }
                verifyDeepSeekModelsBeforePreset(cleanUrl, cleanKey, cleanWriter, cleanBrain)
                repo.applyDeepSeekPrivacyTeam(
                    deepSeekUrl = cleanUrl,
                    deepSeekKey = cleanKey,
                    writerModel = cleanWriter,
                    brainModel = cleanBrain
                )
                val refreshed = repo.loadAiTeamConfig()
                val refreshedPrefs = repo.loadEditorPrefs()
                _state.update {
                    it.copy(
                        modelTesting = false,
                        modelTestStatus = "连通验证通过，已启用隐私优先（全 DeepSeek）",
                        aiConfig = refreshed,
                        prefs = refreshedPrefs,
                        snackbarMessage = "隐私优先已生效：全部 5 个角色均使用 DeepSeek"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        modelTesting = false,
                        modelTestStatus = "启用失败：${e.message}",
                        snackbarMessage = "启用失败：${e.message}"
                    )
                }
            }
        }
    }

    fun testModelConnection(config: ModelConfig) {
        if (_state.value.modelTesting) return
        _state.update { it.copy(modelTesting = true, modelTestStatus = "正在连接模型…") }
        viewModelScope.launch(Dispatchers.IO) {
            var prepared: MoyeRepository.PreparedAiCall? = null
            val api = StreamingApi()
            try {
                prepared = repo.prepareAiCall(
                    bookId = null,
                    roleIndex = 3,
                    taskLabel = "接口连通测试",
                    userPayload = "这是接口连通测试，仅回复：连接成功。",
                    connectionTest = true,
                    customConfigOverride = config
                )
                val result = api.streamComplete(
                    baseUrl = prepared.config.optString("url"),
                    apiKey = prepared.config.optString("key"),
                    model = prepared.config.optString("model"),
                    systemPrompt = prepared.systemPrompt,
                    userPrompt = prepared.userPrompt,
                    outputLimit = 1024
                ) { _, acc ->
                    _state.update { it.copy(modelTestStatus = "已收到响应：${acc.take(80)}") }
                }
                repo.finishAiCall(prepared, result, null)
                val ttftPart = result.ttftMs?.let { "首字 ${it}ms" }.orEmpty()
                val tokenPart = result.totalTokens?.let { "${it} tok" }.orEmpty()
                val meta = listOf(ttftPart, tokenPart).filter { it.isNotEmpty() }.joinToString(" · ")
                val metaText = if (meta.isNotEmpty()) "（$meta）" else ""
                _state.update {
                    it.copy(
                        modelTesting = false,
                        lastModelTtftMs = result.ttftMs ?: it.lastModelTtftMs,
                        modelTestStatus = "连接成功$metaText ${result.text.trim().take(80)}"
                    )
                }
            } catch (e: Exception) {
                prepared?.let { repo.finishAiCall(it, null, e) }
                _state.update {
                    it.copy(modelTesting = false, modelTestStatus = "连接失败：${e.message}")
                }
            }
        }
    }

    fun fetchAvailableModels(config: ModelConfig) {
        if (_state.value.fetchingModels) return
        _state.update { it.copy(fetchingModels = true, fetchModelsError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val models = StreamingApi.fetchModels(config.url, config.apiKey)
                _state.update {
                    it.copy(
                        fetchingModels = false,
                        fetchedModels = models,
                        fetchModelsError = null,
                        snackbarMessage = "已拉取到 ${models.size} 个可用模型"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        fetchingModels = false,
                        fetchModelsError = e.message ?: "拉取模型列表失败"
                    )
                }
            }
        }
    }

    fun clearFetchedModels() {
        _state.update { it.copy(fetchedModels = emptyList(), fetchModelsError = null) }
    }

    fun clearModelTestStatus() {
        _state.update { it.copy(modelTestStatus = null) }
    }

    private fun runBackgroundRoutedCall(
        roleIndex: Int,
        taskLabel: String,
        userPayload: String,
        maxOutputTokens: Int
    ): StreamingApi.StreamResult {
        var currentPrepared: MoyeRepository.PreparedAiCall? = null
        var lastReasoningUiPush = 0L
        var lastNotifPush = 0L
        val keepAliveLease = AiKeepAliveManager.acquire(getApplication(), taskLabel)
        _state.update { it.copy(backgroundReasoningChars = 0) }
        val router = ModelRouter(
            cooldowns = repo.cooldownTracker,
            usageCounter = repo.usageCounter
        )
        val candidates = repo.candidatesForRole(roleIndex)
        try {
            val routed = router.execute(
                candidates = candidates,
                autoSwitch = _state.value.prefs.autoSwitchModel,
                systemPrompt = "",
                userPrompt = "",
                outputLimit = maxOutputTokens,
                reasoningLevel = if (roleIndex == 2) ReasoningLevel.NONE else ReasoningLevel.DEFAULT,
                prepareAttempt = { ep ->
                    val effectiveMax = StreamingApi.effectiveOutputLimitForModel(ep.model, maxOutputTokens)
                    val prep = repo.prepareAiCall(
                        bookId = null,
                        roleIndex = roleIndex,
                        taskLabel = taskLabel,
                        userPayload = userPayload,
                        customConfigOverride = ep.toModelConfig().copy(outputLimit = effectiveMax)
                    )
                    currentPrepared = prep
                    PreparedAttemptPrompt(
                        systemPrompt = prep.systemPrompt,
                        userPrompt = prep.userPrompt,
                        outputLimit = StreamingApi.effectiveOutputLimitForModel(ep.model, minOf(prep.outputLimit, effectiveMax))
                    )
                },
                onAttemptFinish = { _, res, err ->
                    currentPrepared?.let { repo.finishAiCall(it, res, err) }
                    currentPrepared = null
                },
                onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } },
                onReasoningProgress = { chars ->
                    val now = System.currentTimeMillis()
                    if (now - lastReasoningUiPush >= 120L) {
                        lastReasoningUiPush = now
                        _state.update { it.copy(backgroundReasoningChars = chars) }
                    }
                    if (now - lastNotifPush >= 1500L) {
                        lastNotifPush = now
                        AiKeepAliveManager.updateProgress(getApplication(), "已深度思考 $chars 字")
                    }
                },
                onDelta = { _, accumulated ->
                    val now = System.currentTimeMillis()
                    if (now - lastNotifPush >= 1500L) {
                        lastNotifPush = now
                        AiKeepAliveManager.updateProgress(getApplication(), "正在生成结果（${accumulated.length} 字）")
                    }
                }
            )
            return routed.result
        } finally {
            AiKeepAliveManager.release(getApplication(), keepAliveLease)
            _state.update { it.copy(backgroundReasoningChars = 0) }
        }
    }

    fun fetchIdeaProposals(vibe: String, genre: String) {
        if (_state.value.loadingIdeaProposals) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(ideaProposalsError = "尚未配置 AI 模型，请先配置模型") }
            return
        }
        _state.update { it.copy(loadingIdeaProposals = true, ideaProposalsError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val prompt = ArchitectHelper.buildIdeaProposalsPrompt(vibe, genre)
                val (sys, usr) = repo.corePrompts.render("book.bootstrap", mapOf("input.original" to prompt))
                val result = coreGateway.runWithOptions(
                    task = CoreTask.BOOTSTRAP,
                    system = sys,
                    user = usr,
                    taskLabel = "责编三选一脑洞提案",
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                val parsed = ArchitectHelper.parseIdeaProposals(result.text)
                _state.update {
                    it.copy(
                        loadingIdeaProposals = false,
                        ideaProposals = parsed,
                        ideaProposalsError = null,
                        todayUsage = repo.loadTodayUsage(),
                        lastModelTtftMs = result.ttftMs ?: it.lastModelTtftMs
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        loadingIdeaProposals = false,
                        todayUsage = repo.loadTodayUsage(),
                        ideaProposalsError = e.message ?: "生成脑洞失败"
                    )
                }
            }
        }
    }

    fun clearIdeaProposals() {
        _state.update { it.copy(ideaProposals = emptyList(), ideaProposalsError = null) }
    }

    fun rollAiSlotMachine(
        genre: String,
        lockedSetting: String?,
        lockedProtagonist: String?,
        lockedHook: String?,
        lockedIncident: String?
    ) {
        if (_state.value.rollingAiSlot) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(aiSlotError = "尚未配置 AI 模型，可先用「本地秒摇」，或配好模型后无限现摇") }
            return
        }
        _state.update { it.copy(rollingAiSlot = true, aiSlotError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val prompt = ArchitectHelper.buildAiSlotRollPrompt(
                    genre = genre,
                    lockedSetting = lockedSetting,
                    lockedProtagonist = lockedProtagonist,
                    lockedHook = lockedHook,
                    lockedIncident = lockedIncident
                )
                val result = runBackgroundRoutedCall(0, "AI 动态脑洞老虎机", prompt, 900)
                val roll = ArchitectHelper.parseAiSlotRoll(
                    raw = result.text,
                    lockedSetting = lockedSetting,
                    lockedProtagonist = lockedProtagonist,
                    lockedHook = lockedHook,
                    lockedIncident = lockedIncident
                )
                _state.update {
                    it.copy(
                        rollingAiSlot = false,
                        aiSlotRoll = roll,
                        aiSlotError = null,
                        todayUsage = repo.loadTodayUsage(),
                        lastModelTtftMs = result.ttftMs ?: it.lastModelTtftMs
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        rollingAiSlot = false,
                        todayUsage = repo.loadTodayUsage(),
                        aiSlotError = e.message ?: "AI 现摇脑洞失败"
                    )
                }
            }
        }
    }

    fun generateAiStarterPack(genre: String, vibe: String) {
        if (_state.value.generatingAiPack) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(aiPackError = "尚未配置 AI 模型，下方离线开局包随时可用；配好模型即可无限现捏") }
            return
        }
        val prevTitle = _state.value.aiStarterPack?.title
        _state.update { it.copy(generatingAiPack = true, aiPackError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val prompt = ArchitectHelper.buildAiStarterPackPrompt(
                    genre = genre,
                    vibe = vibe,
                    avoidTitle = prevTitle
                )
                val (sys, usr) = repo.corePrompts.render("book.bootstrap", mapOf("input.original" to prompt))
                val result = coreGateway.runWithOptions(
                    task = CoreTask.BOOTSTRAP,
                    system = sys,
                    user = usr,
                    taskLabel = "AI 现捏全新开局包",
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                val pack = ArchitectHelper.parseAiStarterPack(result.text, genre)
                _state.update {
                    it.copy(
                        generatingAiPack = false,
                        aiStarterPack = pack,
                        aiPackError = null,
                        todayUsage = repo.loadTodayUsage(),
                        lastModelTtftMs = result.ttftMs ?: it.lastModelTtftMs,
                        snackbarMessage = "全新开局包《${pack.title}》已现捏完成"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        generatingAiPack = false,
                        todayUsage = repo.loadTodayUsage(),
                        aiPackError = e.message ?: "生成动态开局包失败"
                    )
                }
            }
        }
    }

    fun createBookFromAiStarterPack(pack: GeneratedStarterPack, customTitle: String?, customIdea: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val finalTitle = customTitle?.trim()?.ifEmpty { pack.title } ?: pack.title
                val finalIdea = customIdea?.trim()?.ifEmpty { pack.idea } ?: pack.idea
                val id = repo.createBlankBook(finalTitle, pack.genre, finalIdea, "humor", "mild")
                val msg = repo.applyIdeaBootstrapKit(id, pack.rawJson)
                val books = repo.listBooks()
                val ws = repo.loadWorkspace(id)
                if (ws != null) undoStack.reset(ws.draft.text, ws.draft.text.length)
                _state.update {
                    it.copy(
                        books = books,
                        activeBookId = id,
                        workspace = ws,
                        screen = AppScreen.EDITOR,
                        aiStarterPack = null,
                        canUndoTyping = false,
                        canRedoTyping = false,
                        snackbarMessage = "《$finalTitle》开局就绪：$msg"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "套用 AI 开局包失败：${e.message}") }
            }
        }
    }

    /* ---------- Book Lifecycle ---------- */

    fun createBlankBook(title: String, genre: String, idea: String, styleId: String, scale: String, onCreated: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val id = repo.createBlankBook(title, genre, idea, styleId, scale)
                val books = repo.listBooks()
                val ws = repo.loadWorkspace(id)
                if (ws != null) undoStack.reset(ws.draft.text, ws.draft.text.length)
                _state.update {
                    it.copy(
                        books = books,
                        activeBookId = id,
                        workspace = ws,
                        screen = AppScreen.EDITOR,
                        canUndoTyping = false,
                        canRedoTyping = false,
                        snackbarMessage = "《${title.ifBlank { "未命名故事" }}》已创建，可以直接起笔"
                    )
                }
                withContext(Dispatchers.Main) { onCreated() }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "创建失败：${e.message}") }
            }
        }
    }

    fun createBookFromPack(packId: String, customTitle: String?, customIdea: String?, onCreated: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val id = repo.createBookFromPack(packId, customTitle, customIdea)
                val books = repo.listBooks()
                val ws = repo.loadWorkspace(id)
                if (ws != null) undoStack.reset(ws.draft.text, ws.draft.text.length)
                _state.update {
                    it.copy(
                        books = books,
                        activeBookId = id,
                        workspace = ws,
                        screen = AppScreen.EDITOR,
                        canUndoTyping = false,
                        canRedoTyping = false,
                        snackbarMessage = "开局包已装载：人物口吻、世界铁律与第 1 章细纲已就位"
                    )
                }
                withContext(Dispatchers.Main) { onCreated() }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "套用开局包失败：${e.message}") }
            }
        }
    }

    fun importUserStoryPack(rawJson: String, onDone: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val item = repo.importUserStoryPack(rawJson)
                val packs = repo.listStoryPacks()
                _state.update { it.copy(storyPacks = packs, snackbarMessage = "已导入自定义开局包：${item.name}") }
                withContext(Dispatchers.Main) { onDone() }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "开局包格式有误：${e.message}") }
            }
        }
    }

    fun renameBook(bookId: String, newTitle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.renameBook(bookId, newTitle)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "书名已更新") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "重命名失败：${e.message}") }
            }
        }
    }

    fun deleteBook(bookId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.deleteBookToTrash(bookId)
                val books = repo.listBooks()
                val nextId = if (_state.value.activeBookId == bookId) books.firstOrNull()?.id else _state.value.activeBookId
                val ws = nextId?.let { repo.loadWorkspace(it) }
                _state.update {
                    it.copy(
                        books = books,
                        activeBookId = nextId,
                        workspace = ws,
                        screen = if (it.activeBookId == bookId) AppScreen.SHELF else it.screen,
                        snackbarMessage = "作品已移入回收站，随时可恢复"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "删除失败：${e.message}") }
            }
        }
    }

    fun refreshTrash() {
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(trashBooks = repo.listTrash()) }
        }
    }

    fun restoreTrash(recordId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.restoreFromTrash(recordId)
                _state.update {
                    it.copy(
                        books = repo.listBooks(),
                        trashBooks = repo.listTrash(),
                        snackbarMessage = "作品已恢复到书架"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "恢复失败：${e.message}") }
            }
        }
    }

    fun deleteTrashForever(recordId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.permanentlyDeleteTrash(recordId)
                _state.update { it.copy(trashBooks = repo.listTrash(), snackbarMessage = "已彻底清除") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "清理失败：${e.message}") }
            }
        }
    }

    /* ---------- Fast Live Draft Editing + Real Undo/Redo ---------- */

    fun onDraftTextChanged(newText: String, cursor: Int = newText.length, forceUndoStep: Boolean = false) {
        val bookId = _state.value.activeBookId ?: return
        val currentWs = _state.value.workspace ?: return
        if (currentWs.draft.text == newText) return

        undoStack.recordTyping(newText, cursor, forceNewStep = forceUndoStep)
        repo.updateDraftTextInMemory(bookId, newText)
        applyLiveDraftUpdate(currentWs, newText)
        scheduleDebouncedSave()
    }

    private fun applyLiveDraftUpdate(currentWs: BookWorkspaceData, newText: String) {
        val prevWords = currentWs.summary.draftWords
        val newWords = ProseFormatter.countWords(newText)
        val delta = newWords - prevWords
        val updatedSummary = currentWs.summary.copy(
            draftWords = newWords,
            totalWords = (currentWs.summary.totalWords + delta).coerceAtLeast(0L),
            todayWords = (currentWs.summary.todayWords + delta).coerceAtLeast(0),
            draftPreview = newText.trim().replace(Regex("\\s+"), " ").take(80)
        )
        val updatedDraft = currentWs.draft.copy(
            text = newText,
            canReplaceLastSegment = false
        )
        _state.update {
            val nextSprint = if (it.sprintState.active) {
                it.sprintState.copy(netWords = (newWords - it.sprintState.startWordCount).coerceAtLeast(0))
            } else it.sprintState
            it.copy(
                workspace = currentWs.copy(summary = updatedSummary, draft = updatedDraft),
                saveStatus = SaveStatus.UNSAVED,
                canUndoTyping = undoStack.canUndo,
                canRedoTyping = undoStack.canRedo,
                sprintState = nextSprint
            )
        }
    }

    fun onDraftTitleChanged(newTitle: String) {
        val bookId = _state.value.activeBookId ?: return
        val currentWs = _state.value.workspace ?: return
        if (currentWs.draft.title == newTitle) return
        repo.updateDraftTextInMemory(bookId, currentWs.draft.text, newTitle)
        _state.update {
            it.copy(
                workspace = currentWs.copy(
                    draft = currentWs.draft.copy(title = newTitle),
                    summary = currentWs.summary.copy(draftTitle = newTitle)
                ),
                saveStatus = SaveStatus.UNSAVED
            )
        }
        scheduleDebouncedSave()
    }

    fun undoTyping(): TextUndoStack.Snapshot? {
        val snap = undoStack.undo() ?: return null
        val bookId = _state.value.activeBookId ?: return null
        val currentWs = _state.value.workspace ?: return null
        repo.updateDraftTextInMemory(bookId, snap.text)
        applyLiveDraftUpdate(currentWs, snap.text)
        scheduleDebouncedSave()
        return snap
    }

    fun redoTyping(): TextUndoStack.Snapshot? {
        val snap = undoStack.redo() ?: return null
        val bookId = _state.value.activeBookId ?: return null
        val currentWs = _state.value.workspace ?: return null
        repo.updateDraftTextInMemory(bookId, snap.text)
        applyLiveDraftUpdate(currentWs, snap.text)
        scheduleDebouncedSave()
        return snap
    }

    fun formatCurrentDraft() {
        val currentText = _state.value.workspace?.draft?.text ?: return
        if (currentText.isBlank()) return
        val formatted = ProseFormatter.formatChineseProse(
            raw = currentText,
            indentFirstLine = _state.value.prefs.firstLineIndent,
            blankLineBetweenParagraphs = true
        )
        if (formatted == currentText) {
            showMessage("当前排版已经很整齐了")
            return
        }
        onDraftTextChanged(formatted, formatted.length, forceUndoStep = true)
        showMessage("已自动整理首行缩进与段落间距")
    }

    fun insertOpeningSentence(sentence: String) {
        val currentText = _state.value.workspace?.draft?.text.orEmpty()
        val indent = if (_state.value.prefs.firstLineIndent) "\u3000\u3000" else ""
        val next = if (currentText.isBlank()) {
            "$indent${sentence.trim()}\n\n$indent"
        } else {
            "$indent${sentence.trim()}\n\n$currentText"
        }
        onDraftTextChanged(next, next.length, forceUndoStep = true)
    }

    private fun scheduleDebouncedSave() {
        debounceSaveJob?.cancel()
        debounceSaveJob = viewModelScope.launch {
            delay(800L)
            persistNowInternal()
        }
    }

    fun flushSaveNow() {
        debounceSaveJob?.cancel()
        if (_state.value.saveStatus == SaveStatus.SAVED) return
        viewModelScope.launch { persistNowInternal() }
    }

    private suspend fun persistNowInternal() {
        val bookId = _state.value.activeBookId ?: return
        if (repo.readFailed) return
        _state.update { it.copy(saveStatus = SaveStatus.SAVING) }
        try {
            withContext(Dispatchers.IO) {
                repo.persistCurrentSnapshot(bookId)
            }
            _state.update { it.copy(saveStatus = SaveStatus.SAVED, saveError = "") }
        } catch (e: Exception) {
            _state.update {
                it.copy(saveStatus = SaveStatus.ERROR, saveError = e.message ?: "保存失败")
            }
        }
    }

    fun updateDraftMeta(
        instruction: String? = null,
        colloquial: String? = null,
        segmenting: Boolean? = null,
        pacing: PacingModel? = null
    ) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.persistCurrentSnapshot(bookId)
                repo.updateDraftMeta(bookId, instruction, colloquial, segmenting, pacing)
                refreshActiveWorkspace()
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "更新本章设置失败：${e.message}") }
            }
        }
    }

    fun restoreDraftVersion(versionId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.restoreDraftVersion(bookId, versionId)
                refreshActiveWorkspace(resetUndo = true)
                _state.update { it.copy(snackbarMessage = "已恢复至该草稿版本，原稿已自动备份") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "恢复失败：${e.message}") }
            }
        }
    }

    /* ---------- Non-Blocking Streaming AI Co-Creation ---------- */

    fun cancelStreaming() {
        coreGateway.cancel()
        activeModelRouter?.cancel()
        activeStreamingApi?.cancel()
    }

    fun dismissStreamState() {
        val cur = _state.value.streamState
        if (cur is StreamState.Streaming) return
        if (cur is StreamState.Ready && cur.kind in listOf(
                StreamTaskKind.SEGMENT_APPEND,
                StreamTaskKind.SEGMENT_REPLACE,
                StreamTaskKind.SELECTION_POLISH
            )
        ) {
            val taskId = when (cur.kind) {
                StreamTaskKind.SELECTION_POLISH -> "text.polish"
                else -> lastTemplatedTaskId.ifBlank { "chapter.continue" }
            }
            val modelUsed = lastTemplatedModelName.ifBlank { _state.value.aiConfig.effectiveFor(3).model }
            viewModelScope.launch(Dispatchers.IO) {
                repo.recordAiOutcome(taskId, modelUsed, adopted = false, editRatio = 0.0)
                val adoptions = repo.loadModelAdoptionSuggestions()
                _state.update { it.copy(adoptionSuggestions = adoptions) }
            }
        }
        _state.update { it.copy(streamState = StreamState.Idle) }
    }

    private fun repairWithCorePrompts(schema: String, raw: String): Pair<String, String> =
        repo.corePrompts.render("json.repair", mapOf("input.schema" to schema, "input.raw" to raw))

    private fun launchCoreStream(
        bookId: String,
        task: CoreTask,
        kind: StreamTaskKind,
        label: String,
        roleOverride: Int? = null,
        temperatureOverride: Double? = null,
        originalText: String = "",
        selectionStart: Int = -1,
        selectionEnd: Int = -1,
        instruction: String = "",
        targetBeatId: String? = null,
        buildPrompt: () -> Pair<String, String>
    ) {
        if (_state.value.streamState is StreamState.Streaming) {
            showMessage("当前已有生成进行中，可随时点「停止」")
            return
        }
        if (!_state.value.aiConfig.isReady) {
            _state.update {
                it.copy(
                    streamState = StreamState.Error(
                        kind = kind,
                        label = label,
                        message = "尚未配置模型接口。点击下方「去配置模型」，选个预设粘贴 Key 即可使用。"
                    )
                )
            }
            return
        }
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            var lastUiPush = 0L
            var lastReqId = ""
            try {
                repo.persistCurrentSnapshot(bookId)
                val (sysPrompt, usrPrompt) = buildPrompt()
                _state.update {
                    it.copy(
                        saveStatus = SaveStatus.SAVED,
                        streamState = StreamState.Streaming(
                            requestId = "",
                            kind = kind,
                            label = label,
                            accumulated = "",
                            startedAtMs = startedAt,
                            originalText = originalText,
                            selectionStart = selectionStart,
                            selectionEnd = selectionEnd,
                            instruction = instruction,
                            targetBeatId = targetBeatId
                        )
                    )
                }
                val res = coreGateway.runWithOptions(
                    task = task,
                    system = sysPrompt,
                    user = usrPrompt,
                    roleOverride = roleOverride,
                    temperatureOverride = temperatureOverride,
                    bookId = bookId,
                    taskLabel = label,
                    onAttemptModel = { _, reqId ->
                        lastReqId = reqId
                        _state.update { st ->
                            val cur = st.streamState as? StreamState.Streaming ?: return@update st
                            st.copy(streamState = cur.copy(requestId = reqId))
                        }
                    },
                    onReasoningProgress = { rChars ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiPush >= 120L) {
                            lastUiPush = now
                            _state.update { st ->
                                val cur = st.streamState as? StreamState.Streaming ?: return@update st
                                st.copy(streamState = cur.copy(reasoningChars = rChars))
                            }
                        }
                    },
                    onDelta = { acc ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiPush >= 45L) {
                            lastUiPush = now
                            _state.update { st ->
                                val cur = st.streamState as? StreamState.Streaming ?: return@update st
                                st.copy(streamState = cur.copy(accumulated = acc))
                            }
                        }
                    },
                    onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } }
                )
                lastTemplatedTaskId = task.name
                lastTemplatedModelName = res.model
                if (res.cancelled && res.text.isBlank()) {
                    _state.update {
                        it.copy(
                            todayUsage = repo.loadTodayUsage(),
                            streamState = StreamState.Idle,
                            snackbarMessage = "已停止生成"
                        )
                    }
                    return@launch
                }
                _state.update {
                    it.copy(
                        lastModelTtftMs = res.ttftMs ?: it.lastModelTtftMs,
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Ready(
                            requestId = res.requestId.ifBlank { lastReqId },
                            kind = kind,
                            label = label,
                            text = res.text.trim(),
                            originalText = originalText,
                            selectionStart = selectionStart,
                            selectionEnd = selectionEnd,
                            instruction = instruction,
                            stoppedEarly = res.cancelled,
                            totalTokens = res.totalTokens,
                            targetBeatId = targetBeatId
                        )
                    )
                }
            } catch (_: StreamCancelledException) {
                val partial = coreGateway.partialText.trim()
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = if (partial.isNotEmpty()) {
                            StreamState.Ready(
                                requestId = lastReqId,
                                kind = kind,
                                label = label,
                                text = partial,
                                originalText = originalText,
                                selectionStart = selectionStart,
                                selectionEnd = selectionEnd,
                                instruction = instruction,
                                stoppedEarly = true,
                                targetBeatId = targetBeatId
                            )
                        } else StreamState.Idle,
                        snackbarMessage = "已停止生成"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(
                            kind = kind,
                            label = label,
                            message = e.message ?: "请求未完成，未自动重试",
                            partialText = coreGateway.partialText
                        )
                    )
                }
            }
        }
    }

    fun streamContinueSegment(extraHint: String = "", replacePrevious: Boolean = false) {
        val bookId = _state.value.activeBookId ?: return
        val ws = _state.value.workspace ?: return
        if (replacePrevious && !ws.draft.canReplaceLastSegment) {
            showMessage("上一段已被手动修改或不再末尾，改用「接着写一段」即可")
            return
        }
        when (val route = CoreWritingRouter.decideContinueAction(ws.draft.sceneBeats, replacePrevious)) {
            is ContinueRoute.WriteSceneBeat -> {
                streamWriteSceneBeat(route.beat)
                return
            }
            is ContinueRoute.WriteSegment -> {
                val kind = if (route.replacePrevious) StreamTaskKind.SEGMENT_REPLACE else StreamTaskKind.SEGMENT_APPEND
                val baseLabel = if (ws.draft.segmenting) "接着写一段" else "续写下一节"
                val label = if (route.replacePrevious) "重写这一段" else if (extraHint.isBlank()) baseLabel else "按指引续写：${extraHint.take(16)}"
                launchCoreStream(
                    bookId = bookId,
                    task = CoreTask.SEGMENT_WRITE,
                    kind = kind,
                    label = label,
                    instruction = extraHint
                ) {
                    val values = repo.buildCoreWriteContext(bookId, null).toMutableMap()
                    values["input.direction"] = extraHint.trim().ifBlank { "顺着上文自然推进，朝本章目标走一步" }
                    values["input.words"] = "750"
                    repo.corePrompts.render("segment.write", values)
                }
            }
        }
    }

    fun streamBeatCoach(extraHint: String = "") {
        val bookId = _state.value.activeBookId ?: return
        launchStream(
            bookId = bookId,
            roleIndex = 1,
            kind = StreamTaskKind.BEAT_COACH,
            label = "分镜动作提纲（扶着写）",
            instruction = extraHint
        ) {
            repo.buildBeatCoachPrompt(bookId, extraHint)
        }
    }

    fun createBlankBookAndBootstrap(title: String, genre: String, idea: String, styleId: String, scale: String) {
        if (idea.isBlank()) {
            showMessage("先写一两句故事想法，AI 才能帮你铺开局哦")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val id = repo.createBlankBook(title, genre, idea, styleId, scale)
                val books = repo.listBooks()
                val ws = repo.loadWorkspace(id)
                if (ws != null) undoStack.reset(ws.draft.text, ws.draft.text.length)
                _state.update {
                    it.copy(
                        books = books,
                        activeBookId = id,
                        workspace = ws,
                        screen = AppScreen.EDITOR,
                        canUndoTyping = false,
                        canRedoTyping = false
                    )
                }
                withContext(Dispatchers.Main) {
                    streamBootstrapFromIdea()
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "创建失败：${e.message}") }
            }
        }
    }

    fun streamBootstrapFromIdea() {
        val bookId = _state.value.activeBookId ?: return
        launchCoreStream(
            bookId = bookId,
            task = CoreTask.BOOTSTRAP,
            kind = StreamTaskKind.BOOTSTRAP_IDEA,
            label = "AI 铺设原创开局（人物口吻 + 铁律 + 前 3 章）"
        ) {
            val userPayload = repo.buildIdeaBootstrapPrompt(bookId)
            repo.corePrompts.render("book.bootstrap", mapOf("input.original" to userPayload))
        }
    }

    fun adoptBootstrappedIdea() {
        val bookId = _state.value.activeBookId ?: return
        val ready = _state.value.streamState as? StreamState.Ready ?: return
        if (ready.kind != StreamTaskKind.BOOTSTRAP_IDEA) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val msg = repo.applyIdeaBootstrapKit(bookId, ready.text)
                repo.markGenerationHandled(ready.requestId)
                refreshActiveWorkspace()
                _state.update {
                    it.copy(
                        streamState = StreamState.Idle,
                        snackbarMessage = msg
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "装入开局失败：${e.message}") }
            }
        }
    }

    fun searchActiveBook(query: String, onResults: (List<BookSearchHit>) -> Unit) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val hits = try { repo.searchBook(bookId, query) } catch (_: Exception) { emptyList() }
            withContext(Dispatchers.Main) { onResults(hits) }
        }
    }

    fun streamPlotDirections() {
        val bookId = _state.value.activeBookId ?: return
        launchStream(
            bookId = bookId,
            roleIndex = 1,
            kind = StreamTaskKind.PLOT_DIRECTIONS,
            label = "构思 3 个剧情走向"
        ) {
            repo.buildPlotDirectionsPrompt(bookId)
        }
    }

    fun streamSelectionPolish(start: Int, end: Int, instruction: String) {
        val bookId = _state.value.activeBookId ?: return
        val draftText = _state.value.workspace?.draft?.text ?: return
        if (start < 0 || end <= start || end > draftText.length) {
            showMessage("请先在正文中选中需要润色的文字")
            return
        }
        val originalSlice = draftText.substring(start, end)
        val beforeSlice = draftText.substring((start - 600).coerceAtLeast(0), start)
        val afterSlice = draftText.substring(end, (end + 600).coerceAtMost(draftText.length))
        launchCoreStream(
            bookId = bookId,
            task = CoreTask.POLISH,
            kind = StreamTaskKind.SELECTION_POLISH,
            label = "局部润色 · ${instruction.take(14)}",
            originalText = originalSlice,
            selectionStart = start,
            selectionEnd = end,
            instruction = instruction
        ) {
            val portrait = repo.loadBookStylePortrait(bookId)
            repo.corePrompts.render(
                "selection.polish",
                mapOf(
                    "style.portrait" to portrait,
                    "input.before" to beforeSlice,
                    "input.selected" to originalSlice,
                    "input.after" to afterSlice,
                    "input.instruction" to instruction.trim().ifBlank { "顺畅自然，保留原意" }
                )
            )
        }
    }

    fun streamNaturalizeDraft(customInstruction: String = "") {
        val bookId = _state.value.activeBookId ?: return
        val draftText = _state.value.workspace?.draft?.text.orEmpty()
        if (draftText.isBlank()) {
            showMessage("先写下一些正文，再进行去 AI 腔精修")
            return
        }
        val report = CoreLint.analyze(draftText)
        val severeHits = report.hits.filter { it.severity >= 2 }
        if (severeHits.isEmpty() && customInstruction.isBlank()) {
            showMessage("本章未检出明显 AI 腔（severity ≥ 2），无需整章改写")
            return
        }
        runProseReviseForHits(bookId, draftText, severeHits.take(12), customInstruction)
    }

    fun reviseSingleLintHit(hit: LintHit) {
        val bookId = _state.value.activeBookId ?: return
        val draftText = _state.value.workspace?.draft?.text.orEmpty()
        if (draftText.isBlank()) return
        runProseReviseForHits(bookId, draftText, listOf(hit), "")
    }

    private fun runProseReviseForHits(
        bookId: String,
        draftText: String,
        hits: List<LintHit>,
        customInstruction: String
    ) {
        if (_state.value.streamState is StreamState.Streaming) {
            showMessage("当前已有生成进行中，可随时点「停止」")
            return
        }
        if (!_state.value.aiConfig.isReady) {
            _state.update {
                it.copy(
                    streamState = StreamState.Error(
                        kind = StreamTaskKind.NATURALIZE,
                        label = "去 AI 腔局部改写",
                        message = "尚未配置模型接口。"
                    )
                )
            }
            return
        }
        val label = if (customInstruction.isBlank()) "AI 腔局部改写（${hits.size} 处）" else "按要求修订"
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            _state.update {
                it.copy(
                    streamState = StreamState.Streaming(
                        requestId = "",
                        kind = StreamTaskKind.NATURALIZE,
                        label = label,
                        accumulated = "正在针对 ${hits.size} 处疑似 AI 腔生成局部替换建议…",
                        startedAtMs = startedAt,
                        originalText = draftText,
                        instruction = customInstruction
                    )
                )
            }
            try {
                val portrait = repo.loadBookStylePortrait(bookId)
                val hitsText = if (hits.isNotEmpty()) {
                    hits.map { h ->
                        val sent = CoreLint.sentenceContaining(draftText, h.start, h.end)
                        "[${h.rule}] $sent"
                    }.distinct().joinToString("\n")
                } else {
                    "[CUSTOM] ${draftText.take(2000)}"
                }
                val (sys, usr) = repo.corePrompts.render(
                    "prose.revise",
                    mapOf(
                        "style.portrait" to portrait,
                        "input.context" to draftText.take(6000),
                        "input.instruction" to customInstruction.trim(),
                        "input.hits" to hitsText
                    )
                )
                val outcome = CoreJson.run(
                    llm = coreGateway,
                    task = CoreTask.REVISE,
                    system = sys,
                    user = usr,
                    parser = { obj -> parseCoreEditsJson(obj) },
                    schemaHint = "{\"edits\":[{\"find\":\"原文片段\",\"replace\":\"改后文字\",\"why\":\"原因\"}]}",
                    repairPromptProvider = ::repairWithCorePrompts,
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                when (outcome) {
                    is CoreJsonResult.Ok -> {
                        val applied = CoreEdits.apply(draftText, outcome.value)
                        val note = buildString {
                            append("已局部替换 ${applied.applied.size} 处")
                            if (applied.skipped.isNotEmpty()) append("，跳过 ${applied.skipped.size} 处（原文未唯一匹配）")
                        }
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                snackbarMessage = if (applied.skipped.isNotEmpty()) note else it.snackbarMessage,
                                streamState = StreamState.Ready(
                                    requestId = outcome.requestId,
                                    kind = StreamTaskKind.NATURALIZE,
                                    label = label,
                                    text = applied.newText,
                                    originalText = draftText,
                                    instruction = customInstruction,
                                    coachNote = note
                                )
                            )
                        }
                    }
                    is CoreJsonResult.Failed -> {
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                streamState = StreamState.Error(
                                    kind = StreamTaskKind.NATURALIZE,
                                    label = label,
                                    message = outcome.error,
                                    partialText = outcome.raw
                                )
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(
                            kind = StreamTaskKind.NATURALIZE,
                            label = label,
                            message = e.message ?: "改写失败"
                        )
                    )
                }
            }
        }
    }

    private fun parseCoreEditsJson(obj: JSONObject): List<Edit> {
        val arr = obj.optJSONArray("edits") ?: return emptyList()
        val out = mutableListOf<Edit>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val find = item.optString("find")
            val replace = item.optString("replace")
            val why = item.optString("why")
            if (find.isNotEmpty()) out += Edit(find, replace, why)
        }
        return out
    }

    fun streamReviewDraft() {
        val bookId = _state.value.activeBookId ?: return
        val ws = _state.value.workspace ?: return
        val draftText = ws.draft.text
        if (draftText.isBlank()) {
            showMessage("先写下正文，再请审稿编辑读一遍")
            return
        }
        if (_state.value.streamState is StreamState.Streaming) {
            showMessage("当前已有生成进行中，可随时点「停止」")
            return
        }
        if (!_state.value.aiConfig.isReady) {
            _state.update {
                it.copy(streamState = StreamState.Error(StreamTaskKind.REVIEW, "逻辑审稿", "尚未配置模型接口。"))
            }
            return
        }
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            _state.update {
                it.copy(
                    streamState = StreamState.Streaming(
                        requestId = "",
                        kind = StreamTaskKind.REVIEW,
                        label = "审稿编辑评阅本章",
                        accumulated = "正在核对人物状态、伏笔与逻辑硬伤…",
                        startedAtMs = startedAt
                    )
                )
            }
            try {
                val checkCtx = repo.buildCoreCheckContext(bookId)
                val planText = buildString {
                    if (ws.draft.instruction.isNotBlank()) appendLine("本章目标：${ws.draft.instruction}")
                    ws.draft.sceneBeats.forEach { b -> appendLine("- ${b.title}：${b.detail.take(180)}") }
                }.trim()
                val (sys, usr) = repo.corePrompts.render(
                    "chapter.critic",
                    mapOf(
                        "book.cast" to checkCtx["book.cast"].orEmpty(),
                        "book.threads" to checkCtx["book.threads"].orEmpty(),
                        "input.plan" to planText,
                        "input.chapterText" to draftText.take(12000)
                    )
                )
                val outcome = CoreJson.run(
                    llm = coreGateway,
                    task = CoreTask.CRITIC,
                    system = sys,
                    user = usr,
                    parser = { obj -> obj },
                    schemaHint = "{\"issues\":[{\"level\":\"hard|soft\",\"quote\":\"正文原句\",\"problem\":\"问题\",\"suggestion\":\"怎么改\"}]}",
                    repairPromptProvider = ::repairWithCorePrompts,
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                val formatted = when (outcome) {
                    is CoreJsonResult.Ok -> {
                        val issuesJsonStr = outcome.value.toString()
                        _state.update { it.copy(lastCriticIssuesJson = issuesJsonStr) }
                        formatCriticIssues(outcome.value)
                    }
                    is CoreJsonResult.Failed -> {
                        "审稿返回非标准 JSON，以下为原文：\n\n${outcome.raw}"
                    }
                }
                if (formatted.isNotBlank()) {
                    try {
                        repo.saveReviewResult(bookId, formatted)
                        refreshActiveWorkspace()
                    } catch (_: Exception) {
                    }
                }
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Ready(
                            requestId = (outcome as? CoreJsonResult.Ok)?.requestId.orEmpty(),
                            kind = StreamTaskKind.REVIEW,
                            label = "审稿编辑评阅本章",
                            text = formatted
                        )
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(StreamTaskKind.REVIEW, "审稿编辑评阅本章", e.message ?: "审稿失败")
                    )
                }
            }
        }
    }

    private fun formatCriticIssues(obj: JSONObject): String {
        val arr = obj.optJSONArray("issues") ?: return "未发现明显逻辑硬伤或节奏问题。"
        if (arr.length() == 0) return "未发现明显逻辑硬伤或节奏问题。"
        val hard = mutableListOf<JSONObject>()
        val soft = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            val it = arr.optJSONObject(i) ?: continue
            if (it.optString("level").equals("hard", ignoreCase = true)) hard += it else soft += it
        }
        return buildString {
            if (hard.isNotEmpty()) {
                appendLine("【硬伤必改 (${hard.size})】")
                hard.forEachIndexed { idx, it ->
                    appendLine("${idx + 1}. 原句：「${it.optString("quote")}」")
                    appendLine("   问题：${it.optString("problem")}")
                    appendLine("   建议：${it.optString("suggestion")}")
                }
                appendLine()
            }
            if (soft.isNotEmpty()) {
                appendLine("【节奏建议 (${soft.size})】")
                soft.forEachIndexed { idx, it ->
                    appendLine("${idx + 1}. 原句：「${it.optString("quote")}」")
                    appendLine("   问题：${it.optString("problem")}")
                    appendLine("   建议：${it.optString("suggestion")}")
                }
            }
        }.trim()
    }

    fun fixCriticHardIssues() {
        val bookId = _state.value.activeBookId ?: return
        val draftText = _state.value.workspace?.draft?.text.orEmpty()
        val issuesJson = _state.value.lastCriticIssuesJson.ifBlank {
            _state.value.workspace?.draft?.review.orEmpty()
        }
        if (draftText.isBlank() || issuesJson.isBlank()) {
            showMessage("请先完成一次审稿，再一键修硬伤")
            return
        }
        if (_state.value.streamState is StreamState.Streaming) {
            showMessage("当前已有生成进行中")
            return
        }
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            _state.update {
                it.copy(
                    streamState = StreamState.Streaming(
                        requestId = "",
                        kind = StreamTaskKind.NATURALIZE,
                        label = "一键修硬伤",
                        accumulated = "正在按审稿意见定位并修补硬伤…",
                        startedAtMs = startedAt,
                        originalText = draftText
                    )
                )
            }
            try {
                val (sys, usr) = repo.corePrompts.render(
                    "critic.fix",
                    mapOf(
                        "input.issuesJson" to issuesJson.take(4000),
                        "input.chapterText" to draftText.take(12000)
                    )
                )
                val outcome = CoreJson.run(
                    llm = coreGateway,
                    task = CoreTask.CRITIC_FIX,
                    system = sys,
                    user = usr,
                    parser = { obj -> parseCoreEditsJson(obj) },
                    schemaHint = "{\"edits\":[{\"find\":\"原文\",\"replace\":\"改后\",\"why\":\"对应意见\"}]}",
                    repairPromptProvider = ::repairWithCorePrompts,
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                when (outcome) {
                    is CoreJsonResult.Ok -> {
                        val applied = CoreEdits.apply(draftText, outcome.value)
                        val note = "已修补 ${applied.applied.size} 处硬伤" +
                            if (applied.skipped.isNotEmpty()) "，跳过 ${applied.skipped.size} 处" else ""
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                snackbarMessage = if (applied.skipped.isNotEmpty()) note else it.snackbarMessage,
                                streamState = StreamState.Ready(
                                    requestId = outcome.requestId,
                                    kind = StreamTaskKind.NATURALIZE,
                                    label = "一键修硬伤",
                                    text = applied.newText,
                                    originalText = draftText,
                                    coachNote = note
                                )
                            )
                        }
                    }
                    is CoreJsonResult.Failed -> {
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                streamState = StreamState.Error(StreamTaskKind.NATURALIZE, "一键修硬伤", outcome.error, outcome.raw)
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(StreamTaskKind.NATURALIZE, "一键修硬伤", e.message ?: "修补失败")
                    )
                }
            }
        }
    }

    fun streamSuggestTitles() {
        val bookId = _state.value.activeBookId ?: return
        val ws = _state.value.workspace ?: return
        val draftText = ws.draft.text
        if (draftText.isBlank()) {
            showMessage("先写下正文，再依据本章事件起章名")
            return
        }
        if (_state.value.streamState is StreamState.Streaming) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(streamState = StreamState.Error(StreamTaskKind.TITLES, "构思章名", "尚未配置模型接口。")) }
            return
        }
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            _state.update {
                it.copy(
                    streamState = StreamState.Streaming(
                        requestId = "",
                        kind = StreamTaskKind.TITLES,
                        label = "构思 5 个语义章名",
                        accumulated = "正在依据本章内容起名…",
                        startedAtMs = System.currentTimeMillis()
                    )
                )
            }
            try {
                val (sys, usr) = repo.corePrompts.render(
                    "chapter.titles",
                    mapOf(
                        "chapter.goal" to ws.draft.instruction.trim(),
                        "input.chapterText" to draftText.take(4000)
                    )
                )
                val outcome = CoreJson.run(
                    llm = coreGateway,
                    task = CoreTask.TITLES,
                    system = sys,
                    user = usr,
                    parser = { obj ->
                        val arr = obj.optJSONArray("titles") ?: JSONArray()
                        val list = mutableListOf<String>()
                        for (i in 0 until arr.length()) {
                            val t = arr.optString(i).trim()
                            if (t.isNotEmpty()) list += t
                        }
                        list
                    },
                    schemaHint = "{\"titles\":[\"章名1\",\"章名2\",\"章名3\"]}",
                    repairPromptProvider = ::repairWithCorePrompts,
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                when (outcome) {
                    is CoreJsonResult.Ok -> {
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                streamState = StreamState.Ready(
                                    requestId = outcome.requestId,
                                    kind = StreamTaskKind.TITLES,
                                    label = "构思章名",
                                    text = outcome.value.joinToString("\n"),
                                    suggestedTitles = outcome.value
                                )
                            )
                        }
                    }
                    is CoreJsonResult.Failed -> {
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                streamState = StreamState.Error(StreamTaskKind.TITLES, "构思章名", outcome.error, outcome.raw)
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(StreamTaskKind.TITLES, "构思章名", e.message ?: "起名失败")
                    )
                }
            }
        }
    }

    fun streamContinueAbVariants(extraHint: String = "") {
        val bookId = _state.value.activeBookId ?: return
        if (_state.value.streamState is StreamState.Streaming) {
            showMessage("当前已有生成进行中")
            return
        }
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(streamState = StreamState.Error(StreamTaskKind.AB_SEGMENT, "A/B 对比", "尚未配置模型接口。")) }
            return
        }
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            _state.update {
                it.copy(
                    streamState = StreamState.Streaming(
                        requestId = "",
                        kind = StreamTaskKind.AB_SEGMENT,
                        label = "生成 A/B 双版本对比（正在写版本 A）",
                        accumulated = "",
                        startedAtMs = startedAt,
                        instruction = extraHint
                    )
                )
            }
            try {
                repo.persistCurrentSnapshot(bookId)
                val values = repo.buildCoreWriteContext(bookId, null).toMutableMap()
                values["input.direction"] = extraHint.trim().ifBlank { "顺着上文自然推进，朝本章目标走一步" }
                values["input.words"] = "750"
                val (sys, usr) = repo.corePrompts.render("segment.write", values)

                val resA = coreGateway.runWithOptions(
                    task = CoreTask.SEGMENT_WRITE,
                    system = sys,
                    user = usr,
                    bookId = bookId,
                    taskLabel = "A/B 对比 · 版本 A",
                    onDelta = { acc ->
                        _state.update { st ->
                            val cur = st.streamState as? StreamState.Streaming ?: return@update st
                            st.copy(streamState = cur.copy(accumulated = "【版本 A 生成中】\n$acc"))
                        }
                    },
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                val resB = coreGateway.runWithOptions(
                    task = CoreTask.SEGMENT_WRITE,
                    system = sys,
                    user = usr,
                    temperatureOverride = (CoreTask.SEGMENT_WRITE.temperature + 0.1).coerceAtMost(1.2),
                    bookId = bookId,
                    taskLabel = "A/B 对比 · 版本 B",
                    onDelta = { acc ->
                        _state.update { st ->
                            val cur = st.streamState as? StreamState.Streaming ?: return@update st
                            st.copy(streamState = cur.copy(label = "生成 A/B 双版本对比（正在写版本 B）", accumulated = "【版本 B 生成中】\n$acc"))
                        }
                    },
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                val pair = AbVariantPair(
                    labelA = "版本 A（标准温度）",
                    textA = resA.text.trim(),
                    labelB = "版本 B（温度 +0.1）",
                    textB = resB.text.trim()
                )
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Ready(
                            requestId = resB.requestId.ifBlank { resA.requestId },
                            kind = StreamTaskKind.AB_SEGMENT,
                            label = "A/B 双版本对比",
                            text = pair.textA,
                            abPair = pair,
                            instruction = extraHint
                        )
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(StreamTaskKind.AB_SEGMENT, "A/B 双版本对比", e.message ?: "生成失败")
                    )
                }
            }
        }
    }

    fun streamWriteSceneBeat(beat: SceneBeat) {
        val bookId = _state.value.activeBookId ?: return
        val card = CoreSceneCardCodec.fromSceneBeat(beat)
        launchCoreStream(
            bookId = bookId,
            task = CoreTask.SCENE_WRITE,
            kind = StreamTaskKind.SEGMENT_APPEND,
            label = "写场景：${beat.title}",
            instruction = card.goal,
            targetBeatId = beat.id
        ) {
            val values = repo.buildCoreWriteContext(bookId, card).toMutableMap()
            values["scene.pov"] = card.pov
            values["scene.location"] = card.location
            values["scene.time"] = card.time
            values["scene.causeFrom"] = card.causeFrom
            values["scene.goal"] = card.goal
            values["scene.obstacle"] = card.obstacle
            values["scene.beats"] = CorePrompts.formatBullets(card.beats)
            values["scene.turn"] = card.turn
            values["scene.outcome"] = card.outcome
            values["scene.reveal"] = CorePrompts.formatBullets(card.reveal)
            values["scene.forbid"] = CorePrompts.formatBullets(card.forbid)
            values["scene.words"] = card.words.toString()
            repo.corePrompts.render("scene.write", values)
        }
    }

    fun streamBreakIntoSceneBeats(directionHint: String = "", forFullChapter: Boolean = false) {
        val bookId = _state.value.activeBookId ?: return
        if (_state.value.streamState is StreamState.Streaming) {
            showMessage("当前已有生成进行中")
            return
        }
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(streamState = StreamState.Error(StreamTaskKind.SCENE_BREAKDOWN, "拆解场景卡", "尚未配置模型接口。")) }
            return
        }
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            if (forFullChapter) {
                val jobState = CoreChapterJobState(bookId = bookId, step = "planning", autoContinue = true)
                repo.saveChapterJobState(jobState)
                _state.update { it.copy(fullChapterJob = jobState) }
            }
            _state.update {
                it.copy(
                    streamState = StreamState.Streaming(
                        requestId = "",
                        kind = StreamTaskKind.SCENE_BREAKDOWN,
                        label = "拆解本章场景卡（含逻辑预检）",
                        accumulated = "正在构思因果链场景卡…",
                        startedAtMs = startedAt
                    )
                )
            }
            try {
                repo.persistCurrentSnapshot(bookId)
                val planCtx = repo.buildCorePlanContext(bookId).toMutableMap()
                planCtx["input.direction"] = directionHint.trim()
                val chapterNo = planCtx["chapter.no"]?.toIntOrNull() ?: 1
                val (sys, usr) = repo.corePrompts.render("chapter.plan", planCtx)
                val outcome = CoreJson.run(
                    llm = coreGateway,
                    task = CoreTask.SCENE_PLAN,
                    system = sys,
                    user = usr,
                    parser = { obj -> CoreSceneCardCodec.parsePlanJson(obj) },
                    schemaHint = "{\"scenes\":[{\"no\":1,\"type\":\"悬疑\",\"pov\":\"\",\"location\":\"\",\"time\":\"\",\"cast\":[],\"causeFrom\":\"\",\"goal\":\"\",\"obstacle\":\"\",\"beats\":[],\"turn\":\"\",\"outcome\":\"\",\"reveal\":[],\"forbid\":[],\"words\":1200}],\"chapterHook\":\"\"}",
                    repairPromptProvider = ::repairWithCorePrompts,
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                when (outcome) {
                    is CoreJsonResult.Ok -> {
                        var (cards, hook) = outcome.value
                        val ledger = repo.loadLedgerSnapshot(bookId)
                        val localIssues = CorePrecheck.check(cards, ledger, chapterNo)
                        var precheckNote = ""
                        if (localIssues.isNotEmpty()) {
                            _state.update { st ->
                                val cur = st.streamState as? StreamState.Streaming ?: return@update st
                                st.copy(streamState = cur.copy(accumulated = "本地预检发现 ${localIssues.size} 处风险，正在请编辑自检修正…"))
                            }
                            val localIssuesText = localIssues.joinToString("\n") { "- 第${it.sceneNo}场 [${it.kind}] ${it.detail}" }
                            val scenesArr = JSONArray().apply { cards.forEach { put(it.toJson()) } }
                            val (checkSys, checkUsr) = repo.corePrompts.render(
                                "plan.check",
                                mapOf(
                                    "book.cast" to planCtx["book.cast"].orEmpty(),
                                    "book.threads" to planCtx["book.threads"].orEmpty(),
                                    "input.localIssues" to localIssuesText,
                                    "input.scenesJson" to scenesArr.toString()
                                )
                            )
                            val checked = CoreJson.run(
                                llm = coreGateway,
                                task = CoreTask.PLAN_CHECK,
                                system = checkSys,
                                user = checkUsr,
                                parser = { obj -> CoreSceneCardCodec.parsePlanJson(obj).first },
                                schemaHint = "{\"issues\":[],\"scenes\":[...]}",
                                repairPromptProvider = ::repairWithCorePrompts,
                                onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                            )
                            if (checked is CoreJsonResult.Ok && checked.value.isNotEmpty()) {
                                cards = checked.value
                                precheckNote = "预检已自动修正：\n$localIssuesText"
                            } else {
                                precheckNote = "预检提示：\n$localIssuesText"
                            }
                        }
                        val beats = cards.map { c -> CoreSceneCardCodec.toSceneBeat(c, id = StoryHistory.id()) }
                        if (forFullChapter) {
                            val waiting = CoreChapterJobState(
                                bookId = bookId,
                                step = "waiting_confirm",
                                currentSceneIndex = 0,
                                totalScenes = beats.size,
                                autoContinue = true
                            )
                            repo.saveChapterJobState(waiting)
                            _state.update { it.copy(fullChapterJob = waiting) }
                        }
                        val summaryText = buildString {
                            if (precheckNote.isNotBlank()) appendLine(precheckNote).appendLine()
                            beats.forEach { b -> appendLine("【${b.title}】\n${b.detail}\n") }
                            if (hook.isNotBlank()) appendLine("章末钩子：$hook")
                        }.trim()
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                streamState = StreamState.Ready(
                                    requestId = outcome.requestId,
                                    kind = StreamTaskKind.SCENE_BREAKDOWN,
                                    label = "场景卡已生成（${beats.size} 场）",
                                    text = summaryText,
                                    suggestedBeats = beats,
                                    coachNote = precheckNote
                                )
                            )
                        }
                    }
                    is CoreJsonResult.Failed -> {
                        if (forFullChapter) {
                            repo.clearChapterJobState(bookId)
                            _state.update { it.copy(fullChapterJob = null) }
                        }
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                streamState = StreamState.Error(StreamTaskKind.SCENE_BREAKDOWN, "拆解场景卡", outcome.error, outcome.raw)
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(StreamTaskKind.SCENE_BREAKDOWN, "拆解场景卡", e.message ?: "拆解失败")
                    )
                }
            }
        }
    }

    fun startFullChapterGeneration(directionHint: String = "") {
        streamBreakIntoSceneBeats(directionHint = directionHint, forFullChapter = true)
    }

    fun resumeFullChapterGeneration() {
        val bookId = _state.value.activeBookId ?: return
        val ws = _state.value.workspace ?: return
        val nextUndone = ws.draft.sceneBeats.firstOrNull { !it.done }
        if (nextUndone != null) {
            val idx = ws.draft.sceneBeats.indexOf(nextUndone)
            val running = CoreChapterJobState(
                bookId = bookId,
                step = "writing",
                currentSceneIndex = idx,
                totalScenes = ws.draft.sceneBeats.size,
                autoContinue = _state.value.fullChapterJob?.autoContinue ?: true,
                interrupted = false
            )
            repo.saveChapterJobState(running)
            _state.update { it.copy(fullChapterJob = running) }
            streamWriteSceneBeat(nextUndone)
        } else {
            repo.clearChapterJobState(bookId)
            _state.update { it.copy(fullChapterJob = null, snackbarMessage = "本章所有场景已写完") }
        }
    }

    fun toggleFullChapterAutoContinue(enabled: Boolean) {
        val cur = _state.value.fullChapterJob ?: return
        val updated = cur.copy(autoContinue = enabled)
        repo.saveChapterJobState(updated)
        _state.update { it.copy(fullChapterJob = updated) }
    }

    fun dismissFullChapterJob() {
        val bookId = _state.value.activeBookId ?: return
        repo.clearChapterJobState(bookId)
        _state.update { it.copy(fullChapterJob = null) }
    }

    fun saveStorySkeleton(skeleton: Map<String, String>, confirm: Boolean = true) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.saveStorySkeleton(bookId, skeleton, confirm)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "立项六要素画布已保存") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "画布保存失败：${e.message}") }
            }
        }
    }

    fun streamDeriveSkeleton(coreHint: String) {
        val bookId = _state.value.activeBookId ?: return
        if (_state.value.streamState is StreamState.Streaming) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(streamState = StreamState.Error(StreamTaskKind.SKELETON_DERIVE, "推演故事画布", "尚未配置模型接口。")) }
            return
        }
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            _state.update {
                it.copy(
                    streamState = StreamState.Streaming(
                        requestId = "",
                        kind = StreamTaskKind.SKELETON_DERIVE,
                        label = "AI 推演六要素故事画布",
                        accumulated = "正在推演立项六要素…",
                        startedAtMs = System.currentTimeMillis(),
                        instruction = coreHint
                    )
                )
            }
            try {
                val userPayload = repo.buildDeriveSkeletonPrompt(bookId, coreHint)
                val (sys, usr) = repo.corePrompts.render("book.bootstrap", mapOf("input.original" to userPayload))
                val res = coreGateway.runWithOptions(
                    task = CoreTask.BOOTSTRAP,
                    system = sys,
                    user = usr,
                    bookId = bookId,
                    taskLabel = "AI 推演六要素故事画布",
                    onDelta = { acc ->
                        _state.update { st ->
                            val cur = st.streamState as? StreamState.Streaming ?: return@update st
                            st.copy(streamState = cur.copy(accumulated = acc))
                        }
                    },
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                val parsed = try { ArchitectHelper.parseSkeleton(res.text, coreHint) } catch (_: Exception) { emptyMap() }
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Ready(
                            requestId = res.requestId,
                            kind = StreamTaskKind.SKELETON_DERIVE,
                            label = "AI 推演六要素故事画布",
                            text = res.text.trim(),
                            instruction = coreHint,
                            proposedSkeleton = parsed
                        )
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(StreamTaskKind.SKELETON_DERIVE, "推演故事画布", e.message ?: "推演失败")
                    )
                }
            }
        }
    }

    fun streamArchitectOutline(templateName: String, skeletonDraft: Map<String, String>, currentOutline: String) {
        val bookId = _state.value.activeBookId ?: return
        launchCoreStream(
            bookId = bookId,
            task = CoreTask.OUTLINE,
            kind = StreamTaskKind.OUTLINE_ARCHITECT,
            label = "总纲策划 · 扩写全书总纲",
            originalText = currentOutline,
            instruction = templateName
        ) {
            val orig = repo.buildArchitectOutlinePrompt(bookId, templateName, skeletonDraft, currentOutline)
            repo.corePrompts.render("outline.architect", mapOf("input.original" to orig))
        }
    }

    fun streamCritiqueOutline(currentOutline: String, skeletonDraft: Map<String, String>) {
        val bookId = _state.value.activeBookId ?: return
        launchCoreStream(
            bookId = bookId,
            task = CoreTask.OUTLINE_CRITIC,
            kind = StreamTaskKind.OUTLINE_CRITIQUE,
            label = "总纲漏洞诊断"
        ) {
            val orig = repo.buildCritiqueOutlinePrompt(bookId, currentOutline, skeletonDraft)
            repo.corePrompts.render("outline.critic", mapOf("input.original" to orig))
        }
    }

    fun streamCharacterVoiceFill(name: String, faction: String, existingDetails: String) {
        val bookId = _state.value.activeBookId ?: return
        if (_state.value.streamState is StreamState.Streaming) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(streamState = StreamState.Error(StreamTaskKind.CHARACTER_VOICE_FILL, "人物补全", "尚未配置模型接口。")) }
            return
        }
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            _state.update {
                it.copy(
                    streamState = StreamState.Streaming(
                        requestId = "",
                        kind = StreamTaskKind.CHARACTER_VOICE_FILL,
                        label = "AI 补全人物小传与口吻",
                        accumulated = "正在补全人物设定与示范台词…",
                        startedAtMs = System.currentTimeMillis(),
                        instruction = name
                    )
                )
            }
            try {
                val orig = repo.buildCharacterFillPrompt(bookId, name, faction, existingDetails)
                val (sys, usr) = repo.corePrompts.render("character.fill", mapOf("input.original" to orig))
                val res = coreGateway.runWithOptions(
                    task = CoreTask.CHARACTER,
                    system = sys,
                    user = usr,
                    bookId = bookId,
                    taskLabel = "AI 补全人物小传与口吻",
                    onDelta = { acc ->
                        _state.update { st ->
                            val cur = st.streamState as? StreamState.Streaming ?: return@update st
                            st.copy(streamState = cur.copy(accumulated = acc))
                        }
                    },
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                val parsed = try { ArchitectHelper.parseCharacterFill(res.text) } catch (_: Exception) { null }
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Ready(
                            requestId = res.requestId,
                            kind = StreamTaskKind.CHARACTER_VOICE_FILL,
                            label = "AI 补全人物小传与口吻",
                            text = res.text.trim(),
                            instruction = name,
                            proposedCharacterFill = parsed
                        )
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(StreamTaskKind.CHARACTER_VOICE_FILL, "人物补全", e.message ?: "补全失败")
                    )
                }
            }
        }
    }

    fun sendCoWriterChat(userMessage: String) {
        val bookId = _state.value.activeBookId ?: return
        val clean = userMessage.trim()
        if (clean.isEmpty()) return
        if (_state.value.streamState is StreamState.Streaming) {
            showMessage("当前已有生成进行中，请先稍等或点停笔")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.appendChatMessage(bookId, "user", clean)
                refreshActiveWorkspace()
                withContext(Dispatchers.Main) {
                    launchStream(
                        bookId = bookId,
                        roleIndex = 1,
                        kind = StreamTaskKind.CO_WRITER_CHAT,
                        label = "随身编剧思考中",
                        instruction = clean
                    ) {
                        repo.buildCoWriterChatPrompt(bookId, clean)
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "发送失败：${e.message}") }
            }
        }
    }

    fun clearCoWriterChat() {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearChatHistory(bookId)
            refreshActiveWorkspace()
            _state.update { it.copy(snackbarMessage = "已清空本书编剧对话记录") }
        }
    }

    fun saveSceneBeats(beats: List<SceneBeat>) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveSceneBeats(bookId, beats)
            refreshActiveWorkspace()
        }
    }

    fun addSceneBeat(title: String, detail: String) {
        val cur = _state.value.workspace?.draft?.sceneBeats.orEmpty()
        if (title.isBlank()) return
        saveSceneBeats(cur + SceneBeat(StoryHistory.id(), title.trim(), detail.trim(), false))
        showMessage("已添加场景卡「${title.trim()}」")
    }

    fun toggleSceneBeat(beatId: String) {
        val cur = _state.value.workspace?.draft?.sceneBeats.orEmpty()
        saveSceneBeats(cur.map { if (it.id == beatId) it.copy(done = !it.done) else it })
    }

    fun moveSceneBeat(beatId: String, delta: Int) {
        val cur = _state.value.workspace?.draft?.sceneBeats.orEmpty().toMutableList()
        val idx = cur.indexOfFirst { it.id == beatId }
        val target = idx + delta
        if (idx < 0 || target !in cur.indices) return
        val item = cur.removeAt(idx)
        cur.add(target, item)
        saveSceneBeats(cur)
    }

    fun deleteSceneBeat(beatId: String) {
        val cur = _state.value.workspace?.draft?.sceneBeats.orEmpty()
        saveSceneBeats(cur.filterNot { it.id == beatId })
    }

    fun adoptSuggestedSceneBeats() {
        val ready = _state.value.streamState as? StreamState.Ready ?: return
        if (ready.suggestedBeats.isEmpty()) return
        val bookId = _state.value.activeBookId ?: return
        val wasWaitingFullChapter = _state.value.fullChapterJob?.let {
            it.bookId == bookId && it.step == "waiting_confirm"
        } == true
        viewModelScope.launch(Dispatchers.IO) {
            repo.saveSceneBeats(bookId, ready.suggestedBeats)
            repo.markGenerationHandled(ready.requestId)
            refreshActiveWorkspace()
            _state.update {
                it.copy(
                    streamState = StreamState.Idle,
                    snackbarMessage = "已装入 ${ready.suggestedBeats.size} 张场景卡，点任意卡片即可逐场推进！"
                )
            }
            if (wasWaitingFullChapter) {
                val firstBeat = ready.suggestedBeats.firstOrNull { !it.done }
                if (firstBeat != null) {
                    val running = CoreChapterJobState(
                        bookId = bookId,
                        step = "writing",
                        currentSceneIndex = 0,
                        totalScenes = ready.suggestedBeats.size,
                        autoContinue = _state.value.fullChapterJob?.autoContinue ?: true,
                        interrupted = false
                    )
                    repo.saveChapterJobState(running)
                    _state.update { it.copy(fullChapterJob = running) }
                    withContext(Dispatchers.Main) { streamWriteSceneBeat(firstBeat) }
                }
            }
        }
    }

    fun appendIdeaToChapterGoal(text: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.appendToChapterGoal(bookId, text)
            refreshActiveWorkspace()
            _state.update { it.copy(snackbarMessage = "已追加到本章目标") }
        }
    }

    fun addScratchpadNote(text: String, tag: String = "灵感") {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.addScratchpadNote(bookId, text, tag)
            refreshActiveWorkspace()
            _state.update { it.copy(snackbarMessage = "已存入灵感便签夹") }
        }
    }

    fun deleteScratchpadNote(noteId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteScratchpadNote(bookId, noteId)
            refreshActiveWorkspace()
        }
    }

    fun toggleFactResolved(factId: String, resolved: Boolean) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.toggleFactResolved(bookId, factId, resolved)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = if (resolved) "伏笔已标记为「已回收」" else "伏笔已重新标为「埋设中」") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "更新失败：${e.message}") }
            }
        }
    }

    fun recallForeshadowingInChapter(fact: StoryFactModel) {
        val note = "【回收伏笔】${fact.name}：${fact.details}" +
            if (fact.payoff.isNotBlank()) "（预期：${fact.payoff}）" else ""
        appendIdeaToChapterGoal(note)
        showMessage("已把伏笔「${fact.name}」写入本章目标，准备回收！")
    }

    /* ---------- Writing Sprint Pomodoro Timer ---------- */

    fun startSprint(minutes: Int) {
        sprintJob?.cancel()
        val totalSec = (minutes.coerceIn(5, 90)) * 60
        val startWords = ProseFormatter.countWords(_state.value.workspace?.draft?.text.orEmpty())
        _state.update {
            it.copy(
                sprintState = SprintState(
                    active = true,
                    totalSeconds = totalSec,
                    remainingSeconds = totalSec,
                    startWordCount = startWords,
                    netWords = 0,
                    finishedReport = null
                )
            )
        }
        sprintJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000L)
                remaining--
                val curWords = ProseFormatter.countWords(_state.value.workspace?.draft?.text.orEmpty())
                val net = (curWords - startWords).coerceAtLeast(0)
                _state.update { st ->
                    st.copy(sprintState = st.sprintState.copy(remainingSeconds = remaining, netWords = net))
                }
            }
            finishSprintInternal(totalSec)
        }
    }

    fun stopSprintEarly() {
        val cur = _state.value.sprintState
        if (!cur.active) return
        sprintJob?.cancel()
        val elapsedSec = (cur.totalSeconds - cur.remainingSeconds).coerceAtLeast(1)
        finishSprintInternal(elapsedSec)
    }

    private fun finishSprintInternal(elapsedSeconds: Int) {
        val cur = _state.value.sprintState
        val curWords = ProseFormatter.countWords(_state.value.workspace?.draft?.text.orEmpty())
        val net = (curWords - cur.startWordCount).coerceAtLeast(0)
        val mins = ((elapsedSeconds + 30) / 60).coerceAtLeast(1)
        val speedPerHour = ((net * 3600L) / elapsedSeconds.coerceAtLeast(1)).toInt()
        _state.update {
            it.copy(
                sprintState = SprintState(
                    active = false,
                    totalSeconds = cur.totalSeconds,
                    remainingSeconds = 0,
                    startWordCount = cur.startWordCount,
                    netWords = net,
                    finishedReport = SprintReport(mins, net, speedPerHour)
                )
            )
        }
    }

    fun dismissSprintReport() {
        _state.update { it.copy(sprintState = it.sprintState.copy(finishedReport = null)) }
    }

    /* ---------- Offline TTS Audio Proofreader ---------- */

    private fun ensureSpeaker(): ProseSpeaker {
        speaker?.let { return it }
        val created = ProseSpeaker(getApplication()) { speaking, err ->
            _state.update { st ->
                st.copy(
                    ttsState = st.ttsState.copy(speaking = speaking, error = err),
                    snackbarMessage = if (err != null) err else st.snackbarMessage
                )
            }
        }
        speaker = created
        return created
    }

    fun startReadingAloud(text: String) {
        val sp = ensureSpeaker()
        sp.setRate(_state.value.ttsState.rate)
        sp.speak(text)
    }

    fun stopReadingAloud() {
        speaker?.stop()
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.8f, 1.6f)
        _state.update { it.copy(ttsState = it.ttsState.copy(rate = clamped)) }
        speaker?.setRate(clamped)
    }

    fun streamRollNextThreeChapters(directionHint: String = "") {
        val bookId = _state.value.activeBookId ?: return
        if (_state.value.streamState is StreamState.Streaming) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(streamState = StreamState.Error(StreamTaskKind.ROLL_PLAN, "滚动规划未来 3 章", "尚未配置模型接口。")) }
            return
        }
        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            _state.update {
                it.copy(
                    streamState = StreamState.Streaming(
                        requestId = "",
                        kind = StreamTaskKind.ROLL_PLAN,
                        label = "滚动规划未来 3 章",
                        accumulated = "正在承接上一章结尾与到期伏笔规划未来 3 章…",
                        startedAtMs = System.currentTimeMillis()
                    )
                )
            }
            try {
                val values = repo.buildCorePlanContext(bookId).toMutableMap()
                values["input.direction"] = directionHint.trim()
                val (sys, usr) = repo.corePrompts.render("chapter.roll", values)
                val outcome = CoreJson.run(
                    llm = coreGateway,
                    task = CoreTask.ROLL_CHAPTERS,
                    system = sys,
                    user = usr,
                    parser = { obj -> obj },
                    schemaHint = "{\"chapters\":[{\"offset\":1,\"title\":\"\",\"goal\":\"\",\"conflict\":\"\",\"beats\":[],\"hook\":\"\",\"foreshadow\":\"\",\"forbidReveal\":\"\"}]}",
                    repairPromptProvider = ::repairWithCorePrompts,
                    onNotice = { n -> _state.update { it.copy(snackbarMessage = n) } }
                )
                when (outcome) {
                    is CoreJsonResult.Ok -> {
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                streamState = StreamState.Ready(
                                    requestId = outcome.requestId,
                                    kind = StreamTaskKind.ROLL_PLAN,
                                    label = "滚动规划未来 3 章",
                                    text = outcome.value.toString(2)
                                )
                            )
                        }
                    }
                    is CoreJsonResult.Failed -> {
                        _state.update {
                            it.copy(
                                todayUsage = repo.loadTodayUsage(),
                                streamState = StreamState.Error(StreamTaskKind.ROLL_PLAN, "滚动规划未来 3 章", outcome.error, outcome.raw)
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(StreamTaskKind.ROLL_PLAN, "滚动规划未来 3 章", e.message ?: "规划失败")
                    )
                }
            }
        }
    }

    private fun launchTemplatedTask(
        bookId: String,
        spec: AiTaskSpec,
        kind: StreamTaskKind,
        label: String,
        originalText: String = "",
        selectionStart: Int = -1,
        selectionEnd: Int = -1,
        instruction: String = "",
        targetBeatId: String? = null,
        buildValues: () -> Map<String, String>
    ) {
        if (_state.value.streamState is StreamState.Streaming) {
            showMessage("当前已有生成进行中，可随时点「停止」")
            return
        }
        if (!_state.value.aiConfig.isReady) {
            _state.update {
                it.copy(
                    streamState = StreamState.Error(
                        kind = kind,
                        label = label,
                        message = "尚未配置模型接口。点击下方「去配置模型」，选个预设粘贴 Key 即可使用。"
                    )
                )
            }
            return
        }

        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            val keepAliveLease = AiKeepAliveManager.acquire(getApplication(), label)
            var currentPrepared: MoyeRepository.PreparedAiCall? = null
            var lastRequestId: String = ""
            val router = ModelRouter(
                cooldowns = repo.cooldownTracker,
                usageCounter = repo.usageCounter
            )
            activeModelRouter = router
            try {
                repo.persistCurrentSnapshot(bookId)
                val templateValues = buildValues()
                val candidates = repo.candidatesForRole(spec.roleIndex)
                val autoSwitch = _state.value.prefs.autoSwitchModel
                val startedAt = System.currentTimeMillis()
                var lastUiPush = 0L

                val runner = AiTaskRunner(router, repo.promptTemplates)
                val taskResult = runner.run(
                    spec = spec,
                    candidates = candidates,
                    autoSwitch = autoSwitch,
                    templateValues = templateValues,
                    prepareAttempt = { ep, sysPrompt, usrPrompt, outLimit ->
                        val prep = repo.prepareTemplatedAiCall(
                            bookId = bookId,
                            roleIndex = spec.roleIndex,
                            taskLabel = label,
                            systemPrompt = sysPrompt,
                            userPrompt = usrPrompt,
                            outputLimit = outLimit,
                            endpoint = ep
                        )
                        currentPrepared = prep
                        lastRequestId = prep.requestId
                        _state.update {
                            it.copy(
                                saveStatus = SaveStatus.SAVED,
                                streamState = StreamState.Streaming(
                                    requestId = prep.requestId,
                                    kind = kind,
                                    label = label,
                                    accumulated = "",
                                    startedAtMs = startedAt,
                                    originalText = originalText,
                                    selectionStart = selectionStart,
                                    selectionEnd = selectionEnd,
                                    instruction = instruction,
                                    targetBeatId = targetBeatId
                                )
                            )
                        }
                        PreparedAttemptPrompt(
                            systemPrompt = prep.systemPrompt,
                            userPrompt = prep.userPrompt,
                            outputLimit = prep.outputLimit
                        )
                    },
                    onAttemptFinish = { _, res, err ->
                        currentPrepared?.let { repo.finishAiCall(it, res, err) }
                        currentPrepared = null
                    },
                    onNotice = { notice ->
                        _state.update { it.copy(snackbarMessage = notice) }
                    },
                    onReasoningProgress = { rChars ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiPush >= 120L) {
                            lastUiPush = now
                            _state.update { st ->
                                val cur = st.streamState as? StreamState.Streaming ?: return@update st
                                st.copy(streamState = cur.copy(reasoningChars = rChars))
                            }
                        }
                    },
                    onDelta = { _, accumulated ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiPush >= 45L) {
                            lastUiPush = now
                            _state.update { st ->
                                val cur = st.streamState as? StreamState.Streaming ?: return@update st
                                st.copy(streamState = cur.copy(accumulated = accumulated))
                            }
                        }
                    }
                )

                val result = taskResult.streamResult
                lastTemplatedTaskId = spec.id
                lastTemplatedModelName = taskResult.endpoint.model
                if (result.cancelled && taskResult.rawText.isBlank()) {
                    _state.update {
                        it.copy(
                            todayUsage = repo.loadTodayUsage(),
                            streamState = StreamState.Idle,
                            snackbarMessage = "已停止生成"
                        )
                    }
                    return@launch
                }

                val (finalBodyText, coachNote) = when (kind) {
                    StreamTaskKind.REVIEW -> {
                        val formatted = TemplatedTaskAdapters.formatCritiqueIssues(
                            validatedJson = taskResult.validatedJson,
                            rawText = taskResult.rawText,
                            jsonError = taskResult.jsonError
                        )
                        if (!result.cancelled && formatted.isNotBlank()) {
                            try {
                                repo.saveReviewResult(bookId, formatted)
                                refreshActiveWorkspace()
                            } catch (_: Exception) {
                            }
                        }
                        formatted to ""
                    }
                    StreamTaskKind.SELECTION_POLISH -> PolishCoachHelper.parse(taskResult.rawText)
                    StreamTaskKind.ROLL_PLAN -> {
                        val payload = taskResult.validatedJson?.toString(2) ?: taskResult.rawText.trim()
                        payload to (taskResult.jsonError ?: "")
                    }
                    else -> taskResult.rawText.trim() to ""
                }

                _state.update {
                    it.copy(
                        lastModelTtftMs = result.ttftMs ?: it.lastModelTtftMs,
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Ready(
                            requestId = lastRequestId,
                            kind = kind,
                            label = label,
                            text = finalBodyText,
                            originalText = originalText,
                            selectionStart = selectionStart,
                            selectionEnd = selectionEnd,
                            instruction = instruction,
                            stoppedEarly = result.cancelled,
                            totalTokens = result.totalTokens,
                            targetBeatId = targetBeatId,
                            coachNote = coachNote
                        )
                    )
                }
            } catch (_: StreamCancelledException) {
                val partial = router.partialText.trim()
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = if (partial.isNotEmpty() && lastRequestId.isNotEmpty()) {
                            StreamState.Ready(
                                requestId = lastRequestId,
                                kind = kind,
                                label = label,
                                text = partial,
                                originalText = originalText,
                                selectionStart = selectionStart,
                                selectionEnd = selectionEnd,
                                instruction = instruction,
                                stoppedEarly = true,
                                targetBeatId = targetBeatId
                            )
                        } else {
                            StreamState.Idle
                        },
                        snackbarMessage = "已停止生成"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(
                            kind = kind,
                            label = label,
                            message = e.message ?: "请求未完成，未自动重试",
                            partialText = router.partialText
                        )
                    )
                }
            } finally {
                AiKeepAliveManager.release(getApplication(), keepAliveLease)
                activeModelRouter = null
                activeStreamingApi = null
            }
        }
    }

    private fun launchStream(
        bookId: String,
        roleIndex: Int,
        kind: StreamTaskKind,
        label: String,
        originalText: String = "",
        selectionStart: Int = -1,
        selectionEnd: Int = -1,
        instruction: String = "",
        targetBeatId: String? = null,
        buildPrompt: () -> String
    ) {
        if (_state.value.streamState is StreamState.Streaming) {
            showMessage("当前已有生成进行中，可随时点「停止」")
            return
        }
        if (!_state.value.aiConfig.isReady) {
            _state.update {
                it.copy(
                    streamState = StreamState.Error(
                        kind = kind,
                        label = label,
                        message = "尚未配置模型接口。点击下方「去配置模型」，选个预设粘贴 Key 即可使用。"
                    )
                )
            }
            return
        }

        activeStreamJob = viewModelScope.launch(Dispatchers.IO) {
            val keepAliveLease = AiKeepAliveManager.acquire(getApplication(), label)
            var currentPrepared: MoyeRepository.PreparedAiCall? = null
            var lastRequestId: String = ""
            val router = ModelRouter(
                cooldowns = repo.cooldownTracker,
                usageCounter = repo.usageCounter
            )
            activeModelRouter = router
            try {
                repo.persistCurrentSnapshot(bookId)
                val prompt = buildPrompt()
                val candidates = repo.candidatesForRole(roleIndex)
                val autoSwitch = _state.value.prefs.autoSwitchModel
                val reasoning = when {
                    roleIndex == 2 -> ReasoningLevel.NONE
                    kind == StreamTaskKind.REVIEW -> ReasoningLevel.HIGH
                    roleIndex == 1 -> ReasoningLevel.MEDIUM
                    else -> ReasoningLevel.DEFAULT
                }
                val startedAt = System.currentTimeMillis()
                var lastUiPush = 0L

                val routed = router.execute(
                    candidates = candidates,
                    autoSwitch = autoSwitch,
                    systemPrompt = "",
                    userPrompt = "",
                    outputLimit = candidates.firstOrNull()?.outputLimit ?: RequestBudget.DEFAULT_OUTPUT,
                    reasoningLevel = reasoning,
                    jsonMode = false,
                    prepareAttempt = { ep ->
                        val prep = repo.prepareAiCall(
                            bookId = bookId,
                            roleIndex = roleIndex,
                            taskLabel = label,
                            userPayload = prompt,
                            customConfigOverride = ep.toModelConfig()
                        )
                        currentPrepared = prep
                        lastRequestId = prep.requestId
                        _state.update {
                            it.copy(
                                saveStatus = SaveStatus.SAVED,
                                streamState = StreamState.Streaming(
                                    requestId = prep.requestId,
                                    kind = kind,
                                    label = label,
                                    accumulated = "",
                                    startedAtMs = startedAt,
                                    originalText = originalText,
                                    selectionStart = selectionStart,
                                    selectionEnd = selectionEnd,
                                    instruction = instruction,
                                    targetBeatId = targetBeatId
                                )
                            )
                        }
                        PreparedAttemptPrompt(
                            systemPrompt = prep.systemPrompt,
                            userPrompt = prep.userPrompt,
                            outputLimit = prep.outputLimit
                        )
                    },
                    onAttemptFinish = { _, res, err ->
                        currentPrepared?.let { repo.finishAiCall(it, res, err) }
                        currentPrepared = null
                    },
                    onNotice = { notice ->
                        _state.update { it.copy(snackbarMessage = notice) }
                    },
                    onReasoningProgress = { rChars ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiPush >= 120L) {
                            lastUiPush = now
                            _state.update { st ->
                                val cur = st.streamState as? StreamState.Streaming ?: return@update st
                                st.copy(streamState = cur.copy(reasoningChars = rChars))
                            }
                        }
                    },
                    onDelta = { _, accumulated ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiPush >= 45L) {
                            lastUiPush = now
                            _state.update { st ->
                                val cur = st.streamState as? StreamState.Streaming ?: return@update st
                                st.copy(streamState = cur.copy(accumulated = accumulated))
                            }
                        }
                    }
                )
                if (lastRequestId.isEmpty()) throw IllegalStateException("请求状态异常")
                val result = routed.result

                val directions = if (kind == StreamTaskKind.PLOT_DIRECTIONS) {
                    PlotDirectionsHelper.parse(result.text)
                } else emptyList()

                val titles = if (kind == StreamTaskKind.TITLES) {
                    try {
                        EditorTools.parseTitles(PlotDirectionsHelper.stripMarkdownFence(result.text))
                    } catch (_: Exception) {
                        result.text.lines()
                            .map { it.trim().replaceFirst(Regex("^[0-9一二三]+[、.．\\s\"「【]+"), "").trimEnd('"', '」', '】', ' ') }
                            .filter { it.length in 2..24 }
                            .distinct()
                            .take(3)
                    }
                } else emptyList()

                if (kind == StreamTaskKind.REVIEW && !result.cancelled && result.text.isNotBlank()) {
                    try {
                        repo.saveReviewResult(bookId, result.text)
                        refreshActiveWorkspace()
                    } catch (_: Exception) {
                    }
                }

                if (kind == StreamTaskKind.CO_WRITER_CHAT && result.text.isNotBlank()) {
                    try {
                        repo.appendChatMessage(bookId, "assistant", result.text.trim())
                        refreshActiveWorkspace()
                    } catch (_: Exception) {
                    }
                }

                val abPair = if (kind == StreamTaskKind.AB_SEGMENT) AbVariantHelper.parse(result.text) else null
                val parsedBeats = if (kind == StreamTaskKind.SCENE_BREAKDOWN) SceneBeatHelper.parse(result.text) else emptyList()

                val (finalBodyText, coachNote) = if (kind == StreamTaskKind.SELECTION_POLISH || kind == StreamTaskKind.NATURALIZE) {
                    PolishCoachHelper.parse(result.text)
                } else {
                    result.text.trim() to ""
                }

                val parsedSkeleton = if (kind == StreamTaskKind.SKELETON_DERIVE) {
                    try { ArchitectHelper.parseSkeleton(result.text, instruction) } catch (_: Exception) { emptyMap() }
                } else emptyMap()

                val parsedCharFill = if (kind == StreamTaskKind.CHARACTER_VOICE_FILL) {
                    try { ArchitectHelper.parseCharacterFill(result.text) } catch (_: Exception) { null }
                } else null

                _state.update {
                    it.copy(
                        lastModelTtftMs = result.ttftMs ?: it.lastModelTtftMs,
                        todayUsage = repo.loadTodayUsage(),
                        streamState = if (kind == StreamTaskKind.CO_WRITER_CHAT) {
                            StreamState.Idle
                        } else {
                            StreamState.Ready(
                                requestId = lastRequestId,
                                kind = kind,
                                label = label,
                                text = finalBodyText,
                                originalText = originalText,
                                selectionStart = selectionStart,
                                selectionEnd = selectionEnd,
                                instruction = instruction,
                                stoppedEarly = result.cancelled,
                                totalTokens = result.totalTokens,
                                directions = directions,
                                suggestedTitles = titles,
                                abPair = abPair,
                                suggestedBeats = parsedBeats,
                                targetBeatId = targetBeatId,
                                coachNote = coachNote,
                                proposedSkeleton = parsedSkeleton,
                                proposedCharacterFill = parsedCharFill
                            )
                        }
                    )
                }
            } catch (_: StreamCancelledException) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Idle,
                        snackbarMessage = "已停止生成"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        todayUsage = repo.loadTodayUsage(),
                        streamState = StreamState.Error(
                            kind = kind,
                            label = label,
                            message = e.message ?: "请求未完成，未自动重试",
                            partialText = router.partialText
                        )
                    )
                }
            } finally {
                AiKeepAliveManager.release(getApplication(), keepAliveLease)
                activeModelRouter = null
                activeStreamingApi = null
            }
        }
    }

    /* ---------- Adopting Stream Outputs Safely ---------- */

    fun adoptSegmentFromStream(editedText: String? = null) {
        val bookId = _state.value.activeBookId ?: return
        val ready = _state.value.streamState as? StreamState.Ready ?: return
        val content = (editedText ?: ready.text).trim()
        if (content.isEmpty()) return
        val replace = ready.kind == StreamTaskKind.SEGMENT_REPLACE
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.persistCurrentSnapshot(bookId)
                val fullNext = repo.applyGeneratedSegment(bookId, content, replace)
                val taskId = lastTemplatedTaskId.ifBlank { "chapter.continue" }
                val activeWriterModel = lastTemplatedModelName.ifBlank { _state.value.aiConfig.effectiveFor(3).model }
                val rawOut = ready.text.trim()
                val editRatio = computeEditRatio(rawOut, content)
                if (editRatio > 0.30 && content.length >= 120) {
                    repo.appendEditedStyleSample(bookId, content)
                }
                repo.recordAiOutcome(taskId, activeWriterModel, adopted = true, editRatio = editRatio)
                repo.recordDraftAiSegment(bookId, rawOut.ifEmpty { content }, replace)
                if (replace && chapterAiRawSegments.isNotEmpty()) {
                    chapterAiRawSegments[chapterAiRawSegments.lastIndex] = rawOut.ifEmpty { content }
                } else {
                    chapterAiRawSegments += rawOut.ifEmpty { content }
                }
                undoStack.recordTyping(fullNext, fullNext.length, forceNewStep = true)
                repo.markGenerationHandled(ready.requestId)
                ready.targetBeatId?.let { beatId ->
                    try { repo.markSceneBeatDone(bookId, beatId, true) } catch (_: Exception) {}
                }
                refreshActiveWorkspace()
                val nextWords = ProseFormatter.countWords(fullNext)
                val lintScore = CoreLint.analyze(fullNext).scorePer1k
                _state.update {
                    val nextSprint = if (it.sprintState.active) {
                        it.sprintState.copy(netWords = (nextWords - it.sprintState.startWordCount).coerceAtLeast(0))
                    } else it.sprintState
                    it.copy(
                        streamState = StreamState.Idle,
                        saveStatus = SaveStatus.SAVED,
                        sprintState = nextSprint,
                        draftLintScore = lintScore,
                        bookStyleSamples = repo.loadBookStyleSamples(bookId),
                        snackbarMessage = if (replace) "已换上这一版，旧版保留在草稿历史中" else "已放入正文末尾（+${ProseFormatter.countWords(content)}字）"
                    )
                }
                val job = _state.value.fullChapterJob
                if (job != null && job.bookId == bookId && job.step == "writing") {
                    val beats = _state.value.workspace?.draft?.sceneBeats.orEmpty()
                    val nextBeat = beats.firstOrNull { !it.done }
                    if (nextBeat == null) {
                        repo.clearChapterJobState(bookId)
                        _state.update { it.copy(fullChapterJob = null, snackbarMessage = "整章场景已全部写完！") }
                    } else {
                        val nextIdx = beats.indexOf(nextBeat)
                        val updatedJob = job.copy(currentSceneIndex = nextIdx, totalScenes = beats.size, interrupted = false)
                        repo.saveChapterJobState(updatedJob)
                        _state.update { it.copy(fullChapterJob = updatedJob) }
                        if (updatedJob.autoContinue) {
                            withContext(Dispatchers.Main) { streamWriteSceneBeat(nextBeat) }
                        }
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "采纳失败：${e.message}") }
            }
        }
    }

    fun adoptSelectionPolish(editedReplacement: String) {
        val bookId = _state.value.activeBookId ?: return
        val ready = _state.value.streamState as? StreamState.Ready ?: return
        if (ready.selectionStart < 0 || ready.selectionEnd <= ready.selectionStart) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.persistCurrentSnapshot(bookId)
                val fullNext = repo.applySelectionReplacement(
                    bookId,
                    ready.selectionStart,
                    ready.selectionEnd,
                    editedReplacement,
                    ready.instruction.ifBlank { "局部润色" }
                )
                val modelUsed = lastTemplatedModelName.ifBlank { _state.value.aiConfig.effectiveFor(3).model }
                val editRatio = if (ready.text.trim() != editedReplacement.trim()) 0.2 else 0.0
                repo.recordAiOutcome("text.polish", modelUsed, adopted = true, editRatio = editRatio)
                undoStack.recordTyping(fullNext, ready.selectionStart + editedReplacement.length, forceNewStep = true)
                repo.markGenerationHandled(ready.requestId)
                refreshActiveWorkspace()
                _state.update {
                    it.copy(
                        streamState = StreamState.Idle,
                        saveStatus = SaveStatus.SAVED,
                        snackbarMessage = "已替换选中段落，随时可撤销或回看历史"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "替换失败：${e.message}") }
            }
        }
    }

    fun adoptNaturalizedDraft(editedBody: String) {
        val bookId = _state.value.activeBookId ?: return
        val ready = _state.value.streamState as? StreamState.Ready ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.replaceWholeDraftText(bookId, editedBody, "采用精修稿前")
                undoStack.recordTyping(editedBody, editedBody.length, forceNewStep = true)
                repo.markGenerationHandled(ready.requestId)
                refreshActiveWorkspace()
                _state.update {
                    it.copy(
                        streamState = StreamState.Idle,
                        saveStatus = SaveStatus.SAVED,
                        snackbarMessage = "已采用精修版本，原稿已备份"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "采纳失败：${e.message}") }
            }
        }
    }

    fun adoptSuggestedTitle(title: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val chapterNum = _state.value.workspace?.draft?.chapterNumber ?: 1
                val formatted = if (title.startsWith("第")) title else "第${chapterNum}章 · $title"
                repo.applyDraftTitle(bookId, formatted)
                refreshActiveWorkspace()
                _state.update { it.copy(streamState = StreamState.Idle, snackbarMessage = "章名已更新为「$formatted」") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "更新章名失败：${e.message}") }
            }
        }
    }

    fun adoptRolledPlan() {
        val bookId = _state.value.activeBookId ?: return
        val ready = _state.value.streamState as? StreamState.Ready ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val count = repo.mergeTemplatedRolledPlan(bookId, ready.text, 3)
                repo.markGenerationHandled(ready.requestId)
                refreshActiveWorkspace()
                _state.update {
                    it.copy(
                        streamState = StreamState.Idle,
                        snackbarMessage = "已合并未来 3 章规划（共 $count 个节点），旧规划已自动备份"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "规划合并失败：${e.message}") }
            }
        }
    }

    /* ---------- Chapter Finish Ceremony & Automatic Memory Wrap-Up ---------- */

    fun finishCurrentChapter() {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.persistCurrentSnapshot(bookId)
                val persistedSegments = repo.loadDraftAiSegments(bookId)
                val effectiveSegments = if (persistedSegments.isNotEmpty()) persistedSegments else chapterAiRawSegments.toList()
                val rawFinish = repo.confirmDraftChapter(bookId)
                val authStats = AuthorshipCalculator.calculate(
                    bookId = bookId,
                    chapterIndex = rawFinish.chapterIndex,
                    aiRawSegments = effectiveSegments,
                    finalChapterText = rawFinish.chapterText
                )
                repo.saveChapterAuthorshipStats(authStats)
                repo.clearDraftAiSegments(bookId)
                chapterAiRawSegments.clear()
                val overlapRatio = repo.checkTextSimilarityAgainstBenchmark(bookId, rawFinish.chapterText)
                val overlapWarning = if (overlapRatio != null && overlapRatio > 0.03) {
                    String.format(java.util.Locale.US, "⚠️ 本章与对标原文 8 字重合度 %.2f%%（超过 3%%），发书前建议调整句式", overlapRatio * 100.0)
                } else null
                val finish = rawFinish.copy(authorshipStats = authStats)
                refreshActiveWorkspace(resetUndo = true)
                _state.update {
                    it.copy(
                        finishState = finish,
                        ngramOverlapRatio = overlapRatio ?: it.ngramOverlapRatio,
                        snackbarMessage = overlapWarning ?: it.snackbarMessage,
                        saveStatus = SaveStatus.SAVED
                    )
                }

                val mode = _state.value.prefs.ledgerConfirmMode
                val chapterNum = finish.chapterIndex + 1
                val shouldAutoExtract = when (mode) {
                    "every_chapter" -> true
                    "every_3_chapters" -> chapterNum % 3 == 0
                    else -> false
                }
                if (shouldAutoExtract && _state.value.aiConfig.isReady) {
                    extractLedgerChangesForChapter(bookId, finish.chapterIndex, finish.chapterTitle)
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "定稿失败：${e.message}") }
            }
        }
    }

    fun triggerManualLedgerExtractForLatestChapter() {
        val bookId = _state.value.activeBookId ?: return
        val chapters = _state.value.workspace?.chapters.orEmpty()
        if (chapters.isEmpty()) {
            showMessage("请先至少定稿一章，再提取本章账本变化")
            return
        }
        val last = chapters.last()
        viewModelScope.launch(Dispatchers.IO) {
            extractLedgerChangesForChapter(bookId, last.index, last.title)
        }
    }

    private fun extractLedgerChangesForChapter(bookId: String, chapterIndex: Int, chapterTitle: String) {
        val branchId = _state.value.ledgerSnapshot.branchId.ifBlank { "main" }
        val chapterNo = chapterIndex + 1
        _state.update {
            it.copy(
                ledgerPendingProposal = LedgerPendingProposal(
                    bookId = bookId,
                    branchId = branchId,
                    chapterIndex = chapterNo,
                    chapterTitle = chapterTitle,
                    loading = true
                )
            )
        }
        try {
            val values = repo.buildLedgerExtractTemplateValues(bookId, chapterIndex)
            val (sys, usr) = repo.corePrompts.render(
                "state.extract",
                mapOf(
                    "input.ledgerSnapshot" to values["input.ledgerSnapshot"].orEmpty(),
                    "input.chapterMeta" to values["input.chapterMeta"].orEmpty(),
                    "input.chapterText" to values["input.chapterText"].orEmpty()
                )
            )
            val outcome = CoreJson.run(
                llm = coreGateway,
                task = CoreTask.EXTRACT,
                system = sys,
                user = usr,
                parser = { obj -> obj },
                schemaHint = "{\"summary\":\"\",\"changes\":[],\"newEntities\":[]}",
                repairPromptProvider = ::repairWithCorePrompts,
                onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } }
            )
            val validatedJson = (outcome as? CoreJsonResult.Ok)?.value
            val rawFallback = (outcome as? CoreJsonResult.Failed)?.raw
            val summaryText = validatedJson?.optString("summary")?.trim().orEmpty()
            if (summaryText.isNotEmpty()) {
                try {
                    repo.saveChapterSummary(bookId, chapterIndex, summaryText.take(ChapterMemory.SUMMARY_LIMIT))
                } catch (_: Exception) {
                }
            }
            if (CoreStyle.shouldGenerateArcSummary(chapterNo)) {
                try {
                    val fromNo = (chapterNo - 9).coerceAtLeast(1)
                    val summaries = repo.loadChapterSummariesRange(bookId, fromNo, chapterNo)
                    if (summaries.isNotBlank()) {
                        val (arcSys, arcUsr) = repo.corePrompts.render(
                            "arc.summary",
                            mapOf(
                                "input.fromNo" to fromNo.toString(),
                                "input.toNo" to chapterNo.toString(),
                                "input.summaries" to summaries
                            )
                        )
                        val arcRes = coreGateway.runWithOptions(
                            task = CoreTask.ARC_SUMMARY,
                            system = arcSys,
                            user = arcUsr,
                            bookId = bookId,
                            taskLabel = "阶段摘要（第${fromNo}-${chapterNo}章）"
                        )
                        if (arcRes.text.isNotBlank()) {
                            repo.saveArcSummary(bookId, fromNo, chapterNo, arcRes.text.trim())
                        }
                    }
                } catch (_: Exception) {
                }
            }
            val proposal = repo.buildLedgerProposalFromJson(
                bookId = bookId,
                chapterIndex = chapterIndex,
                chapterTitle = chapterTitle,
                validatedJson = validatedJson,
                rawFallbackText = rawFallback
            )
            refreshActiveWorkspace()
            _state.update { st ->
                val curFinish = st.finishState
                st.copy(
                    todayUsage = repo.loadTodayUsage(),
                    ledgerPendingProposal = proposal,
                    finishState = curFinish?.copy(
                        extracting = false,
                        extractedSummary = summaryText.ifBlank { curFinish.extractedSummary },
                        extractedFactsAdded = proposal.changes.size + proposal.newEntities.size,
                        extractError = if (validatedJson == null) "账本提取未返回标准 JSON，请查看下方原文" else null
                    )
                )
            }
        } catch (e: Exception) {
            _state.update { st ->
                st.copy(
                    ledgerPendingProposal = LedgerPendingProposal(
                        bookId = bookId,
                        branchId = branchId,
                        chapterIndex = chapterNo,
                        chapterTitle = chapterTitle,
                        loading = false,
                        error = "提取账本变化失败：${e.message}"
                    ),
                    finishState = st.finishState?.copy(extracting = false, extractError = e.message)
                )
            }
        }
    }

    fun toggleLedgerProposalChange(index: Int) {
        _state.update { st ->
            val prop = st.ledgerPendingProposal ?: return@update st
            val next = prop.changes.mapIndexed { idx, item ->
                if (idx == index) item.copy(selected = !item.selected) else item
            }
            st.copy(ledgerPendingProposal = prop.copy(changes = next))
        }
    }

    fun toggleLedgerProposalEntity(index: Int) {
        _state.update { st ->
            val prop = st.ledgerPendingProposal ?: return@update st
            val next = prop.newEntities.mapIndexed { idx, item ->
                if (idx == index) item.copy(selected = !item.selected) else item
            }
            st.copy(ledgerPendingProposal = prop.copy(newEntities = next))
        }
    }

    fun confirmLedgerProposal() {
        val prop = _state.value.ledgerPendingProposal ?: return
        val bookId = prop.bookId
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val chosenEntities = prop.newEntities.filter { it.selected }
                for (ent in chosenEntities) {
                    repo.addLedgerEntity(bookId, ent.type, ent.name, ent.detail, prop.chapterIndex)
                }
                val chosenChanges = prop.changes.filter { it.selected }.map { it.change }
                repo.addLedgerChanges(chosenChanges, replaceChapterAiExtract = true)
                val snap = repo.loadLedgerSnapshot(bookId)
                val issues = repo.auditDraftAgainstLedger(bookId)
                _state.update {
                    it.copy(
                        ledgerPendingProposal = null,
                        ledgerSnapshot = snap,
                        ledgerAuditIssues = issues,
                        snackbarMessage = "已写入 ${chosenChanges.size} 条状态变化、${chosenEntities.size} 个新实体到账本"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "写入账本失败：${e.message}") }
            }
        }
    }

    fun dismissLedgerProposal() {
        _state.update { it.copy(ledgerPendingProposal = null) }
    }

    fun selectLedgerChapterCursor(chapter: Int) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val snap = repo.loadLedgerSnapshot(bookId, upToChapter = chapter)
            _state.update { it.copy(ledgerSnapshot = snap) }
        }
    }

    fun importLegacyToLedger() {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (chars, threads) = repo.importLegacyIntoLedger(bookId)
                val snap = repo.loadLedgerSnapshot(bookId)
                val issues = repo.auditDraftAgainstLedger(bookId)
                _state.update {
                    it.copy(
                        ledgerSnapshot = snap,
                        ledgerAuditIssues = issues,
                        snackbarMessage = "已从旧设定只读导入 $chars 位人物、$threads 条伏笔线索"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "导入账本失败：${e.message}") }
            }
        }
    }

    fun runLedgerLocalAudit() {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val issues = repo.auditDraftAgainstLedger(bookId)
            _state.update {
                it.copy(
                    ledgerAuditIssues = issues,
                    snackbarMessage = if (issues.isEmpty()) "纯代码账本体检通过：未发现设定矛盾" else "发现 ${issues.size} 处疑似设定冲突，已标出"
                )
            }
        }
    }

    fun addLedgerLadder(name: String, levelsCsv: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val levels = levelsCsv.split(",", "，", "→", ">", "、")
                repo.addLedgerLadder(bookId, name, levels)
                val snap = repo.loadLedgerSnapshot(bookId)
                _state.update { it.copy(ledgerSnapshot = snap, snackbarMessage = "已添加等级体系「$name」") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "保存等级体系失败：${e.message}") }
            }
        }
    }

    fun addLedgerEntity(type: LedgerEntityType, name: String, detail: String) {
        val bookId = _state.value.activeBookId ?: return
        val curCh = _state.value.workspace?.draft?.chapterNumber ?: 1
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.addLedgerEntity(bookId, type, name, detail, curCh)
                val snap = repo.loadLedgerSnapshot(bookId)
                _state.update { it.copy(ledgerSnapshot = snap, snackbarMessage = "已添加${type.label}「$name」") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "添加实体失败：${e.message}") }
            }
        }
    }

    fun addManualLedgerChange(
        op: LedgerChangeOp,
        entity: String,
        field: String,
        toValue: String,
        target: String,
        dueChapter: Int?
    ) {
        val bookId = _state.value.activeBookId ?: return
        val branchId = _state.value.ledgerSnapshot.branchId.ifBlank { "main" }
        val curCh = _state.value.workspace?.draft?.chapterNumber ?: 1
        val prefixedEntity = if (entity.contains(":")) entity else {
            val prefix = when (op) {
                LedgerChangeOp.GIVE -> "item"
                LedgerChangeOp.LEARN -> "secret"
                LedgerChangeOp.OPEN, LedgerChangeOp.CLOSE -> "thread"
                else -> "character"
            }
            "$prefix:$entity"
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.addLedgerChanges(
                    listOf(
                        LedgerChange(
                            bookId = bookId,
                            branchId = branchId,
                            chapterIndex = curCh,
                            op = op,
                            entityId = prefixedEntity,
                            field = field,
                            toValue = toValue,
                            targetEntityId = if (target.isNotBlank()) "character:$target" else "",
                            dueChapter = dueChapter,
                            source = "manual"
                        )
                    )
                )
                val snap = repo.loadLedgerSnapshot(bookId)
                val issues = repo.auditDraftAgainstLedger(bookId)
                _state.update {
                    it.copy(
                        ledgerSnapshot = snap,
                        ledgerAuditIssues = issues,
                        snackbarMessage = "已记录到第 $curCh 章账本"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "记录失败：${e.message}") }
            }
        }
    }

    fun runFinishMemoryWrapUp() {
        val bookId = _state.value.activeBookId ?: return
        val finish = _state.value.finishState ?: return
        if (finish.extracting) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(finishState = finish.copy(extractError = "尚未配置 AI 模型，可在设置中配置后一键提取")) }
            return
        }
        _state.update { it.copy(finishState = finish.copy(extracting = true, extractError = null)) }
        viewModelScope.launch(Dispatchers.IO) {
            extractLedgerChangesForChapter(bookId, finish.chapterIndex, finish.chapterTitle)
        }
    }

    fun startNextChapterFromFinish() {
        val bookId = _state.value.activeBookId ?: return
        val finish = _state.value.finishState
        viewModelScope.launch(Dispatchers.IO) {
            if (finish?.nextPlannedNodeId != null) {
                try {
                    repo.applyPlanNodeToDraft(bookId, finish.nextPlannedNodeId)
                } catch (_: Exception) {
                }
            }
            refreshActiveWorkspace(resetUndo = true)
            _state.update { it.copy(finishState = null, screen = AppScreen.EDITOR) }
        }
    }

    fun dismissFinishSheet() {
        _state.update { it.copy(finishState = null) }
    }

    fun editConfirmedChapter(chapterIndex: Int, title: String, text: String, instruction: String, delete: Boolean = false) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val note = repo.editConfirmedChapter(bookId, chapterIndex, title, text, instruction, delete)
                refreshActiveWorkspace(resetUndo = true)
                _state.update {
                    it.copy(
                        screen = if (delete) AppScreen.EDITOR else it.screen,
                        snackbarMessage = note
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "修改章节失败：${e.message}") }
            }
        }
    }

    /* ---------- World, Characters, Outline, Memory, Style & Branches ---------- */

    fun saveCharacter(
        existingId: String?,
        name: String,
        details: String,
        voice: String,
        aliases: String,
        faction: String,
        powerTier: String,
        powerRank: Int?,
        relations: String,
        status: String,
        enabled: Boolean
    ) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.upsertCharacter(bookId, existingId, name, details, voice, aliases, faction, powerTier, powerRank, relations, status, enabled)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "人物卡「$name」已保存") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "保存失败：${e.message}") }
            }
        }
    }

    fun saveWorldRule(existingId: String?, kind: String, name: String, details: String, enabled: Boolean) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.upsertWorldRule(bookId, existingId, kind, name, details, enabled)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "设定「$name」已保存") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "保存失败：${e.message}") }
            }
        }
    }

    fun toggleKnowledge(entryId: String, enabled: Boolean) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.toggleKnowledgeEnabled(bookId, entryId, enabled)
                refreshActiveWorkspace()
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = e.message) }
            }
        }
    }

    fun deleteKnowledge(entryId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.deleteKnowledge(bookId, entryId)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "已删除该设定（已自动备份）") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "删除失败：${e.message}") }
            }
        }
    }

    fun savePlanNode(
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
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.upsertPlanNode(bookId, existingId, parentId, kind, title, goal, details, pov, place, hook, avoid, chapterNumber, targetWords)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "规划「$title」已保存") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "保存规划失败：${e.message}") }
            }
        }
    }

    fun deletePlanNode(nodeId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.deletePlanNode(bookId, nodeId)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "规划节点已删除") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "删除失败：${e.message}") }
            }
        }
    }

    fun applyPlanNodeToDraft(nodeId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.applyPlanNodeToDraft(bookId, nodeId)
                refreshActiveWorkspace()
                _state.update { it.copy(screen = AppScreen.EDITOR, snackbarMessage = "章节细纲已填入当前草稿") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "填入失败：${e.message}") }
            }
        }
    }

    fun addManualFact(kind: String, name: String, details: String, location: String, status: String, payoff: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.addManualStoryFact(bookId, kind, name, details, location, status, payoff)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "已记录到故事记忆库") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "添加失败：${e.message}") }
            }
        }
    }

    fun adoptFact(factId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.adoptPendingFact(bookId, factId)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "已确认写入正史记忆") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "采纳失败：${e.message}") }
            }
        }
    }

    fun adoptAllPendingFacts() {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.adoptAllPendingFacts(bookId)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "已批量确认全部有效候选记忆") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "批量采纳失败：${e.message}") }
            }
        }
    }

    fun deleteFact(factId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.deleteStoryFact(bookId, factId)
                refreshActiveWorkspace()
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "删除失败：${e.message}") }
            }
        }
    }

    fun updateStyleAndPen(defaultStyle: String, note: String, languageScale: String, penLevel: String, genre: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.updateStyleAndPen(bookId, defaultStyle, note, languageScale, penLevel, genre)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "笔法与文风配置已更新，下次生成立即生效") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "更新失败：${e.message}") }
            }
        }
    }

    fun updateBookIntentAndOutline(intent: String, outline: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.updateBookIntentAndOutline(bookId, intent, outline)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "故事想法与总纲已保存") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "保存失败：${e.message}") }
            }
        }
    }

    fun switchBranch(branchId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.persistCurrentSnapshot(bookId)
                repo.switchBranch(bookId, branchId)
                refreshActiveWorkspace(resetUndo = true)
                _state.update { it.copy(snackbarMessage = "已切换剧情分支") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "切换失败：${e.message}") }
            }
        }
    }

    fun promoteBranch(branchId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.promoteBranch(bookId, branchId)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = "已设为正史主线") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = e.message) }
            }
        }
    }

    fun pruneOrRestoreBranch(branchId: String, prune: Boolean) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (prune) repo.pruneBranch(bookId, branchId) else repo.restoreBranch(bookId, branchId)
                refreshActiveWorkspace()
                _state.update { it.copy(snackbarMessage = if (prune) "分支已归档剪枝" else "分支已恢复") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = e.message) }
            }
        }
    }

    fun restoreBookCheckpoint(checkpointId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.restoreBookCheckpoint(bookId, checkpointId)
                refreshActiveWorkspace(resetUndo = true)
                _state.update { it.copy(snackbarMessage = "已恢复至该历史备份，恢复前版本已留档") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "恢复失败：${e.message}") }
            }
        }
    }

    /* ---------- Inbox, Backup, Import & Export ---------- */

    fun refreshInboxAndRuns() {
        viewModelScope.launch(Dispatchers.IO) {
            val inbox = repo.listGenerationInbox()
            val runs = repo.listRequestRuns()
            _state.update { it.copy(inboxItems = inbox, requestRuns = runs) }
        }
    }

    /* ---------- Phase 4: Stockpile, Benchmark, Metrics & Adoption ---------- */

    fun toggleChapterPublished(chapterIndex: Int, published: Boolean) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repo.setChapterPublished(bookId, chapterIndex, published)
            val pubMap = repo.loadPublishedChapters(bookId)
            val stockpile = repo.loadStockpileStats(bookId)
            _state.update {
                it.copy(
                    publishedChapters = pubMap,
                    stockpileStats = stockpile,
                    snackbarMessage = if (published) "第${chapterIndex + 1}章已标记为「已发布」" else "已取消发布标记"
                )
            }
        }
    }

    fun savePlatformConfig(cfg: PlatformConfig) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.savePlatformConfig(cfg)
            val bookId = _state.value.activeBookId
            val stockpile = bookId?.let { repo.loadStockpileStats(it) } ?: _state.value.stockpileStats
            _state.update {
                it.copy(
                    platformConfig = cfg,
                    stockpileStats = stockpile,
                    snackbarMessage = "平台参数「${cfg.modeName}」已保存"
                )
            }
        }
    }

    fun analyzeBenchmarkBook(label: String, sampleText: String, retainSource: Boolean) {
        val bookId = _state.value.activeBookId ?: return
        if (_state.value.benchmarkLoading) return
        _state.update { it.copy(benchmarkLoading = true, benchmarkError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            var currentPrepared: MoyeRepository.PreparedAiCall? = null
            try {
                val values = mapOf(
                    "benchmark.label" to label,
                    "input.sampleChapters" to sampleText.take(18000)
                )
                val router = ModelRouter(cooldowns = repo.cooldownTracker, usageCounter = repo.usageCounter)
                val runner = AiTaskRunner(router, repo.promptTemplates)
                val taskRes = runner.run(
                    spec = AiTaskCatalog.BENCHMARK_BEATS,
                    candidates = repo.candidatesForRole(4),
                    autoSwitch = _state.value.prefs.autoSwitchModel,
                    templateValues = values,
                    prepareAttempt = { ep, sysPrompt, usrPrompt, outLimit ->
                        val prep = repo.prepareTemplatedAiCall(
                            bookId = bookId,
                            roleIndex = 4,
                            taskLabel = "对标书拆节奏表",
                            systemPrompt = sysPrompt,
                            userPrompt = usrPrompt,
                            outputLimit = outLimit,
                            endpoint = ep
                        )
                        currentPrepared = prep
                        PreparedAttemptPrompt(prep.systemPrompt, prep.userPrompt, prep.outputLimit)
                    },
                    onAttemptFinish = { _, res, err ->
                        currentPrepared?.let { repo.finishAiCall(it, res, err) }
                        currentPrepared = null
                    },
                    onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } },
                    onDelta = { _, _ -> }
                )
                val rows = BenchmarkAnalyzer.parseBeatsJson(taskRes.validatedJson, taskRes.rawText)
                if (rows.isEmpty()) {
                    val rawPreview = taskRes.rawText.trim().take(320)
                    val errDetail = if (rawPreview.isNotEmpty()) {
                        "未能解析出章节节奏表，请重试。\n原始返回：$rawPreview"
                    } else {
                        "未能解析出章节节奏表，请重试或补充章节标记"
                    }
                    _state.update {
                        it.copy(
                            benchmarkLoading = false,
                            todayUsage = repo.loadTodayUsage(),
                            benchmarkError = errDetail
                        )
                    }
                } else {
                    val saved = repo.saveBenchmarkAnalysis(bookId, label, rows, retainSource, sampleText)
                    _state.update {
                        it.copy(
                            benchmarkLoading = false,
                            benchmarkSummary = saved,
                            benchmarkError = null,
                            ngramOverlapRatio = null,
                            todayUsage = repo.loadTodayUsage(),
                            snackbarMessage = if (retainSource) "节奏表已生成（已保留原文供防撞句检查）" else "节奏表已生成，对标原文已自动删除"
                        )
                    }
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        benchmarkLoading = false,
                        todayUsage = repo.loadTodayUsage(),
                        benchmarkError = "拆书失败：${e.message}"
                    )
                }
            }
        }
    }

    fun mapBenchmarkToOutline(directionHint: String) {
        val bookId = _state.value.activeBookId ?: return
        val summary = _state.value.benchmarkSummary
        if (summary.rows.isEmpty()) return
        if (_state.value.benchmarkLoading) return
        _state.update { it.copy(benchmarkLoading = true, benchmarkError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            var currentPrepared: MoyeRepository.PreparedAiCall? = null
            try {
                val rhythmTable = buildString {
                    append(summary.summaryStats).append("\n")
                    summary.rows.forEach { r ->
                        append("第${r.chapter}章 [${r.function}] 张力${r.tension}：${r.beats.joinToString("->")}；钩子：${r.hook}\n")
                    }
                }
                val values = repo.buildBenchmarkMapTemplateValues(bookId, rhythmTable, directionHint)
                val router = ModelRouter(cooldowns = repo.cooldownTracker, usageCounter = repo.usageCounter)
                val runner = AiTaskRunner(router, repo.promptTemplates)
                val taskRes = runner.run(
                    spec = AiTaskCatalog.BENCHMARK_MAP,
                    candidates = repo.candidatesForRole(1),
                    autoSwitch = _state.value.prefs.autoSwitchModel,
                    templateValues = values,
                    prepareAttempt = { ep, sysPrompt, usrPrompt, outLimit ->
                        val prep = repo.prepareTemplatedAiCall(
                            bookId = bookId,
                            roleIndex = 1,
                            taskLabel = "对标节奏映射为细纲",
                            systemPrompt = sysPrompt,
                            userPrompt = usrPrompt,
                            outputLimit = outLimit,
                            endpoint = ep
                        )
                        currentPrepared = prep
                        PreparedAttemptPrompt(prep.systemPrompt, prep.userPrompt, prep.outputLimit)
                    },
                    onAttemptFinish = { _, res, err ->
                        currentPrepared?.let { repo.finishAiCall(it, res, err) }
                        currentPrepared = null
                    },
                    onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } },
                    onDelta = { _, _ -> }
                )
                val rawJson = taskRes.validatedJson?.toString() ?: taskRes.rawText
                val count = repo.mergeTemplatedRolledPlan(
                    bookId = bookId,
                    rawOrJsonText = rawJson,
                    count = summary.rows.size.coerceIn(1, 30),
                    adaptiveCount = true
                )
                refreshActiveWorkspace()
                _state.update {
                    it.copy(
                        benchmarkLoading = false,
                        todayUsage = repo.loadTodayUsage(),
                        snackbarMessage = "已按对标节奏生成 $count 章原创细纲骨架并写入「总纲与细纲」"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        benchmarkLoading = false,
                        todayUsage = repo.loadTodayUsage(),
                        benchmarkError = "映射细纲失败：${e.message}"
                    )
                }
            }
        }
    }

    fun checkDraftSimilarity() {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val ratio = repo.checkDraftSimilarityAgainstBenchmark(bookId)
            _state.update {
                it.copy(
                    ngramOverlapRatio = ratio,
                    snackbarMessage = if (ratio == null) "当前未保留对标原文（已合规删除）" else "本地 8 字防撞句检查完成"
                )
            }
        }
    }

    fun analyzeMarketTopics(rankListText: String) {
        if (_state.value.marketLoading) return
        _state.update { it.copy(marketLoading = true, marketError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            var currentPrepared: MoyeRepository.PreparedAiCall? = null
            try {
                val values = mapOf("input.rankList" to rankListText.take(12000))
                val router = ModelRouter(cooldowns = repo.cooldownTracker, usageCounter = repo.usageCounter)
                val runner = AiTaskRunner(router, repo.promptTemplates)
                val taskRes = runner.run(
                    spec = AiTaskCatalog.MARKET_TOPICS,
                    candidates = repo.candidatesForRole(0),
                    autoSwitch = _state.value.prefs.autoSwitchModel,
                    templateValues = values,
                    prepareAttempt = { ep, sysPrompt, usrPrompt, outLimit ->
                        val prep = repo.prepareTemplatedAiCall(
                            bookId = _state.value.activeBookId,
                            roleIndex = 0,
                            taskLabel = "榜单选题归纳",
                            systemPrompt = sysPrompt,
                            userPrompt = usrPrompt,
                            outputLimit = outLimit,
                            endpoint = ep
                        )
                        currentPrepared = prep
                        PreparedAttemptPrompt(prep.systemPrompt, prep.userPrompt, prep.outputLimit)
                    },
                    onAttemptFinish = { _, res, err ->
                        currentPrepared?.let { repo.finishAiCall(it, res, err) }
                        currentPrepared = null
                    },
                    onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } },
                    onDelta = { _, _ -> }
                )
                val topics = MarketTopicParser.parse(taskRes.validatedJson, taskRes.rawText)
                val rawTopicFallback = if (topics.isEmpty() && taskRes.rawText.isNotBlank()) {
                    "\n原始返回：${taskRes.rawText.trim().take(320)}"
                } else ""
                _state.update {
                    it.copy(
                        marketLoading = false,
                        marketTopics = topics,
                        marketError = if (topics.isEmpty()) "未归纳出选题卡片，请补充更完整的书名与简介$rawTopicFallback" else null,
                        todayUsage = repo.loadTodayUsage()
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        marketLoading = false,
                        todayUsage = repo.loadTodayUsage(),
                        marketError = "榜单分析失败：${e.message}"
                    )
                }
            }
        }
    }

    fun applyMarketTopicToBook(card: MarketTopicCard) {
        val bookId = _state.value.activeBookId ?: return
        val outline = _state.value.workspace?.outlineText.orEmpty()
        updateBookIntentAndOutline("【${card.genre}】${card.pitch}", outline)
        showMessage("已将选题卖点填入本书核心想法")
    }

    fun importMetricsPaste(pastedRaw: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val rows = repo.saveMetricsPaste(bookId, pastedRaw)
                val diag = RetentionAnalyzer.analyze(rows)
                _state.update {
                    it.copy(
                        metricsRows = rows,
                        retentionDiagnosis = diag,
                        snackbarMessage = "已录入 ${rows.size} 章后台数据并更新留存曲线"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "录入失败：${e.message}") }
            }
        }
    }

    fun runAiDataDiagnose() {
        val bookId = _state.value.activeBookId ?: return
        if (_state.value.dataDiagnoseLoading) return
        val diag = _state.value.retentionDiagnosis
        _state.update { it.copy(dataDiagnoseLoading = true) }
        viewModelScope.launch(Dispatchers.IO) {
            var currentPrepared: MoyeRepository.PreparedAiCall? = null
            try {
                val values = repo.buildDataDiagnoseTemplateValues(bookId, diag)
                val router = ModelRouter(cooldowns = repo.cooldownTracker, usageCounter = repo.usageCounter)
                val runner = AiTaskRunner(router, repo.promptTemplates)
                val taskRes = runner.run(
                    spec = AiTaskCatalog.DATA_DIAGNOSE,
                    candidates = repo.candidatesForRole(4),
                    autoSwitch = _state.value.prefs.autoSwitchModel,
                    templateValues = values,
                    prepareAttempt = { ep, sysPrompt, usrPrompt, outLimit ->
                        val prep = repo.prepareTemplatedAiCall(
                            bookId = bookId,
                            roleIndex = 4,
                            taskLabel = "读者留存与流失诊断",
                            systemPrompt = sysPrompt,
                            userPrompt = usrPrompt,
                            outputLimit = outLimit,
                            endpoint = ep
                        )
                        currentPrepared = prep
                        PreparedAttemptPrompt(prep.systemPrompt, prep.userPrompt, prep.outputLimit)
                    },
                    onAttemptFinish = { _, res, err ->
                        currentPrepared?.let { repo.finishAiCall(it, res, err) }
                        currentPrepared = null
                    },
                    onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } },
                    onDelta = { _, _ -> }
                )
                _state.update {
                    it.copy(
                        dataDiagnoseLoading = false,
                        dataDiagnoseReport = taskRes.rawText.trim(),
                        todayUsage = repo.loadTodayUsage()
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        dataDiagnoseLoading = false,
                        todayUsage = repo.loadTodayUsage(),
                        snackbarMessage = "AI 数据诊断失败：${e.message}"
                    )
                }
            }
        }
    }

    fun acceptModelAdoptionSuggestion(suggestion: ModelAdoptionSuggestion) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.promoteModelInRoleRoute(suggestion.taskId, suggestion.betterModel)
            val refreshed = repo.loadModelAdoptionSuggestions()
            _state.update {
                it.copy(
                    adoptionSuggestions = refreshed,
                    snackbarMessage = "已将「${suggestion.betterModel}」调整为该任务的首选模型"
                )
            }
        }
    }

    fun setModelDailyLimit(model: String, limit: Int?) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.setModelDailyLimit(model, limit)
            val usage = repo.loadTodayUsage()
            _state.update {
                it.copy(
                    todayUsage = usage,
                    snackbarMessage = if (limit == null || limit <= 0) "已取消 $model 的每日提醒上限" else "已设置 $model 每日上限 $limit 次"
                )
            }
        }
    }

    fun importPromptPackJson(rawJson: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val count = repo.importPromptPackJson(rawJson)
                val status = repo.loadPromptPackStatus()
                _state.update {
                    it.copy(
                        promptPackStatus = status,
                        snackbarMessage = "已成功导入并启用 $count 个提示词模板覆盖"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "提示词包校验失败：${e.message}") }
            }
        }
    }

    fun resetPromptTemplate(templateId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.resetPromptTemplate(templateId)
            val status = repo.loadPromptPackStatus()
            _state.update {
                it.copy(
                    promptPackStatus = status,
                    snackbarMessage = "模板「$templateId」已恢复默认"
                )
            }
        }
    }

    fun resetAllPromptOverrides() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.resetAllPromptOverrides()
            val status = repo.loadPromptPackStatus()
            _state.update {
                it.copy(
                    promptPackStatus = status,
                    snackbarMessage = "全部提示词模板已恢复为内置默认版"
                )
            }
        }
    }

    fun refreshSettings() {
        viewModelScope.launch(Dispatchers.IO) {
            val aiConfig = repo.loadAiTeamConfig()
            val extBackup = repo.loadExternalBackupState()
            val runs = repo.listRequestRuns()
            val inbox = repo.listGenerationInbox()
            val books = repo.listBooks()
            val usage = repo.loadTodayUsage()
            val promptPack = repo.loadPromptPackStatus()
            val adoptions = repo.loadModelAdoptionSuggestions()
            _state.update {
                it.copy(
                    aiConfig = aiConfig,
                    externalBackup = extBackup,
                    requestRuns = runs,
                    inboxItems = inbox,
                    books = books,
                    todayUsage = usage,
                    promptPackStatus = promptPack,
                    adoptionSuggestions = adoptions
                )
            }
        }
    }

    fun loadGenerationContent(requestId: String, onLoaded: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = try { repo.readGenerationContent(requestId) } catch (e: Exception) { "读取失败：${e.message}" }
            withContext(Dispatchers.Main) { onLoaded(text) }
        }
    }

    fun markInboxHandled(requestId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.markGenerationHandled(requestId)
            refreshInboxAndRuns()
        }
    }

    fun deleteInboxItem(requestId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repo.deleteGenerationResult(requestId)
            refreshInboxAndRuns()
            _state.update { it.copy(snackbarMessage = "已删除该候选结果（不影响已采纳正文）") }
        }
    }

    fun onBackupDirectoryPicked(uri: Uri, flags: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.selectBackupDirectory(uri, flags)
                _state.update {
                    it.copy(
                        externalBackup = repo.loadExternalBackupState(),
                        snackbarMessage = "已授权备份目录，现在可随时手动备份或开启自动周期备份"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "授权目录失败：${e.message}") }
            }
        }
    }

    fun setExternalBackupEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.setExternalBackupEnabled(enabled)
                _state.update { it.copy(externalBackup = repo.loadExternalBackupState()) }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = e.message) }
            }
        }
    }

    fun runExternalBackupNow() {
        if (_state.value.busyBackup) return
        _state.update { it.copy(busyBackup = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val res = repo.runExternalBackupNow()
                _state.update {
                    it.copy(
                        busyBackup = false,
                        externalBackup = repo.loadExternalBackupState(),
                        snackbarMessage = "外部备份成功并通过哈希回读校验：${res.fileName}"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        busyBackup = false,
                        externalBackup = repo.loadExternalBackupState(),
                        snackbarMessage = "外部备份失败：${e.message}"
                    )
                }
            }
        }
    }

    fun prepareExportBook(bookId: String, markdown: Boolean, onReady: (String, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.persistCurrentSnapshot(bookId)
                val (name, content) = repo.exportBookText(bookId, markdown)
                pendingExportPayload = name to content
                val mime = if (markdown) "text/markdown" else "text/plain"
                withContext(Dispatchers.Main) { onReady(name, mime) }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "导出准备失败：${e.message}") }
            }
        }
    }

    fun prepareExportFullBackup(onReady: (String, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _state.value.activeBookId?.let { repo.persistCurrentSnapshot(it) }
                val json = repo.exportFullBackupJson()
                val name = "moye-backup-${System.currentTimeMillis() / 1000}.json"
                pendingExportPayload = name to json
                withContext(Dispatchers.Main) { onReady(name, "application/json") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "准备整库备份失败：${e.message}") }
            }
        }
    }

    fun completeExportToUri(uri: Uri) {
        val payload = pendingExportPayload ?: return
        pendingExportPayload = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.writeUriText(uri, payload.second)
                _state.update { it.copy(snackbarMessage = "已成功导出：${payload.first}") }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "写入导出文件失败：${e.message}") }
            }
        }
    }

    fun previewRestoreFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val staged = repo.previewRestoreBackup(uri)
                pendingRestoreJson = staged.root
                pendingLedgerRestoreJson = staged.ledgerBackup
                _state.update { it.copy(pendingRestorePreview = staged.counts.books to staged.counts.chapters) }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "备份文件校验失败：${e.message}") }
            }
        }
    }

    fun confirmRestoreBackup() {
        val json = pendingRestoreJson ?: return
        val ledgerJson = pendingLedgerRestoreJson
        pendingRestoreJson = null
        pendingLedgerRestoreJson = null
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repo.commitRestoreBackup(json, ledgerJson)
                val books = repo.listBooks()
                val firstId = books.firstOrNull()?.id
                val ws = firstId?.let { repo.loadWorkspace(it) }
                val ledgerSnap = firstId?.let { repo.loadLedgerSnapshot(it) } ?: LedgerSnapshot()
                val pipeline = firstId?.let { repo.loadBookPipelineState(it) } ?: BookPipelineState()
                val pubMap = firstId?.let { repo.loadPublishedChapters(it) } ?: emptyMap()
                val stockpile = firstId?.let { repo.loadStockpileStats(it) } ?: StockpileStats()
                val (benchSum, _) = firstId?.let { repo.loadBenchmarkRhythm(it) } ?: (BenchmarkRhythmSummary() to "")
                val metrics = firstId?.let { repo.loadChapterMetrics(it) } ?: emptyList()
                val ledgerNote = if (ledgerJson != null) "（含故事状态账本与变现数据）" else ""
                _state.update {
                    it.copy(
                        books = books,
                        activeBookId = firstId,
                        workspace = ws,
                        ledgerSnapshot = ledgerSnap,
                        pipelineState = pipeline,
                        publishedChapters = pubMap,
                        stockpileStats = stockpile,
                        benchmarkSummary = benchSum,
                        metricsRows = metrics,
                        retentionDiagnosis = RetentionAnalyzer.analyze(metrics),
                        adoptionSuggestions = repo.loadModelAdoptionSuggestions(),
                        pendingRestorePreview = null,
                        readOnlyMode = false,
                        screen = AppScreen.SHELF,
                        snackbarMessage = "整库恢复成功$ledgerNote！恢复前原库已自动留存救援副本"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(pendingRestorePreview = null, snackbarMessage = "恢复失败，原数据完好：${e.message}") }
            }
        }
    }

    fun cancelRestorePreview() {
        pendingRestoreJson = null
        pendingLedgerRestoreJson = null
        _state.update { it.copy(pendingRestorePreview = null) }
    }

    fun previewImportManuscript(uri: Uri, title: String, encoding: ImportEncoding = ImportEncoding.AUTO, split: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val preview = repo.previewManuscriptImport(uri, title, encoding, split)
                _state.update { it.copy(importPreview = preview) }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "旧稿解析失败（可尝试切换编码为 GB18030）：${e.message}") }
            }
        }
    }

    fun updateImportOptions(title: String, encoding: ImportEncoding, split: Boolean) {
        val current = _state.value.importPreview ?: return
        previewImportManuscript(Uri.parse(current.uriString), title, encoding, split)
    }

    fun confirmImportManuscript(title: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val (id, chapterCount) = repo.commitStagedManuscriptImport(title)
                val books = repo.listBooks()
                val ws = repo.loadWorkspace(id)
                _state.update {
                    it.copy(
                        books = books,
                        activeBookId = id,
                        workspace = ws,
                        importPreview = null,
                        screen = AppScreen.EDITOR,
                        snackbarMessage = "已成功导入《$title》（共 $chapterCount 章）"
                    )
                }
            } catch (e: Exception) {
                _state.update { it.copy(snackbarMessage = "导入写入失败：${e.message}") }
            }
        }
    }

    fun cancelImportPreview() {
        repo.clearStagedImport()
        _state.update { it.copy(importPreview = null) }
    }

    /* ---------- Full-App Co-Create Chat Room (v1.7.0) ---------- */

    private data class CoCreateTargetMeta(
        val charExistingId: String? = null,
        val charStatus: String = "alive",
        val charEnabled: Boolean = true,
        val ruleExistingId: String? = null,
        val ruleKind: String = "static",
        val ruleEnabled: Boolean = true,
        val planExistingId: String? = null,
        val planParentId: String = "",
        val planKind: String = "chapter",
        val planChapterNumber: Int? = null,
        val planTargetWords: Int = 2600,
        val starterGenre: String = "",
        val starterVibe: String = "",
        val ideaRaw: String = "",
        val ideaGenre: String = "",
        val ideaVibe: String = "",
        val slotGenre: String = ""
    )

    private fun buildActiveBookContextSummary(): String {
        val ws = _state.value.workspace ?: return ""
        return buildString {
            appendLine("书名：《${ws.summary.title}》｜题材：${ws.summary.genre.ifBlank { "未指定" }}")
            if (ws.summary.intent.isNotBlank()) appendLine("核心卖点：${ws.summary.intent.take(260)}")
            if (ws.outlineText.isNotBlank()) appendLine("总纲摘要：${ws.outlineText.take(600)}")
            if (ws.characters.isNotEmpty()) {
                appendLine("已有人物：" + ws.characters.take(8).joinToString("；") { "${it.name}(${it.faction.ifBlank { "角色" }})" })
            }
            if (ws.worldRules.isNotEmpty()) {
                appendLine("已有世界规则：" + ws.worldRules.take(6).joinToString("；") { "${it.name}：${it.details.take(80)}" })
            }
        }.trim()
    }

    private fun openCoCreateSession(session: CoCreateSessionContext, meta: CoCreateTargetMeta) {
        activeCoCreateJob?.cancel()
        activeCoCreateRouter?.cancel()
        pendingCoCreateMeta = meta
        val history = coCreateStore.load(session.sessionKey)
        _state.update {
            it.copy(
                coCreate = CoCreateUiState(
                    session = session,
                    messages = history,
                    selectedRoleIndex = session.scope.defaultRoleIndex
                )
            )
        }
        goTo(AppScreen.CO_CREATE)
    }

    fun openCoCreateStarterPackNew(genre: String, vibe: String) {
        val g = genre.ifBlank { "随机题材" }
        val session = CoCreateSessionContext(
            sessionKey = "starter_pack_new_${g}",
            scope = CoCreateScope.STARTER_PACK_NEW,
            anchorTitle = "全新「$g」开局包共创",
            anchorSummary = "题材意向：$g｜氛围偏好：${vibe.ifBlank { "自由发挥" }}",
            snapshotJson = "",
            fallbackGenre = if (g == "随机题材") "" else g,
            returnScreen = AppScreen.SHELF
        )
        openCoCreateSession(session, CoCreateTargetMeta(starterGenre = g, starterVibe = vibe))
    }

    fun openCoCreateStarterPackRefine(pack: GeneratedStarterPack, customTitle: String, customIdea: String) {
        val snap = runCatching {
            val obj = JSONObject(pack.rawJson)
            if (customTitle.isNotBlank()) obj.put("title", customTitle.trim())
            if (customIdea.isNotBlank()) obj.put("idea", customIdea.trim())
            obj.toString(2)
        }.getOrDefault(pack.rawJson)
        val title = customTitle.trim().ifBlank { pack.title }
        val session = CoCreateSessionContext(
            sessionKey = "starter_pack_refine_${title.take(24)}",
            scope = CoCreateScope.STARTER_PACK_REFINE,
            anchorTitle = title,
            anchorSummary = "题材：${pack.genre}\n卖点：${customIdea.ifBlank { pack.idea }}\n\n${pack.preview}",
            snapshotJson = snap,
            fallbackGenre = pack.genre,
            returnScreen = AppScreen.SHELF
        )
        openCoCreateSession(session, CoCreateTargetMeta(starterGenre = pack.genre))
    }

    fun openCoCreateIdeaProposals(rawIdea: String, genre: String, vibe: String, proposals: List<IdeaProposal>) {
        val snap = CoCreateEngine.snapshotIdeaProposals(rawIdea, proposals)
        val summary = buildString {
            appendLine("题材：$genre｜氛围：$vibe")
            if (rawIdea.isNotBlank()) appendLine("当前想法：$rawIdea")
            proposals.forEachIndexed { i, p ->
                appendLine("${i + 1}. 《${p.title}》(${p.tag})：${p.idea.take(80)}")
            }
        }.trim()
        val session = CoCreateSessionContext(
            sessionKey = "idea_proposals_${genre}",
            scope = CoCreateScope.IDEA_PROPOSALS,
            anchorTitle = "灵感起笔 · $genre",
            anchorSummary = summary,
            snapshotJson = snap,
            fallbackGenre = genre,
            returnScreen = AppScreen.SHELF
        )
        openCoCreateSession(session, CoCreateTargetMeta(ideaRaw = rawIdea, ideaGenre = genre, ideaVibe = vibe))
    }

    fun openCoCreateSlotMachine(genre: String, roll: SlotMachineRoll) {
        val snap = CoCreateEngine.snapshotSlotMachine(roll)
        val summary = "背景：${roll.setting}\n主角：${roll.protagonist}\n金手指/困境：${roll.hook}\n开局变故：${roll.incident}" +
            if (roll.suggestedTitle.isNotBlank()) "\n建议书名：《${roll.suggestedTitle}》" else ""
        val session = CoCreateSessionContext(
            sessionKey = "slot_machine_${genre}",
            scope = CoCreateScope.SLOT_MACHINE,
            anchorTitle = "脑洞老虎机 · $genre",
            anchorSummary = summary,
            snapshotJson = snap,
            fallbackGenre = genre,
            returnScreen = AppScreen.SHELF
        )
        openCoCreateSession(session, CoCreateTargetMeta(slotGenre = genre))
    }

    fun openCoCreateCharacter(
        existing: CharacterModel?,
        draftName: String,
        draftFaction: String,
        draftVoice: String,
        draftDetails: String,
        draftRelations: String,
        draftAliases: String,
        draftTier: String,
        draftRank: Int?,
        draftStatus: String,
        draftEnabled: Boolean,
        focusField: String = ""
    ) {
        val bookId = _state.value.activeBookId ?: "nobook"
        val charModel = CharacterModel(
            id = existing?.id.orEmpty(),
            name = draftName.trim().ifBlank { existing?.name.orEmpty().ifBlank { "未命名人物" } },
            details = draftDetails.trim(),
            voice = draftVoice.trim(),
            aliases = draftAliases.split("、", ",", "，").map { it.trim() }.filter { it.isNotEmpty() },
            faction = draftFaction.trim(),
            powerTier = draftTier.trim(),
            powerRank = draftRank,
            relations = draftRelations.trim(),
            dynamicStatus = draftStatus,
            enabled = draftEnabled,
            staleReason = existing?.staleReason.orEmpty(),
            updatedAt = existing?.updatedAt.orEmpty()
        )
        val summary = buildString {
            appendLine("${charModel.name}（${charModel.faction.ifBlank { "身份待定" }}）")
            if (charModel.voice.isNotBlank()) appendLine("口吻：${charModel.voice}")
            if (charModel.details.isNotBlank()) appendLine("设定：${charModel.details.take(260)}")
            if (charModel.relations.isNotBlank()) appendLine("关系：${charModel.relations}")
        }.trim()
        val keySuffix = existing?.id?.ifBlank { null } ?: "new_${charModel.name}"
        val session = CoCreateSessionContext(
            sessionKey = "book_${bookId}_char_$keySuffix",
            scope = CoCreateScope.CHARACTER,
            anchorTitle = charModel.name,
            anchorSummary = summary,
            focusField = focusField,
            bookContext = buildActiveBookContextSummary(),
            snapshotJson = CoCreateEngine.snapshotCharacter(charModel),
            targetId = existing?.id.orEmpty(),
            returnScreen = AppScreen.STUDIO
        )
        openCoCreateSession(
            session,
            CoCreateTargetMeta(
                charExistingId = existing?.id,
                charStatus = draftStatus,
                charEnabled = draftEnabled
            )
        )
    }

    fun openCoCreateWorldRule(
        existing: WorldRuleModel?,
        kind: String,
        draftName: String,
        draftDetails: String,
        draftEnabled: Boolean,
        focusField: String = ""
    ) {
        val bookId = _state.value.activeBookId ?: "nobook"
        val ruleModel = WorldRuleModel(
            id = existing?.id.orEmpty(),
            kind = kind,
            name = draftName.trim().ifBlank { existing?.name.orEmpty().ifBlank { "未命名规则" } },
            details = draftDetails.trim(),
            enabled = draftEnabled,
            staleReason = existing?.staleReason.orEmpty(),
            updatedAt = existing?.updatedAt.orEmpty()
        )
        val keySuffix = existing?.id?.ifBlank { null } ?: "new_${ruleModel.name}"
        val session = CoCreateSessionContext(
            sessionKey = "book_${bookId}_rule_$keySuffix",
            scope = CoCreateScope.WORLD_RULE,
            anchorTitle = ruleModel.name,
            anchorSummary = "[${if (kind == "static") "核心规则" else "动态设定"}] ${ruleModel.name}\n${ruleModel.details}",
            focusField = focusField,
            bookContext = buildActiveBookContextSummary(),
            snapshotJson = CoCreateEngine.snapshotWorldRule(ruleModel),
            targetId = existing?.id.orEmpty(),
            returnScreen = AppScreen.STUDIO
        )
        openCoCreateSession(
            session,
            CoCreateTargetMeta(
                ruleExistingId = existing?.id,
                ruleKind = kind,
                ruleEnabled = draftEnabled
            )
        )
    }

    fun openCoCreatePlanNode(
        existing: PlanNodeModel?,
        parentId: String,
        kind: String,
        draftTitle: String,
        draftGoal: String,
        draftDetails: String,
        draftPov: String,
        draftPlace: String,
        draftHook: String,
        draftAvoid: String,
        chapterNumber: Int?,
        targetWords: Int,
        focusField: String = ""
    ) {
        val bookId = _state.value.activeBookId ?: "nobook"
        val ws = _state.value.workspace
        val nodeModel = PlanNodeModel(
            id = existing?.id.orEmpty(),
            parentId = parentId,
            kind = kind,
            title = draftTitle.trim().ifBlank { existing?.title.orEmpty().ifBlank { "未命名规划" } },
            goal = draftGoal.trim(),
            details = draftDetails.trim(),
            pov = draftPov.trim(),
            place = draftPlace.trim(),
            hook = draftHook.trim(),
            avoid = draftAvoid.trim(),
            chapterNumber = chapterNumber ?: 0,
            targetWords = targetWords,
            stale = existing?.stale ?: false,
            depth = existing?.depth ?: 0
        )
        val neighborPlans = ws?.planNodes?.take(8)?.joinToString("\n") { p ->
            "· [${p.kind}] ${if (p.chapterNumber > 0) "第${p.chapterNumber}章 " else ""}${p.title}：${p.goal.take(60)}"
        }.orEmpty()
        val bookCtx = buildString {
            appendLine(buildActiveBookContextSummary())
            if (neighborPlans.isNotBlank()) {
                appendLine()
                appendLine("已有大纲/章节目录参考：")
                appendLine(neighborPlans)
            }
        }.trim()
        val summary = buildString {
            appendLine(nodeModel.title)
            if (nodeModel.goal.isNotBlank()) appendLine("目标：${nodeModel.goal}")
            if (nodeModel.details.isNotBlank()) appendLine("细纲：${nodeModel.details}")
            if (nodeModel.hook.isNotBlank()) appendLine("钩子：${nodeModel.hook}")
        }.trim()
        val keySuffix = existing?.id?.ifBlank { null } ?: "new_${kind}_${chapterNumber ?: 0}_${nodeModel.title.take(16)}"
        val session = CoCreateSessionContext(
            sessionKey = "book_${bookId}_plan_$keySuffix",
            scope = CoCreateScope.PLAN_NODE,
            anchorTitle = nodeModel.title,
            anchorSummary = summary,
            focusField = focusField,
            bookContext = bookCtx,
            snapshotJson = CoCreateEngine.snapshotPlanNode(nodeModel),
            targetId = existing?.id.orEmpty(),
            returnScreen = AppScreen.STUDIO
        )
        openCoCreateSession(
            session,
            CoCreateTargetMeta(
                planExistingId = existing?.id,
                planParentId = parentId,
                planKind = kind,
                planChapterNumber = chapterNumber,
                planTargetWords = targetWords
            )
        )
    }

    fun openCoCreateChapterPlot() {
        val ws = _state.value.workspace ?: return
        val draft = ws.draft
        val title = "第${draft.chapterNumber}章 · ${draft.title.ifBlank { "未命名章节" }}"
        val activePlan = ws.planNodes.firstOrNull { it.chapterNumber == draft.chapterNumber }
        val bookCtx = buildString {
            appendLine(buildActiveBookContextSummary())
            if (activePlan != null) {
                appendLine()
                appendLine("本章预设细纲：目标=${activePlan.goal}｜冲突=${activePlan.details}｜钩子=${activePlan.hook}")
            }
        }.trim()
        val summary = buildString {
            appendLine("$title（已写 ${draft.text.length} 字）")
            if (draft.instruction.isNotBlank()) appendLine("当前续写指令：${draft.instruction}")
            if (draft.text.isNotBlank()) appendLine("正文末尾：……${draft.text.takeLast(240)}")
        }.trim()
        val session = CoCreateSessionContext(
            sessionKey = "book_${ws.summary.id}_chapter_${draft.chapterNumber}",
            scope = CoCreateScope.CHAPTER_PLOT,
            anchorTitle = title,
            anchorSummary = summary,
            bookContext = bookCtx,
            snapshotJson = CoCreateEngine.snapshotChapterDraft(draft),
            targetId = draft.id,
            returnScreen = AppScreen.EDITOR
        )
        openCoCreateSession(session, CoCreateTargetMeta())
    }

    fun selectCoCreateRole(roleIndex: Int) {
        _state.update { it.copy(coCreate = it.coCreate.copy(selectedRoleIndex = roleIndex)) }
    }

    fun resetCoCreateTopic() {
        val session = _state.value.coCreate.session ?: return
        activeCoCreateJob?.cancel()
        activeCoCreateRouter?.cancel()
        coCreateStore.clear(session.sessionKey)
        _state.update {
            it.copy(
                coCreate = it.coCreate.copy(
                    messages = emptyList(),
                    streamingReply = "",
                    streamingReasoningChars = 0,
                    isSending = false,
                    isExtracting = false,
                    error = "",
                    proposal = null,
                    extractRawFallback = ""
                ),
                snackbarMessage = "已开启新话题（原表单内容未受影响）"
            )
        }
    }

    fun stopCoCreateGeneration() {
        activeCoCreateRouter?.cancel()
        activeCoCreateJob?.cancel()
        _state.update {
            val partial = it.coCreate.streamingReply.trim()
            val session = it.coCreate.session
            val updatedMsgs = if (partial.isNotBlank() && session != null) {
                val list = it.coCreate.messages + CoCreateMessage(
                    id = "a_${System.currentTimeMillis()}",
                    role = "assistant",
                    content = "$partial\n（已手动停止）",
                    modelName = it.coCreate.streamingModel
                )
                coCreateStore.save(session.sessionKey, list)
                list
            } else {
                it.coCreate.messages
            }
            it.copy(
                coCreate = it.coCreate.copy(
                    messages = updatedMsgs,
                    streamingReply = "",
                    streamingReasoningChars = 0,
                    isSending = false,
                    isExtracting = false
                )
            )
        }
    }

    fun sendCoCreateMessage(text: String) {
        val trimmed = text.trim()
        val cur = _state.value.coCreate
        val session = cur.session ?: return
        if (trimmed.isBlank() || cur.isSending || cur.isExtracting) return
        if (!_state.value.aiConfig.isReady) {
            _state.update { it.copy(coCreate = it.coCreate.copy(error = "请先前往右上角「模型设置」配置可用 AI 接口")) }
            return
        }

        val userMsg = CoCreateMessage(
            id = "u_${System.currentTimeMillis()}",
            role = "user",
            content = trimmed
        )
        val historyBefore = cur.messages
        val withUser = historyBefore + userMsg
        coCreateStore.save(session.sessionKey, withUser)

        val roleIdx = cur.selectedRoleIndex
        val systemPrompt = CoCreateEngine.buildChatSystemPrompt(session)
        val turns = CoCreateEngine.buildChatTurns(historyBefore, trimmed)

        _state.update {
            it.copy(
                coCreate = it.coCreate.copy(
                    messages = withUser,
                    streamingReply = "",
                    streamingReasoningChars = 0,
                    streamingModel = "",
                    isSending = true,
                    error = ""
                )
            )
        }

        activeCoCreateJob = viewModelScope.launch(Dispatchers.IO) {
            var lastUiPush = 0L
            try {
                val res = coreGateway.chatWithOptions(
                    task = CoreTask.DISCUSS,
                    system = systemPrompt,
                    turns = turns,
                    roleOverride = roleIdx,
                    bookId = _state.value.activeBookId,
                    taskLabel = "商量室 · ${session.scope.title}",
                    onAttemptModel = { m -> _state.update { it.copy(coCreate = it.coCreate.copy(streamingModel = m)) } },
                    onReasoningProgress = { chars ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiPush >= 120L) {
                            lastUiPush = now
                            _state.update { it.copy(coCreate = it.coCreate.copy(streamingReasoningChars = chars)) }
                        }
                    },
                    onDelta = { acc ->
                        val now = System.currentTimeMillis()
                        if (now - lastUiPush >= 48L) {
                            lastUiPush = now
                            _state.update { it.copy(coCreate = it.coCreate.copy(streamingReply = acc)) }
                        }
                    },
                    onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } }
                )
                val finalReply = res.text.trim()
                val aiMsg = CoCreateMessage(
                    id = "a_${System.currentTimeMillis()}",
                    role = "assistant",
                    content = finalReply,
                    modelName = res.model
                )
                val updated = withUser + aiMsg
                coCreateStore.save(session.sessionKey, updated)
                _state.update {
                    it.copy(
                        coCreate = it.coCreate.copy(
                            messages = updated,
                            streamingReply = "",
                            streamingReasoningChars = 0,
                            isSending = false
                        ),
                        todayUsage = repo.loadTodayUsage()
                    )
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    _state.update {
                        it.copy(
                            coCreate = it.coCreate.copy(
                                streamingReply = "",
                                streamingReasoningChars = 0,
                                isSending = false,
                                error = e.message ?: "商量回复失败，请重试"
                            )
                        )
                    }
                }
            }
        }
    }

    fun triggerCoCreateExtract() {
        val cur = _state.value.coCreate
        val session = cur.session ?: return
        if (cur.isSending || cur.isExtracting || cur.messages.isEmpty()) return

        _state.update {
            it.copy(
                coCreate = it.coCreate.copy(
                    isExtracting = true,
                    error = "",
                    proposal = null,
                    extractRawFallback = ""
                )
            )
        }

        val roleIdx = cur.selectedRoleIndex
        val sysPrompt = CoCreateEngine.buildExtractSystemPrompt(session.scope)
        val userPrompt = CoCreateEngine.buildExtractUserPrompt(session, cur.messages)

        activeCoCreateJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val outcome = CoreJson.run(
                    llm = coreGateway,
                    task = CoreTask.DISCUSS_EXTRACT,
                    system = sysPrompt,
                    user = userPrompt,
                    roleOverride = roleIdx,
                    parser = { obj -> CoCreateEngine.parseExtraction(session.scope, obj.toString(), session) },
                    schemaHint = "严格遵循商量室回填 JSON 结构",
                    repairPromptProvider = ::repairWithCorePrompts,
                    onNotice = { notice -> _state.update { it.copy(snackbarMessage = notice) } }
                )
                when (outcome) {
                    is CoreJsonResult.Ok -> {
                        _state.update {
                            it.copy(
                                coCreate = it.coCreate.copy(
                                    isExtracting = false,
                                    proposal = outcome.value
                                ),
                                todayUsage = repo.loadTodayUsage()
                            )
                        }
                    }
                    is CoreJsonResult.Failed -> {
                        _state.update {
                            it.copy(
                                coCreate = it.coCreate.copy(
                                    isExtracting = false,
                                    extractRawFallback = outcome.raw.ifBlank { outcome.error }
                                ),
                                todayUsage = repo.loadTodayUsage()
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) {
                    _state.update {
                        it.copy(
                            coCreate = it.coCreate.copy(
                                isExtracting = false,
                                error = "整理失败：${e.message}"
                            )
                        )
                    }
                }
            }
        }
    }

    fun dismissCoCreateProposal() {
        _state.update { it.copy(coCreate = it.coCreate.copy(proposal = null)) }
    }

    fun dismissCoCreateRawFallback() {
        _state.update { it.copy(coCreate = it.coCreate.copy(extractRawFallback = "")) }
    }

    fun consumeReopenNewBookSheetTab() {
        _state.update { it.copy(reopenNewBookSheetTab = null) }
    }

    fun confirmApplyCoCreateProposal(andImmediateAction: Boolean) {
        val cur = _state.value.coCreate
        val session = cur.session ?: return
        val proposal = cur.proposal ?: return
        val meta = pendingCoCreateMeta ?: CoCreateTargetMeta()

        when (proposal.scope) {
            CoCreateScope.STARTER_PACK_NEW, CoCreateScope.STARTER_PACK_REFINE -> {
                val pack = proposal.starterPack ?: return
                val prevPack = _state.value.aiStarterPack
                lastCoCreateUndo = {
                    _state.update {
                        it.copy(
                            aiStarterPack = prevPack,
                            canUndoCoCreateApply = false,
                            snackbarMessage = "已撤回刚才的开局包修改"
                        )
                    }
                }
                _state.update {
                    it.copy(
                        aiStarterPack = pack,
                        aiPackError = null,
                        coCreate = it.coCreate.copy(proposal = null),
                        canUndoCoCreateApply = !andImmediateAction,
                        reopenNewBookSheetTab = if (andImmediateAction) null else 0,
                        snackbarMessage = if (andImmediateAction) "正在用商量好的开局包建书…" else "已更新开局包《${pack.title}》"
                    )
                }
                if (andImmediateAction) {
                    createBookFromAiStarterPack(pack, pack.title, pack.idea)
                } else {
                    goTo(AppScreen.SHELF, pushHistory = false)
                }
            }

            CoCreateScope.IDEA_PROPOSALS -> {
                val list = proposal.ideaProposals ?: return
                val prev = _state.value.ideaProposals
                lastCoCreateUndo = {
                    _state.update {
                        it.copy(
                            ideaProposals = prev,
                            canUndoCoCreateApply = false,
                            snackbarMessage = "已撤回刚才的灵感方案修改"
                        )
                    }
                }
                _state.update {
                    it.copy(
                        ideaProposals = list,
                        ideaProposalsError = null,
                        coCreate = it.coCreate.copy(proposal = null),
                        canUndoCoCreateApply = true,
                        reopenNewBookSheetTab = 1,
                        snackbarMessage = "已按商量结果更新 ${list.size} 套灵感方案"
                    )
                }
                goTo(AppScreen.SHELF, pushHistory = false)
            }

            CoCreateScope.SLOT_MACHINE -> {
                val roll = proposal.slotRoll ?: return
                val prev = _state.value.aiSlotRoll
                lastCoCreateUndo = {
                    _state.update {
                        it.copy(
                            aiSlotRoll = prev,
                            canUndoCoCreateApply = false,
                            snackbarMessage = "已撤回刚才的老虎机槽位修改"
                        )
                    }
                }
                _state.update {
                    it.copy(
                        aiSlotRoll = roll,
                        aiSlotError = null,
                        coCreate = it.coCreate.copy(proposal = null),
                        canUndoCoCreateApply = true,
                        reopenNewBookSheetTab = 1,
                        snackbarMessage = "已按商量结果刷新老虎机槽位"
                    )
                }
                goTo(AppScreen.SHELF, pushHistory = false)
            }

            CoCreateScope.CHARACTER -> {
                val patch = proposal.characterPatch ?: return
                val bookId = _state.value.activeBookId ?: return
                val existingChar = _state.value.workspace?.characters?.firstOrNull { it.id == meta.charExistingId }
                val finalName = patch.name?.ifBlank { null } ?: existingChar?.name ?: session.anchorTitle
                val finalDetails = patch.details?.ifBlank { null } ?: existingChar?.details ?: "待补充"
                val finalVoice = patch.voice ?: existingChar?.voice.orEmpty()
                val finalAliases = (patch.aliases ?: existingChar?.aliases.orEmpty()).joinToString("、")
                val finalFaction = patch.faction ?: existingChar?.faction.orEmpty()
                val finalTier = patch.powerTier ?: existingChar?.powerTier.orEmpty()
                val finalRank = patch.powerRank ?: existingChar?.powerRank
                val finalRelations = patch.relations ?: existingChar?.relations.orEmpty()

                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        repo.upsertCharacter(
                            bookId, meta.charExistingId, finalName, finalDetails, finalVoice,
                            finalAliases, finalFaction, finalTier, finalRank, finalRelations,
                            meta.charStatus, meta.charEnabled
                        )
                        if (existingChar != null) {
                            lastCoCreateUndo = {
                                saveCharacter(
                                    existingChar.id, existingChar.name, existingChar.details, existingChar.voice,
                                    existingChar.aliases.joinToString("、"), existingChar.faction, existingChar.powerTier,
                                    existingChar.powerRank, existingChar.relations, existingChar.dynamicStatus, existingChar.enabled
                                )
                                _state.update { it.copy(canUndoCoCreateApply = false, snackbarMessage = "已撤回人物「${existingChar.name}」的修改") }
                            }
                        } else {
                            lastCoCreateUndo = null
                        }
                        refreshActiveWorkspace()
                        _state.update {
                            it.copy(
                                coCreate = it.coCreate.copy(proposal = null),
                                canUndoCoCreateApply = existingChar != null,
                                snackbarMessage = "人物「$finalName」已按商量结果回填保存"
                            )
                        }
                        withContext(Dispatchers.Main) {
                            goTo(AppScreen.STUDIO, pushHistory = false)
                        }
                    } catch (e: Exception) {
                        _state.update { it.copy(coCreate = it.coCreate.copy(error = "回填保存失败：${e.message}")) }
                    }
                }
            }

            CoCreateScope.WORLD_RULE -> {
                val patch = proposal.rulePatch ?: return
                val bookId = _state.value.activeBookId ?: return
                val existingRule = _state.value.workspace?.worldRules?.firstOrNull { it.id == meta.ruleExistingId }
                val finalName = patch.name?.ifBlank { null } ?: existingRule?.name ?: session.anchorTitle
                val finalKind = patch.kind?.ifBlank { null } ?: meta.ruleKind
                val finalDetails = patch.details?.ifBlank { null } ?: existingRule?.details ?: "待补充"

                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        repo.upsertWorldRule(bookId, meta.ruleExistingId, finalKind, finalName, finalDetails, meta.ruleEnabled)
                        if (existingRule != null) {
                            lastCoCreateUndo = {
                                saveWorldRule(existingRule.id, existingRule.kind, existingRule.name, existingRule.details, existingRule.enabled)
                                _state.update { it.copy(canUndoCoCreateApply = false, snackbarMessage = "已撤回规则「${existingRule.name}」的修改") }
                            }
                        } else {
                            lastCoCreateUndo = null
                        }
                        refreshActiveWorkspace()
                        _state.update {
                            it.copy(
                                coCreate = it.coCreate.copy(proposal = null),
                                canUndoCoCreateApply = existingRule != null,
                                snackbarMessage = "世界规则「$finalName」已按商量结果回填保存"
                            )
                        }
                        withContext(Dispatchers.Main) {
                            goTo(AppScreen.STUDIO, pushHistory = false)
                        }
                    } catch (e: Exception) {
                        _state.update { it.copy(coCreate = it.coCreate.copy(error = "回填保存失败：${e.message}")) }
                    }
                }
            }

            CoCreateScope.PLAN_NODE -> {
                val patch = proposal.planPatch ?: return
                val bookId = _state.value.activeBookId ?: return
                val existingNode = _state.value.workspace?.planNodes?.firstOrNull { it.id == meta.planExistingId }
                val finalTitle = patch.title?.ifBlank { null } ?: existingNode?.title ?: session.anchorTitle
                val finalGoal = patch.goal ?: existingNode?.goal.orEmpty()
                val finalDetails = patch.details ?: existingNode?.details.orEmpty()
                val finalPov = patch.pov ?: existingNode?.pov.orEmpty()
                val finalPlace = patch.place ?: existingNode?.place.orEmpty()
                val finalHook = patch.hook ?: existingNode?.hook.orEmpty()
                val finalAvoid = patch.avoid ?: existingNode?.avoid.orEmpty()

                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        repo.upsertPlanNode(
                            bookId, meta.planExistingId, meta.planParentId, meta.planKind,
                            finalTitle, finalGoal, finalDetails, finalPov, finalPlace, finalHook, finalAvoid,
                            meta.planChapterNumber, meta.planTargetWords
                        )
                        if (existingNode != null) {
                            lastCoCreateUndo = {
                                savePlanNode(
                                    existingNode.id, existingNode.parentId, existingNode.kind,
                                    existingNode.title, existingNode.goal, existingNode.details,
                                    existingNode.pov, existingNode.place, existingNode.hook, existingNode.avoid,
                                    existingNode.chapterNumber.takeIf { it > 0 }, existingNode.targetWords
                                )
                                _state.update { it.copy(canUndoCoCreateApply = false, snackbarMessage = "已撤回规划「${existingNode.title}」的修改") }
                            }
                        } else {
                            lastCoCreateUndo = null
                        }
                        refreshActiveWorkspace()
                        _state.update {
                            it.copy(
                                coCreate = it.coCreate.copy(proposal = null),
                                canUndoCoCreateApply = existingNode != null,
                                snackbarMessage = "规划「$finalTitle」已按商量结果回填保存"
                            )
                        }
                        withContext(Dispatchers.Main) {
                            goTo(AppScreen.STUDIO, pushHistory = false)
                        }
                    } catch (e: Exception) {
                        _state.update { it.copy(coCreate = it.coCreate.copy(error = "回填保存失败：${e.message}")) }
                    }
                }
            }

            CoCreateScope.CHAPTER_PLOT -> {
                val inst = proposal.chapterInstruction ?: return
                val prevInst = _state.value.workspace?.draft?.instruction.orEmpty()
                lastCoCreateUndo = {
                    updateDraftMeta(instruction = prevInst)
                    _state.update { it.copy(canUndoCoCreateApply = false, snackbarMessage = "已撤回本章续写指令修改") }
                }
                updateDraftMeta(instruction = inst)
                _state.update {
                    it.copy(
                        coCreate = it.coCreate.copy(proposal = null),
                        canUndoCoCreateApply = !andImmediateAction,
                        snackbarMessage = if (andImmediateAction) "已写入指令并开始 AI 续写…" else "已将商量结果写入本章续写指令"
                    )
                }
                goTo(AppScreen.EDITOR, pushHistory = false)
                if (andImmediateAction) {
                    streamContinueSegment(extraHint = inst, replacePrevious = false)
                }
            }
        }
    }

    fun undoLastCoCreateApply() {
        val action = lastCoCreateUndo ?: return
        lastCoCreateUndo = null
        action()
    }

    /* ---------- C9: Style Samples & Portrait ---------- */

    fun analyzeBookStyleSamples(rawPaste: String) {
        val bookId = _state.value.activeBookId ?: return
        val chunks = CoreStyle.splitSamples(rawPaste)
        if (chunks.isEmpty()) {
            showMessage("未切分出有效样本片段")
            return
        }
        _state.update { it.copy(analyzingStyleSamples = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val formatted = chunks.mapIndexed { idx, txt -> "[${idx + 1}]\n$txt" }.joinToString("\n\n")
                var portrait = repo.loadBookStylePortrait(bookId)
                val typeMap = mutableMapOf<Int, String>()
                if (_state.value.aiConfig.isReady) {
                    val (sys, usr) = repo.corePrompts.render("style.profile", mapOf("input.samples" to formatted.take(12000)))
                    val outcome = CoreJson.run(
                        llm = coreGateway,
                        task = CoreTask.STYLE,
                        system = sys,
                        user = usr,
                        parser = { obj -> obj },
                        schemaHint = "{\"portrait\":\"\",\"types\":[{\"index\":1,\"type\":\"其他\"}]}",
                        repairPromptProvider = ::repairWithCorePrompts
                    )
                    if (outcome is CoreJsonResult.Ok) {
                        val p = outcome.value.optString("portrait").trim()
                        if (p.isNotEmpty()) portrait = p
                        val arr = outcome.value.optJSONArray("types")
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val item = arr.optJSONObject(i) ?: continue
                                typeMap[item.optInt("index")] = item.optString("type", "其他").trim().ifBlank { "其他" }
                            }
                        }
                    }
                }
                val existing = repo.loadBookStyleSamples(bookId)
                val added = chunks.mapIndexed { idx, txt ->
                    CoreStyleSample(
                        id = "s_${System.currentTimeMillis()}_$idx",
                        type = typeMap[idx + 1] ?: "其他",
                        text = txt,
                        source = "manual"
                    )
                }
                val merged = (existing + added).takeLast(30)
                repo.saveBookStyleProfile(bookId, portrait, merged)
                _state.update {
                    it.copy(
                        analyzingStyleSamples = false,
                        bookStylePortrait = portrait,
                        bookStyleSamples = merged,
                        snackbarMessage = "已收录 ${added.size} 段文风样本并更新文风画像"
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(analyzingStyleSamples = false, snackbarMessage = "文风分析失败：${e.message}")
                }
            }
        }
    }

    fun saveBookStylePortrait(portrait: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val samples = repo.loadBookStyleSamples(bookId)
            repo.saveBookStyleProfile(bookId, portrait, samples)
            _state.update { it.copy(bookStylePortrait = portrait.trim(), snackbarMessage = "文风画像已保存") }
        }
    }

    fun deleteBookStyleSample(sampleId: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = repo.loadBookStyleSamples(bookId).filterNot { it.id == sampleId }
            repo.saveBookStyleProfile(bookId, repo.loadBookStylePortrait(bookId), updated)
            _state.update { it.copy(bookStyleSamples = updated, snackbarMessage = "已删除该样本") }
        }
    }

    fun updateBookStyleSampleType(sampleId: String, newType: String) {
        val bookId = _state.value.activeBookId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = repo.loadBookStyleSamples(bookId).map {
                if (it.id == sampleId) it.copy(type = newType) else it
            }
            repo.saveBookStyleProfile(bookId, repo.loadBookStylePortrait(bookId), updated)
            _state.update { it.copy(bookStyleSamples = updated) }
        }
    }

    fun analyzeGlobalStyleSamples(rawPaste: String) {
        val chunks = CoreStyle.splitSamples(rawPaste)
        if (chunks.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = repo.loadGlobalStyleSamples()
            val added = chunks.mapIndexed { idx, txt ->
                CoreStyleSample("g_${System.currentTimeMillis()}_$idx", "其他", txt, "manual")
            }
            val merged = (existing + added).takeLast(30)
            repo.saveGlobalStyleSamples(merged)
            _state.update { it.copy(globalStyleSamples = merged, snackbarMessage = "已添加 ${added.size} 段全局文风样本") }
        }
    }

    fun deleteGlobalStyleSample(sampleId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = repo.loadGlobalStyleSamples().filterNot { it.id == sampleId }
            repo.saveGlobalStyleSamples(updated)
            _state.update { it.copy(globalStyleSamples = updated) }
        }
    }

    fun updateGlobalStyleSampleType(sampleId: String, newType: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = repo.loadGlobalStyleSamples().map {
                if (it.id == sampleId) it.copy(type = newType) else it
            }
            repo.saveGlobalStyleSamples(updated)
            _state.update { it.copy(globalStyleSamples = updated) }
        }
    }

    override fun onCleared() {
        coreGateway.cancel()
        sprintJob?.cancel()
        speaker?.release()
        activeModelRouter?.cancel()
        activeStreamingApi?.cancel()
        activeCoCreateRouter?.cancel()
        activeCoCreateJob?.cancel()
        super.onCleared()
    }
}
