package cn.moye.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.moye.app.ui.cocreate.CoCreateChatScreen
import cn.moye.app.ui.editor.ChapterReaderScreen
import cn.moye.app.ui.editor.EditorScreen
import cn.moye.app.ui.settings.InboxAndRunsScreen
import cn.moye.app.ui.settings.SettingsScreen
import cn.moye.app.ui.settings.TrashScreen
import cn.moye.app.ui.shelf.ShelfScreen
import cn.moye.app.ui.theme.MoyeTheme
import cn.moye.app.ui.workspace.StoryStudioScreen

class MainActivity : ComponentActivity() {

    private val viewModel: MoyeViewModel by viewModels()

    private val exportDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) viewModel.completeExportToUri(uri)
    }

    private val backupDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            viewModel.onBackupDirectoryPicked(uri, flags)
        }
    }

    private val restoreBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.previewRestoreFile(uri)
    }

    private val importManuscriptLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val guessedTitle = queryDisplayName(uri)
                .substringBeforeLast('.')
                .trim()
                .ifEmpty { "导入作品" }
            viewModel.previewImportManuscript(uri, guessedTitle)
        }
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                val prefs = getSharedPreferences("moye_studio_prefs", MODE_PRIVATE)
                if (!prefs.getBoolean("askedNotifPerm164", false)) {
                    prefs.edit().putBoolean("askedNotifPerm164", true).apply()
                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }

        val versionLabel = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0"
        } catch (_: Exception) {
            "1.0.0"
        }

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val isDark = state.prefs.theme == ReaderTheme.NIGHT
            val isAiRunning = state.streamState is StreamState.Streaming ||
                state.coCreate.isSending ||
                state.coCreate.isExtracting ||
                state.loadingDirectorCards ||
                state.generatingAiPack ||
                state.loadingIdeaProposals

            LaunchedEffect(isAiRunning) {
                if (isAiRunning) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            MoyeTheme(theme = state.prefs.theme) {
                MoyeAppRoot(
                    state = state,
                    versionName = versionLabel,
                    viewModel = viewModel,
                    onLaunchExport = { suggested -> exportDocumentLauncher.launch(suggested) },
                    onLaunchPickBackupDir = { backupDirLauncher.launch(null) },
                    onLaunchPickRestore = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                    onLaunchPickImport = { importManuscriptLauncher.launch(arrayOf("text/*", "*/*")) }
                )
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.flushSaveNow()
    }

    private fun queryDisplayName(uri: Uri): String {
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) cursor.getString(0) ?: "" else ""
        } catch (_: Exception) {
            ""
        } finally {
            cursor?.close()
        }
    }
}

@Composable
private fun MoyeAppRoot(
    state: MoyeUiState,
    versionName: String,
    viewModel: MoyeViewModel,
    onLaunchExport: (String) -> Unit,
    onLaunchPickBackupDir: () -> Unit,
    onLaunchPickRestore: () -> Unit,
    onLaunchPickImport: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage, state.canUndoCoCreateApply) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            val result = if (state.canUndoCoCreateApply) {
                snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = "撤回",
                    duration = SnackbarDuration.Long
                )
            } else {
                snackbarHostState.showSnackbar(msg)
            }
            viewModel.clearSnackbar()
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoLastCoCreateApply()
            }
        }
    }

    BackHandler(enabled = state.screen != AppScreen.SHELF || state.focusMode) {
        viewModel.navigateBack()
    }

    fun depthOf(s: AppScreen): Int = when (s) {
        AppScreen.SHELF -> 0
        AppScreen.EDITOR, AppScreen.SETTINGS, AppScreen.INBOX -> 1
        AppScreen.STUDIO, AppScreen.CHAPTER_READER, AppScreen.TRASH -> 2
        AppScreen.CO_CREATE -> 3
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state.screen,
            transitionSpec = {
                val forward = depthOf(targetState) >= depthOf(initialState)
                val slideOffset = { fullWidth: Int -> (fullWidth * 0.08f).toInt() }
                if (forward) {
                    (slideInHorizontally(tween(240)) { slideOffset(it) } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { -slideOffset(it) / 2 } + fadeOut(tween(180)))
                } else {
                    (slideInHorizontally(tween(240)) { -slideOffset(it) } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { slideOffset(it) / 2 } + fadeOut(tween(180)))
                }
            },
            label = "moyeScreenNav"
        ) { screen ->
            val ws = state.workspace
            when {
                screen == AppScreen.SHELF || (ws == null && screen in listOf(AppScreen.EDITOR, AppScreen.STUDIO, AppScreen.CHAPTER_READER)) -> {
                    ShelfScreen(
                        state = state,
                        onOpenBook = viewModel::openBook,
                        onCreateBlank = { t, g, i, s, sc -> viewModel.createBlankBook(t, g, i, s, sc) },
                        onCreateBlankAndBootstrap = { t, g, i, s, sc -> viewModel.createBlankBookAndBootstrap(t, g, i, s, sc) },
                        onCreateFromPack = { p, t, i -> viewModel.createBookFromPack(p, t, i) },
                        onImportUserPack = { raw -> viewModel.importUserStoryPack(raw) },
                        onPickImportManuscript = onLaunchPickImport,
                        onRenameBook = viewModel::renameBook,
                        onDeleteBook = viewModel::deleteBook,
                        onUpdateDailyGoal = { goal -> viewModel.updatePrefs { it.copy(dailyWordGoal = goal) } },
                        onSavePrimaryModel = { cfg -> viewModel.savePrimaryModel(cfg) },
                        onTestConnection = viewModel::testModelConnection,
                        onFetchIdeaProposals = viewModel::fetchIdeaProposals,
                        onRollAiSlot = viewModel::rollAiSlotMachine,
                        onGenerateAiPack = viewModel::generateAiStarterPack,
                        onCreateFromAiPack = viewModel::createBookFromAiStarterPack,
                        onNavigate = { target -> viewModel.goTo(target) },
                        onExecutePipelineStep = { targetScreen, openDirector ->
                            val primaryId = state.activeBookId ?: state.books.firstOrNull()?.id
                            if (primaryId != null) {
                                viewModel.openBook(primaryId, targetScreen, openDirector)
                            } else {
                                viewModel.goTo(targetScreen)
                            }
                        },
                        onTogglePipelineChecklist = viewModel::togglePipelineChecklistItem,
                        onConsumeReopenNewBookSheetTab = viewModel::consumeReopenNewBookSheetTab,
                        onCoCreateStarterPackNew = viewModel::openCoCreateStarterPackNew,
                        onCoCreateStarterPackRefine = viewModel::openCoCreateStarterPackRefine,
                        onCoCreateIdeaProposals = viewModel::openCoCreateIdeaProposals,
                        onCoCreateSlotMachine = viewModel::openCoCreateSlotMachine
                    )
                }

                screen == AppScreen.EDITOR && ws != null -> {
                    EditorScreen(
                        state = state,
                        workspace = ws,
                        onBackToShelf = { viewModel.goTo(AppScreen.SHELF) },
                        onOpenStudio = { viewModel.goTo(AppScreen.STUDIO) },
                        onOpenSettings = { viewModel.goTo(AppScreen.SETTINGS) },
                        onOpenChapterReader = viewModel::openChapterReader,
                        onApplyPlanNode = viewModel::applyPlanNodeToDraft,
                        onDraftTextChanged = viewModel::onDraftTextChanged,
                        onDraftTitleChanged = viewModel::onDraftTitleChanged,
                        onUndo = viewModel::undoTyping,
                        onRedo = viewModel::redoTyping,
                        onFormatDraft = viewModel::formatCurrentDraft,
                        onInsertOpening = viewModel::insertOpeningSentence,
                        onUpdateDraftMeta = viewModel::updateDraftMeta,
                        onRestoreDraftVersion = viewModel::restoreDraftVersion,
                        onUpdatePrefs = viewModel::updatePrefs,
                        onUpdatePenLevel = { pen ->
                            viewModel.updateStyleAndPen(
                                ws.style.defaultStyle,
                                ws.style.note,
                                ws.style.languageScale,
                                pen,
                                ws.style.genre
                            )
                        },
                        onToggleFocusMode = viewModel::toggleFocusMode,
                        onStreamContinue = viewModel::streamContinueSegment,
                        onStreamAbVariants = viewModel::streamContinueAbVariants,
                        onStreamBeatCoach = viewModel::streamBeatCoach,
                        onStreamWriteBeat = viewModel::streamWriteSceneBeat,
                        onStreamBreakBeats = viewModel::streamBreakIntoSceneBeats,
                        onAdoptSuggestedBeats = viewModel::adoptSuggestedSceneBeats,
                        onAddBeat = viewModel::addSceneBeat,
                        onToggleBeat = viewModel::toggleSceneBeat,
                        onMoveBeat = viewModel::moveSceneBeat,
                        onDeleteBeat = viewModel::deleteSceneBeat,
                        onSendChat = viewModel::sendCoWriterChat,
                        onClearChat = viewModel::clearCoWriterChat,
                        onApplyIdeaToGoal = viewModel::appendIdeaToChapterGoal,
                        onSaveForeshadowing = { title, detail ->
                            viewModel.addManualFact("thread", title, detail, "", "", "")
                        },
                        onAddScratchpad = viewModel::addScratchpadNote,
                        onDeleteScratchpad = viewModel::deleteScratchpadNote,
                        onToggleFactResolved = viewModel::toggleFactResolved,
                        onRecallForeshadowing = viewModel::recallForeshadowingInChapter,
                        onStartSprint = viewModel::startSprint,
                        onStopSprint = viewModel::stopSprintEarly,
                        onDismissSprintReport = viewModel::dismissSprintReport,
                        onStartTts = viewModel::startReadingAloud,
                        onStopTts = viewModel::stopReadingAloud,
                        onSetTtsRate = viewModel::setSpeechRate,
                        onStreamBootstrapIdea = viewModel::streamBootstrapFromIdea,
                        onStreamPlotDirections = viewModel::streamPlotDirections,
                        onStreamSelectionPolish = viewModel::streamSelectionPolish,
                        onStreamNaturalize = viewModel::streamNaturalizeDraft,
                        onStreamReview = viewModel::streamReviewDraft,
                        onStreamTitles = viewModel::streamSuggestTitles,
                        onCancelStream = viewModel::cancelStreaming,
                        onDismissStream = viewModel::dismissStreamState,
                        onAdoptSegment = viewModel::adoptSegmentFromStream,
                        onAdoptSelectionPolish = viewModel::adoptSelectionPolish,
                        onAdoptNaturalizedDraft = viewModel::adoptNaturalizedDraft,
                        onAdoptTitle = viewModel::adoptSuggestedTitle,
                        onAdoptBootstrapKit = viewModel::adoptBootstrappedIdea,
                        onSearchBook = viewModel::searchActiveBook,
                        onFinishChapter = viewModel::finishCurrentChapter,
                        onRunFinishMemoryWrapUp = viewModel::runFinishMemoryWrapUp,
                        onStartNextChapterFromFinish = viewModel::startNextChapterFromFinish,
                        onDismissFinish = viewModel::dismissFinishSheet,
                        onSavePrimaryModel = { cfg -> viewModel.savePrimaryModel(cfg) },
                        onTestConnection = viewModel::testModelConnection,
                        onShowMessage = viewModel::showMessage,
                        onToggleLedgerProposalChange = viewModel::toggleLedgerProposalChange,
                        onToggleLedgerProposalEntity = viewModel::toggleLedgerProposalEntity,
                        onConfirmLedgerProposal = viewModel::confirmLedgerProposal,
                        onDismissLedgerProposal = viewModel::dismissLedgerProposal,
                        onRunLedgerAudit = viewModel::runLedgerLocalAudit,
                        onConsumeOpenDirector = viewModel::consumeOpenDirectorTrigger,
                        onGenerateDirectorCards = viewModel::generateDirectorCards,
                        onDraftWithDirectorCard = viewModel::draftWithDirectorCard,
                        onOpenCoCreateChapterPlot = viewModel::openCoCreateChapterPlot,
                        onReviseLintHit = viewModel::reviseSingleLintHit,
                        onFixCriticHardIssues = viewModel::fixCriticHardIssues,
                        onAnalyzeStyleSamples = viewModel::analyzeBookStyleSamples,
                        onSaveStylePortrait = viewModel::saveBookStylePortrait,
                        onDeleteStyleSample = viewModel::deleteBookStyleSample,
                        onChangeStyleSampleType = viewModel::updateBookStyleSampleType
                    )
                }

                screen == AppScreen.CHAPTER_READER && ws != null -> {
                    ChapterReaderScreen(
                        workspace = ws,
                        chapterIndex = state.readingChapterIndex,
                        prefs = state.prefs,
                        onBack = viewModel::navigateBack,
                        onSelectChapter = viewModel::openChapterReader,
                        onEditChapter = { idx, t, body, goal -> viewModel.editConfirmedChapter(idx, t, body, goal, false) },
                        onCopied = { viewModel.showMessage("已复制本章发书格式到剪贴板") }
                    )
                }

                screen == AppScreen.STUDIO && ws != null -> {
                    StoryStudioScreen(
                        workspace = ws,
                        streamState = state.streamState,
                        ledgerSnapshot = state.ledgerSnapshot,
                        ledgerAuditIssues = state.ledgerAuditIssues,
                        onSelectLedgerChapterCursor = viewModel::selectLedgerChapterCursor,
                        onImportLegacyToLedger = viewModel::importLegacyToLedger,
                        onRunLedgerLocalAudit = viewModel::runLedgerLocalAudit,
                        onAddLedgerLadder = viewModel::addLedgerLadder,
                        onAddLedgerEntity = viewModel::addLedgerEntity,
                        onAddManualLedgerChange = viewModel::addManualLedgerChange,
                        publishedChapters = state.publishedChapters,
                        stockpileStats = state.stockpileStats,
                        platformConfig = state.platformConfig,
                        benchmarkSummary = state.benchmarkSummary,
                        benchmarkLoading = state.benchmarkLoading,
                        benchmarkError = state.benchmarkError,
                        ngramOverlapRatio = state.ngramOverlapRatio,
                        marketTopics = state.marketTopics,
                        marketLoading = state.marketLoading,
                        marketError = state.marketError,
                        metricsRows = state.metricsRows,
                        retentionDiagnosis = state.retentionDiagnosis,
                        dataDiagnoseReport = state.dataDiagnoseReport,
                        dataDiagnoseLoading = state.dataDiagnoseLoading,
                        onToggleChapterPublished = viewModel::toggleChapterPublished,
                        onSavePlatformConfig = viewModel::savePlatformConfig,
                        onAnalyzeBenchmark = viewModel::analyzeBenchmarkBook,
                        onMapBenchmarkToOutline = viewModel::mapBenchmarkToOutline,
                        onCheckDraftSimilarity = viewModel::checkDraftSimilarity,
                        onAnalyzeMarketTopics = viewModel::analyzeMarketTopics,
                        onApplyTopicToBookIntent = viewModel::applyMarketTopicToBook,
                        onImportMetricsPaste = viewModel::importMetricsPaste,
                        onRunAiDataDiagnose = viewModel::runAiDataDiagnose,
                        onBackToEditor = { viewModel.goTo(AppScreen.EDITOR) },
                        onSaveCharacter = viewModel::saveCharacter,
                        onStreamCharacterVoiceFill = viewModel::streamCharacterVoiceFill,
                        onSaveWorldRule = viewModel::saveWorldRule,
                        onToggleKnowledge = viewModel::toggleKnowledge,
                        onDeleteKnowledge = viewModel::deleteKnowledge,
                        onSavePlanNode = viewModel::savePlanNode,
                        onDeletePlanNode = viewModel::deletePlanNode,
                        onApplyPlanNode = viewModel::applyPlanNodeToDraft,
                        onRollNextThreeChapters = viewModel::streamRollNextThreeChapters,
                        onCancelStream = viewModel::cancelStreaming,
                        onAdoptRolledPlan = viewModel::adoptRolledPlan,
                        onDismissStream = viewModel::dismissStreamState,
                        onUpdateIntentOutline = viewModel::updateBookIntentAndOutline,
                        onSaveStorySkeleton = viewModel::saveStorySkeleton,
                        onStreamDeriveSkeleton = viewModel::streamDeriveSkeleton,
                        onStreamArchitectOutline = viewModel::streamArchitectOutline,
                        onStreamCritiqueOutline = viewModel::streamCritiqueOutline,
                        onUpdateStylePen = viewModel::updateStyleAndPen,
                        onAddManualFact = viewModel::addManualFact,
                        onAdoptFact = viewModel::adoptFact,
                        onAdoptAllFacts = viewModel::adoptAllPendingFacts,
                        onDeleteFact = viewModel::deleteFact,
                        onToggleFactResolved = viewModel::toggleFactResolved,
                        onRecallForeshadowing = { fact ->
                            viewModel.recallForeshadowingInChapter(fact)
                            viewModel.goTo(AppScreen.EDITOR)
                        },
                        onAddScratchpad = viewModel::addScratchpadNote,
                        onDeleteScratchpad = viewModel::deleteScratchpadNote,
                        onStreamBootstrapIdea = {
                            viewModel.goTo(AppScreen.EDITOR)
                            viewModel.streamBootstrapFromIdea()
                        },
                        onSwitchBranch = viewModel::switchBranch,
                        onPromoteBranch = viewModel::promoteBranch,
                        onPruneOrRestoreBranch = viewModel::pruneOrRestoreBranch,
                        onRestoreCheckpoint = viewModel::restoreBookCheckpoint,
                        onExportBook = { md ->
                            viewModel.prepareExportBook(ws.summary.id, md) { fileName, _ ->
                                onLaunchExport(fileName)
                            }
                        },
                        onDeleteBook = { viewModel.deleteBook(ws.summary.id) },
                        onOpenCoCreateCharacter = viewModel::openCoCreateCharacter,
                        onOpenCoCreateWorldRule = viewModel::openCoCreateWorldRule,
                        onOpenCoCreatePlanNode = viewModel::openCoCreatePlanNode
                    )
                }

                screen == AppScreen.SETTINGS -> {
                    SettingsScreen(
                        state = state,
                        versionName = versionName,
                        onBack = viewModel::navigateBack,
                        onSavePrimaryModel = { cfg -> viewModel.savePrimaryModel(cfg) },
                        onSaveRoleOverride = viewModel::saveRoleModelOverride,
                        onApplyGeminiFreeTeam = { gKey -> viewModel.applyGeminiFreeTeamPreset(gKey) },
                        onApplyDeepSeekGeminiHybrid = { dsUrl, dsKey, writerM, brainM, gKey ->
                            viewModel.applyDeepSeekGeminiHybridPreset(dsUrl, dsKey, writerM, brainM, gKey)
                        },
                        onApplyDeepSeekPrivacy = { dsUrl, dsKey, writerM, brainM ->
                            viewModel.applyDeepSeekPrivacyPreset(dsUrl, dsKey, writerM, brainM)
                        },
                        onSetModelDailyLimit = viewModel::setModelDailyLimit,
                        onAcceptAdoptionSuggestion = viewModel::acceptModelAdoptionSuggestion,
                        onImportPromptPack = viewModel::importPromptPackJson,
                        onResetPromptTemplate = viewModel::resetPromptTemplate,
                        onResetAllPromptOverrides = viewModel::resetAllPromptOverrides,
                        onTestConnection = viewModel::testModelConnection,
                        onFetchModels = viewModel::fetchAvailableModels,
                        onClearModelTestStatus = viewModel::clearModelTestStatus,
                        onUpdatePrefs = viewModel::updatePrefs,
                        onPickBackupDirectory = onLaunchPickBackupDir,
                        onSetAutoBackup = viewModel::setExternalBackupEnabled,
                        onRunBackupNow = viewModel::runExternalBackupNow,
                        onExportFullBackup = {
                            viewModel.prepareExportFullBackup { fileName, _ -> onLaunchExport(fileName) }
                        },
                        onPickRestoreBackup = onLaunchPickRestore,
                        onNavigate = { target -> viewModel.goTo(target) }
                    )
                }

                screen == AppScreen.INBOX -> {
                    InboxAndRunsScreen(
                        state = state,
                        onBack = viewModel::navigateBack,
                        onLoadContent = viewModel::loadGenerationContent,
                        onMarkHandled = viewModel::markInboxHandled,
                        onDeleteInbox = viewModel::deleteInboxItem,
                        onShowMessage = viewModel::showMessage
                    )
                }

                screen == AppScreen.TRASH -> {
                    TrashScreen(
                        state = state,
                        onBack = viewModel::navigateBack,
                        onRestore = viewModel::restoreTrash,
                        onDeleteForever = viewModel::deleteTrashForever
                    )
                }

                screen == AppScreen.CO_CREATE -> {
                    CoCreateChatScreen(
                        uiState = state.coCreate,
                        aiConfig = state.aiConfig,
                        onBack = viewModel::navigateBack,
                        onSendMessage = viewModel::sendCoCreateMessage,
                        onStopGenerating = viewModel::stopCoCreateGeneration,
                        onSelectRole = viewModel::selectCoCreateRole,
                        onResetTopic = viewModel::resetCoCreateTopic,
                        onTriggerExtract = viewModel::triggerCoCreateExtract,
                        onDismissProposal = viewModel::dismissCoCreateProposal,
                        onConfirmApplyProposal = viewModel::confirmApplyCoCreateProposal,
                        onDismissRawFallback = viewModel::dismissCoCreateRawFallback,
                        onRetryExtract = viewModel::triggerCoCreateExtract,
                        onOpenSettings = { viewModel.goTo(AppScreen.SETTINGS) },
                        onShowMessage = viewModel::showMessage
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }

    // Global Dialog 1: Import Manuscript Preview (TXT / Markdown)
    state.importPreview?.let { preview ->
        var title by remember(preview.uriString) { mutableStateOf(preview.bookTitle) }
        AlertDialog(
            onDismissRequest = viewModel::cancelImportPreview,
            title = { Text("旧稿导入预览") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("新建书名") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "识别编码：${preview.detectedEncoding} · 共 ${preview.chapterCount} 章 · ${preview.totalCharacters} 字符",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (preview.emptyChapters > 0 || preview.duplicateTitles > 0) {
                        Text(
                            text = "提示：空章 ${preview.emptyChapters}，重复标题 ${preview.duplicateTitles}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Text("编码切换", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ImportEncoding.entries) { enc ->
                            FilterChip(
                                selected = preview.encoding == enc,
                                onClick = { viewModel.updateImportOptions(title, enc, preview.splitChapters) },
                                label = { Text(enc.name) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("按中文章节 / Markdown 标题自动分章", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = preview.splitChapters,
                            onCheckedChange = { split -> viewModel.updateImportOptions(title, preview.encoding, split) }
                        )
                    }
                    if (preview.sampleChapters.isNotEmpty()) {
                        Text("前几章预览：", style = MaterialTheme.typography.labelMedium)
                        preview.sampleChapters.forEach { (chTitle, chars) ->
                            Text("· $chTitle（$chars 字）", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmImportManuscript(title.ifBlank { "导入作品" }) }) {
                    Text("确认导入为新作品")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelImportPreview) { Text("取消") }
            }
        )
    }

    // Global Dialog 2: Full Backup Restore Confirmation
    state.pendingRestorePreview?.let { (booksCount, chaptersCount) ->
        AlertDialog(
            onDismissRequest = viewModel::cancelRestorePreview,
            title = { Text("确认整库恢复？") },
            text = {
                Text("该备份校验通过，包含 $booksCount 部作品、共 $chaptersCount 章。\n\n确认后会先为当前可读书库保留一份救援副本，再用此备份替换全部书库（API 密钥保留本机不受影响）。")
            },
            confirmButton = {
                Button(onClick = viewModel::confirmRestoreBackup) { Text("确认整库恢复") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelRestorePreview) { Text("取消") }
            }
        )
    }
}
