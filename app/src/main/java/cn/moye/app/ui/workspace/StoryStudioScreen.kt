package cn.moye.app.ui.workspace

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.BenchmarkRhythmSummary
import cn.moye.app.BookWorkspaceData
import cn.moye.app.ChapterMetricRow
import cn.moye.app.CharacterModel
import cn.moye.app.LedgerAuditIssue
import cn.moye.app.LedgerChangeOp
import cn.moye.app.LedgerEntityType
import cn.moye.app.LedgerSnapshot
import cn.moye.app.MarketTopicCard
import cn.moye.app.MoyeDomainBridge
import cn.moye.app.PlanNodeModel
import cn.moye.app.PlatformConfig
import cn.moye.app.ProseRadar
import cn.moye.app.RetentionDiagnosis
import cn.moye.app.ScratchpadNote
import cn.moye.app.StockpileStats
import cn.moye.app.StoryFactModel
import cn.moye.app.StreamState
import cn.moye.app.StreamTaskKind
import cn.moye.app.WorldRuleModel
import cn.moye.app.ui.components.CountdownConfirmDialog
import cn.moye.app.ui.components.EmptyPlaceholder
import cn.moye.app.ui.components.MoyeCard
import cn.moye.app.ui.components.MoyeTextField
import cn.moye.app.ui.components.ProseDiffView
import cn.moye.app.ui.components.PulsingInkDot
import cn.moye.app.ui.components.SectionHeader
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.theme.LocalMoyeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryStudioScreen(
    workspace: BookWorkspaceData,
    streamState: StreamState,
    ledgerSnapshot: LedgerSnapshot = LedgerSnapshot(),
    ledgerAuditIssues: List<LedgerAuditIssue> = emptyList(),
    onSelectLedgerChapterCursor: (Int) -> Unit = {},
    onImportLegacyToLedger: () -> Unit = {},
    onRunLedgerLocalAudit: () -> Unit = {},
    onAddLedgerLadder: (String, String) -> Unit = { _, _ -> },
    onAddLedgerEntity: (LedgerEntityType, String, String) -> Unit = { _, _, _ -> },
    onAddManualLedgerChange: (LedgerChangeOp, String, String, String, String, Int?) -> Unit = { _, _, _, _, _, _ -> },
    publishedChapters: Map<Int, Long> = emptyMap(),
    stockpileStats: StockpileStats = StockpileStats(),
    platformConfig: PlatformConfig = PlatformConfig(),
    benchmarkSummary: BenchmarkRhythmSummary = BenchmarkRhythmSummary(),
    benchmarkLoading: Boolean = false,
    benchmarkError: String? = null,
    ngramOverlapRatio: Double? = null,
    marketTopics: List<MarketTopicCard> = emptyList(),
    marketLoading: Boolean = false,
    marketError: String? = null,
    metricsRows: List<ChapterMetricRow> = emptyList(),
    retentionDiagnosis: RetentionDiagnosis = RetentionDiagnosis(),
    dataDiagnoseReport: String? = null,
    dataDiagnoseLoading: Boolean = false,
    onToggleChapterPublished: (Int, Boolean) -> Unit = { _, _ -> },
    onSavePlatformConfig: (PlatformConfig) -> Unit = {},
    onAnalyzeBenchmark: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onMapBenchmarkToOutline: (String) -> Unit = {},
    onCheckDraftSimilarity: () -> Unit = {},
    onAnalyzeMarketTopics: (String) -> Unit = {},
    onApplyTopicToBookIntent: (MarketTopicCard) -> Unit = {},
    onImportMetricsPaste: (String) -> Unit = {},
    onRunAiDataDiagnose: () -> Unit = {},
    onBackToEditor: () -> Unit,
    onSaveCharacter: (
        id: String?, name: String, details: String, voice: String, aliases: String,
        faction: String, powerTier: String, powerRank: Int?, relations: String, status: String, enabled: Boolean
    ) -> Unit,
    onStreamCharacterVoiceFill: (name: String, faction: String, existingDetails: String) -> Unit,
    onSaveWorldRule: (id: String?, kind: String, name: String, details: String, enabled: Boolean) -> Unit,
    onToggleKnowledge: (String, Boolean) -> Unit,
    onDeleteKnowledge: (String) -> Unit,
    onSavePlanNode: (
        id: String?, parentId: String, kind: String, title: String, goal: String,
        details: String, pov: String, place: String, hook: String, avoid: String,
        chapterNumber: Int?, targetWords: Int
    ) -> Unit,
    onDeletePlanNode: (String) -> Unit,
    onApplyPlanNode: (String) -> Unit,
    onRollNextThreeChapters: () -> Unit,
    onCancelStream: () -> Unit,
    onAdoptRolledPlan: () -> Unit,
    onDismissStream: () -> Unit,
    onUpdateIntentOutline: (String, String) -> Unit,
    onSaveStorySkeleton: (Map<String, String>, Boolean) -> Unit,
    onStreamDeriveSkeleton: (String) -> Unit,
    onStreamArchitectOutline: (templateName: String, skeletonDraft: Map<String, String>, currentOutline: String) -> Unit,
    onStreamCritiqueOutline: (currentOutline: String, skeletonDraft: Map<String, String>) -> Unit,
    onUpdateStylePen: (defaultStyle: String, note: String, scale: String, penLevel: String, genre: String) -> Unit,
    onAddManualFact: (kind: String, name: String, details: String, location: String, status: String, payoff: String) -> Unit,
    onAdoptFact: (String) -> Unit,
    onAdoptAllFacts: () -> Unit,
    onDeleteFact: (String) -> Unit,
    onToggleFactResolved: (String, Boolean) -> Unit,
    onRecallForeshadowing: (StoryFactModel) -> Unit,
    onAddScratchpad: (text: String, tag: String) -> Unit,
    onDeleteScratchpad: (String) -> Unit,
    onStreamBootstrapIdea: () -> Unit,
    onSwitchBranch: (String) -> Unit,
    onPromoteBranch: (String) -> Unit,
    onPruneOrRestoreBranch: (String, Boolean) -> Unit,
    onRestoreCheckpoint: (String) -> Unit,
    onExportBook: (markdown: Boolean) -> Unit,
    onDeleteBook: () -> Unit = {},
    onOpenCoCreateCharacter: (
        existing: CharacterModel?, draftName: String, draftFaction: String, draftVoice: String,
        draftDetails: String, draftRelations: String, draftAliases: String, draftTier: String,
        draftRank: Int?, draftStatus: String, draftEnabled: Boolean, focusField: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _ -> },
    onOpenCoCreateWorldRule: (
        existing: WorldRuleModel?, kind: String, draftName: String, draftDetails: String,
        draftEnabled: Boolean, focusField: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    onOpenCoCreatePlanNode: (
        existing: PlanNodeModel?, parentId: String, kind: String, draftTitle: String,
        draftGoal: String, draftDetails: String, draftPov: String, draftPlace: String,
        draftHook: String, draftAvoid: String, chapterNumber: Int?, targetWords: Int, focusField: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val extra = LocalMoyeColors.current
    var selectedTab by remember { mutableIntStateOf(0) }

    var editingCharacter by remember { mutableStateOf<CharacterModel?>(null) }
    var addingCharacter by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<WorldRuleModel?>(null) }
    var addingRuleKind by remember { mutableStateOf<String?>(null) }

    var editingPlanNode by remember { mutableStateOf<PlanNodeModel?>(null) }
    var addingPlanSpec by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showOutlineStudio by remember { mutableStateOf(false) }
    var showStyleSheet by remember { mutableStateOf(false) }
    var showAddFactSheet by remember { mutableStateOf(false) }
    var showAddScratchpadSheet by remember { mutableStateOf(false) }
    var showDeleteBookDialog by remember { mutableStateOf(false) }

    val pendingCount = remember(workspace.facts) { workspace.facts.count { it.group == "pending" } }

    // Full-Screen Immersive「总纲策划室」
    if (showOutlineStudio) {
        BackHandler { showOutlineStudio = false }
        OutlineArchitectStudio(
            workspace = workspace,
            streamState = streamState,
            onClose = { showOutlineStudio = false },
            onSaveSkeleton = onSaveStorySkeleton,
            onSaveIntentOutline = onUpdateIntentOutline,
            onDeriveSkeleton = onStreamDeriveSkeleton,
            onArchitectOutline = onStreamArchitectOutline,
            onCritiqueOutline = onStreamCritiqueOutline,
            onRollNextThree = {
                showOutlineStudio = false
                selectedTab = 1
                onRollNextThreeChapters()
            },
            onCancelStream = onCancelStream,
            onDismissStream = onDismissStream
        )
        return
    }

    Scaffold(
        containerColor = extra.paperBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = extra.paperBg),
                navigationIcon = {
                    IconButton(onClick = onBackToEditor) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回写作", tint = extra.ink)
                    }
                },
                title = {
                    Column {
                        Text(workspace.summary.title, style = MaterialTheme.typography.titleMedium, color = extra.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("故事资料 · 设定 / 总纲 / 记忆", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                    }
                },
                actions = {
                    IconButton(onClick = { showDeleteBookDialog = true }) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "删除作品",
                            tint = extra.diffRemovedText.copy(alpha = 0.85f)
                        )
                    }
                    Button(
                        onClick = onBackToEditor,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("去写作", fontSize = 12.sp)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = extra.paperBg) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("设定", fontSize = 12.sp) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("大纲", fontSize = 12.sp) })
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(if (pendingCount > 0) "记忆($pendingCount)" else "记忆", fontSize = 12.sp) }
                )
                Tab(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    text = {
                        val badge = if (ledgerAuditIssues.isNotEmpty()) "(${ledgerAuditIssues.size})" else ""
                        Text("账本$badge", fontSize = 12.sp)
                    }
                )
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("运营", fontSize = 12.sp) })
            }

            when (selectedTab) {
                0 -> WorldAndCharactersTab(
                    workspace = workspace,
                    onAddCharacter = { addingCharacter = true },
                    onEditCharacter = { editingCharacter = it },
                    onAddRule = { kind -> addingRuleKind = kind },
                    onEditRule = { editingRule = it },
                    onToggleKnowledge = onToggleKnowledge,
                    onDeleteKnowledge = onDeleteKnowledge,
                    onStreamBootstrapIdea = onStreamBootstrapIdea
                )

                1 -> OutlineAndStyleTab(
                    workspace = workspace,
                    streamState = streamState,
                    onOpenOutlineStudio = { showOutlineStudio = true },
                    onEditStyle = { showStyleSheet = true },
                    onAddNode = { parentId, kind -> addingPlanSpec = parentId to kind },
                    onEditNode = { editingPlanNode = it },
                    onDeleteNode = onDeletePlanNode,
                    onApplyNode = onApplyPlanNode,
                    onRollNextThree = onRollNextThreeChapters,
                    onCancelStream = onCancelStream,
                    onAdoptRolledPlan = onAdoptRolledPlan,
                    onDismissStream = onDismissStream
                )

                2 -> MemoryAndHistoryTab(
                    workspace = workspace,
                    onAddManualFact = { showAddFactSheet = true },
                    onAdoptFact = onAdoptFact,
                    onAdoptAllFacts = onAdoptAllFacts,
                    onDeleteFact = onDeleteFact,
                    onToggleFactResolved = onToggleFactResolved,
                    onRecallForeshadowing = onRecallForeshadowing,
                    onAddScratchpadClick = { showAddScratchpadSheet = true },
                    onDeleteScratchpad = onDeleteScratchpad,
                    onPromoteScratchpadToFact = { note ->
                        onAddManualFact("thread", note.text.take(24), note.text, "", "", "")
                    },
                    onSwitchBranch = onSwitchBranch,
                    onPromoteBranch = onPromoteBranch,
                    onPruneOrRestoreBranch = onPruneOrRestoreBranch,
                    onRestoreCheckpoint = onRestoreCheckpoint,
                    onExportBook = onExportBook,
                    onDeleteBook = { showDeleteBookDialog = true }
                )

                3 -> LedgerStudioTab(
                    snapshot = ledgerSnapshot,
                    auditIssues = ledgerAuditIssues,
                    currentChapterNumber = workspace.draft.chapterNumber,
                    onSelectChapterCursor = onSelectLedgerChapterCursor,
                    onImportFromLegacy = onImportLegacyToLedger,
                    onRunLocalAudit = onRunLedgerLocalAudit,
                    onAddLadder = onAddLedgerLadder,
                    onAddManualChange = onAddManualLedgerChange,
                    onAddEntity = onAddLedgerEntity
                )

                4 -> CommercialStudioTab(
                    chapters = workspace.chapters,
                    publishedChapters = publishedChapters,
                    stockpile = stockpileStats,
                    platformConfig = platformConfig,
                    benchmarkSummary = benchmarkSummary,
                    benchmarkLoading = benchmarkLoading,
                    benchmarkError = benchmarkError,
                    ngramOverlapRatio = ngramOverlapRatio,
                    marketTopics = marketTopics,
                    marketLoading = marketLoading,
                    marketError = marketError,
                    metricsRows = metricsRows,
                    retentionDiagnosis = retentionDiagnosis,
                    dataDiagnoseReport = dataDiagnoseReport,
                    dataDiagnoseLoading = dataDiagnoseLoading,
                    onToggleChapterPublished = onToggleChapterPublished,
                    onSavePlatformConfig = onSavePlatformConfig,
                    onAnalyzeBenchmark = onAnalyzeBenchmark,
                    onMapBenchmarkToOutline = { hint ->
                        selectedTab = 1
                        onMapBenchmarkToOutline(hint)
                    },
                    onCheckDraftSimilarity = onCheckDraftSimilarity,
                    onAnalyzeMarketTopics = onAnalyzeMarketTopics,
                    onApplyTopicToBookIntent = { topic ->
                        selectedTab = 1
                        onApplyTopicToBookIntent(topic)
                    },
                    onImportMetricsPaste = onImportMetricsPaste,
                    onRunAiDataDiagnose = onRunAiDataDiagnose
                )
            }
        }
    }

    /* ---------- Spacious ModalBottomSheets (Replacing ALL Cramped AlertDialogs) ---------- */

    if (addingCharacter || editingCharacter != null) {
        CharacterEditorSheet(
            existing = editingCharacter,
            streamState = streamState,
            onDismiss = {
                addingCharacter = false
                editingCharacter = null
                if (streamState is StreamState.Ready && streamState.kind == StreamTaskKind.CHARACTER_VOICE_FILL) {
                    onDismissStream()
                }
            },
            onAiFill = onStreamCharacterVoiceFill,
            onConsumeAiFill = onDismissStream,
            onCoCreate = { draftName, draftFaction, draftVoice, draftDetails, draftRelations, draftAliases, draftTier, draftRank, draftStatus, draftEnabled, focusField ->
                val target = editingCharacter
                addingCharacter = false
                editingCharacter = null
                onOpenCoCreateCharacter(
                    target, draftName, draftFaction, draftVoice, draftDetails, draftRelations,
                    draftAliases, draftTier, draftRank, draftStatus, draftEnabled, focusField
                )
            },
            onSave = { name, details, voice, aliases, faction, tier, rank, relations, status, enabled ->
                onSaveCharacter(editingCharacter?.id, name, details, voice, aliases, faction, tier, rank, relations, status, enabled)
                addingCharacter = false
                editingCharacter = null
            }
        )
    }

    if (addingRuleKind != null || editingRule != null) {
        val kind = editingRule?.kind ?: addingRuleKind ?: "static"
        WorldRuleEditorSheet(
            existing = editingRule,
            kind = kind,
            onDismiss = { addingRuleKind = null; editingRule = null },
            onCoCreate = { draftName, draftDetails, draftEnabled, focusField ->
                val target = editingRule
                addingRuleKind = null
                editingRule = null
                onOpenCoCreateWorldRule(target, kind, draftName, draftDetails, draftEnabled, focusField)
            },
            onSave = { name, details, enabled ->
                onSaveWorldRule(editingRule?.id, kind, name, details, enabled)
                addingRuleKind = null
                editingRule = null
            }
        )
    }

    if (addingPlanSpec != null || editingPlanNode != null) {
        val parentId = editingPlanNode?.parentId ?: addingPlanSpec?.first.orEmpty()
        val kind = editingPlanNode?.kind ?: addingPlanSpec?.second ?: "volume"
        val defaultChapNum = editingPlanNode?.chapterNumber?.takeIf { it > 0 } ?: (workspace.chapters.size + 1)
        PlanNodeEditorSheet(
            existing = editingPlanNode,
            kind = kind,
            defaultChapterNumber = defaultChapNum,
            onDismiss = { addingPlanSpec = null; editingPlanNode = null },
            onCoCreate = { draftTitle, draftGoal, draftDetails, draftPov, draftPlace, draftHook, draftAvoid, chapNum, words, focusField ->
                val target = editingPlanNode
                addingPlanSpec = null
                editingPlanNode = null
                onOpenCoCreatePlanNode(
                    target, parentId, kind, draftTitle, draftGoal, draftDetails, draftPov,
                    draftPlace, draftHook, draftAvoid, chapNum, words, focusField
                )
            },
            onSave = { title, goal, details, pov, place, hook, avoid, chapNum, words ->
                onSavePlanNode(editingPlanNode?.id, parentId, kind, title, goal, details, pov, place, hook, avoid, chapNum, words)
                addingPlanSpec = null
                editingPlanNode = null
            }
        )
    }

    if (showStyleSheet) {
        StyleEditorSheet(
            workspace = workspace,
            onDismiss = { showStyleSheet = false },
            onSave = { styleId, note, scale, pen, genre ->
                onUpdateStylePen(styleId, note, scale, pen, genre)
                showStyleSheet = false
            }
        )
    }

    if (showAddFactSheet) {
        AddFactSheet(
            onDismiss = { showAddFactSheet = false },
            onSave = { kind, name, details, location, status, payoff ->
                onAddManualFact(kind, name, details, location, status, payoff)
                showAddFactSheet = false
            }
        )
    }

    if (showAddScratchpadSheet) {
        AddScratchpadSheet(
            onDismiss = { showAddScratchpadSheet = false },
            onSave = { text, tag ->
                onAddScratchpad(text, tag)
                showAddScratchpadSheet = false
            }
        )
    }

    if (showDeleteBookDialog) {
        CountdownConfirmDialog(
            title = "删除作品（移入回收站）",
            message = "《${workspace.summary.title}》及其全部分支、细纲与历史快照会先移入回收站，不会直接物理销毁，随时可在「设置 → 作品回收站」恢复。",
            confirmLabel = "移入回收站",
            countdownSeconds = 3,
            isDestructive = true,
            requireSecondStep = false,
            onConfirm = {
                showDeleteBookDialog = false
                onDeleteBook()
            },
            onDismiss = { showDeleteBookDialog = false }
        )
    }
}

/**
 * Full-Screen Immersive「总纲策划室」:
 * Layer 1: 6-Card One-Page Story Canvas (GuidedStory.skeleton) with 大神心法 tips & AI derivation
 * Layer 2: Spacious Serif Master Outline Editor + 4 Web-Novel Templates + Role 0 Architect Streaming + Diff Preview + Critique
 * Layer 3: One-Tap Roll First Volume & First 3 Chapters
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun OutlineArchitectStudio(
    workspace: BookWorkspaceData,
    streamState: StreamState,
    onClose: () -> Unit,
    onSaveSkeleton: (Map<String, String>, Boolean) -> Unit,
    onSaveIntentOutline: (String, String) -> Unit,
    onDeriveSkeleton: (String) -> Unit,
    onArchitectOutline: (String, Map<String, String>, String) -> Unit,
    onCritiqueOutline: (String, Map<String, String>) -> Unit,
    onRollNextThree: () -> Unit,
    onCancelStream: () -> Unit,
    onDismissStream: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val skeletonDraft = remember(workspace.summary.id) {
        mutableStateMapOf<String, String>().apply {
            MoyeDomainBridge.skeletonSpecs.forEach { spec ->
                val v = workspace.skeleton[spec.key].orEmpty()
                put(spec.key, if (spec.key == "core" && v.isBlank()) workspace.summary.intent.take(spec.maxChars) else v)
            }
        }
    }
    var intentText by remember(workspace.summary.id) { mutableStateOf(workspace.summary.intent) }
    var outlineText by remember(workspace.summary.id) { mutableStateOf(workspace.outlineText) }
    var selectedTemplateName by remember { mutableStateOf("") }

    // Apply AI-derived 6-card skeleton into draft fields when ready
    LaunchedEffect(streamState) {
        if (streamState is StreamState.Ready && streamState.kind == StreamTaskKind.SKELETON_DERIVE && streamState.proposedSkeleton.isNotEmpty()) {
            streamState.proposedSkeleton.forEach { (k, v) -> skeletonDraft[k] = v }
            if (intentText.isBlank()) {
                intentText = streamState.proposedSkeleton["core"].orEmpty()
            }
            onDismissStream()
        }
    }

    val totalSkeletonChars = MoyeDomainBridge.skeletonSpecs.sumOf { skeletonDraft[it.key].orEmpty().trim().length }
    val allSixFilled = MoyeDomainBridge.skeletonSpecs.all { skeletonDraft[it.key].orEmpty().trim().isNotEmpty() }
    val skeletonValid = allSixFilled && totalSkeletonChars <= MoyeDomainBridge.SKELETON_TOTAL_LIMIT

    val isDeriving = streamState is StreamState.Streaming && streamState.kind == StreamTaskKind.SKELETON_DERIVE
    val isArchitecting = streamState is StreamState.Streaming && streamState.kind == StreamTaskKind.OUTLINE_ARCHITECT
    val isCritiquing = streamState is StreamState.Streaming && streamState.kind == StreamTaskKind.OUTLINE_CRITIQUE
    val architectReady = (streamState as? StreamState.Ready)?.takeIf { it.kind == StreamTaskKind.OUTLINE_ARCHITECT }
    val critiqueReady = (streamState as? StreamState.Ready)?.takeIf { it.kind == StreamTaskKind.OUTLINE_CRITIQUE }

    Scaffold(
        containerColor = extra.paperBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = extra.paperBg),
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回设定页", tint = extra.ink)
                    }
                },
                title = {
                    Column {
                        Text("总纲策划室", style = MaterialTheme.typography.titleLarge, color = extra.ink)
                        Text("《${workspace.summary.title}》 · 一页纸立项与全书蓝图", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            onSaveIntentOutline(intentText.ifBlank { skeletonDraft["core"].orEmpty() }, outlineText)
                            if (skeletonValid) {
                                onSaveSkeleton(skeletonDraft.toMap(), true)
                            }
                            onClose()
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 10.dp)
                    ) {
                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("保存", fontSize = 12.sp)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // LAYER 1: 6-Card One-Page Story Canvas (GuidedStory.skeleton)
            MoyeCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("第一层 · 一页纸故事画布（立项 6 要素）", style = MaterialTheme.typography.titleMedium, color = extra.ink)
                            Text(
                                text = "只填第 1 格也可点右侧让 AI 帮你推演补齐 · 合计 $totalSkeletonChars/${MoyeDomainBridge.SKELETON_TOTAL_LIMIT} 字",
                                fontSize = 11.sp,
                                color = if (totalSkeletonChars > MoyeDomainBridge.SKELETON_TOTAL_LIMIT) extra.diffRemovedText else extra.mutedInk
                            )
                        }
                        if (workspace.skeletonConfirmed) {
                            SoftPill("已立项")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onDeriveSkeleton(skeletonDraft["core"].orEmpty().ifBlank { intentText }) },
                            enabled = !isDeriving && !isArchitecting && !isCritiquing,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (isDeriving) "推演画布中…" else "AI 推演故事画布", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onSaveSkeleton(skeletonDraft.toMap(), true) },
                            enabled = skeletonValid,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Check, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("锁定六要素", fontSize = 12.sp)
                        }
                    }

                    if (isDeriving) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PulsingInkDot()
                            Text("总纲策划正在推演其余 5 格要素…", fontSize = 12.sp, color = extra.accent, modifier = Modifier.weight(1f))
                            TextButton(onClick = onCancelStream) { Text("停止", fontSize = 12.sp) }
                        }
                    }

                    MoyeDomainBridge.skeletonSpecs.forEach { spec ->
                        MoyeTextField(
                            value = skeletonDraft[spec.key].orEmpty(),
                            onValueChange = { skeletonDraft[spec.key] = it },
                            label = spec.title,
                            placeholder = spec.placeholder,
                            helperText = spec.masterTip,
                            maxChars = spec.maxChars,
                            minLines = if (spec.key == "firstThree") 3 else 2,
                            maxLines = 5
                        )
                    }
                }
            }

            // LAYER 2: Spacious Full-Book Outline Editor + 4 Templates + Role 0 Architect
            MoyeCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("第二层 · 全书总纲与分卷蓝图", style = MaterialTheme.typography.titleMedium, color = extra.ink)
                    Text("可先点一套网文结构模板打底，再让 0 号「总纲策划」扩写或挑漏洞（先看 Diff 再采纳，绝不覆盖手写稿）", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(MoyeDomainBridge.outlineTemplates, key = { it.id }) { tpl ->
                            FilterChip(
                                selected = selectedTemplateName == tpl.name,
                                onClick = {
                                    selectedTemplateName = tpl.name
                                    if (outlineText.isBlank()) {
                                        outlineText = tpl.body
                                    } else {
                                        outlineText = outlineText.trimEnd() + "\n\n" + tpl.body
                                    }
                                },
                                label = { Text("${tpl.name} · ${tpl.tagline}", fontSize = 11.5.sp) }
                            )
                        }
                    }

                    MoyeTextField(
                        value = outlineText,
                        onValueChange = { outlineText = it },
                        label = "全书总纲正文（${outlineText.length} 字）",
                        placeholder = "在这里写下分卷大纲、中期反转与终局方向；也可以直接点下方「AI 扩写总纲」起草第一版…",
                        minLines = 10,
                        maxLines = 22,
                        useSerif = true
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onArchitectOutline(selectedTemplateName, skeletonDraft.toMap(), outlineText) },
                            enabled = !isArchitecting && !isCritiquing && !isDeriving,
                            modifier = Modifier.weight(1.25f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (outlineText.isBlank()) "AI 起草总纲" else "AI 扩写深化", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { onCritiqueOutline(outlineText, skeletonDraft.toMap()) },
                            enabled = !isArchitecting && !isCritiquing && !isDeriving && outlineText.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.Search, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("挑总纲漏洞", fontSize = 12.sp)
                        }
                    }

                    if (isArchitecting || isCritiquing) {
                        val streaming = streamState as StreamState.Streaming
                        Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.4f))) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PulsingInkDot()
                                    Spacer(Modifier.width(8.dp))
                                    Text("${streaming.label} · ${streaming.accumulated.length} 字", style = MaterialTheme.typography.titleSmall, color = extra.accent, modifier = Modifier.weight(1f))
                                    TextButton(onClick = onCancelStream) { Text("停笔", fontSize = 12.sp) }
                                }
                                Text(streaming.accumulated.ifBlank { "正在推敲主线结构与伏笔埋点……" }, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                            }
                        }
                    }

                    if (architectReady != null) {
                        Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, border = BorderStroke(1.2.dp, extra.accent.copy(alpha = 0.5f))) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("总纲策划草案（请审阅后决定是否采纳）", style = MaterialTheme.typography.titleSmall, color = extra.accent)
                                if (architectReady.originalText.isNotBlank()) {
                                    ProseDiffView(original = architectReady.originalText, revised = architectReady.text, useSerif = true)
                                } else {
                                    Text(architectReady.text, style = MaterialTheme.typography.bodyMedium, color = extra.ink)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            outlineText = architectReady.text
                                            onSaveIntentOutline(intentText.ifBlank { skeletonDraft["core"].orEmpty() }, architectReady.text)
                                            onDismissStream()
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text("采纳并保存总纲", fontSize = 12.sp) }
                                    OutlinedButton(onClick = onDismissStream, shape = RoundedCornerShape(10.dp)) { Text("放弃草案", fontSize = 12.sp) }
                                }
                            }
                        }
                    }

                    if (critiqueReady != null) {
                        Surface(shape = RoundedCornerShape(12.dp), color = extra.brass.copy(alpha = 0.10f), border = BorderStroke(1.dp, extra.brass.copy(alpha = 0.4f))) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Lightbulb, null, tint = extra.brass, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("主编漏洞诊断报告", style = MaterialTheme.typography.titleSmall, color = extra.brass, modifier = Modifier.weight(1f))
                                    IconButton(onClick = onDismissStream, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Rounded.Close, null, tint = extra.mutedInk, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Text(critiqueReady.text, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                            }
                        }
                    }
                }
            }

            // LAYER 3: One-Tap Roll Down to Volume 1 & First 3 Chapters
            MoyeCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("第三层 · 往下拆解前 3 章细纲", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                        Text("把上面定好的总纲自动落成第一卷与未来 3 章的场景细纲", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                    }
                    Button(
                        onClick = {
                            onSaveIntentOutline(intentText.ifBlank { skeletonDraft["core"].orEmpty() }, outlineText)
                            if (skeletonValid) onSaveSkeleton(skeletonDraft.toMap(), true)
                            onRollNextThree()
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("拆前 3 章", fontSize = 12.sp)
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun WorldAndCharactersTab(
    workspace: BookWorkspaceData,
    onAddCharacter: () -> Unit,
    onEditCharacter: (CharacterModel) -> Unit,
    onAddRule: (String) -> Unit,
    onEditRule: (WorldRuleModel) -> Unit,
    onToggleKnowledge: (String, Boolean) -> Unit,
    onDeleteKnowledge: (String) -> Unit,
    onStreamBootstrapIdea: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val staticRules = workspace.worldRules.filter { it.kind == "static" }
    val dynamicRules = workspace.worldRules.filter { it.kind != "static" }
    val voiceAlerts = remember(workspace.characters) { ProseRadar.checkCastVoices(workspace.characters) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "人物档案（${workspace.characters.size}）",
                subtitle = "本场在场角色（含别名）会自动优先注入 AI 提示词，避免串腔",
                trailing = {
                    Button(onClick = onAddCharacter, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("加人物", fontSize = 12.sp)
                    }
                }
            )
        }

        if (voiceAlerts.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extra.accentSoft.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.WarningAmber, null, tint = extra.accent, modifier = Modifier.size(16.dp))
                            Text("本地口吻体检提醒", style = MaterialTheme.typography.titleSmall, color = extra.accent)
                        }
                        voiceAlerts.forEach { alert ->
                            Text("· ${alert.title}：${alert.detail}", style = MaterialTheme.typography.bodySmall, color = extra.ink)
                        }
                    }
                }
            }
        }

        if (workspace.characters.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EmptyPlaceholder(
                        title = "还没有人物卡",
                        body = "给主要角色写一句具体的「说话口吻」（如：短句、不爱解释、总先反问），能让对话彻底摆脱 AI 同腔。",
                        actionLabel = "添加第一个人物",
                        onAction = onAddCharacter
                    )
                    if (workspace.summary.intent.isNotBlank()) {
                        OutlinedButton(
                            onClick = onStreamBootstrapIdea,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("按故事想法让 AI 一键生成开局人物与铁律")
                        }
                    }
                }
            }
        } else {
            items(workspace.characters, key = { it.id }) { ch ->
                MoyeCard(onClick = { onEditCharacter(ch) }) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(38.dp).clip(CircleShape).background(extra.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(ch.name.take(1), color = extra.accent, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif, fontSize = 16.sp)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(ch.name, style = MaterialTheme.typography.titleMedium, color = extra.ink)
                                    SoftPill(MoyeDomainBridge.characterStatusLabel(ch.dynamicStatus), extra.subtleSurface, extra.mutedInk)
                                    if (ch.faction.isNotBlank()) SoftPill(ch.faction)
                                }
                                if (ch.aliases.isNotEmpty() || ch.powerTier.isNotBlank() || ch.powerRank != null) {
                                    Text(
                                        listOfNotNull(
                                            ch.aliases.takeIf { it.isNotEmpty() }?.let { "别名：${it.joinToString("、")}" },
                                            ch.powerTier.takeIf { it.isNotBlank() }?.let { "实力：$it" },
                                            ch.powerRank?.let { "战力序位 $it/100" }
                                        ).joinToString(" · "),
                                        fontSize = 11.sp,
                                        color = extra.mutedInk
                                    )
                                }
                            }
                            Switch(checked = ch.enabled, onCheckedChange = { onToggleKnowledge(ch.id, it) })
                        }

                        if (ch.voice.isNotBlank()) {
                            Text(
                                text = "口吻：${ch.voice}",
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.accent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(extra.accentSoft.copy(alpha = 0.65f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                        Text(ch.details, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (ch.staleReason.isNotBlank()) {
                            Text("⚠ 待重核：${ch.staleReason}", fontSize = 11.sp, color = extra.brass)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onEditCharacter(ch) }) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("编辑", fontSize = 12.sp)
                            }
                            TextButton(onClick = { onDeleteKnowledge(ch.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("删除", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "静态世界铁律（${staticRules.size}）",
                subtitle = "作者确立的硬规则，每次生成强制携带",
                trailing = {
                    OutlinedButton(onClick = { onAddRule("static") }, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Text("加铁律", fontSize = 12.sp)
                    }
                }
            )
        }
        items(staticRules, key = { it.id }) { rule ->
            RuleCard(rule, onEdit = { onEditRule(rule) }, onToggle = { onToggleKnowledge(rule.id, it) }, onDelete = { onDeleteKnowledge(rule.id) })
        }

        item {
            SectionHeader(
                title = "动态世界设定（${dynamicRules.size}）",
                subtitle = "随剧情演变的势力、地点与物品规则",
                trailing = {
                    OutlinedButton(onClick = { onAddRule("dynamic") }, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Text("加设定", fontSize = 12.sp)
                    }
                }
            )
        }
        items(dynamicRules, key = { it.id }) { rule ->
            RuleCard(rule, onEdit = { onEditRule(rule) }, onToggle = { onToggleKnowledge(rule.id, it) }, onDelete = { onDeleteKnowledge(rule.id) })
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

@Composable
private fun RuleCard(
    rule: WorldRuleModel,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val extra = LocalMoyeColors.current
    MoyeCard(onClick = onEdit) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (rule.kind == "static") {
                    Icon(Icons.Rounded.Shield, null, tint = extra.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(rule.name, style = MaterialTheme.typography.titleSmall, color = extra.ink, modifier = Modifier.weight(1f))
                Switch(checked = rule.enabled, onCheckedChange = onToggle)
            }
            Text(rule.details, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onEdit) { Text("编辑", fontSize = 12.sp) }
                TextButton(onClick = onDelete) { Text("删除", fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun OutlineAndStyleTab(
    workspace: BookWorkspaceData,
    streamState: StreamState,
    onOpenOutlineStudio: () -> Unit,
    onEditStyle: () -> Unit,
    onAddNode: (parentId: String, kind: String) -> Unit,
    onEditNode: (PlanNodeModel) -> Unit,
    onDeleteNode: (String) -> Unit,
    onApplyNode: (String) -> Unit,
    onRollNextThree: () -> Unit,
    onCancelStream: () -> Unit,
    onAdoptRolledPlan: () -> Unit,
    onDismissStream: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val nextChapterNumber = workspace.chapters.size + 1
    val filledSkeletonCount = workspace.skeleton.values.count { it.isNotBlank() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Upgraded Entry Card into Full-Screen「总纲策划室」
        item {
            MoyeCard(onClick = onOpenOutlineStudio) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("总纲策划室", style = MaterialTheme.typography.titleMedium, color = extra.ink)
                                SoftPill(if (filledSkeletonCount >= 6) "6要素已齐" else "画布 $filledSkeletonCount/6")
                            }
                            Text("一页纸立项画布 · 网文总纲模板 · 0 号策划 AI 扩写与挑刺", fontSize = 11.sp, color = extra.mutedInk)
                        }
                        Button(
                            onClick = onOpenOutlineStudio,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text("进入策划室", fontSize = 12.sp) }
                    }
                    Text(
                        workspace.summary.intent.ifBlank { workspace.outlineText.take(120) }.ifBlank { "点这里进入全屏总纲策划室，填写一句话卖点即可推演全书蓝图。" },
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedInk,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        item {
            MoyeCard(onClick = onEditStyle) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("文风与去 AI 味笔法", style = MaterialTheme.typography.titleMedium, color = extra.ink)
                        val styleLabel = MoyeDomainBridge.writingStyles.firstOrNull { it.first == workspace.style.defaultStyle }?.second ?: "自定义"
                        Text(
                            "文风：$styleLabel · 笔法：${MoyeDomainBridge.penLevelLabel(workspace.style.penLevel)} · 题材：${workspace.style.genre.ifBlank { "自动" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.accent
                        )
                    }
                    TextButton(onClick = onEditStyle) { Text("调整") }
                }
            }
        }

        if (streamState is StreamState.Streaming && streamState.kind == StreamTaskKind.ROLL_PLAN) {
            item {
                MoyeCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PulsingInkDot()
                            Spacer(Modifier.width(8.dp))
                            Text("细纲编剧正在规划未来 3 章…", style = MaterialTheme.typography.titleSmall, color = extra.accent, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = onCancelStream) {
                                Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(16.dp))
                                Text("停止")
                            }
                        }
                        Text(streamState.accumulated.takeLast(320), style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                    }
                }
            }
        } else if (streamState is StreamState.Ready && streamState.kind == StreamTaskKind.ROLL_PLAN) {
            item {
                MoyeCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("未来 3 章细纲草案已生成", style = MaterialTheme.typography.titleMedium, color = extra.accent)
                        Text(streamState.text.take(600), style = MaterialTheme.typography.bodySmall, color = extra.ink)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onAdoptRolledPlan) { Text("合并到章节规划") }
                            TextButton(onClick = onDismissStream) { Text("放弃") }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "分层规划树（${workspace.planNodes.size}）",
                subtitle = "分卷 → 剧情弧 → 章节 → 场景",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onAddNode("", "volume") },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("+分卷", fontSize = 12.sp) }
                        Button(
                            onClick = onRollNextThree,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("AI 排3章", fontSize = 12.sp)
                        }
                    }
                }
            )
        }

        if (workspace.planNodes.isEmpty()) {
            item {
                EmptyPlaceholder(
                    title = "还没有章节规划",
                    body = "你可以先去上方「总纲策划室」定好大方向，或直接点右上角「AI 排 3 章」滚动安排后续剧情。",
                    actionLabel = "新建第一个分卷",
                    onAction = { onAddNode("", "volume") }
                )
            }
        } else {
            items(workspace.planNodes, key = { it.id }) { node ->
                val indentDp = (node.depth.coerceAtMost(3) * 14).dp
                val nextChildKind = when (node.kind) {
                    "volume" -> "arc"
                    "arc" -> "chapter"
                    "chapter" -> "scene"
                    else -> null
                }
                Surface(
                    onClick = { onEditNode(node) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (node.depth == 0) extra.cardBg else extra.paperBg,
                    border = BorderStroke(
                        1.dp,
                        if (node.kind == "chapter" && node.chapterNumber == nextChapterNumber) extra.accent else extra.divider
                    ),
                    modifier = Modifier.fillMaxWidth().padding(start = indentDp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SoftPill(
                                text = if (node.kind == "chapter") "第${node.chapterNumber}章" else MoyeDomainBridge.planKindLabel(node.kind),
                                containerColor = if (node.kind == "chapter" && node.chapterNumber == nextChapterNumber) extra.accentSoft else extra.subtleSurface,
                                contentColor = if (node.kind == "chapter" && node.chapterNumber == nextChapterNumber) extra.accent else extra.mutedInk
                            )
                            Text(node.title, style = MaterialTheme.typography.titleSmall, color = extra.ink, modifier = Modifier.weight(1f))
                            if (node.stale) SoftPill("待核对", extra.brass.copy(alpha = 0.18f), extra.brass)
                        }
                        if (node.goal.isNotBlank()) {
                            Text(node.goal, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                        }
                        if (node.hook.isNotBlank()) {
                            Text("钩子：${node.hook}", fontSize = 11.sp, color = extra.brass)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (node.kind == "chapter" && node.chapterNumber == nextChapterNumber) {
                                TextButton(onClick = { onApplyNode(node.id) }) { Text("填入当前草稿", fontSize = 12.sp) }
                            }
                            if (nextChildKind != null) {
                                TextButton(onClick = { onAddNode(node.id, nextChildKind) }) {
                                    Text("+${MoyeDomainBridge.planKindLabel(nextChildKind)}", fontSize = 12.sp)
                                }
                            }
                            TextButton(onClick = { onEditNode(node) }) { Text("编辑", fontSize = 12.sp) }
                            TextButton(onClick = { onDeleteNode(node.id) }) { Text("删除", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

@Composable
private fun MemoryAndHistoryTab(
    workspace: BookWorkspaceData,
    onAddManualFact: () -> Unit,
    onAdoptFact: (String) -> Unit,
    onAdoptAllFacts: () -> Unit,
    onDeleteFact: (String) -> Unit,
    onToggleFactResolved: (String, Boolean) -> Unit,
    onRecallForeshadowing: (StoryFactModel) -> Unit,
    onAddScratchpadClick: () -> Unit,
    onDeleteScratchpad: (String) -> Unit,
    onPromoteScratchpadToFact: (ScratchpadNote) -> Unit,
    onSwitchBranch: (String) -> Unit,
    onPromoteBranch: (String) -> Unit,
    onPruneOrRestoreBranch: (String, Boolean) -> Unit,
    onRestoreCheckpoint: (String) -> Unit,
    onExportBook: (Boolean) -> Unit,
    onDeleteBook: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val pending = remember(workspace.facts) { workspace.facts.filter { it.group == "pending" } }
    val allThreads = remember(workspace.facts) {
        workspace.facts.filter { it.group != "pending" && (it.group == "threads" || it.kind == "thread") }
    }
    val openThreads = remember(allThreads) { allThreads.filter { !it.resolved } }
    val resolvedThreads = remember(allThreads) { allThreads.filter { it.resolved } }
    val otherConfirmed = remember(workspace.facts) {
        workspace.facts.filter { it.group != "pending" && it.group != "threads" && it.kind != "thread" }
    }
    var showResolvedThreads by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // C8: Legacy StoryState pending facts hidden; Ledger tab is the single source of truth.
        if (false && pending.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "待确认候选记忆（${pending.size}）",
                    subtitle = "由 AI 从定稿章节提取并附带原文证据，勾一下才进入正史上下文",
                    trailing = {
                        Button(onClick = onAdoptAllFacts, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text("全部确认", fontSize = 12.sp)
                        }
                    }
                )
            }
            items(pending, key = { it.id }) { fact ->
                MoyeCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SoftPill(MoyeDomainBridge.factKindLabel(fact.kind), extra.brass.copy(alpha = 0.18f), extra.brass)
                            Text(fact.name, style = MaterialTheme.typography.titleSmall, color = extra.ink, modifier = Modifier.weight(1f))
                        }
                        Text(fact.details, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                        if (fact.sourceQuote.isNotBlank()) {
                            Text("原文证据：「${fact.sourceQuote}」", fontSize = 11.sp, color = extra.mutedInk)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onDeleteFact(fact.id) }) {
                                Icon(Icons.Rounded.Close, null, modifier = Modifier.size(16.dp))
                                Text("丢弃", fontSize = 12.sp)
                            }
                            Spacer(Modifier.width(6.dp))
                            Button(onClick = { onAdoptFact(fact.id) }, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("确认入库", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "全书伏笔雷达（未回收 ${openThreads.size}）",
                subtitle = "自动追踪每条伏笔已悬置多少章；标为「已回收」后 AI 不再反复提醒",
                trailing = {
                    OutlinedButton(onClick = onAddManualFact, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Text("埋伏笔", fontSize = 12.sp)
                    }
                }
            )
            if (allThreads.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    FilterChip(
                        selected = !showResolvedThreads,
                        onClick = { showResolvedThreads = false },
                        label = { Text("未回收 (${openThreads.size})") }
                    )
                    FilterChip(
                        selected = showResolvedThreads,
                        onClick = { showResolvedThreads = true },
                        label = { Text("已回收 (${resolvedThreads.size})") }
                    )
                }
            }
        }

        val displayedThreads = if (showResolvedThreads) resolvedThreads else openThreads
        if (displayedThreads.isEmpty()) {
            item {
                EmptyPlaceholder(
                    title = if (showResolvedThreads) "暂无已回收的伏笔" else "当前没有悬而未决的伏笔",
                    body = if (showResolvedThreads) "当你写完某条伏笔的兑现章节后，点一下「标已回收」，就会归档到这里。"
                    else "点「埋伏笔」手动记录，或在完章后让记忆官自动从正文提取伏笔线索。"
                )
            }
        } else {
            items(displayedThreads, key = { it.id }) { thread ->
                MoyeCard {
                    Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(thread.name, style = MaterialTheme.typography.titleSmall, color = extra.ink, modifier = Modifier.weight(1f))
                            if (thread.resolved) {
                                SoftPill("已回收", extra.subtleSurface, extra.mutedInk)
                            } else if (thread.hangingChapters > 0) {
                                SoftPill(
                                    "已悬置 ${thread.hangingChapters} 章",
                                    extra.brass.copy(alpha = if (thread.hangingChapters >= 3) 0.24f else 0.14f),
                                    extra.brass
                                )
                            } else {
                                SoftPill("埋设中", extra.accentSoft, extra.accent)
                            }
                            IconButton(onClick = { onDeleteFact(thread.id) }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = extra.mutedInk, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(thread.details, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                        if (thread.payoff.isNotBlank()) {
                            Text("预期回收：${thread.payoff}", fontSize = 11.sp, color = extra.brass)
                        }
                        if (thread.status.isNotBlank()) {
                            Text("状态：${thread.status}", fontSize = 11.sp, color = extra.mutedInk)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (!thread.resolved) {
                                TextButton(onClick = { onRecallForeshadowing(thread) }) {
                                    Icon(Icons.Rounded.Flag, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("在本章回收 →", fontSize = 12.sp)
                                }
                            }
                            TextButton(onClick = { onToggleFactResolved(thread.id, !thread.resolved) }) {
                                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(if (thread.resolved) "标回未回收" else "标已回收", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "已发生事实与状态记忆（${otherConfirmed.size}）",
                subtitle = "事件、人物动态、地点与关键物品归属"
            )
        }

        if (otherConfirmed.isEmpty()) {
            item {
                EmptyPlaceholder(
                    title = "暂无其他事实记忆",
                    body = "写完一章点「完章」后可一键提取，避免后面章节写错人物位置、伤势或物品归属。"
                )
            }
        } else {
            items(otherConfirmed.take(40), key = { it.id }) { fact ->
                MoyeCard {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SoftPill(MoyeDomainBridge.factKindLabel(fact.kind))
                            Text(fact.name, style = MaterialTheme.typography.titleSmall, color = extra.ink, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onDeleteFact(fact.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = extra.mutedInk, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(fact.details, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "随手灵感便签夹（${workspace.scratchpad.size}）",
                subtitle = "好台词、半夜灵光或删掉舍不得的句子",
                trailing = {
                    OutlinedButton(onClick = onAddScratchpadClick, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.StickyNote2, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("记便签", fontSize = 12.sp)
                    }
                }
            )
        }
        if (workspace.scratchpad.isEmpty()) {
            item {
                EmptyPlaceholder(
                    title = "灵感夹还是空的",
                    body = "写作途中也可以在键盘工具条点「便签」随手记，不打断码字节奏。"
                )
            }
        } else {
            items(workspace.scratchpad, key = { it.id }) { note ->
                MoyeCard {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SoftPill(note.tag)
                            Spacer(Modifier.weight(1f))
                            Text(note.createdAt.take(16).replace('T', ' '), fontSize = 10.sp, color = extra.mutedInk)
                        }
                        Text(note.text, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onPromoteScratchpadToFact(note) }) {
                                Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("转为伏笔", fontSize = 12.sp)
                            }
                            IconButton(onClick = { onDeleteScratchpad(note.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = extra.mutedInk, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(title = "剧情分支（${workspace.branches.size}）", subtitle = "改写历史章会自动分叉，正史与推演线互不干扰")
        }
        items(workspace.branches, key = { it.id }) { br ->
            MoyeCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.AccountTree, null, tint = if (br.isCurrent) extra.accent else extra.mutedInk, modifier = Modifier.size(18.dp))
                        Text(br.name, style = MaterialTheme.typography.titleSmall, color = extra.ink, modifier = Modifier.weight(1f))
                        if (br.isCurrent) SoftPill("当前")
                        if (br.isCanonical) SoftPill("正史", extra.brass.copy(alpha = 0.18f), extra.brass)
                        if (br.isPruned) SoftPill("已剪枝", extra.subtleSurface, extra.mutedInk)
                    }
                    Text("${br.chapterCount} 章 · ${br.time.take(19)}", fontSize = 11.sp, color = extra.mutedInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!br.isCurrent && !br.isPruned) {
                            OutlinedButton(onClick = { onSwitchBranch(br.id) }, shape = RoundedCornerShape(10.dp)) { Text("切换到此线", fontSize = 12.sp) }
                        }
                        if (!br.isCanonical && !br.isPruned) {
                            TextButton(onClick = { onPromoteBranch(br.id) }) { Text("设为正史", fontSize = 12.sp) }
                        }
                        if (!br.isCurrent && !br.isCanonical) {
                            TextButton(onClick = { onPruneOrRestoreBranch(br.id, !br.isPruned) }) {
                                Text(if (br.isPruned) "恢复分支" else "剪枝归档", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(title = "导出本书", subtitle = "导出当前分支正文与细纲，不含 API 密钥")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { onExportBook(false) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Description, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导出 TXT")
                }
                OutlinedButton(onClick = { onExportBook(true) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Description, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导出 Markdown")
                }
            }
        }

        item {
            SectionHeader(title = "作品管理", subtitle = "删除后会先进入「设置 → 作品回收站」，可随时恢复")
            OutlinedButton(
                onClick = onDeleteBook,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, extra.diffRemovedText.copy(alpha = 0.55f))
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = extra.diffRemovedText, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("删除这部作品（移入回收站）", color = extra.diffRemovedText)
            }
        }

        item {
            SectionHeader(title = "本书历史快照（最近 ${minOf(workspace.backups.size, 12)} 次）", subtitle = "每次重大操作前自动留档，随时可时光倒流")
        }
        items(workspace.backups.take(12), key = { it.id }) { cp ->
            MoyeCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.History, null, tint = extra.mutedInk, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cp.reason, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                        Text("${cp.chapterCount} 章 · ${cp.branchName} · ${cp.time.take(19)}", fontSize = 11.sp, color = extra.mutedInk)
                    }
                    TextButton(onClick = { onRestoreCheckpoint(cp.id) }) {
                        Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(16.dp))
                        Text("恢复", fontSize = 12.sp)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(40.dp)) }
    }
}

/* ---------- Spacious ModalBottomSheets ---------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterEditorSheet(
    existing: CharacterModel?,
    streamState: StreamState,
    onDismiss: () -> Unit,
    onAiFill: (name: String, faction: String, existingDetails: String) -> Unit,
    onConsumeAiFill: () -> Unit,
    onCoCreate: (
        draftName: String, draftFaction: String, draftVoice: String, draftDetails: String,
        draftRelations: String, draftAliases: String, draftTier: String, draftRank: Int?,
        draftStatus: String, draftEnabled: Boolean, focusField: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onSave: (String, String, String, String, String, String, Int?, String, String, Boolean) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var voice by remember { mutableStateOf(existing?.voice.orEmpty()) }
    var details by remember { mutableStateOf(existing?.details.orEmpty()) }
    var aliases by remember { mutableStateOf(existing?.aliases?.joinToString("、").orEmpty()) }
    var faction by remember { mutableStateOf(existing?.faction.orEmpty()) }
    var tier by remember { mutableStateOf(existing?.powerTier.orEmpty()) }
    var rank by remember { mutableStateOf(existing?.powerRank?.toString().orEmpty()) }
    var relations by remember { mutableStateOf(existing?.relations.orEmpty()) }
    var status by remember { mutableStateOf(existing?.dynamicStatus ?: "active") }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }

    val isFilling = streamState is StreamState.Streaming && streamState.kind == StreamTaskKind.CHARACTER_VOICE_FILL
    LaunchedEffect(streamState) {
        if (streamState is StreamState.Ready && streamState.kind == StreamTaskKind.CHARACTER_VOICE_FILL) {
            streamState.proposedCharacterFill?.let { sug ->
                if (sug.voice.isNotBlank()) voice = sug.voice
                if (sug.details.isNotBlank()) details = sug.details
                if (sug.relations.isNotBlank() && relations.isBlank()) relations = sug.relations
                if (sug.aliases.isNotBlank() && aliases.isBlank()) aliases = sug.aliases
            }
            onConsumeAiFill()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (existing == null) "新增人物卡" else "编辑人物：${existing.name}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = extra.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onCoCreate(
                            name, faction, voice, details, relations, aliases, tier,
                            rank.toIntOrNull()?.coerceIn(0, 100), status, enabled, ""
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("与 AI 商量", fontSize = 11.5.sp)
                }
                OutlinedButton(
                    onClick = { onAiFill(name.trim(), faction.trim(), details.trim()) },
                    enabled = name.isNotBlank() && !isFilling,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(if (isFilling) "补全中…" else "补全", fontSize = 11.5.sp)
                }
            }

            if (isFilling) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PulsingInkDot()
                    Text("正在为「$name」构思独一无二的说话口吻与小传…", fontSize = 12.sp, color = extra.accent)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoyeTextField(value = name, onValueChange = { name = it }, label = "人物姓名（必填）", maxChars = 80, singleLine = true, modifier = Modifier.weight(1.2f))
                MoyeTextField(value = faction, onValueChange = { faction = it }, label = "阵营 / 身份", maxChars = 80, singleLine = true, modifier = Modifier.weight(1f))
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            onCoCreate(
                                name, faction, voice, details, relations, aliases, tier,
                                rank.toIntOrNull()?.coerceIn(0, 100), status, enabled, "说话口吻"
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(13.dp), tint = extra.accent)
                        Spacer(Modifier.width(3.dp))
                        Text("商量口吻", fontSize = 11.5.sp, color = extra.accent)
                    }
                }
                MoyeTextField(
                    value = voice,
                    onValueChange = { voice = it },
                    label = "说话口吻（防串腔核心 · 强烈推荐填写）",
                    placeholder = "例：平时客气但嫌麻烦、碰上底线直接冷脸；典型台词一句",
                    maxChars = 400,
                    minLines = 2,
                    maxLines = 4
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = {
                            onCoCreate(
                                name, faction, voice, details, relations, aliases, tier,
                                rank.toIntOrNull()?.coerceIn(0, 100), status, enabled, "人物基础设定与执念"
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(13.dp), tint = extra.accent)
                        Spacer(Modifier.width(3.dp))
                        Text("商量小传与反差", fontSize = 11.5.sp, color = extra.accent)
                    }
                }
                MoyeTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = "人物基础设定与执念（必填）",
                    placeholder = "外貌记忆点、核心性格反差、最想要和最害怕的东西",
                    maxChars = 1200,
                    minLines = 3,
                    maxLines = 6
                )
            }
            MoyeTextField(value = aliases, onValueChange = { aliases = it }, label = "别名 / 外号（顿号分隔）", singleLine = true)
            MoyeTextField(value = relations, onValueChange = { relations = it }, label = "关键人物关系", maxChars = 400, minLines = 2, maxLines = 3)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoyeTextField(value = tier, onValueChange = { tier = it }, label = "实力 / 境界（可选）", maxChars = 80, singleLine = true, modifier = Modifier.weight(1.4f))
                MoyeTextField(
                    value = rank,
                    onValueChange = { rank = it.filter { c -> c.isDigit() }.take(3) },
                    label = "战力序位 (0-100)",
                    placeholder = "如 65",
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Text("当前动态状态", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MoyeDomainBridge.characterStatuses) { (key, label) ->
                    FilterChip(selected = status == key, onClick = { status = key }, label = { Text(label) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("启用此人物卡（参与 AI 上下文召回）", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = extra.ink)
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("取消") }
                Button(
                    onClick = {
                        if (name.isNotBlank() && details.isNotBlank()) {
                            onSave(name, details, voice, aliases, faction, tier, rank.toIntOrNull()?.coerceIn(0, 100), relations, status, enabled)
                        }
                    },
                    enabled = name.isNotBlank() && details.isNotBlank(),
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("保存人物卡") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorldRuleEditorSheet(
    existing: WorldRuleModel?,
    kind: String,
    onDismiss: () -> Unit,
    onCoCreate: (draftName: String, draftDetails: String, draftEnabled: Boolean, focusField: String) -> Unit = { _, _, _, _ -> },
    onSave: (String, String, Boolean) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var details by remember { mutableStateOf(existing?.details.orEmpty()) }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }
    val label = if (kind == "static") "静态世界铁律" else "动态世界设定"

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    (if (existing == null) "添加" else "编辑") + label,
                    style = MaterialTheme.typography.headlineSmall,
                    color = extra.ink,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onCoCreate(name, details, enabled, "") },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("与 AI 商量", fontSize = 11.5.sp)
                }
            }
            MoyeTextField(value = name, onValueChange = { name = it }, label = "规则名称", maxChars = 80, singleLine = true)
            MoyeTextField(value = details, onValueChange = { details = it }, label = "详细规则内容", maxChars = 1200, minLines = 4, maxLines = 8)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("启用此条设定", modifier = Modifier.weight(1f), color = extra.ink)
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("取消") }
                Button(
                    onClick = { if (name.isNotBlank() && details.isNotBlank()) onSave(name, details, enabled) },
                    enabled = name.isNotBlank() && details.isNotBlank(),
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("保存设定") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanNodeEditorSheet(
    existing: PlanNodeModel?,
    kind: String,
    defaultChapterNumber: Int,
    onDismiss: () -> Unit,
    onCoCreate: (
        draftTitle: String, draftGoal: String, draftDetails: String, draftPov: String,
        draftPlace: String, draftHook: String, draftAvoid: String,
        chapterNumber: Int?, targetWords: Int, focusField: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onSave: (String, String, String, String, String, String, String, Int?, Int) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var goal by remember { mutableStateOf(existing?.goal.orEmpty()) }
    var details by remember { mutableStateOf(existing?.details.orEmpty()) }
    var pov by remember { mutableStateOf(existing?.pov.orEmpty()) }
    var place by remember { mutableStateOf(existing?.place.orEmpty()) }
    var hook by remember { mutableStateOf(existing?.hook.orEmpty()) }
    var avoid by remember { mutableStateOf(existing?.avoid.orEmpty()) }
    var chapNum by remember { mutableStateOf(defaultChapterNumber.toString()) }
    var words by remember { mutableStateOf((existing?.targetWords ?: if (kind == "chapter") 2600 else 0).toString()) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    (if (existing == null) "新建" else "编辑") + MoyeDomainBridge.planKindLabel(kind),
                    style = MaterialTheme.typography.headlineSmall,
                    color = extra.ink,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onCoCreate(
                            title, goal, details, pov, place, hook, avoid,
                            if (kind == "chapter") chapNum.toIntOrNull() ?: defaultChapterNumber else null,
                            words.toIntOrNull() ?: 0,
                            ""
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("与 AI 商量", fontSize = 11.5.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoyeTextField(value = title, onValueChange = { title = it }, label = "名称（必填）", singleLine = true, modifier = Modifier.weight(1.5f))
                if (kind == "chapter") {
                    MoyeTextField(value = chapNum, onValueChange = { chapNum = it.filter { c -> c.isDigit() } }, label = "章节序号", singleLine = true, modifier = Modifier.weight(0.8f))
                }
            }
            MoyeTextField(value = goal, onValueChange = { goal = it }, label = "本段必须推进的目标", minLines = 2, maxLines = 4)
            MoyeTextField(value = details, onValueChange = { details = it }, label = "冲突、信息增量与变化", minLines = 2, maxLines = 4)
            MoyeTextField(value = hook, onValueChange = { hook = it }, label = "伏笔与章末钩子", singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoyeTextField(value = place, onValueChange = { place = it }, label = "时间与地点", singleLine = true, modifier = Modifier.weight(1f))
                MoyeTextField(value = pov, onValueChange = { pov = it }, label = "视角 / 出场人物", singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MoyeTextField(value = avoid, onValueChange = { avoid = it }, label = "不能提前揭露的事项", singleLine = true, modifier = Modifier.weight(1.4f))
                MoyeTextField(value = words, onValueChange = { words = it.filter { c -> c.isDigit() } }, label = "目标字数", singleLine = true, modifier = Modifier.weight(0.8f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("取消") }
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onSave(
                                title, goal, details, pov, place, hook, avoid,
                                if (kind == "chapter") chapNum.toIntOrNull() ?: defaultChapterNumber else null,
                                words.toIntOrNull() ?: 0
                            )
                        }
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("保存规划") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StyleEditorSheet(
    workspace: BookWorkspaceData,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var styleId by remember { mutableStateOf(workspace.style.defaultStyle) }
    var note by remember { mutableStateOf(workspace.style.note) }
    var scale by remember { mutableStateOf(workspace.style.languageScale) }
    var pen by remember { mutableStateOf(workspace.style.penLevel) }
    var genre by remember { mutableStateOf(workspace.style.genre) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("全书文风与去 AI 味笔法", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
            Text("默认文风", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MoyeDomainBridge.writingStyles) { (id, name) ->
                    FilterChip(selected = styleId == id, onClick = { styleId = id }, label = { Text(name) })
                }
            }
            MoyeTextField(value = note, onValueChange = { note = it }, label = "文风补充说明（可选）", maxChars = 300, minLines = 2, maxLines = 4)
            Text("表达尺度", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MoyeDomainBridge.languageScales.forEach { (id, label) ->
                    FilterChip(selected = scale == id, onClick = { scale = id }, label = { Text(label) })
                }
            }
            Text("去 AI 味笔法强度", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MoyeDomainBridge.penLevels) { (id, title, _) ->
                    FilterChip(selected = pen == id, onClick = { pen = id }, label = { Text(title) })
                }
            }
            Text("题材联动", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MoyeDomainBridge.genres) { g ->
                    FilterChip(selected = genre == g, onClick = { genre = g }, label = { Text(g) })
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("取消") }
                Button(onClick = { onSave(styleId, note, scale, pen, genre) }, modifier = Modifier.weight(1.4f), shape = RoundedCornerShape(12.dp)) { Text("保存文风设置") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddFactSheet(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var kind by remember { mutableStateOf("thread") }
    var name by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var payoff by remember { mutableStateOf("") }
    val kinds = listOf("thread" to "伏笔线索", "event" to "已发事件", "character" to "人物状态", "item" to "关键物品", "place" to "地点")

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("记录事实或伏笔", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(kinds) { (k, l) ->
                    FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(l) })
                }
            }
            MoyeTextField(value = name, onValueChange = { name = it }, label = "名称（必填）", singleLine = true)
            MoyeTextField(value = details, onValueChange = { details = it }, label = "具体内容（已发生事实）", minLines = 3, maxLines = 5)
            MoyeTextField(value = location, onValueChange = { location = it }, label = "地点（可选）", singleLine = true)
            MoyeTextField(value = payoff, onValueChange = { payoff = it }, label = "预计回收方式（伏笔可选）", singleLine = true)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("取消") }
                Button(
                    onClick = { if (name.isNotBlank() && details.isNotBlank()) onSave(kind, name, details, location, "", payoff) },
                    enabled = name.isNotBlank() && details.isNotBlank(),
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("存入记忆库") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddScratchpadSheet(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var noteText by remember { mutableStateOf("") }
    var noteTag by remember { mutableStateOf("灵感") }
    val tags = listOf("灵感", "金句台词", "反转点子", "待查细节")

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("存入灵感便签夹", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(tags) { tg ->
                    FilterChip(selected = noteTag == tg, onClick = { noteTag = tg }, label = { Text(tg) })
                }
            }
            MoyeTextField(value = noteText, onValueChange = { noteText = it }, label = "灵感内容", maxChars = 500, minLines = 3, maxLines = 6)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("取消") }
                Button(
                    onClick = { if (noteText.isNotBlank()) onSave(noteText.trim(), noteTag) },
                    enabled = noteText.isNotBlank(),
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("存入便签夹") }
            }
        }
    }
}
