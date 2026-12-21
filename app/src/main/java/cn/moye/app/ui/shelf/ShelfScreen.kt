package cn.moye.app.ui.shelf

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.AppScreen
import cn.moye.app.BookSummary
import cn.moye.app.GeneratedStarterPack
import cn.moye.app.IdeaProposal
import cn.moye.app.SlotMachineRoll
import cn.moye.app.ModelConfig
import cn.moye.app.MoyeDomainBridge
import cn.moye.app.MoyeUiState
import cn.moye.app.PackItem
import cn.moye.app.ui.components.CountdownConfirmDialog
import cn.moye.app.ui.components.DailyProgressRing
import cn.moye.app.ui.components.InkBookCover
import cn.moye.app.ui.components.InkHeatmapStrip
import cn.moye.app.ui.components.MoyeCard
import cn.moye.app.ui.components.MoyeTextField
import cn.moye.app.ui.components.MoyeTopBarDivider
import cn.moye.app.ui.components.QuickAiSetupSheet
import cn.moye.app.ui.components.SectionHeader
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.components.formatWordCount
import cn.moye.app.ui.theme.LocalMoyeColors
import java.time.LocalTime
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfScreen(
    state: MoyeUiState,
    onOpenBook: (String, AppScreen) -> Unit,
    onCreateBlank: (title: String, genre: String, idea: String, styleId: String, scale: String) -> Unit,
    onCreateBlankAndBootstrap: (title: String, genre: String, idea: String, styleId: String, scale: String) -> Unit,
    onCreateFromPack: (packId: String, customTitle: String?, customIdea: String?) -> Unit,
    onImportUserPack: (String) -> Unit,
    onPickImportManuscript: () -> Unit,
    onRenameBook: (String, String) -> Unit,
    onDeleteBook: (String) -> Unit,
    onUpdateDailyGoal: (Int) -> Unit,
    onSavePrimaryModel: (ModelConfig) -> Unit,
    onTestConnection: (ModelConfig) -> Unit,
    onFetchIdeaProposals: (vibe: String, genre: String) -> Unit,
    onRollAiSlot: (genre: String, lockedSetting: String?, lockedProtagonist: String?, lockedHook: String?, lockedIncident: String?) -> Unit,
    onGenerateAiPack: (genre: String, vibe: String) -> Unit,
    onCreateFromAiPack: (pack: GeneratedStarterPack, customTitle: String?, customIdea: String?) -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onExecutePipelineStep: (targetScreen: AppScreen, openDirector: Boolean) -> Unit = { s, _ -> onNavigate(s) },
    onTogglePipelineChecklist: (itemId: String, done: Boolean) -> Unit = { _, _ -> },
    onConsumeReopenNewBookSheetTab: () -> Unit = {},
    onCoCreateStarterPackNew: (genre: String, vibe: String) -> Unit = { _, _ -> },
    onCoCreateStarterPackRefine: (pack: GeneratedStarterPack, customTitle: String, customIdea: String) -> Unit = { _, _, _ -> },
    onCoCreateIdeaProposals: (rawIdea: String, genre: String, vibe: String, proposals: List<IdeaProposal>) -> Unit = { _, _, _, _ -> },
    onCoCreateSlotMachine: (genre: String, roll: SlotMachineRoll) -> Unit = { _, _ -> }
) {
    val extra = LocalMoyeColors.current
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }

    var showNewBookSheet by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var newBookInitialTab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var autoExpandIncubator by remember { mutableStateOf(false) }

    LaunchedEffect(state.reopenNewBookSheetTab) {
        val tab = state.reopenNewBookSheetTab
        if (tab != null) {
            newBookInitialTab = tab
            autoExpandIncubator = (tab == 1)
            showNewBookSheet = true
            onConsumeReopenNewBookSheetTab()
        }
    }
    var renamingBook by remember { mutableStateOf<BookSummary?>(null) }
    var deletingBook by remember { mutableStateOf<BookSummary?>(null) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showQuickAiSheet by remember { mutableStateOf(false) }

    val primaryBook = remember(state.books, state.activeBookId) {
        state.books.firstOrNull { it.id == state.activeBookId } ?: state.books.firstOrNull()
    }
    val otherBooks = remember(state.books, primaryBook?.id) {
        state.books.filter { it.id != primaryBook?.id }
    }
    val todayTotal = remember(state.books) { state.books.sumOf { it.todayWords } }
    val maxStreak = remember(state.books) { state.books.maxOfOrNull { it.streakDays } ?: 0 }
    val greeting = remember {
        val h = try { LocalTime.now().hour } catch (_: Exception) { 14 }
        when (h) {
            in 5..10 -> "晨光微熹 · 宜落笔新章"
            in 11..13 -> "日暖风恬 · 续一段风云"
            in 14..18 -> "午后松窗 · 慢慢磨人物"
            in 19..22 -> "灯火可亲 · 故事渐入佳境"
            else -> "夜深人静 · 灵思最盛时"
        }
    }

    Scaffold(
        containerColor = extra.paperBg,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = extra.paperBg),
                    title = {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "墨页",
                                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 25.sp),
                                    color = extra.ink
                                )
                                Spacer(Modifier.width(8.dp))
                                SoftPill(
                                    text = if (state.aiConfig.isReady) "AI 共创就绪" else "点此配 AI",
                                    containerColor = if (state.aiConfig.isReady) extra.accentSoft else extra.brass.copy(alpha = 0.16f),
                                    contentColor = if (state.aiConfig.isReady) extra.accent else extra.brass,
                                    modifier = Modifier.clickable {
                                        if (state.aiConfig.isReady) onNavigate(AppScreen.SETTINGS)
                                        else showQuickAiSheet = true
                                    }
                                )
                            }
                            Text(text = greeting, fontSize = 11.sp, color = extra.mutedInk)
                        }
                    },
                    actions = {
                        IconButton(onClick = { onNavigate(AppScreen.INBOX) }) {
                            Icon(Icons.Rounded.Inbox, contentDescription = "生成结果收件箱", tint = extra.ink)
                        }
                        IconButton(onClick = onPickImportManuscript) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = "导入 TXT/Markdown 旧稿", tint = extra.ink)
                        }
                        IconButton(onClick = { onNavigate(AppScreen.SETTINGS) }) {
                            Box {
                                Icon(Icons.Rounded.Settings, contentDescription = "设置与模型", tint = extra.ink)
                                if (!state.aiConfig.isReady) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(extra.brass)
                                    )
                                }
                            }
                        }
                    }
                )
                MoyeTopBarDivider(scrolled = isScrolled)
            }
        },
        floatingActionButton = {
            if (!state.readOnlyMode) {
                ExtendedFloatingActionButton(
                    onClick = {
                        newBookInitialTab = 0
                        showNewBookSheet = true
                    },
                    containerColor = extra.accent,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("写新故事") }
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.readOnlyMode) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = extra.diffRemovedBg,
                        border = BorderStroke(1.dp, extra.diffRemovedText.copy(alpha = 0.25f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = extra.diffRemovedText)
                                Spacer(Modifier.width(8.dp))
                                Text("数据只读保护已启动", color = extra.diffRemovedText, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "为保护原文件已禁止写入。请先前往设置导出备份或恢复有效备份，切勿卸载应用。\n${state.startupError}",
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.diffRemovedText
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = { onNavigate(AppScreen.SETTINGS) }) {
                                Text("前往备份与恢复")
                            }
                        }
                    }
                }
            }

            if (primaryBook != null && !state.aiConfig.isReady) {
                item {
                    MoyeCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("尚未接入 AI 共创密钥", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text(
                                    "粘贴免费 Gemini Key 即刻自动配好 5 角色分工，也可在设置启用 DeepSeek 混编",
                                    fontSize = 11.5.sp,
                                    color = extra.mutedInk
                                )
                            }
                            Button(
                                onClick = { showQuickAiSheet = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("粘贴 Key", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (primaryBook != null) {
                item {
                    PipelineNextStepCard(
                        pipeline = state.pipelineState,
                        onExecuteNextStep = onExecutePipelineStep,
                        onToggleManualChecklistItem = onTogglePipelineChecklist
                    )
                }

                if (state.stockpileStats.lowStockpileWarning) {
                    item {
                        MoyeCard {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Warning, null, tint = extra.diffRemovedText, modifier = Modifier.size(18.dp))
                                Text(
                                    text = String.format(
                                        java.util.Locale.US,
                                        "存稿预警：当前未发布存稿 %d 章（约够 %.1f 天），建议先囤稿再日更",
                                        state.stockpileStats.unpublishedStockpile,
                                        state.stockpileStats.stockpileDays
                                    ),
                                    fontSize = 12.sp,
                                    color = extra.diffRemovedText
                                )
                            }
                        }
                    }
                }

                item {
                    AuthorDeskHeroCard(
                        book = primaryBook,
                        todayTotal = todayTotal,
                        dailyGoal = state.prefs.dailyWordGoal,
                        streakDays = maxStreak,
                        dailyHistory = state.dailyHistory,
                        onContinueWriting = { onOpenBook(primaryBook.id, AppScreen.EDITOR) },
                        onOpenStudio = { onOpenBook(primaryBook.id, AppScreen.STUDIO) },
                        onRename = { renamingBook = primaryBook },
                        onDelete = { deletingBook = primaryBook },
                        onTapGoal = { showGoalDialog = true }
                    )
                }

                if (otherBooks.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "其余藏书（${otherBooks.size}）",
                            subtitle = "点任意作品切换主创书案"
                        )
                    }

                    items(otherBooks, key = { it.id }) { book ->
                        BookShelfCard(
                            book = book,
                            isActive = false,
                            onWrite = { onOpenBook(book.id, AppScreen.EDITOR) },
                            onStudio = { onOpenBook(book.id, AppScreen.STUDIO) },
                            onRename = { renamingBook = book },
                            onDelete = { deletingBook = book }
                        )
                    }
                }
            } else {
                item {
                    WelcomeDeskCard(
                        packsCount = state.storyPacks.size,
                        onPickPack = {
                            newBookInitialTab = 0
                            showNewBookSheet = true
                        },
                        onCreateBlank = {
                            newBookInitialTab = 1
                            showNewBookSheet = true
                        },
                        onImportOld = onPickImportManuscript,
                        onConfigureAi = { showQuickAiSheet = true },
                        aiConfigured = state.aiConfig.isReady
                    )
                }
            }
        }
    }

    if (showNewBookSheet) {
        NewBookSheet(
            initialTab = newBookInitialTab,
            initialExpandIncubator = autoExpandIncubator,
            packs = state.storyPacks,
            aiConfigured = state.aiConfig.isReady,
            ideaProposals = state.ideaProposals,
            loadingIdeaProposals = state.loadingIdeaProposals,
            ideaProposalsError = state.ideaProposalsError,
            aiSlotRoll = state.aiSlotRoll,
            rollingAiSlot = state.rollingAiSlot,
            aiSlotError = state.aiSlotError,
            aiStarterPack = state.aiStarterPack,
            generatingAiPack = state.generatingAiPack,
            aiPackError = state.aiPackError,
            backgroundReasoningChars = state.backgroundReasoningChars,
            onDismiss = {
                showNewBookSheet = false
                autoExpandIncubator = false
            },
            onCreateBlank = { title, genre, idea, styleId, scale ->
                showNewBookSheet = false
                onCreateBlank(title, genre, idea, styleId, scale)
            },
            onCreateBlankAndBootstrap = { title, genre, idea, styleId, scale ->
                showNewBookSheet = false
                onCreateBlankAndBootstrap(title, genre, idea, styleId, scale)
            },
            onCreateFromPack = { packId, title, idea ->
                showNewBookSheet = false
                onCreateFromPack(packId, title, idea)
            },
            onFetchIdeaProposals = onFetchIdeaProposals,
            onRollAiSlot = onRollAiSlot,
            onGenerateAiPack = onGenerateAiPack,
            onCreateFromAiPack = { pack, title, idea ->
                showNewBookSheet = false
                onCreateFromAiPack(pack, title, idea)
            },
            onImportUserPack = onImportUserPack,
            onPickImportManuscript = {
                showNewBookSheet = false
                onPickImportManuscript()
            },
            onCoCreateStarterPackNew = { genre, vibe ->
                showNewBookSheet = false
                onCoCreateStarterPackNew(genre, vibe)
            },
            onCoCreateStarterPackRefine = { pack, title, idea ->
                showNewBookSheet = false
                onCoCreateStarterPackRefine(pack, title, idea)
            },
            onCoCreateIdeaProposals = { rawIdea, genre, vibe, proposals ->
                showNewBookSheet = false
                onCoCreateIdeaProposals(rawIdea, genre, vibe, proposals)
            },
            onCoCreateSlotMachine = { genre, roll ->
                showNewBookSheet = false
                onCoCreateSlotMachine(genre, roll)
            }
        )
    }

    renamingBook?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.title) }
        AlertDialog(
            onDismissRequest = { renamingBook = null },
            title = { Text("修改书名") },
            text = {
                MoyeTextField(value = text, onValueChange = { text = it }, singleLine = true, label = "作品名称")
            },
            confirmButton = {
                Button(onClick = {
                    if (text.isNotBlank()) {
                        onRenameBook(target.id, text.trim())
                        renamingBook = null
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { renamingBook = null }) { Text("取消") } }
        )
    }

    deletingBook?.let { target ->
        CountdownConfirmDialog(
            title = "删除作品（移入回收站）",
            message = "《${target.title}》及其全部分支、细纲与历史快照会先移入回收站，不会直接物理销毁，随时可在「设置 → 作品回收站」恢复。",
            confirmLabel = "移入回收站",
            countdownSeconds = 3,
            isDestructive = true,
            requireSecondStep = false,
            onConfirm = {
                onDeleteBook(target.id)
                deletingBook = null
            },
            onDismiss = { deletingBook = null }
        )
    }

    if (showGoalDialog) {
        var goalInput by remember { mutableStateOf(state.prefs.dailyWordGoal.toString()) }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("每日码字目标") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("设定一个让你每天都愿意打卡的小目标，比如 1000 或 2000 字。", style = MaterialTheme.typography.bodySmall)
                    MoyeTextField(
                        value = goalInput,
                        onValueChange = { goalInput = it.filter { c -> c.isDigit() }.take(5) },
                        singleLine = true,
                        label = "目标字数"
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf(1000, 2000, 3000, 4000, 6000)) { preset ->
                            FilterChip(
                                selected = goalInput == preset.toString(),
                                onClick = { goalInput = preset.toString() },
                                label = { Text("${preset}字") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    goalInput.toIntOrNull()?.let { onUpdateDailyGoal(it.coerceIn(200, 50000)) }
                    showGoalDialog = false
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showGoalDialog = false }) { Text("取消") } }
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
            onOpenFullSettings = { onNavigate(AppScreen.SETTINGS) }
        )
    }
}

@Composable
private fun AuthorDeskHeroCard(
    book: BookSummary,
    todayTotal: Int,
    dailyGoal: Int,
    streakDays: Int,
    dailyHistory: List<Pair<String, Int>>,
    onContinueWriting: () -> Unit,
    onOpenStudio: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onTapGoal: () -> Unit
) {
    val extra = LocalMoyeColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    MoyeCard(onClick = onContinueWriting) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                InkBookCover(
                    title = book.title,
                    seed = book.id,
                    genre = book.genre,
                    width = 86.dp,
                    height = 128.dp
                )
                Spacer(Modifier.width(15.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SoftPill(text = "主创书案", containerColor = extra.accentSoft, contentColor = extra.accent)
                            if (book.genre.isNotBlank()) {
                                SoftPill(
                                    text = book.genre,
                                    containerColor = extra.subtleSurface,
                                    contentColor = extra.mutedInk,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                        Box {
                            Surface(
                                shape = CircleShape,
                                color = extra.subtleSurface,
                                border = BorderStroke(0.8.dp, extra.divider)
                            ) {
                                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = extra.ink.copy(alpha = 0.82f), modifier = Modifier.size(20.dp))
                                }
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("进入故事设定与大纲") },
                                    leadingIcon = { Icon(Icons.Rounded.AutoStories, null) },
                                    onClick = { menuExpanded = false; onOpenStudio() }
                                )
                                DropdownMenuItem(
                                    text = { Text("修改书名") },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                    onClick = { menuExpanded = false; onRename() }
                                )
                                DropdownMenuItem(
                                    text = { Text("删除作品（移入回收站）", color = extra.diffRemovedText) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = extra.diffRemovedText) },
                                    onClick = { menuExpanded = false; onDelete() }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = extra.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${book.chapterCount} 章定稿 · 累计 ${formatWordCount(book.totalWords)} · ${book.characterCount} 位人物",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedInk
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "正在执笔：${book.draftTitle}（${book.draftWords} 字）",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.accent,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (book.pendingFactsCount > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text(text = "· 有 ${book.pendingFactsCount} 条新提取的伏笔/事实待确认", fontSize = 11.sp, color = extra.brass)
                    }
                }
            }

            if (book.draftPreview.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extra.paperBg,
                    border = BorderStroke(0.6.dp, extra.divider)
                ) {
                    Text(
                        text = "「${book.draftPreview}……」",
                        fontFamily = FontFamily.Serif,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = extra.mutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            HorizontalDivider(color = extra.divider.copy(alpha = 0.7f))

            Row(verticalAlignment = Alignment.CenterVertically) {
                DailyProgressRing(
                    todayWords = todayTotal,
                    goalWords = dailyGoal,
                    size = 56.dp,
                    modifier = Modifier.clickable(onClick = onTapGoal)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "今日 $todayTotal / $dailyGoal 字",
                            style = MaterialTheme.typography.titleSmall,
                            color = extra.ink,
                            modifier = Modifier.clickable(onClick = onTapGoal)
                        )
                        if (streakDays > 0) {
                            SoftPill(text = "连更 $streakDays 天", containerColor = extra.brass.copy(alpha = 0.16f), contentColor = extra.brass)
                        }
                    }
                    InkHeatmapStrip(dailyHistory = dailyHistory, dailyGoal = dailyGoal)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onContinueWriting,
                    modifier = Modifier.weight(1.5f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (book.draftWords == 0 && book.chapterCount == 0) "落笔写第一章" else "继续执笔")
                }
                OutlinedButton(
                    onClick = onOpenStudio,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(Icons.Rounded.AutoStories, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("设定与总纲")
                }
            }
        }
    }
}

@Composable
private fun BookShelfCard(
    book: BookSummary,
    isActive: Boolean,
    onWrite: () -> Unit,
    onStudio: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val extra = LocalMoyeColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    MoyeCard(onClick = onWrite) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                InkBookCover(title = book.title, seed = book.id, genre = book.genre, width = 76.dp, height = 112.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = extra.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            Surface(
                                shape = CircleShape,
                                color = extra.subtleSurface,
                                border = BorderStroke(0.8.dp, extra.divider)
                            ) {
                                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = extra.ink.copy(alpha = 0.82f), modifier = Modifier.size(20.dp))
                                }
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(text = { Text("进入设定与大纲") }, leadingIcon = { Icon(Icons.Rounded.AutoStories, null) }, onClick = { menuExpanded = false; onStudio() })
                                DropdownMenuItem(text = { Text("修改书名") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menuExpanded = false; onRename() })
                                DropdownMenuItem(
                                    text = { Text("删除作品（移入回收站）", color = extra.diffRemovedText) },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = extra.diffRemovedText) },
                                    onClick = { menuExpanded = false; onDelete() }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = book.intent.ifBlank { "故事正在这里生长。" },
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (book.genre.isNotBlank()) SoftPill(book.genre, modifier = Modifier.weight(1f, fill = false))
                        SoftPill(text = "${book.chapterCount} 章 · ${formatWordCount(book.totalWords)}", containerColor = extra.subtleSurface, contentColor = extra.mutedInk)
                        if (book.pendingFactsCount > 0) {
                            SoftPill(text = "${book.pendingFactsCount} 条待核记忆", containerColor = extra.brass.copy(alpha = 0.16f), contentColor = extra.brass)
                        }
                    }
                }
            }
            if (book.draftPreview.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "「${book.draftTitle}」 ${book.draftPreview}",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.mutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(extra.paperBg).padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = (if (book.isCanonicalBranch) "正史" else "推演") + " · ${book.characterCount} 个人物" + if (isActive) " · 最近编辑" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.mutedInk
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onStudio, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("资料") }
                    Button(onClick = onWrite, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                        Text(if (book.chapterCount == 0 && book.draftWords == 0) "开始写" else "继续写")
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeDeskCard(
    packsCount: Int,
    onPickPack: () -> Unit,
    onCreateBlank: () -> Unit,
    onImportOld: () -> Unit,
    onConfigureAi: () -> Unit,
    aiConfigured: Boolean
) {
    val extra = LocalMoyeColors.current
    MoyeCard {
        Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            InkBookCover(title = "从此页始", seed = "welcome-first-page", genre = "墨", width = 96.dp, height = 138.dp)
            Spacer(Modifier.height(20.dp))
            Text(text = "让故事，从这一页开始", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "零灵感也不怕：点「空白起笔」摇一摇脑洞老虎机或让责编递 3 个抓人点子；或者直接挑套开局包 30 秒动笔。",
                style = MaterialTheme.typography.bodyMedium,
                color = extra.mutedInk,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onPickPack,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("选一个开局包，30 秒开写（$packsCount 套题材）")
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCreateBlank, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Create, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("灵感孵化 / 新建")
                }
                OutlinedButton(onClick = onImportOld, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导入旧稿")
                }
            }
            if (!aiConfigured) {
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onConfigureAi) {
                    Text("顺便配置 AI 模型（DeepSeek / 通义 / 豆包等，也可不配纯手写）", fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewBookSheet(
    initialTab: Int,
    initialExpandIncubator: Boolean = false,
    packs: List<PackItem>,
    aiConfigured: Boolean,
    ideaProposals: List<IdeaProposal>,
    loadingIdeaProposals: Boolean,
    ideaProposalsError: String?,
    aiSlotRoll: SlotMachineRoll?,
    rollingAiSlot: Boolean,
    aiSlotError: String?,
    aiStarterPack: GeneratedStarterPack?,
    generatingAiPack: Boolean,
    aiPackError: String?,
    backgroundReasoningChars: Int = 0,
    onDismiss: () -> Unit,
    onCreateBlank: (title: String, genre: String, idea: String, styleId: String, scale: String) -> Unit,
    onCreateBlankAndBootstrap: (title: String, genre: String, idea: String, styleId: String, scale: String) -> Unit,
    onCreateFromPack: (packId: String, customTitle: String?, customIdea: String?) -> Unit,
    onFetchIdeaProposals: (vibe: String, genre: String) -> Unit,
    onRollAiSlot: (genre: String, lockedSetting: String?, lockedProtagonist: String?, lockedHook: String?, lockedIncident: String?) -> Unit,
    onGenerateAiPack: (genre: String, vibe: String) -> Unit,
    onCreateFromAiPack: (pack: GeneratedStarterPack, customTitle: String?, customIdea: String?) -> Unit,
    onImportUserPack: (String) -> Unit,
    onPickImportManuscript: () -> Unit,
    onCoCreateStarterPackNew: (genre: String, vibe: String) -> Unit = { _, _ -> },
    onCoCreateStarterPackRefine: (pack: GeneratedStarterPack, customTitle: String, customIdea: String) -> Unit = { _, _, _ -> },
    onCoCreateIdeaProposals: (rawIdea: String, genre: String, vibe: String, proposals: List<IdeaProposal>) -> Unit = { _, _, _, _ -> },
    onCoCreateSlotMachine: (genre: String, roll: SlotMachineRoll) -> Unit = { _, _ -> }
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(initialTab) }

    var blankTitle by remember { mutableStateOf("") }
    var blankGenre by remember { mutableStateOf("都市") }
    var blankIdea by remember { mutableStateOf("") }
    var selectedStyleId by remember { mutableStateOf("humor") }
    var selectedScale by remember { mutableStateOf("mild") }

    // Zero-Inspiration Beginner Incubator State (Offline Instant + AI Infinite Lock-Aware Slot Machine)
    var showIncubator by remember { mutableStateOf(initialExpandIncubator) }
    var curSetting by remember { mutableStateOf(MoyeDomainBridge.slotSettings[0]) }
    var curProtag by remember { mutableStateOf(MoyeDomainBridge.slotProtagonists[0]) }
    var curHook by remember { mutableStateOf(MoyeDomainBridge.slotHooks[0]) }
    var curIncident by remember { mutableStateOf(MoyeDomainBridge.slotIncidents[0]) }
    var slotSuggestedTitle by remember { mutableStateOf("") }
    var slotIsAi by remember { mutableStateOf(false) }
    var lockSetting by remember { mutableStateOf(false) }
    var lockProtag by remember { mutableStateOf(false) }
    var lockHook by remember { mutableStateOf(false) }
    var lockIncident by remember { mutableStateOf(false) }
    var selectedVibe by remember { mutableStateOf("强钩子反转") }

    // AI Dynamic Starter Pack Generator state (Tab 0)
    var aiPackGenre by remember { mutableStateOf("随机题材") }
    var aiPackCustomTitle by remember { mutableStateOf("") }
    var aiPackCustomIdea by remember { mutableStateOf("") }

    LaunchedEffect(aiSlotRoll) {
        aiSlotRoll?.let { r ->
            if (!lockSetting) curSetting = r.setting
            if (!lockProtag) curProtag = r.protagonist
            if (!lockHook) curHook = r.hook
            if (!lockIncident) curIncident = r.incident
            slotSuggestedTitle = r.suggestedTitle
            slotIsAi = r.isAiGenerated
        }
    }

    LaunchedEffect(aiStarterPack) {
        aiStarterPack?.let { p ->
            aiPackCustomTitle = p.title
            aiPackCustomIdea = p.idea
        }
    }

    var previewPack by remember { mutableStateOf<PackItem?>(null) }
    var packCustomTitle by remember { mutableStateOf("") }
    var packCustomIdea by remember { mutableStateOf("") }
    var showImportPackDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = extra.cardBg
    ) {
        Column(modifier = Modifier.fillMaxWidth().imePadding().padding(bottom = 24.dp)) {
            Text(
                text = "开启一部新作品",
                style = MaterialTheme.typography.headlineSmall,
                color = extra.ink,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(10.dp))

            TabRow(selectedTabIndex = selectedTab, containerColor = extra.cardBg) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0; previewPack = null }, text = { Text("开局包 (${packs.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("灵感起笔") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("导入旧稿") })
            }

            when (selectedTab) {
                0 -> {
                    val activePack = previewPack
                    if (activePack == null) {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(460.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // AI Infinite Custom Starter Pack Generator (每次都不一样！)
                            item {
                                val packGenres = listOf("随机题材", "都市", "玄幻", "悬疑", "言情", "科幻", "历史权谋", "怪谈", "末世")
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = extra.accentSoft.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.35f))
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Rounded.AutoAwesome, null, tint = extra.accent, modifier = Modifier.size(19.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("AI 无限现捏开局包（每次都不重样）", style = MaterialTheme.typography.titleSmall, color = extra.accent)
                                                Text("挑个题材或完全随机，现场生成原创书名、人物口吻、铁律与前 3 章", fontSize = 11.sp, color = extra.mutedInk)
                                            }
                                        }

                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(packGenres) { g ->
                                                FilterChip(
                                                    selected = aiPackGenre == g,
                                                    onClick = { aiPackGenre = g },
                                                    label = { Text(g, fontSize = 11.5.sp) }
                                                )
                                            }
                                        }

                                        Button(
                                            onClick = { onGenerateAiPack(aiPackGenre, selectedVibe) },
                                            enabled = !generatingAiPack,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(11.dp),
                                            contentPadding = PaddingValues(vertical = 10.dp)
                                        ) {
                                            if (generatingAiPack) {
                                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color.White)
                                                Spacer(Modifier.width(7.dp))
                                                val progressNote = if (backgroundReasoningChars > 0) {
                                                    "总编正在深度推演开局包（已思考 $backgroundReasoningChars 字）…"
                                                } else {
                                                    "总编正在现场捏造全新开局包…"
                                                }
                                                Text(progressNote, fontSize = 12.5.sp)
                                            } else {
                                                Icon(if (aiStarterPack != null) Icons.Rounded.Refresh else Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = when {
                                                        !aiConfigured -> "需先配置 AI 模型（下方离线包随时可用）"
                                                        aiStarterPack != null -> "不满意？换一套全新「$aiPackGenre」开局包"
                                                        else -> "AI 现捏一套「$aiPackGenre」全新开局包"
                                                    },
                                                    fontSize = 12.5.sp
                                                )
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = { onCoCreateStarterPackNew(aiPackGenre, selectedVibe) },
                                            enabled = !generatingAiPack,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(11.dp),
                                            contentPadding = PaddingValues(vertical = 9.dp)
                                        ) {
                                            Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("对话共创开局（像找责编聊选题，聊妥再打包）", fontSize = 12.sp)
                                        }

                                        if (!aiPackError.isNullOrBlank()) {
                                            Text(aiPackError, fontSize = 11.sp, color = extra.diffRemovedText)
                                        }

                                        aiStarterPack?.let { genPack ->
                                            Surface(
                                                shape = RoundedCornerShape(13.dp),
                                                color = extra.cardBg,
                                                border = BorderStroke(0.9.dp, extra.accent.copy(alpha = 0.4f))
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        SoftPill("AI 现捏")
                                                        if (genPack.genre.isNotBlank()) SoftPill(genPack.genre, extra.subtleSurface, extra.mutedInk)
                                                        Spacer(Modifier.weight(1f))
                                                        Text("${genPack.castCount}人 · ${genPack.ruleCount}规则 · ${genPack.chapterCount}章", fontSize = 11.sp, color = extra.accent)
                                                    }
                                                    MoyeTextField(
                                                        value = aiPackCustomTitle,
                                                        onValueChange = { aiPackCustomTitle = it },
                                                        label = "书名（可改）",
                                                        singleLine = true
                                                    )
                                                    MoyeTextField(
                                                        value = aiPackCustomIdea,
                                                        onValueChange = { aiPackCustomIdea = it },
                                                        label = "核心卖点（可改）",
                                                        minLines = 2,
                                                        maxLines = 8
                                                    )
                                                    Surface(shape = RoundedCornerShape(10.dp), color = extra.paperBg, modifier = Modifier.fillMaxWidth()) {
                                                        Text(
                                                            text = genPack.preview,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = extra.ink,
                                                            modifier = Modifier.padding(10.dp)
                                                        )
                                                    }
                                                    OutlinedButton(
                                                        onClick = { onCoCreateStarterPackRefine(genPack, aiPackCustomTitle, aiPackCustomIdea) },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(11.dp),
                                                        contentPadding = PaddingValues(vertical = 9.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(15.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text("还差点意思？带这套去和 AI 商量微调", fontSize = 12.sp)
                                                    }
                                                    Button(
                                                        onClick = { onCreateFromAiPack(genPack, aiPackCustomTitle, aiPackCustomIdea) },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(11.dp),
                                                        contentPadding = PaddingValues(vertical = 11.dp)
                                                    ) {
                                                        Text("直接用这套开写第 1 章", fontSize = 13.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Text(
                                    text = "离线精选开局包（内置 ${packs.size} 套，断网随时可用；所有内容创建后皆可自由修改）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extra.mutedInk,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            items(packs, key = { it.id }) { pack ->
                                Surface(
                                    onClick = {
                                        previewPack = pack
                                        packCustomTitle = pack.title
                                        packCustomIdea = pack.idea
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = extra.paperBg,
                                    border = BorderStroke(1.dp, extra.divider)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        InkBookCover(title = pack.name, seed = pack.id, genre = pack.genre, width = 50.dp, height = 72.dp)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(pack.name, style = MaterialTheme.typography.titleMedium, color = extra.ink)
                                                if (pack.genre.isNotBlank()) SoftPill(pack.genre)
                                            }
                                            Spacer(Modifier.height(3.dp))
                                            Text("《${pack.title}》 · ${pack.note}", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Spacer(Modifier.height(4.dp))
                                            Text("${pack.characterCount} 位人物(含口吻) · ${pack.chapterCount} 章细纲 · ${pack.openings.size} 句开场", fontSize = 11.sp, color = extra.accent)
                                        }
                                    }
                                }
                            }
                            item {
                                OutlinedButton(onClick = { showImportPackDialog = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                    Text("粘贴导入我自己的开局包 JSON")
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().height(470.dp).verticalScroll(rememberScrollState()).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { previewPack = null }) { Text("← 返回列表") }
                                Spacer(Modifier.weight(1f))
                                SoftPill(activePack.name)
                            }
                            MoyeTextField(value = packCustomTitle, onValueChange = { packCustomTitle = it }, label = "书名（可改）", singleLine = true)
                            MoyeTextField(value = packCustomIdea, onValueChange = { packCustomIdea = it }, label = "核心想法（可改）", minLines = 2, maxLines = 8)
                            Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, modifier = Modifier.fillMaxWidth()) {
                                Text(text = activePack.preview, style = MaterialTheme.typography.bodySmall, color = extra.ink, modifier = Modifier.padding(12.dp))
                            }
                            Button(
                                onClick = { onCreateFromPack(activePack.id, packCustomTitle, packCustomIdea) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(vertical = 13.dp)
                            ) { Text("用这个开局包，直接开始写第 1 章") }
                        }
                    }
                }

                1 -> {
                    val genres = listOf("都市", "玄幻", "悬疑", "言情", "科幻", "历史权谋", "武侠", "末世", "校园", "怪谈")
                    val styles = listOf("humor" to "轻松搞笑", "suspense" to "悬疑克制", "heroic" to "热血爽文", "romance" to "甜宠轻松", "healing" to "温暖治愈", "somber" to "沉重压抑")
                    val scales = listOf("clean" to "干净克制", "mild" to "偶尔口语", "rough" to "接地气粗口")
                    val vibes = listOf("强钩子反转", "轻松爽感", "悬疑烧脑", "双强拉扯", "逆袭打脸")

                    Column(
                        modifier = Modifier.fillMaxWidth().height(490.dp).verticalScroll(rememberScrollState()).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Zero-Inspiration Beginner Incubator Banner
                        Surface(
                            onClick = { showIncubator = !showIncubator },
                            shape = RoundedCornerShape(14.dp),
                            color = extra.accentSoft.copy(alpha = 0.72f),
                            border = BorderStroke(0.9.dp, extra.accent.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.Lightbulb, null, tint = extra.accent, modifier = Modifier.size(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("完全没灵感？点开「新手脑洞孵化器」", style = MaterialTheme.typography.titleSmall, color = extra.accent)
                                    Text("离线摇脑洞老虎机 + 责编 AI 三选一提案（附留存拆解）", fontSize = 11.sp, color = extra.mutedInk)
                                }
                                SoftPill(if (showIncubator) "收起" else "展开")
                            }
                        }

                        AnimatedVisibility(visible = showIncubator) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extra.paperBg,
                                border = BorderStroke(0.8.dp, extra.divider)
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = if (slotIsAi) "① AI 动态脑洞老虎机（点锁头固定满意项）" else "① 脑洞混搭老虎机（点锁头固定满意项）",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = extra.ink,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (slotIsAi) SoftPill("AI 现摇")
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    if (!lockSetting) curSetting = MoyeDomainBridge.slotSettings[Random.nextInt(MoyeDomainBridge.slotSettings.size)]
                                                    if (!lockProtag) curProtag = MoyeDomainBridge.slotProtagonists[Random.nextInt(MoyeDomainBridge.slotProtagonists.size)]
                                                    if (!lockHook) curHook = MoyeDomainBridge.slotHooks[Random.nextInt(MoyeDomainBridge.slotHooks.size)]
                                                    if (!lockIncident) curIncident = MoyeDomainBridge.slotIncidents[Random.nextInt(MoyeDomainBridge.slotIncidents.size)]
                                                    slotSuggestedTitle = ""
                                                    slotIsAi = false
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("本地秒摇", fontSize = 12.sp)
                                            }
                                            Button(
                                                onClick = {
                                                    onRollAiSlot(
                                                        blankGenre,
                                                        if (lockSetting) curSetting else null,
                                                        if (lockProtag) curProtag else null,
                                                        if (lockHook) curHook else null,
                                                        if (lockIncident) curIncident else null
                                                    )
                                                },
                                                enabled = !rollingAiSlot,
                                                modifier = Modifier.weight(1.3f),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                if (rollingAiSlot) {
                                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                                                    Spacer(Modifier.width(5.dp))
                                                    Text("AI 现摇中…", fontSize = 12.sp)
                                                } else {
                                                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("AI 无限现摇", fontSize = 12.sp)
                                                }
                                            }
                                        }
                                        if (!aiSlotError.isNullOrBlank()) {
                                            Text(aiSlotError, fontSize = 11.sp, color = extra.diffRemovedText)
                                        }
                                    }

                                    SlotReelRow("世界背景", curSetting, lockSetting) { lockSetting = !lockSetting }
                                    SlotReelRow("反差主角", curProtag, lockProtag) { lockProtag = !lockProtag }
                                    SlotReelRow("金手指/困境", curHook, lockHook) { lockHook = !lockHook }
                                    SlotReelRow("开局变故", curIncident, lockIncident) { lockIncident = !lockIncident }

                                    OutlinedButton(
                                        onClick = {
                                            if (blankTitle.isBlank() && slotSuggestedTitle.isNotBlank()) {
                                                blankTitle = slotSuggestedTitle
                                            }
                                            blankIdea = "在${curSetting}里，主角是一名${curProtag}，意外${curHook}。开局${curIncident}。"
                                            showIncubator = false
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = if (slotSuggestedTitle.isNotBlank()) "采用这组脑洞（含推荐书名《$slotSuggestedTitle》）" else "把这组脑洞填入下方「故事想法」",
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            onCoCreateSlotMachine(
                                                blankGenre,
                                                SlotMachineRoll(curSetting, curProtag, curHook, curIncident, slotSuggestedTitle, slotIsAi)
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(vertical = 8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("与 AI 商量微调当前槽位（只改不满意项）", fontSize = 12.sp)
                                    }

                                    HorizontalDivider(color = extra.divider)

                                    Text("② AI 金牌责编 · 三选一脑洞提案（附为什么火）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = extra.ink)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(vibes) { v ->
                                            FilterChip(selected = selectedVibe == v, onClick = { selectedVibe = v }, label = { Text(v, fontSize = 11.5.sp) })
                                        }
                                    }
                                    Button(
                                        onClick = { onFetchIdeaProposals(selectedVibe, blankGenre) },
                                        enabled = !loadingIdeaProposals,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        if (loadingIdeaProposals) {
                                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color.White)
                                            Spacer(Modifier.width(6.dp))
                                            Text("责编正在构思 3 个抓人脑洞…", fontSize = 12.sp)
                                        } else {
                                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text("让责编出 3 个「$blankGenre · $selectedVibe」脑洞", fontSize = 12.sp)
                                        }
                                    }
                                    if (!ideaProposalsError.isNullOrBlank()) {
                                        Text(ideaProposalsError, fontSize = 11.sp, color = extra.diffRemovedText)
                                    }
                                    ideaProposals.forEach { prop ->
                                        Surface(
                                            onClick = {
                                                blankTitle = prop.title
                                                if (prop.genre in genres) blankGenre = prop.genre
                                                blankIdea = prop.idea
                                                showIncubator = false
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            color = extra.cardBg,
                                            border = BorderStroke(0.8.dp, extra.accent.copy(alpha = 0.3f))
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    SoftPill(prop.tag)
                                                    Text("《${prop.title}》", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                                }
                                                Text(prop.idea, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                                                if (prop.whyItWorks.isNotBlank()) {
                                                    Text("💡 责编拆解：${prop.whyItWorks}", fontSize = 11.sp, color = extra.brass)
                                                }
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onCoCreateIdeaProposals(blankIdea, blankGenre, selectedVibe, ideaProposals) },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(vertical = 8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Forum, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            if (ideaProposals.isNotEmpty()) "带当前方案去和 AI 商量混搭/改方向" else "直接和 AI 责编聊灵感方向",
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }

                        MoyeTextField(value = blankTitle, onValueChange = { blankTitle = it }, label = "书名", placeholder = "比如：深巷来信、第七次早班车", singleLine = true)
                        Text("题材", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(genres) { g ->
                                FilterChip(selected = blankGenre == g, onClick = { blankGenre = g }, label = { Text(g) })
                            }
                        }
                        MoyeTextField(
                            value = blankIdea,
                            onValueChange = { blankIdea = it },
                            label = "一句话故事想法（可先留空或点上方孵化器生成）",
                            placeholder = "主角是谁？最想要什么？遇到了什么麻烦？",
                            minLines = 3,
                            maxLines = 5
                        )
                        Text("默认文风", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(styles) { (id, name) ->
                                FilterChip(selected = selectedStyleId == id, onClick = { selectedStyleId = id }, label = { Text(name) })
                            }
                        }
                        Text("表达尺度", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            scales.forEach { (id, name) ->
                                FilterChip(selected = selectedScale == id, onClick = { selectedScale = id }, label = { Text(name) })
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        if (aiConfigured && blankIdea.isNotBlank()) {
                            Button(
                                onClick = {
                                    onCreateBlankAndBootstrap(blankTitle.ifBlank { "未命名故事" }, blankGenre, blankIdea, selectedStyleId, selectedScale)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(vertical = 13.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("AI 按这个想法铺开局（人物口吻 + 铁律 + 前 3 章）")
                            }
                            OutlinedButton(
                                onClick = {
                                    onCreateBlank(blankTitle.ifBlank { "未命名故事" }, blankGenre, blankIdea, selectedStyleId, selectedScale)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) { Text("不调用 AI，直接空白进入写作页") }
                        } else {
                            Button(
                                onClick = {
                                    onCreateBlank(blankTitle.ifBlank { "未命名故事" }, blankGenre, blankIdea, selectedStyleId, selectedScale)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(vertical = 13.dp)
                            ) { Text("创建并直接进入写作页") }
                        }
                    }
                }

                2 -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.UploadFile, null, tint = extra.accent, modifier = Modifier.size(44.dp))
                        Text("导入已有 TXT / Markdown 小说", style = MaterialTheme.typography.titleLarge, color = extra.ink)
                        Text(
                            "自动识别 UTF-8 / UTF-16，支持手动切换 GB18030，智能按中文章节标题或 Markdown 标题分章；导入前先预览，不覆盖旧书、不调用 AI。",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedInk
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = onPickImportManuscript,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(vertical = 13.dp)
                        ) { Text("选择本地 TXT / MD 文件") }
                    }
                }
            }
        }
    }

    if (showImportPackDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportPackDialog = false },
            title = { Text("导入自定义开局包 JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("粘贴符合墨页开局包格式的 JSON，导入后将长期保存在本机。", style = MaterialTheme.typography.bodySmall)
                    MoyeTextField(value = jsonInput, onValueChange = { jsonInput = it }, minLines = 6, maxLines = 10, placeholder = "{ \"id\": \"my-pack\", ... }")
                    TextButton(onClick = { jsonInput = MoyeDomainBridge.samplePackJson() }) { Text("填入示例模板") }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (jsonInput.isNotBlank()) {
                        onImportUserPack(jsonInput)
                        showImportPackDialog = false
                    }
                }) { Text("校验并导入") }
            },
            dismissButton = { TextButton(onClick = { showImportPackDialog = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun SlotReelRow(
    label: String,
    value: String,
    locked: Boolean,
    onToggleLock: () -> Unit
) {
    val extra = LocalMoyeColors.current
    Surface(
        onClick = onToggleLock,
        shape = RoundedCornerShape(10.dp),
        color = if (locked) extra.accentSoft.copy(alpha = 0.6f) else extra.cardBg,
        border = BorderStroke(0.7.dp, if (locked) extra.accent.copy(alpha = 0.45f) else extra.divider)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SoftPill(label, extra.subtleSurface, extra.mutedInk)
            Text(value, style = MaterialTheme.typography.bodySmall, color = extra.ink, modifier = Modifier.weight(1f))
            Icon(
                imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = if (locked) "已锁定" else "未锁定",
                tint = if (locked) extra.accent else extra.mutedInk.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
