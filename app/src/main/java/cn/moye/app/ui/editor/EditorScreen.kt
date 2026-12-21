package cn.moye.app.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.BookSearchHit
import cn.moye.app.BookWorkspaceData
import cn.moye.app.DirectorPlotCard
import cn.moye.app.DirectorTone
import cn.moye.app.EditorPrefs
import cn.moye.app.FindReplace
import cn.moye.app.ModelConfig
import cn.moye.app.MoyeDomainBridge
import cn.moye.app.MoyeUiState
import cn.moye.app.PacingModel
import cn.moye.app.PlotDirection
import cn.moye.app.ProseFormatter
import cn.moye.app.SaveStatus
import cn.moye.app.SceneBeat
import cn.moye.app.ScratchpadNote
import cn.moye.app.SmartPunctuation
import cn.moye.app.StoryFactModel
import cn.moye.app.StreamState
import cn.moye.app.StreamTaskKind
import cn.moye.app.TextUndoStack
import cn.moye.app.ui.components.InkBookCover
import cn.moye.app.ui.components.MoyeTextField
import cn.moye.app.ui.components.PulsingInkDot
import cn.moye.app.ui.components.QuickAiSetupSheet
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.components.formatWordCount
import cn.moye.app.ui.theme.LocalMoyeColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    state: MoyeUiState,
    workspace: BookWorkspaceData,
    onBackToShelf: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChapterReader: (Int) -> Unit,
    onApplyPlanNode: (String) -> Unit,
    onDraftTextChanged: (String, Int, Boolean) -> Unit,
    onDraftTitleChanged: (String) -> Unit,
    onUndo: () -> TextUndoStack.Snapshot?,
    onRedo: () -> TextUndoStack.Snapshot?,
    onFormatDraft: () -> Unit,
    onInsertOpening: (String) -> Unit,
    onUpdateDraftMeta: (String?, String?, Boolean?, PacingModel?) -> Unit,
    onRestoreDraftVersion: (String) -> Unit,
    onUpdatePrefs: ((EditorPrefs) -> EditorPrefs) -> Unit,
    onUpdatePenLevel: (String) -> Unit,
    onToggleFocusMode: () -> Unit,
    onStreamContinue: (extraHint: String, replacePrevious: Boolean) -> Unit,
    onStreamAbVariants: (extraHint: String) -> Unit,
    onStreamBeatCoach: (extraHint: String) -> Unit,
    onStreamWriteBeat: (SceneBeat) -> Unit,
    onStreamBreakBeats: () -> Unit,
    onAdoptSuggestedBeats: () -> Unit,
    onAddBeat: (title: String, detail: String) -> Unit,
    onToggleBeat: (String) -> Unit,
    onMoveBeat: (String, Int) -> Unit,
    onDeleteBeat: (String) -> Unit,
    onSendChat: (String) -> Unit,
    onClearChat: () -> Unit,
    onApplyIdeaToGoal: (String) -> Unit,
    onSaveForeshadowing: (title: String, detail: String) -> Unit,
    onAddScratchpad: (text: String, tag: String) -> Unit,
    onDeleteScratchpad: (String) -> Unit,
    onToggleFactResolved: (String, Boolean) -> Unit,
    onRecallForeshadowing: (StoryFactModel) -> Unit,
    onStartSprint: (minutes: Int) -> Unit,
    onStopSprint: () -> Unit,
    onDismissSprintReport: () -> Unit,
    onStartTts: (String) -> Unit,
    onStopTts: () -> Unit,
    onSetTtsRate: (Float) -> Unit,
    onStreamBootstrapIdea: () -> Unit,
    onStreamPlotDirections: () -> Unit,
    onStreamSelectionPolish: (start: Int, end: Int, instruction: String) -> Unit,
    onStreamNaturalize: (instruction: String) -> Unit,
    onStreamReview: () -> Unit,
    onStreamTitles: () -> Unit,
    onCancelStream: () -> Unit,
    onDismissStream: () -> Unit,
    onAdoptSegment: (String?) -> Unit,
    onAdoptSelectionPolish: (String) -> Unit,
    onAdoptNaturalizedDraft: (String) -> Unit,
    onAdoptTitle: (String) -> Unit,
    onAdoptBootstrapKit: () -> Unit,
    onSearchBook: (String, (List<BookSearchHit>) -> Unit) -> Unit,
    onFinishChapter: () -> Unit,
    onRunFinishMemoryWrapUp: () -> Unit,
    onStartNextChapterFromFinish: () -> Unit,
    onDismissFinish: () -> Unit,
    onSavePrimaryModel: (ModelConfig) -> Unit,
    onTestConnection: (ModelConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    onToggleLedgerProposalChange: (Int) -> Unit = {},
    onToggleLedgerProposalEntity: (Int) -> Unit = {},
    onConfirmLedgerProposal: () -> Unit = {},
    onDismissLedgerProposal: () -> Unit = {},
    onRunLedgerAudit: () -> Unit = {},
    onConsumeOpenDirector: () -> Unit = {},
    onGenerateDirectorCards: (String) -> Unit = {},
    onDraftWithDirectorCard: (DirectorPlotCard, DirectorTone, String) -> Unit = { _, _, _ -> },
    onOpenCoCreateChapterPlot: () -> Unit = {},
    onReviseLintHit: (cn.moye.app.LintHit) -> Unit = {},
    onFixCriticHardIssues: () -> Unit = {},
    onAnalyzeStyleSamples: (String) -> Unit = {},
    onSaveStylePortrait: (String) -> Unit = {},
    onDeleteStyleSample: (String) -> Unit = {},
    onChangeStyleSampleType: (String, String) -> Unit = { _, _ -> }
) {
    val extra = LocalMoyeColors.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val canvasScrollState = rememberScrollState()
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val imeVisible = WindowInsets.isImeVisible

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    var textValue by remember(workspace.summary.id, workspace.draft.id) {
        mutableStateOf(TextFieldValue(workspace.draft.text, TextRange(workspace.draft.text.length)))
    }
    LaunchedEffect(workspace.draft.text) {
        if (workspace.draft.text != textValue.text) {
            val safePos = textValue.selection.end.coerceIn(0, workspace.draft.text.length)
            textValue = TextFieldValue(workspace.draft.text, TextRange(safePos))
        }
    }

    var microHint by remember(workspace.draft.id) { mutableStateOf("") }
    var showReferenceSheet by remember { mutableStateOf(false) }
    var referenceInitialTab by remember { mutableIntStateOf(0) }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showPolishSheet by remember { mutableStateOf(false) }
    var polishWholeDraft by remember { mutableStateOf(false) }
    var pinnedSelStart by remember { mutableIntStateOf(-1) }
    var pinnedSelEnd by remember { mutableIntStateOf(-1) }
    var pinnedSelText by remember { mutableStateOf("") }
    var showCharacterPicker by remember { mutableStateOf(false) }
    var showFindReplace by remember { mutableStateOf(false) }
    var showBookSearch by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }
    var showFinishConfirm by remember { mutableStateOf(false) }
    var starterBannerDismissed by remember(workspace.draft.id) { mutableStateOf(false) }
    var bootstrapBannerDismissed by remember(workspace.summary.id) { mutableStateOf(false) }
    var showCoWriterChat by remember { mutableStateOf(false) }
    var showProseRadar by remember { mutableStateOf(false) }
    var showSprintPicker by remember { mutableStateOf(false) }
    var showAddBeatDialog by remember { mutableStateOf(false) }
    var showInspirationDeck by remember { mutableStateOf(false) }
    var showQuickAiSheet by remember { mutableStateOf(false) }
    var showDirectorSheet by remember { mutableStateOf(false) }
    var beatsExpanded by remember(workspace.draft.id) { mutableStateOf(workspace.draft.sceneBeats.isNotEmpty()) }

    LaunchedEffect(state.openDirectorOnEditorEnter) {
        if (state.openDirectorOnEditorEnter) {
            onConsumeOpenDirector()
            if (!state.aiConfig.isReady) {
                showQuickAiSheet = true
            } else {
                showDirectorSheet = true
            }
        }
    }

    LaunchedEffect(workspace.draft.sceneBeats.size) {
        if (workspace.draft.sceneBeats.isNotEmpty()) beatsExpanded = true
    }

    val studioOnlyKinds = remember {
        setOf(
            StreamTaskKind.ROLL_PLAN,
            StreamTaskKind.SKELETON_DERIVE,
            StreamTaskKind.OUTLINE_ARCHITECT,
            StreamTaskKind.OUTLINE_CRITIQUE,
            StreamTaskKind.CHARACTER_VOICE_FILL
        )
    }

    LaunchedEffect(state.streamState) {
        val st = state.streamState
        if (st is StreamState.Streaming &&
            st.kind != StreamTaskKind.SELECTION_POLISH &&
            st.kind != StreamTaskKind.NATURALIZE &&
            st.kind != StreamTaskKind.CO_WRITER_CHAT &&
            st.kind !in studioOnlyKinds
        ) {
            canvasScrollState.animateScrollTo(canvasScrollState.maxValue)
        } else if (st is StreamState.Ready &&
            st.kind != StreamTaskKind.SELECTION_POLISH &&
            st.kind != StreamTaskKind.NATURALIZE &&
            st.kind != StreamTaskKind.CO_WRITER_CHAT &&
            st.kind !in studioOnlyKinds
        ) {
            canvasScrollState.animateScrollTo(canvasScrollState.maxValue)
        }
    }

    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var currentMatchIndex by remember { mutableIntStateOf(0) }
    val matches = remember(textValue.text, findQuery, showFindReplace) {
        if (showFindReplace && findQuery.isNotEmpty()) FindReplace.findAll(textValue.text, findQuery) else emptyList()
    }

    val selStart = minOf(textValue.selection.start, textValue.selection.end).coerceIn(0, textValue.text.length)
    val selEnd = maxOf(textValue.selection.start, textValue.selection.end).coerceIn(0, textValue.text.length)
    val hasSelection = selEnd > selStart
    val currentWordCount = workspace.summary.draftWords

    LaunchedEffect(state.streamState) {
        val st = state.streamState
        if ((st is StreamState.Streaming && (st.kind == StreamTaskKind.SELECTION_POLISH || st.kind == StreamTaskKind.NATURALIZE)) ||
            (st is StreamState.Ready && (st.kind == StreamTaskKind.SELECTION_POLISH || st.kind == StreamTaskKind.NATURALIZE))
        ) {
            polishWholeDraft = (st as? StreamState.Streaming)?.kind == StreamTaskKind.NATURALIZE ||
                (st as? StreamState.Ready)?.kind == StreamTaskKind.NATURALIZE
            showPolishSheet = true
        }
    }

    fun applySmartInsert(res: SmartPunctuation.InsertResult) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        textValue = TextFieldValue(res.text, TextRange(res.selectionStart, res.selectionEnd))
        onDraftTextChanged(res.text, res.selectionEnd, true)
    }

    fun insertAtCursor(token: String) {
        applySmartInsert(SmartPunctuation.insert(textValue.text, textValue.selection.start, textValue.selection.end, token))
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !state.focusMode,
        drawerContent = {
            EditorOutlineDrawer(
                workspace = workspace,
                onBackToShelf = { scope.launch { drawerState.close() }; onBackToShelf() },
                onOpenStudio = { scope.launch { drawerState.close() }; onOpenStudio() },
                onOpenChapter = { idx -> scope.launch { drawerState.close() }; onOpenChapterReader(idx) },
                onSelectDraft = { scope.launch { drawerState.close() } },
                onApplyPlanNode = { nodeId -> scope.launch { drawerState.close() }; onApplyPlanNode(nodeId) }
            )
        }
    ) {
        Scaffold(
            containerColor = extra.paperBg,
            topBar = {
                AnimatedVisibility(
                    visible = !state.focusMode,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = extra.paperBg),
                        navigationIcon = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Rounded.Menu, contentDescription = "目录与大纲", tint = extra.ink)
                            }
                        },
                        title = {
                            Column(
                                modifier = Modifier.clickable {
                                    referenceInitialTab = 3
                                    showReferenceSheet = true
                                }
                            ) {
                                Text(
                                    text = workspace.summary.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = extra.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val saveLabel = when (state.saveStatus) {
                                    SaveStatus.SAVED -> "已保存"
                                    SaveStatus.SAVING -> "保存中…"
                                    SaveStatus.UNSAVED -> "待保存"
                                    SaveStatus.ERROR -> "保存异常"
                                }
                                Text(
                                    text = "$currentWordCount 字 · $saveLabel · ${MoyeDomainBridge.penLevelLabel(workspace.style.penLevel)}笔法",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (state.saveStatus == SaveStatus.ERROR) extra.diffRemovedText else extra.mutedInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            IconButton(onClick = { showCoWriterChat = true }) {
                                Icon(Icons.Rounded.Forum, contentDescription = "随身编剧室", tint = extra.accent)
                            }
                            IconButton(onClick = { referenceInitialTab = 0; showReferenceSheet = true }) {
                                Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = "创作小抄", tint = extra.ink)
                            }
                            IconButton(onClick = onToggleFocusMode) {
                                Icon(Icons.Rounded.Fullscreen, contentDescription = "专注模式", tint = extra.ink)
                            }
                            Box {
                                IconButton(onClick = { showMoreMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多工具", tint = extra.ink)
                                }
                                DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("本地文风体检雷达（0流量）") },
                                        leadingIcon = { Icon(Icons.Rounded.Analytics, null) },
                                        onClick = { showMoreMenu = false; showProseRadar = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (state.ttsState.speaking) "停止离线朗读听稿" else "离线朗读听稿校对") },
                                        leadingIcon = { Icon(Icons.Rounded.Headphones, null) },
                                        onClick = {
                                            showMoreMenu = false
                                            if (state.ttsState.speaking) onStopTts() else onStartTts(textValue.text)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (state.sprintState.active) "结束当前码字冲刺" else "开启番茄码字冲刺") },
                                        leadingIcon = { Icon(Icons.Rounded.Timer, null) },
                                        onClick = {
                                            showMoreMenu = false
                                            if (state.sprintState.active) onStopSprint() else showSprintPicker = true
                                        }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("纸张、排版与笔法") },
                                        leadingIcon = { Icon(Icons.Rounded.Palette, null) },
                                        onClick = { showMoreMenu = false; showAppearanceSheet = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("本章查找与替换") },
                                        leadingIcon = { Icon(Icons.Rounded.FindReplace, null) },
                                        onClick = { showMoreMenu = false; showFindReplace = !showFindReplace }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("搜索全书正文") },
                                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                        onClick = { showMoreMenu = false; showBookSearch = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("整章去 AI 腔精修（带 Diff + 拆解）") },
                                        leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, null) },
                                        onClick = { showMoreMenu = false; polishWholeDraft = true; showPolishSheet = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("请审稿编辑读一遍") },
                                        leadingIcon = { Icon(Icons.Rounded.DoneAll, null) },
                                        onClick = { showMoreMenu = false; onStreamReview() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("AI 构思 3 个章名") },
                                        leadingIcon = { Icon(Icons.Rounded.TextFields, null) },
                                        onClick = { showMoreMenu = false; onStreamTitles() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("草稿历史对比 Diff（${workspace.draft.versions.size}）") },
                                        leadingIcon = { Icon(Icons.Rounded.History, null) },
                                        onClick = { showMoreMenu = false; showHistorySheet = true }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("重复短句检查") },
                                        leadingIcon = { Icon(Icons.Rounded.AutoStories, null) },
                                        onClick = { showMoreMenu = false; showStatsDialog = true }
                                    )
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("进入完整设定与总纲页") },
                                        leadingIcon = { Icon(Icons.Rounded.AutoStories, null) },
                                        onClick = { showMoreMenu = false; onOpenStudio() }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("模型与备份设置") },
                                        leadingIcon = { Icon(Icons.Rounded.Settings, null) },
                                        onClick = { showMoreMenu = false; onOpenSettings() }
                                    )
                                }
                            }
                        }
                    )
                }
            },
            bottomBar = {
                val isStreaming = state.streamState is StreamState.Streaming
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .navigationBarsPadding()
                ) {
                    // Floating Co-Creation Capsule (includes "分镜" Beat Coach for anti-dependency growth!)
                    AnimatedVisibility(visible = !imeVisible && !state.focusMode) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(18.dp),
                            color = extra.cardBg,
                            shadowElevation = if (extra.isDark) 0.dp else 3.dp,
                            border = BorderStroke(0.8.dp, extra.divider)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    BasicTextField(
                                        value = microHint,
                                        onValueChange = { microHint = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = extra.ink, fontSize = 13.sp),
                                        cursorBrush = SolidColor(extra.accent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(extra.paperBg)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        decorationBox = { inner ->
                                            if (microHint.isEmpty()) {
                                                Text(
                                                    "给下一段一句轻提示（留空则紧接上文自然往下写）…",
                                                    color = extra.mutedInk,
                                                    fontSize = 12.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            inner()
                                        }
                                    )
                                    if (microHint.isNotEmpty()) {
                                        IconButton(onClick = { microHint = "" }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Close, null, tint = extra.mutedInk, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (!state.aiConfig.isReady) {
                                                showQuickAiSheet = true
                                            } else {
                                                onOpenCoCreateChapterPlot()
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = extra.accentSoft,
                                        border = BorderStroke(0.7.dp, extra.accent.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(Icons.Rounded.Forum, null, tint = extra.accent, modifier = Modifier.size(14.dp))
                                            Text("商量", fontSize = 11.5.sp, color = extra.accent, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (!state.aiConfig.isReady) {
                                                showQuickAiSheet = true
                                            } else {
                                                val hint = microHint.trim()
                                                microHint = ""
                                                onStreamContinue(hint, false)
                                            }
                                        },
                                        enabled = !isStreaming,
                                        modifier = Modifier.weight(1.32f),
                                        shape = RoundedCornerShape(11.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 9.dp)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = when {
                                                !state.aiConfig.isReady -> "配 AI 续写"
                                                textValue.text.isBlank() && workspace.draft.segmenting -> "写第一段"
                                                textValue.text.isBlank() -> "生成开篇"
                                                workspace.draft.segmenting -> "接着写段"
                                                else -> "续写下节"
                                            },
                                            fontSize = 12.5.sp,
                                            maxLines = 1
                                        )
                                    }

                                    // Director Mode (Phase 3c: 选剧情卡 + 情绪基调 -> 起草)
                                    OutlinedButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (!state.aiConfig.isReady) {
                                                showQuickAiSheet = true
                                            } else {
                                                showDirectorSheet = true
                                            }
                                        },
                                        enabled = !isStreaming,
                                        modifier = Modifier.weight(1.02f),
                                        shape = RoundedCornerShape(11.dp),
                                        contentPadding = PaddingValues(horizontal = 5.dp, vertical = 9.dp)
                                    ) {
                                        Icon(Icons.Rounded.Movie, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("导演", fontSize = 12.sp, maxLines = 1)
                                    }

                                    if (!state.prefs.noviceMode) {
                                        // Anti-dependency Coach: 3-Step Film Beat Outline (扶着写不代写)
                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (!state.aiConfig.isReady) {
                                                    showQuickAiSheet = true
                                                } else {
                                                    val hint = microHint.trim()
                                                    microHint = ""
                                                    onStreamBeatCoach(hint)
                                                }
                                            },
                                            enabled = !isStreaming,
                                            modifier = Modifier.weight(0.92f),
                                            shape = RoundedCornerShape(11.dp),
                                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 9.dp)
                                        ) {
                                            Text("分镜", fontSize = 12.sp, maxLines = 1)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (!state.aiConfig.isReady) {
                                                    showQuickAiSheet = true
                                                } else {
                                                    val hint = microHint.trim()
                                                    microHint = ""
                                                    onStreamAbVariants(hint)
                                                }
                                            },
                                            enabled = !isStreaming,
                                            modifier = Modifier.weight(0.92f),
                                            shape = RoundedCornerShape(11.dp),
                                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 9.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.CompareArrows, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("双版", fontSize = 12.sp, maxLines = 1)
                                        }
                                    }

                                    if (workspace.draft.canReplaceLastSegment) {
                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onStreamContinue(microHint.trim(), true)
                                            },
                                            enabled = !isStreaming,
                                            modifier = Modifier.weight(0.92f),
                                            shape = RoundedCornerShape(11.dp),
                                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 9.dp)
                                        ) {
                                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(2.dp))
                                            Text("换版", fontSize = 12.sp, maxLines = 1)
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                if (state.aiConfig.isReady) onStreamPlotDirections() else showInspirationDeck = true
                                            },
                                            enabled = !isStreaming,
                                            modifier = Modifier.weight(0.98f),
                                            shape = RoundedCornerShape(11.dp),
                                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 9.dp)
                                        ) {
                                            Icon(Icons.Rounded.Lightbulb, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(2.dp))
                                            Text("卡住了", fontSize = 12.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Smart Writer Keyboard Ribbon (with 1-Tap 「润本段」!)
                    Surface(color = extra.cardBg, border = BorderStroke(0.6.dp, extra.divider)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onUndo()?.let { snap -> textValue = TextFieldValue(snap.text, TextRange(snap.cursor)) }
                                },
                                enabled = state.canUndoTyping,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Undo,
                                    contentDescription = "撤销",
                                    tint = if (state.canUndoTyping) extra.ink else extra.mutedInk.copy(alpha = 0.32f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRedo()?.let { snap -> textValue = TextFieldValue(snap.text, TextRange(snap.cursor)) }
                                },
                                enabled = state.canRedoTyping,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Redo,
                                    contentDescription = "重做",
                                    tint = if (state.canRedoTyping) extra.ink else extra.mutedInk.copy(alpha = 0.32f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            if (hasSelection) {
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        pinnedSelStart = selStart
                                        pinnedSelEnd = selEnd
                                        pinnedSelText = textValue.text.substring(selStart, selEnd)
                                        polishWholeDraft = false
                                        showPolishSheet = true
                                    },
                                    shape = RoundedCornerShape(9.dp),
                                    color = extra.accent
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.AutoFixHigh, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("改选中(${selEnd - selStart}字)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            } else if (textValue.text.isNotBlank()) {
                                // 1-Tap Polish Current Paragraph without tedious mobile finger-dragging!
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val bounds = SmartPunctuation.findParagraphBounds(textValue.text, textValue.selection.end)
                                        if (bounds != null) {
                                            pinnedSelStart = bounds.first
                                            pinnedSelEnd = bounds.second
                                            pinnedSelText = textValue.text.substring(bounds.first, bounds.second)
                                            polishWholeDraft = false
                                            showPolishSheet = true
                                        } else {
                                            onShowMessage("光标当前不在有效段落内")
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = extra.accentSoft
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.AutoFixHigh, null, tint = extra.accent, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("润本段", color = extra.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }

                            Surface(
                                onClick = {
                                    applySmartInsert(
                                        SmartPunctuation.insertNewDialogue(textValue.text, textValue.selection.start, textValue.selection.end, state.prefs.firstLineIndent)
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = extra.brass.copy(alpha = 0.15f),
                                border = BorderStroke(0.6.dp, extra.brass.copy(alpha = 0.35f))
                            ) {
                                Text("↵对白", color = extra.brass, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.5.dp))
                            }

                            Surface(
                                onClick = {
                                    applySmartInsert(
                                        SmartPunctuation.insertNewParagraph(textValue.text, textValue.selection.start, textValue.selection.end, state.prefs.firstLineIndent)
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = extra.paperBg,
                                border = BorderStroke(0.6.dp, extra.divider)
                            ) {
                                Text("↵新段", color = extra.ink, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.5.dp))
                            }

                            listOf("“”", "——", "……", "「」", "（）").forEach { symbol ->
                                Surface(onClick = { insertAtCursor(symbol) }, shape = RoundedCornerShape(8.dp), color = extra.paperBg) {
                                    Text(symbol, color = extra.ink, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.5.dp))
                                }
                            }

                            if (imeVisible) {
                                Surface(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (!state.aiConfig.isReady) showQuickAiSheet = true
                                        else if (!isStreaming) onStreamContinue(microHint.trim(), false)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = extra.accentSoft
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.AutoAwesome, null, tint = extra.accent, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("续写", color = extra.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }

                            Surface(
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); showInspirationDeck = true },
                                shape = RoundedCornerShape(8.dp),
                                color = extra.paperBg
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 8.5.dp, vertical = 5.5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Lightbulb, null, tint = extra.brass, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("锦囊", color = extra.ink, fontSize = 12.sp)
                                }
                            }

                            Surface(
                                onClick = { showCharacterPicker = true },
                                shape = RoundedCornerShape(8.dp),
                                color = extra.accentSoft.copy(alpha = 0.7f)
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 8.5.dp, vertical = 5.5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Person, null, tint = extra.accent, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("人物", color = extra.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }

                            Surface(
                                onClick = { referenceInitialTab = 4; showReferenceSheet = true },
                                shape = RoundedCornerShape(8.dp),
                                color = extra.paperBg
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 8.5.dp, vertical = 5.5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.AutoMirrored.Rounded.StickyNote2, null, tint = extra.mutedInk, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("便签", color = extra.ink, fontSize = 12.sp)
                                }
                            }

                            Surface(
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onFormatDraft() },
                                shape = RoundedCornerShape(8.dp),
                                color = extra.paperBg
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 8.5.dp, vertical = 5.5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.AutoMirrored.Rounded.FormatAlignLeft, null, tint = extra.mutedInk, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("排版", color = extra.ink, fontSize = 12.sp)
                                }
                            }

                            Surface(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRunLedgerAudit()
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (state.ledgerAuditIssues.isNotEmpty()) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    extra.paperBg
                                }
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 8.5.dp, vertical = 5.5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (state.ledgerAuditIssues.isNotEmpty()) {
                                            "账本体检(${state.ledgerAuditIssues.size})"
                                        } else {
                                            "账本体检"
                                        },
                                        color = if (state.ledgerAuditIssues.isNotEmpty()) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            extra.ink
                                        },
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(visible = state.sprintState.active) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (state.focusMode) Spacer(Modifier.statusBarsPadding())
                            SprintActiveBar(sprintState = state.sprintState, onStopEarly = onStopSprint)
                        }
                    }

                    AnimatedVisibility(visible = state.ttsState.speaking) {
                        TtsControlBar(
                            ttsState = state.ttsState,
                            onCycleRate = {
                                val nextRate = when {
                                    state.ttsState.rate < 1.0f -> 1.1f
                                    state.ttsState.rate < 1.2f -> 1.3f
                                    state.ttsState.rate < 1.4f -> 1.5f
                                    else -> 0.9f
                                }
                                onSetTtsRate(nextRate)
                            },
                            onStop = onStopTts
                        )
                    }

                    AnimatedVisibility(visible = showFindReplace && !state.focusMode) {
                        FindReplaceBar(
                            query = findQuery,
                            replacement = replaceQuery,
                            matchCount = matches.size,
                            currentIndex = if (matches.isEmpty()) 0 else (currentMatchIndex % matches.size) + 1,
                            onQueryChange = { findQuery = it; currentMatchIndex = 0 },
                            onReplacementChange = { replaceQuery = it },
                            onPrev = {
                                if (matches.isNotEmpty()) {
                                    currentMatchIndex = (currentMatchIndex - 1 + matches.size) % matches.size
                                    val r = matches[currentMatchIndex]
                                    textValue = textValue.copy(selection = TextRange(r.first, r.last + 1))
                                }
                            },
                            onNext = {
                                if (matches.isNotEmpty()) {
                                    currentMatchIndex = (currentMatchIndex + 1) % matches.size
                                    val r = matches[currentMatchIndex]
                                    textValue = textValue.copy(selection = TextRange(r.first, r.last + 1))
                                }
                            },
                            onReplaceOne = {
                                if (matches.isNotEmpty()) {
                                    val idx = currentMatchIndex.coerceIn(0, matches.lastIndex)
                                    val r = matches[idx]
                                    val next = FindReplace.replaceOne(textValue.text, r, replaceQuery)
                                    val cursor = r.first + replaceQuery.length
                                    textValue = TextFieldValue(next, TextRange(cursor))
                                    onDraftTextChanged(next, cursor, true)
                                }
                            },
                            onReplaceAll = {
                                val (next, count) = FindReplace.replaceAll(textValue.text, findQuery, replaceQuery)
                                if (count > 0) {
                                    textValue = TextFieldValue(next, TextRange(next.length))
                                    onDraftTextChanged(next, next.length, true)
                                    onShowMessage("已替换 $count 处「$findQuery」")
                                }
                            },
                            onClose = { showFindReplace = false }
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(canvasScrollState)
                            .padding(horizontal = 24.dp, vertical = if (state.focusMode) 28.dp else 14.dp)
                    ) {
                        if (state.focusMode && !state.sprintState.active) {
                            Spacer(Modifier.statusBarsPadding())
                        }

                        val chapTarget = remember(workspace.planNodes, workspace.draft.chapterNumber) {
                            workspace.planNodes.firstOrNull {
                                it.kind == "chapter" && it.chapterNumber == workspace.draft.chapterNumber
                            }?.targetWords?.takeIf { it > 0 } ?: 2600
                        }

                        if (!state.focusMode) {
                            val beats = workspace.draft.sceneBeats
                            val doneBeats = beats.count { it.done }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "第 ${workspace.draft.chapterNumber} 章 · $currentWordCount/$chapTarget",
                                    fontSize = 11.5.sp,
                                    color = extra.mutedInk,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Surface(
                                    onClick = { referenceInitialTab = 3; showReferenceSheet = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (workspace.draft.instruction.isNotBlank()) extra.accentSoft else extra.subtleSurface.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = if (workspace.draft.instruction.isNotBlank()) "已设目标" else "+目标",
                                        fontSize = 11.sp,
                                        color = if (workspace.draft.instruction.isNotBlank()) extra.accent else extra.mutedInk,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
                                    )
                                }

                                Surface(
                                    onClick = { beatsExpanded = !beatsExpanded },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (beats.isNotEmpty() || beatsExpanded) extra.accentSoft else extra.subtleSurface.copy(alpha = 0.7f)
                                ) {
                                    Text(
                                        text = if (beats.isEmpty()) "场景卡" else "场景 $doneBeats/${beats.size}",
                                        fontSize = 11.sp,
                                        color = if (beats.isNotEmpty() || beatsExpanded) extra.accent else extra.mutedInk,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp)
                                    )
                                }

                                Surface(
                                    onClick = { showInspirationDeck = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = extra.brass.copy(alpha = 0.14f)
                                ) {
                                    Text("锦囊", fontSize = 11.sp, color = extra.brass, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp))
                                }

                                if (textValue.text.isNotBlank()) {
                                    Surface(
                                        onClick = { showFinishConfirm = true },
                                        shape = RoundedCornerShape(8.dp),
                                        color = extra.subtleSurface
                                    ) {
                                        Text("完章", fontSize = 11.sp, color = extra.ink, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp))
                                    }
                                }
                            }

                            if (workspace.draft.instruction.isNotBlank() && !beatsExpanded) {
                                Text(
                                    text = "↳ ${workspace.draft.instruction.replace('\n', ' ')}",
                                    fontSize = 11.5.sp,
                                    color = extra.mutedInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                        .clickable { referenceInitialTab = 3; showReferenceSheet = true }
                                )
                            }

                            AnimatedVisibility(visible = beatsExpanded) {
                                Column(modifier = Modifier.padding(top = 8.dp)) {
                                    SceneBeatStrip(
                                        beats = workspace.draft.sceneBeats,
                                        expanded = true,
                                        isStreaming = state.streamState is StreamState.Streaming,
                                        onToggleExpand = { beatsExpanded = false },
                                        onAddBeatClick = { showAddBeatDialog = true },
                                        onAiBreakBeats = { if (!state.aiConfig.isReady) showQuickAiSheet = true else onStreamBreakBeats() },
                                        onToggleBeat = { id -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onToggleBeat(id) },
                                        onMoveBeat = onMoveBeat,
                                        onDeleteBeat = onDeleteBeat,
                                        onWriteBeat = { beat -> if (!state.aiConfig.isReady) showQuickAiSheet = true else onStreamWriteBeat(beat) }
                                    )
                                }
                            }

                            if (workspace.characters.isEmpty() &&
                                workspace.planNodes.isEmpty() &&
                                workspace.summary.intent.isNotBlank() &&
                                !bootstrapBannerDismissed &&
                                state.streamState is StreamState.Idle
                            ) {
                                Spacer(Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = extra.accentSoft.copy(alpha = 0.65f),
                                    border = BorderStroke(0.8.dp, extra.accent.copy(alpha = 0.28f))
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, null, tint = extra.accent, modifier = Modifier.size(17.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("按故事想法自动铺好开局？", style = MaterialTheme.typography.titleSmall, color = extra.accent)
                                            Text("一键生成人物口吻、铁律与前 3 章细纲", fontSize = 11.sp, color = extra.mutedInk)
                                        }
                                        Button(
                                            onClick = { if (!state.aiConfig.isReady) showQuickAiSheet = true else onStreamBootstrapIdea() },
                                            shape = RoundedCornerShape(9.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                                        ) { Text("铺开局", fontSize = 12.sp) }
                                        IconButton(onClick = { bootstrapBannerDismissed = true }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Rounded.Close, null, tint = extra.mutedInk, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                        }

                        BasicTextField(
                            value = workspace.draft.title,
                            onValueChange = onDraftTitleChanged,
                            textStyle = TextStyle(
                                color = extra.ink,
                                fontSize = 24.sp,
                                lineHeight = 32.sp,
                                letterSpacing = 0.5.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold
                            ),
                            cursorBrush = SolidColor(extra.accent),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (workspace.draft.title.isEmpty()) {
                                    Text(
                                        "第 ${workspace.draft.chapterNumber} 章 · 标题",
                                        color = extra.mutedInk.copy(alpha = 0.5f),
                                        fontSize = 24.sp,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                inner()
                            }
                        )

                        Spacer(Modifier.height(10.dp))
                        val chapProgress = (currentWordCount.toFloat() / chapTarget).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { chapProgress },
                            modifier = Modifier.fillMaxWidth().height(1.5.dp),
                            color = if (chapProgress >= 1f) extra.brass else extra.accent.copy(alpha = 0.65f),
                            trackColor = extra.divider.copy(alpha = 0.6f)
                        )
                        Spacer(Modifier.height(16.dp))

                        val openings = workspace.starter?.openings.orEmpty()
                        if (textValue.text.isBlank() && openings.isNotEmpty() && !starterBannerDismissed) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extra.cardBg,
                                border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.25f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.TipsAndUpdates, null, tint = extra.accent, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("不知道第一句怎么写？点一句直接落笔", style = MaterialTheme.typography.titleSmall, color = extra.accent, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { starterBannerDismissed = true }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Close, null, tint = extra.mutedInk, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    openings.forEach { sentence ->
                                        Surface(onClick = { onInsertOpening(sentence) }, shape = RoundedCornerShape(10.dp), color = extra.paperBg) {
                                            Text(text = sentence, fontFamily = FontFamily.Serif, fontSize = 14.sp, lineHeight = 22.sp, color = extra.ink, modifier = Modifier.fillMaxWidth().padding(10.dp))
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }

                        val bodyFontFamily = if (state.prefs.useSerif) FontFamily.Serif else FontFamily.SansSerif
                        BasicTextField(
                            value = textValue,
                            onValueChange = { updated ->
                                val changedText = updated.text != textValue.text
                                textValue = updated
                                if (changedText) {
                                    onDraftTextChanged(updated.text, updated.selection.end, false)
                                }
                            },
                            textStyle = TextStyle(
                                color = extra.ink,
                                fontSize = state.prefs.fontSizeSp.sp,
                                lineHeight = (state.prefs.fontSizeSp * state.prefs.lineHeightMultiplier).sp,
                                letterSpacing = 0.35.sp,
                                fontFamily = bodyFontFamily
                            ),
                            cursorBrush = SolidColor(extra.accent),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 360.dp).padding(bottom = 18.dp),
                            decorationBox = { inner ->
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (textValue.text.isEmpty()) {
                                        Text(
                                            text = "落笔写下第一句，点键盘上方「↵对白」秒起对话、「润本段」一键精修当前段；想自己练笔可点下方「分镜」让 AI 只给动作提纲不代写。",
                                            color = extra.mutedInk.copy(alpha = 0.52f),
                                            fontSize = state.prefs.fontSizeSp.sp,
                                            lineHeight = (state.prefs.fontSizeSp * state.prefs.lineHeightMultiplier).sp,
                                            letterSpacing = 0.35.sp,
                                            fontFamily = bodyFontFamily
                                        )
                                    }
                                    inner()
                                }
                            }
                        )

                        InlineAiWorkspaceCard(
                            streamState = state.streamState,
                            useSerif = state.prefs.useSerif,
                            onCancel = onCancelStream,
                            onDismiss = onDismissStream,
                            onAdoptSegment = { seg ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onAdoptSegment(seg)
                            },
                            onRegenerateSegment = { hint, replace -> onStreamContinue(hint, replace) },
                            onRegenerateAb = onStreamAbVariants,
                            onRegenerateBeatCoach = onStreamBeatCoach,
                            onAdoptSuggestedBeats = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onAdoptSuggestedBeats()
                            },
                            onRegenerateBeats = onStreamBreakBeats,
                            onPickDirection = { dir ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDismissStream()
                                onStreamContinue(dir.promptHint, false)
                            },
                            onPickTitle = onAdoptTitle,
                            onAdoptBootstrapKit = onAdoptBootstrapKit,
                            onRepairFromReview = {
                                polishWholeDraft = true
                                showPolishSheet = true
                                onFixCriticHardIssues()
                            },
                            onOpenSettings = { showQuickAiSheet = true }
                        )

                        Spacer(Modifier.height(220.dp))
                    }
                }

                if (state.focusMode) {
                    Surface(
                        onClick = onToggleFocusMode,
                        shape = RoundedCornerShape(20.dp),
                        color = extra.cardBg.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, extra.divider),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(top = if (state.sprintState.active) 50.dp else 12.dp, end = 12.dp)
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FullscreenExit, null, tint = extra.ink, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("退出专注", fontSize = 12.sp, color = extra.ink)
                        }
                    }
                }
            }
        }
    }

    if (showReferenceSheet) {
        ReferenceCheatSheet(
            workspace = workspace,
            initialTab = referenceInitialTab,
            onDismiss = { showReferenceSheet = false },
            onInsertCharacterName = { name -> insertAtCursor(name) },
            onInsertSensorySeed = { seed -> insertAtCursor(seed) },
            onQuickAddCharacter = onOpenStudio,
            onUpdateDraftMeta = onUpdateDraftMeta,
            onToggleFactResolved = onToggleFactResolved,
            onRecallForeshadowing = onRecallForeshadowing,
            onAddScratchpad = onAddScratchpad,
            onDeleteScratchpad = onDeleteScratchpad,
            onPromoteScratchpadToFact = { note: ScratchpadNote -> onSaveForeshadowing(note.text.take(24), note.text) },
            onOpenStudio = onOpenStudio
        )
    }

    if (showCoWriterChat) {
        CoWriterChatSheet(
            workspace = workspace,
            streamState = state.streamState,
            onDismiss = { showCoWriterChat = false },
            onSendMessage = onSendChat,
            onCancelStream = onCancelStream,
            onClearHistory = onClearChat,
            onApplyToGoal = onApplyIdeaToGoal,
            onSaveAsSceneBeat = onAddBeat,
            onSaveAsForeshadowing = onSaveForeshadowing,
            onOpenSettings = { showQuickAiSheet = true },
            onShowMessage = onShowMessage
        )
    }

    if (showInspirationDeck) {
        InspirationDeckSheet(
            aiReady = state.aiConfig.isReady,
            onDismiss = { showInspirationDeck = false },
            onInsertPhrase = { phrase -> insertAtCursor(phrase) },
            onUseTwistForAi = { hint -> onStreamContinue(hint, false) },
            onSaveTwistAsBeat = onAddBeat,
            onRequestAiDirections = onStreamPlotDirections
        )
    }

    if (showQuickAiSheet) {
        QuickAiSetupSheet(
            initialConfig = state.aiConfig.primary,
            testing = state.modelTesting,
            testStatus = state.modelTestStatus,
            onDismiss = { showQuickAiSheet = false },
            onTestConnection = onTestConnection,
            onSave = onSavePrimaryModel,
            onOpenFullSettings = onOpenSettings
        )
    }

    if (showProseRadar) {
        ProseRadarSheet(
            draftText = textValue.text,
            workspace = workspace,
            onDismiss = { showProseRadar = false },
            onFindWord = { word ->
                findQuery = word
                currentMatchIndex = 0
                showFindReplace = true
                val firstHit = FindReplace.findAll(textValue.text, word).firstOrNull()
                if (firstHit != null) {
                    textValue = textValue.copy(selection = TextRange(firstHit.first, firstHit.last + 1))
                }
            },
            onNaturalizeWithCliches = { instruction ->
                polishWholeDraft = true
                showPolishSheet = true
                onStreamNaturalize(instruction)
            },
            onOpenStudio = onOpenStudio,
            onSelectRange = { s, e ->
                textValue = textValue.copy(
                    selection = TextRange(s.coerceIn(0, textValue.text.length), e.coerceIn(0, textValue.text.length))
                )
            },
            onReviseHit = { hit ->
                polishWholeDraft = true
                showPolishSheet = true
                onReviseLintHit(hit)
            }
        )
    }

    if (showSprintPicker) {
        SprintPickerDialog(
            onDismiss = { showSprintPicker = false },
            onStartSprint = { mins ->
                showSprintPicker = false
                onStartSprint(mins)
                onShowMessage("已开启 $mins 分钟码字冲刺，加油！")
            }
        )
    }

    state.sprintState.finishedReport?.let { report ->
        SprintReportDialog(report = report, onDismiss = onDismissSprintReport)
    }

    if (showAddBeatDialog) {
        var beatTitle by remember { mutableStateOf("") }
        var beatDetail by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBeatDialog = false },
            title = { Text("添加章内场景卡") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoyeTextField(value = beatTitle, onValueChange = { beatTitle = it }, label = "场景短标题（必填）", placeholder = "例：雨夜茶馆对峙", maxChars = 40, singleLine = true)
                    MoyeTextField(value = beatDetail, onValueChange = { beatDetail = it }, label = "这场要发生的动作、冲突或钩子", placeholder = "例：老周拍出旧照片试探陈默", maxChars = 240, minLines = 3, maxLines = 5)
                }
            },
            confirmButton = {
                Button(onClick = { if (beatTitle.isNotBlank()) { onAddBeat(beatTitle.trim(), beatDetail.trim()); showAddBeatDialog = false } }) { Text("添加") }
            },
            dismissButton = { TextButton(onClick = { showAddBeatDialog = false }) { Text("取消") } }
        )
    }

    var showStyleSamplesSheet by remember { mutableStateOf(false) }

    if (showAppearanceSheet) {
        AppearanceAndPenSheet(
            prefs = state.prefs,
            currentPenLevel = workspace.style.penLevel,
            currentGenre = workspace.style.genre,
            currentStyleId = workspace.style.defaultStyle,
            currentStyleNote = workspace.style.note,
            currentScale = workspace.style.languageScale,
            onDismiss = { showAppearanceSheet = false },
            onUpdatePrefs = onUpdatePrefs,
            onUpdatePenLevel = { level ->
                if (level == "__open_style_samples__") {
                    showAppearanceSheet = false
                    showStyleSamplesSheet = true
                } else {
                    onUpdatePenLevel(level)
                }
            }
        )
    }

    if (showStyleSamplesSheet) {
        StyleSamplesSheet(
            title = "本书文风样本与画像",
            portrait = state.bookStylePortrait,
            samples = state.bookStyleSamples,
            analyzing = state.analyzingStyleSamples,
            showPortrait = true,
            onAnalyzePaste = onAnalyzeStyleSamples,
            onSavePortrait = onSaveStylePortrait,
            onDeleteSample = onDeleteStyleSample,
            onChangeSampleType = onChangeStyleSampleType,
            onDismiss = { showStyleSamplesSheet = false }
        )
    }

    if (showHistorySheet) {
        DraftHistorySheet(
            versions = workspace.draft.versions,
            currentDraftText = textValue.text,
            useSerif = state.prefs.useSerif,
            onDismiss = { showHistorySheet = false },
            onRestore = onRestoreDraftVersion
        )
    }

    if (showPolishSheet) {
        val effStart = if (pinnedSelEnd > pinnedSelStart) pinnedSelStart else selStart
        val effEnd = if (pinnedSelEnd > pinnedSelStart) pinnedSelEnd else selEnd
        val targetSlice = if (polishWholeDraft) {
            textValue.text
        } else if (pinnedSelText.isNotEmpty()) {
            pinnedSelText
        } else if (hasSelection) {
            textValue.text.substring(selStart, selEnd)
        } else {
            (state.streamState as? StreamState.Ready)?.originalText
                ?: (state.streamState as? StreamState.Streaming)?.originalText
                ?: ""
        }
        SelectionPolishSheet(
            selectedText = targetSlice,
            selectionStart = effStart,
            selectionEnd = effEnd,
            isWholeDraft = polishWholeDraft,
            streamState = state.streamState,
            useSerif = state.prefs.useSerif,
            onDismiss = {
                showPolishSheet = false
                pinnedSelStart = -1
                pinnedSelEnd = -1
                pinnedSelText = ""
                if (state.streamState !is StreamState.Streaming) onDismissStream()
            },
            onRunSelection = onStreamSelectionPolish,
            onRunNaturalize = onStreamNaturalize,
            onStopStream = onCancelStream,
            onAdoptSelection = onAdoptSelectionPolish,
            onAdoptWholeDraft = onAdoptNaturalizedDraft
        )
    }

    if (showBookSearch) {
        var bookQuery by remember { mutableStateOf("") }
        var hits by remember { mutableStateOf<List<BookSearchHit>>(emptyList()) }
        var searched by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showBookSearch = false },
            title = { Text("搜索全书正文") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MoyeTextField(value = bookQuery, onValueChange = { bookQuery = it }, placeholder = "人物、地名或台词关键词", singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = { if (bookQuery.isNotBlank()) { searched = true; onSearchBook(bookQuery.trim()) { hits = it } } }, shape = RoundedCornerShape(10.dp)) { Text("搜") }
                    }
                    if (searched && hits.isEmpty()) {
                        Text("当前分支没有找到「$bookQuery」", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                    } else if (hits.isNotEmpty()) {
                        Text("找到 ${hits.size} 处匹配（点击跳转阅读）：", fontSize = 11.sp, color = extra.accent)
                        Column(modifier = Modifier.height(260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            hits.forEach { hit ->
                                Surface(
                                    onClick = { showBookSearch = false; if (!hit.isDraft) onOpenChapterReader(hit.chapterIndex) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = extra.paperBg,
                                    border = BorderStroke(1.dp, extra.divider)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                        Text(hit.title, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                        Text(hit.snippet, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBookSearch = false }) { Text("关闭") } }
        )
    }

    if (showCharacterPicker) {
        AlertDialog(
            onDismissRequest = { showCharacterPicker = false },
            title = { Text("快速插入人物名（附口吻提示）") },
            text = {
                if (workspace.characters.isEmpty()) {
                    Text("还没有建立人物卡，可以先去「设定与大纲」添加人物和口吻。")
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        workspace.characters.forEach { ch ->
                            Surface(
                                onClick = { insertAtCursor(ch.name); showCharacterPicker = false },
                                shape = RoundedCornerShape(10.dp),
                                color = extra.paperBg,
                                border = BorderStroke(1.dp, extra.divider)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                    Text(ch.name, fontWeight = FontWeight.Bold, color = extra.ink)
                                    if (ch.voice.isNotBlank()) Text(ch.voice, fontSize = 11.sp, color = extra.accent, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCharacterPicker = false }) { Text("关闭") } }
        )
    }

    if (showStatsDialog) {
        val statsText = remember(textValue.text) { MoyeDomainBridge.renderEditorStats(textValue.text) }
        AlertDialog(
            onDismissRequest = { showStatsDialog = false },
            title = { Text("本章正文统计与重复短句") },
            text = { Column(modifier = Modifier.verticalScroll(rememberScrollState())) { Text(statsText, style = MaterialTheme.typography.bodySmall, color = extra.ink) } },
            confirmButton = { TextButton(onClick = { showStatsDialog = false }) { Text("知道了") } }
        )
    }

    if (showFinishConfirm) {
        AlertDialog(
            onDismissRequest = { showFinishConfirm = false },
            title = { Text("完成本章定稿？") },
            text = { Text("将把《${workspace.draft.title}》（$currentWordCount 字）归档为正式定稿章，随后可以查看本地文风成长复盘、一键复制发书并提炼摘要伏笔。") },
            confirmButton = { Button(onClick = { showFinishConfirm = false; onFinishChapter() }) { Text("确认定稿") } },
            dismissButton = { TextButton(onClick = { showFinishConfirm = false }) { Text("继续修改") } }
        )
    }

    if (showDirectorSheet) {
        DirectorModeSheet(
            cards = state.directorCards,
            loadingCards = state.loadingDirectorCards,
            cardsError = state.directorCardsError,
            targetWords = state.prefs.directorTargetWords,
            onUpdateTargetWords = { w -> onUpdatePrefs { it.copy(directorTargetWords = w) } },
            onDismiss = { showDirectorSheet = false },
            onGenerateCards = onGenerateDirectorCards,
            onDraftWithCard = onDraftWithDirectorCard
        )
    }

    state.ledgerPendingProposal?.let { proposal ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter
        ) {
            LedgerProposalConfirmBar(
                proposal = proposal,
                onToggleChange = onToggleLedgerProposalChange,
                onToggleNewEntity = onToggleLedgerProposalEntity,
                onConfirm = onConfirmLedgerProposal,
                onDismiss = onDismissLedgerProposal
            )
        }
    }

    state.finishState?.let { finish ->
        ChapterFinishSheet(
            finish = finish,
            dailyGoal = state.prefs.dailyWordGoal,
            authorshipThresholdPercent = state.prefs.authorshipThresholdPercent,
            onDismiss = onDismissFinish,
            onCopyForPublish = {
                clipboard.setText(AnnotatedString(ProseFormatter.formatForPublishing(finish.chapterTitle, finish.chapterText)))
                onShowMessage("已按发书格式复制到剪贴板，去发章吧！")
            },
            onRunMemoryWrapUp = onRunFinishMemoryWrapUp,
            onStartNextChapter = onStartNextChapterFromFinish,
            onOpenStudioMemory = onOpenStudio
        )
    }
}

@Composable
private fun SceneBeatStrip(
    beats: List<SceneBeat>,
    expanded: Boolean,
    isStreaming: Boolean,
    onToggleExpand: () -> Unit,
    onAddBeatClick: () -> Unit,
    onAiBreakBeats: () -> Unit,
    onToggleBeat: (String) -> Unit,
    onMoveBeat: (String, Int) -> Unit,
    onDeleteBeat: (String) -> Unit,
    onWriteBeat: (SceneBeat) -> Unit
) {
    val extra = LocalMoyeColors.current
    val doneCount = beats.count { it.done }

    Surface(shape = RoundedCornerShape(10.dp), color = extra.cardBg, border = BorderStroke(1.dp, extra.divider)) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onToggleExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Checklist, null, tint = extra.accent, modifier = Modifier.size(16.dp))
                Text(
                    text = if (beats.isEmpty()) "章内场景卡 · 拆成 3~5 场逐场写" else "章内场景卡（已完成 $doneCount / ${beats.size}）",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (beats.isEmpty()) extra.mutedInk else extra.ink,
                    fontWeight = if (beats.isEmpty()) FontWeight.Normal else FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(onClick = onAddBeatClick, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(14.dp))
                    Text("加场", fontSize = 11.sp)
                }
                TextButton(onClick = onAiBreakBeats, enabled = !isStreaming, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("AI拆场", fontSize = 11.sp)
                }
                Icon(imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = extra.mutedInk, modifier = Modifier.size(18.dp))
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (beats.isEmpty()) {
                        Text(
                            "把一章拆成 3~5 张场景节拍卡，点每张卡右侧的「写这场」，AI 就会紧贴这场冲突写正文，写完自动打勾。",
                            fontSize = 11.sp,
                            color = extra.mutedInk,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    } else {
                        beats.forEachIndexed { idx, beat ->
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (beat.done) extra.subtleSurface.copy(alpha = 0.55f) else extra.paperBg,
                                border = BorderStroke(1.dp, extra.divider)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = beat.done, onCheckedChange = { onToggleBeat(beat.id) }, modifier = Modifier.size(30.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${idx + 1}. ${beat.title}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (beat.done) extra.mutedInk else extra.ink,
                                                textDecoration = if (beat.done) TextDecoration.LineThrough else TextDecoration.None
                                            )
                                            if (beat.detail.isNotBlank()) {
                                                Text(beat.detail, fontSize = 11.sp, color = extra.mutedInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Surface(onClick = { if (!isStreaming) onWriteBeat(beat) }, shape = RoundedCornerShape(8.dp), color = extra.accentSoft) {
                                            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.PlayArrow, null, tint = extra.accent, modifier = Modifier.size(14.dp))
                                                Text("写这场", fontSize = 11.sp, color = extra.accent, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                        if (idx > 0) {
                                            IconButton(onClick = { onMoveBeat(beat.id, -1) }, modifier = Modifier.size(26.dp)) {
                                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "上移", tint = extra.mutedInk, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        if (idx < beats.lastIndex) {
                                            IconButton(onClick = { onMoveBeat(beat.id, 1) }, modifier = Modifier.size(26.dp)) {
                                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "下移", tint = extra.mutedInk, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        IconButton(onClick = { onDeleteBeat(beat.id) }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = extra.mutedInk, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineAiWorkspaceCard(
    streamState: StreamState,
    useSerif: Boolean,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onAdoptSegment: (String?) -> Unit,
    onRegenerateSegment: (String, Boolean) -> Unit,
    onRegenerateAb: (String) -> Unit,
    onRegenerateBeatCoach: (String) -> Unit,
    onAdoptSuggestedBeats: () -> Unit,
    onRegenerateBeats: () -> Unit,
    onPickDirection: (PlotDirection) -> Unit,
    onPickTitle: (String) -> Unit,
    onAdoptBootstrapKit: () -> Unit,
    onRepairFromReview: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val ignoredKinds = remember {
        setOf(
            StreamTaskKind.SELECTION_POLISH,
            StreamTaskKind.NATURALIZE,
            StreamTaskKind.CO_WRITER_CHAT,
            StreamTaskKind.ROLL_PLAN,
            StreamTaskKind.SKELETON_DERIVE,
            StreamTaskKind.OUTLINE_ARCHITECT,
            StreamTaskKind.OUTLINE_CRITIQUE,
            StreamTaskKind.CHARACTER_VOICE_FILL
        )
    }

    when (streamState) {
        StreamState.Idle -> Unit

        is StreamState.Streaming -> {
            if (streamState.kind in ignoredKinds) return
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = extra.cardBg,
                border = BorderStroke(1.5.dp, extra.accent.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulsingInkDot()
                        Spacer(Modifier.width(8.dp))
                        val progressHeader = if (streamState.accumulated.isEmpty() && streamState.reasoningChars > 0) {
                            "${streamState.label} · 深度推演 ${streamState.reasoningChars} 字"
                        } else {
                            "${streamState.label} · ${streamState.accumulated.length} 字"
                        }
                        Text(progressHeader, style = MaterialTheme.typography.titleSmall, color = extra.accent, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("停笔保留", fontSize = 12.sp)
                        }
                    }
                    Text(
                        text = streamState.accumulated.ifBlank {
                            if (streamState.reasoningChars > 0) {
                                "模型正在深度推演剧情与设定（已思考 ${streamState.reasoningChars} 字），推演完成后即刻输出正文……"
                            } else {
                                "正在根据本场在场人物口吻与远期伏笔落笔……（你可以照常点右上角翻看小抄）"
                            }
                        },
                        color = extra.ink,
                        fontFamily = if (useSerif) FontFamily.Serif else FontFamily.SansSerif,
                        fontSize = 16.sp,
                        lineHeight = 27.sp
                    )
                }
            }
        }

        is StreamState.Ready -> {
            if (streamState.kind in ignoredKinds) return

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = extra.cardBg,
                border = BorderStroke(
                    1.5.dp,
                    if (streamState.kind == StreamTaskKind.BEAT_COACH) extra.brass.copy(alpha = 0.55f) else extra.accent.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (streamState.kind == StreamTaskKind.BEAT_COACH) Icons.Rounded.Movie else Icons.Rounded.AutoAwesome,
                            null,
                            tint = if (streamState.kind == StreamTaskKind.BEAT_COACH) extra.brass else extra.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = streamState.label + if (streamState.stoppedEarly) "（已提前停笔）" else "",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (streamState.kind == StreamTaskKind.BEAT_COACH) extra.brass else extra.accent,
                            modifier = Modifier.weight(1f)
                        )
                        if (streamState.totalTokens != null) SoftPill("${streamState.totalTokens} tok")
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, null, tint = extra.mutedInk, modifier = Modifier.size(16.dp))
                        }
                    }

                    when (streamState.kind) {
                        StreamTaskKind.BEAT_COACH -> {
                            Text("照着下面 3 步动作自己填肉写正文，写完可点「润本段」看红绿 Diff 拆解：", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, modifier = Modifier.fillMaxWidth()) {
                                Text(text = streamState.text, style = MaterialTheme.typography.bodyMedium, color = extra.ink, lineHeight = 23.sp, modifier = Modifier.padding(12.dp))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onDismiss, shape = RoundedCornerShape(10.dp)) { Text("收起，我自己写") }
                                OutlinedButton(onClick = { onRegenerateBeatCoach(streamState.instruction) }, shape = RoundedCornerShape(10.dp)) { Text("换一组分镜") }
                            }
                        }

                        StreamTaskKind.AB_SEGMENT -> {
                            val pair = streamState.abPair
                            if (pair != null) {
                                var activeTab by remember(streamState.requestId) { mutableIntStateOf(0) }
                                var editMode by remember(streamState.requestId) { mutableStateOf(false) }
                                var textA by remember(streamState.requestId) { mutableStateOf(pair.textA) }
                                var textB by remember(streamState.requestId) { mutableStateOf(pair.textB) }
                                val shown = if (activeTab == 0) textA else textB

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = activeTab == 0, onClick = { activeTab = 0 }, label = { Text(pair.labelA, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }, modifier = Modifier.weight(1f))
                                    FilterChip(selected = activeTab == 1, onClick = { activeTab = 1 }, label = { Text(pair.labelB, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }, modifier = Modifier.weight(1f))
                                }

                                if (editMode) {
                                    OutlinedTextField(value = shown, onValueChange = { if (activeTab == 0) textA = it else textB = it }, minLines = 5, maxLines = 12, modifier = Modifier.fillMaxWidth())
                                } else {
                                    Text(text = shown, color = extra.ink, fontFamily = if (useSerif) FontFamily.Serif else FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 27.sp)
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onAdoptSegment(shown) }, modifier = Modifier.weight(1.35f), shape = RoundedCornerShape(10.dp)) {
                                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (activeTab == 0) "采用 A 版" else "采用 B 版")
                                    }
                                    OutlinedButton(onClick = { editMode = !editMode }, shape = RoundedCornerShape(10.dp)) { Text(if (editMode) "预览" else "微调") }
                                    OutlinedButton(onClick = { onRegenerateAb(streamState.instruction) }, shape = RoundedCornerShape(10.dp)) { Text("重写") }
                                }
                            } else {
                                Text(text = streamState.text, color = extra.ink, fontFamily = if (useSerif) FontFamily.Serif else FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 27.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onAdoptSegment(streamState.text) }, shape = RoundedCornerShape(10.dp)) { Text("放入正文") }
                                    OutlinedButton(onClick = { onRegenerateAb(streamState.instruction) }, shape = RoundedCornerShape(10.dp)) { Text("重出双版") }
                                }
                            }
                        }

                        StreamTaskKind.SCENE_BREAKDOWN -> {
                            if (streamState.suggestedBeats.isEmpty()) {
                                Text(streamState.text, style = MaterialTheme.typography.bodyMedium, color = extra.ink)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = onRegenerateBeats, shape = RoundedCornerShape(10.dp)) { Text("重新拆场") }
                                    TextButton(onClick = onDismiss) { Text("收起") }
                                }
                            } else {
                                Text("本章已拆出 ${streamState.suggestedBeats.size} 张场景卡（装入后可逐场生成、排序或手改）：", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                                streamState.suggestedBeats.forEachIndexed { idx, beat ->
                                    Surface(shape = RoundedCornerShape(10.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.divider)) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text("${idx + 1}. ${beat.title}", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                            if (beat.detail.isNotBlank()) Text(beat.detail, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = onAdoptSuggestedBeats, shape = RoundedCornerShape(10.dp)) {
                                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("装入本章场景卡")
                                    }
                                    OutlinedButton(onClick = onRegenerateBeats, shape = RoundedCornerShape(10.dp)) { Text("重拆") }
                                }
                            }
                        }

                        StreamTaskKind.PLOT_DIRECTIONS -> {
                            if (streamState.directions.isEmpty()) {
                                Text(streamState.text, style = MaterialTheme.typography.bodyMedium, color = extra.ink)
                            } else {
                                Text("挑一个你最心动的方向，点一下直接按它续写这一段：", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                                streamState.directions.forEach { dir ->
                                    Surface(onClick = { onPickDirection(dir) }, shape = RoundedCornerShape(12.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.divider)) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                SoftPill(dir.tag)
                                                Text(dir.title, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                            }
                                            Text(dir.summary, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                                        }
                                    }
                                }
                            }
                        }

                        StreamTaskKind.TITLES -> {
                            Text("点击即可设为本章标题：", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            streamState.suggestedTitles.forEach { title ->
                                Surface(onClick = { onPickTitle(title) }, shape = RoundedCornerShape(10.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.divider)) {
                                    Text("「$title」", style = MaterialTheme.typography.titleMedium, color = extra.ink, modifier = Modifier.fillMaxWidth().padding(12.dp))
                                }
                            }
                        }

                        StreamTaskKind.BOOTSTRAP_IDEA -> {
                            Text("专属原创开局已生成（含人物口吻、世界铁律、前 3 章细纲与开场句）：", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            Text(streamState.text.take(650) + if (streamState.text.length > 650) "……" else "", style = MaterialTheme.typography.bodySmall, color = extra.ink)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onAdoptBootstrapKit, shape = RoundedCornerShape(10.dp)) {
                                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("一键装入设定与开场句")
                                }
                                TextButton(onClick = onDismiss) { Text("放弃") }
                            }
                        }

                        StreamTaskKind.REVIEW -> {
                            Text(streamState.text, style = MaterialTheme.typography.bodyMedium, color = extra.ink)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onRepairFromReview, shape = RoundedCornerShape(10.dp)) { Text("按审稿意见生成修订 Diff") }
                                TextButton(onClick = onDismiss) { Text("收起") }
                            }
                        }

                        else -> {
                            var editBeforeAdopt by remember(streamState.requestId) { mutableStateOf(false) }
                            var editable by remember(streamState.requestId) { mutableStateOf(streamState.text) }

                            if (editBeforeAdopt) {
                                OutlinedTextField(value = editable, onValueChange = { editable = it }, minLines = 5, maxLines = 12, modifier = Modifier.fillMaxWidth())
                            } else {
                                Text(text = editable, color = extra.ink, fontFamily = if (useSerif) FontFamily.Serif else FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 27.sp)
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onAdoptSegment(editable) }, modifier = Modifier.weight(1.3f), shape = RoundedCornerShape(10.dp)) {
                                    Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (streamState.kind == StreamTaskKind.SEGMENT_REPLACE) "替换上一段" else "放入正文")
                                }
                                OutlinedButton(onClick = { editBeforeAdopt = !editBeforeAdopt }, shape = RoundedCornerShape(10.dp)) { Text(if (editBeforeAdopt) "预览" else "微调") }
                                OutlinedButton(onClick = { onRegenerateSegment(streamState.instruction, streamState.kind == StreamTaskKind.SEGMENT_REPLACE) }, shape = RoundedCornerShape(10.dp)) { Text("重写") }
                            }
                        }
                    }
                }
            }
        }

        is StreamState.Error -> {
            if (streamState.kind in ignoredKinds) return
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extra.diffRemovedBg,
                border = BorderStroke(1.dp, extra.diffRemovedText.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(streamState.label + "未完成", fontWeight = FontWeight.Bold, color = extra.diffRemovedText)
                    Text(streamState.message, style = MaterialTheme.typography.bodySmall, color = extra.diffRemovedText)
                    if (streamState.partialText.isNotBlank()) {
                        Text("已收到部分内容（${streamState.partialText.length} 字）：${streamState.partialText.take(120)}…", style = MaterialTheme.typography.bodySmall, color = extra.ink)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (streamState.message.contains("配置")) {
                            Button(onClick = { onDismiss(); onOpenSettings() }, shape = RoundedCornerShape(10.dp)) { Text("去配置模型") }
                        }
                        TextButton(onClick = onDismiss) { Text("知道了") }
                    }
                }
            }
        }
    }
}

@Composable
private fun FindReplaceBar(
    query: String,
    replacement: String,
    matchCount: Int,
    currentIndex: Int,
    onQueryChange: (String) -> Unit,
    onReplacementChange: (String) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    val extra = LocalMoyeColors.current
    Surface(color = extra.cardBg, shadowElevation = 2.dp) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = extra.ink, fontSize = 14.sp),
                    cursorBrush = SolidColor(extra.accent),
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(extra.paperBg).padding(horizontal = 10.dp, vertical = 8.dp),
                    decorationBox = { inner -> if (query.isEmpty()) Text("查找文字…", color = extra.mutedInk, fontSize = 13.sp); inner() }
                )
                Text(text = if (query.isEmpty()) "" else "$currentIndex/$matchCount", fontSize = 12.sp, color = extra.mutedInk)
                IconButton(onClick = onPrev, enabled = matchCount > 0, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.KeyboardArrowUp, null, modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onNext, enabled = matchCount > 0, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Close, null, modifier = Modifier.size(18.dp)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BasicTextField(
                    value = replacement,
                    onValueChange = onReplacementChange,
                    singleLine = true,
                    textStyle = TextStyle(color = extra.ink, fontSize = 14.sp),
                    cursorBrush = SolidColor(extra.accent),
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(extra.paperBg).padding(horizontal = 10.dp, vertical = 8.dp),
                    decorationBox = { inner -> if (replacement.isEmpty()) Text("替换为…", color = extra.mutedInk, fontSize = 13.sp); inner() }
                )
                TextButton(onClick = onReplaceOne, enabled = matchCount > 0, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("替换", fontSize = 12.sp) }
                TextButton(onClick = onReplaceAll, enabled = matchCount > 0, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("全部", fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun EditorOutlineDrawer(
    workspace: BookWorkspaceData,
    onBackToShelf: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenChapter: (Int) -> Unit,
    onSelectDraft: () -> Unit,
    onApplyPlanNode: (String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val upcomingPlans = remember(workspace.planNodes, workspace.chapters.size) {
        workspace.planNodes.filter { it.kind == "chapter" && it.chapterNumber > workspace.chapters.size }
    }

    ModalDrawerSheet(drawerContainerColor = extra.cardBg, modifier = Modifier.width(305.dp)) {
        Column(modifier = Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding()) {
            Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                InkBookCover(title = workspace.summary.title, seed = workspace.summary.id, genre = workspace.summary.genre, width = 48.dp, height = 68.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = workspace.summary.title, style = MaterialTheme.typography.titleMedium, color = extra.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(text = "${workspace.chapters.size} 章 · ${formatWordCount(workspace.summary.totalWords)}", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                    Text(
                        text = (if (workspace.summary.isCanonicalBranch) "正史 · " else "推演 · ") + workspace.summary.branchName,
                        fontSize = 11.sp,
                        color = extra.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onBackToShelf, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("书架", fontSize = 12.sp)
                }
                Button(onClick = onOpenStudio, modifier = Modifier.weight(1.2f), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                    Icon(Icons.Rounded.AutoStories, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("设定与总纲", fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = extra.divider)

            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Text("当前正在写", style = MaterialTheme.typography.labelMedium, color = extra.accent, modifier = Modifier.padding(vertical = 4.dp))
                    Surface(onClick = onSelectDraft, shape = RoundedCornerShape(10.dp), color = extra.accentSoft, border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.35f))) {
                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                            Text(workspace.draft.title, style = MaterialTheme.typography.titleSmall, color = extra.accent)
                            Text("${workspace.summary.draftWords} 字 · 草稿编辑中", fontSize = 11.sp, color = extra.mutedInk)
                        }
                    }
                }

                if (workspace.chapters.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("已定稿章节（${workspace.chapters.size}）", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk, modifier = Modifier.padding(vertical = 4.dp))
                    }
                    items(workspace.chapters, key = { it.id }) { ch ->
                        Surface(onClick = { onOpenChapter(ch.index) }, shape = RoundedCornerShape(10.dp), color = extra.paperBg) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ch.title, style = MaterialTheme.typography.bodyMedium, color = extra.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${ch.wordCount} 字" + if (ch.summary.isNotBlank()) " · 已有摘要" else "", fontSize = 11.sp, color = extra.mutedInk)
                                }
                            }
                        }
                    }
                }

                if (upcomingPlans.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("后续章节规划（点击载入草稿）", style = MaterialTheme.typography.labelMedium, color = extra.brass, modifier = Modifier.padding(vertical = 4.dp))
                    }
                    items(upcomingPlans, key = { it.id }) { node ->
                        Surface(onClick = { onApplyPlanNode(node.id) }, shape = RoundedCornerShape(10.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.divider)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                Text("第 ${node.chapterNumber} 章 · ${node.title}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = extra.ink)
                                if (node.goal.isNotBlank()) Text(node.goal, fontSize = 11.sp, color = extra.mutedInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
