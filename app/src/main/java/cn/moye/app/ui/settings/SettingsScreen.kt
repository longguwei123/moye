package cn.moye.app.ui.settings

import cn.moye.app.CoreRequestLogEntry
import cn.moye.app.CoreRequestLogStore
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.AppScreen
import cn.moye.app.EditorPrefs
import cn.moye.app.GenerationInboxModel
import cn.moye.app.ModelAdoptionSuggestion
import cn.moye.app.ModelConfig
import cn.moye.app.ModelPresets
import cn.moye.app.ModelUsageSummary
import cn.moye.app.MoyeUiState
import cn.moye.app.ReaderTheme
import cn.moye.app.RoleSpec
import cn.moye.app.RoleSpecs
import cn.moye.app.TrashBookModel
import cn.moye.app.UsageLimitStatus
import cn.moye.app.ui.components.CountdownConfirmDialog
import cn.moye.app.ui.components.EmptyPlaceholder
import cn.moye.app.ui.components.MoyeCard
import cn.moye.app.ui.components.MoyeExpandableCard
import cn.moye.app.ui.components.MoyeTextField
import cn.moye.app.ui.components.MoyeTopBarDivider
import cn.moye.app.ui.components.SectionHeader
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.components.formatTimeShort
import cn.moye.app.ui.components.formatWordCount
import cn.moye.app.ui.theme.LocalMoyeColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: MoyeUiState,
    versionName: String,
    onBack: () -> Unit,
    onSavePrimaryModel: (ModelConfig) -> Unit,
    onSaveRoleOverride: (Int, ModelConfig?) -> Unit,
    onApplyGeminiFreeTeam: (String?) -> Unit,
    onApplyDeepSeekGeminiHybrid: (String, String, String, String, String?) -> Unit,
    onApplyDeepSeekPrivacy: (String, String, String, String) -> Unit,
    onSetModelDailyLimit: (String, Int?) -> Unit,
    onAcceptAdoptionSuggestion: (ModelAdoptionSuggestion) -> Unit = {},
    onImportPromptPack: (String) -> Unit,
    onResetPromptTemplate: (String) -> Unit,
    onResetAllPromptOverrides: () -> Unit,
    onTestConnection: (ModelConfig) -> Unit,
    onFetchModels: (ModelConfig) -> Unit,
    onClearModelTestStatus: () -> Unit,
    onUpdatePrefs: ((EditorPrefs) -> EditorPrefs) -> Unit,
    onPickBackupDirectory: () -> Unit,
    onSetAutoBackup: (Boolean) -> Unit,
    onRunBackupNow: () -> Unit,
    onExportFullBackup: () -> Unit,
    onPickRestoreBackup: () -> Unit,
    onNavigate: (AppScreen) -> Unit
) {
    val extra = LocalMoyeColors.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }

    var url by remember(state.aiConfig.primary.url) { mutableStateOf(state.aiConfig.primary.url.ifBlank { ModelPresets.ALL[0].baseUrl }) }
    var apiKey by remember(state.aiConfig.primary.apiKey) { mutableStateOf(state.aiConfig.primary.apiKey) }
    var model by remember(state.aiConfig.primary.model) { mutableStateOf(state.aiConfig.primary.model.ifBlank { ModelPresets.ALL[0].defaultModel }) }
    var outputLimit by remember(state.aiConfig.primary.outputLimit) { mutableStateOf(state.aiConfig.primary.outputLimit.toString()) }
    var showKey by remember { mutableStateOf(false) }
    var modelEditorExpanded by remember(state.aiConfig.primary.isConfigured) {
        mutableStateOf(!state.aiConfig.primary.isConfigured)
    }
    var showRoleOverrides by remember { mutableStateOf(false) }
    var showHybridCard by remember { mutableStateOf(false) }
    var showPromptPackCard by remember { mutableStateOf(false) }
    var hybridDsUrl by remember(state.aiConfig.primary.url) {
        val current = state.aiConfig.primary.url
        mutableStateOf(
            if (current.isNotBlank() && !current.contains("generativelanguage.googleapis.com", ignoreCase = true)) {
                current
            } else {
                "https://api.deepseek.com/v1"
            }
        )
    }
    var hybridDsKey by remember(state.aiConfig.primary.apiKey, state.aiConfig.primary.url) {
        val current = state.aiConfig.primary.url
        mutableStateOf(
            if (current.isNotBlank() && !current.contains("generativelanguage.googleapis.com", ignoreCase = true)) {
                state.aiConfig.primary.apiKey
            } else {
                ""
            }
        )
    }
    var hybridWriterModel by remember(state.aiConfig.primary.model, state.aiConfig.primary.url) {
        val p = state.aiConfig.primary
        val raw = if (p.model.isNotBlank() && !p.url.contains("generativelanguage.googleapis.com", ignoreCase = true)) {
            p.model.trim()
        } else {
            "deepseek-flash"
        }
        val normalized = if (raw.startsWith("DeepSeek-V4.1-Flash", ignoreCase = true)) "deepseek-flash" else raw
        mutableStateOf(normalized)
    }
    var hybridBrainModel by remember(state.aiConfig.roleOverrides) {
        val arch = state.aiConfig.roleOverrides["Architect"]
        val raw = if (arch != null && arch.model.isNotBlank() && !arch.url.contains("generativelanguage.googleapis.com", ignoreCase = true)) {
            arch.model.trim()
        } else {
            "deepseek-v4-pro"
        }
        val normalized = if (raw.startsWith("DeepSeek-V4-Pro", ignoreCase = true)) "deepseek-v4-pro" else raw
        mutableStateOf(normalized)
    }
    var hybridPickTarget by remember { mutableStateOf("writer") }
    var hybridFetchedByCard by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(state.fetchedModels) {
        if (hybridFetchedByCard && state.fetchedModels.isNotEmpty()) {
            if (hybridWriterModel.isBlank() || hybridWriterModel !in state.fetchedModels) {
                hybridWriterModel = state.fetchedModels.firstOrNull { it.equals("deepseek-flash", ignoreCase = true) }
                    ?: state.fetchedModels.firstOrNull {
                        it.contains("flash", ignoreCase = true) || it.contains("chat", ignoreCase = true)
                    } ?: state.fetchedModels.first()
            }
            if (hybridBrainModel.isBlank() || hybridBrainModel !in state.fetchedModels) {
                hybridBrainModel = state.fetchedModels.firstOrNull { it.equals("deepseek-v4-pro", ignoreCase = true) }
                    ?: state.fetchedModels.firstOrNull {
                        it.contains("pro", ignoreCase = true) || it.contains("reasoner", ignoreCase = true)
                    } ?: state.fetchedModels.lastOrNull() ?: state.fetchedModels.first()
            }
        }
    }
    var hybridGeminiKey by remember(state.aiConfig) {
        val existingGemini = buildList {
            add(state.aiConfig.primary)
            addAll(state.aiConfig.roleOverrides.values)
        }.firstOrNull {
            it.url.contains("generativelanguage.googleapis.com", ignoreCase = true) && it.apiKey.isNotBlank()
        }?.apiKey.orEmpty()
        mutableStateOf(existingGemini)
    }
    var showHybridDsKey by remember { mutableStateOf(false) }
    var showHybridGeminiKey by remember { mutableStateOf(false) }
    var editingRole by remember { mutableStateOf<RoleSpec?>(null) }
    var modelFilterQuery by remember { mutableStateOf("") }

    val selectedPreset = remember(url) {
        ModelPresets.ALL.firstOrNull { it.id != "custom" && url.startsWith(it.baseUrl) }
    }

    val totalWords = remember(state.books) { state.books.sumOf { it.totalWords } }
    val totalTokens = remember(state.requestRuns) {
        state.requestRuns.sumOf { (it.totalTokens ?: 0).toLong() }
    }
    val totalCalls = state.requestRuns.size
    val unhandledInbox = remember(state.inboxItems) { state.inboxItems.count { !it.handled } }

    Scaffold(
        containerColor = extra.paperBg,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = extra.paperBg),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = extra.ink)
                        }
                    },
                    title = { Text("书房控制台", style = MaterialTheme.typography.titleLarge, color = extra.ink) }
                )
                MoyeTopBarDivider(scrolled = isScrolled)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Literary Desk & Compute Overview Hero Card
            item {
                MoyeCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (state.aiConfig.isReady) extra.accent else extra.brass)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.aiConfig.isReady) {
                                        val pModel = state.aiConfig.primary.model.ifBlank { "独立角色配置" }
                                        val overrideCount = state.aiConfig.roleOverrides.size
                                        if (overrideCount > 0) {
                                            "团队分工就绪 · 主笔 $pModel + $overrideCount 角色分工"
                                        } else {
                                            "主力引擎就绪 · $pModel（全角色统一）"
                                        }
                                    } else {
                                        "尚未接入 AI 引擎（当前为纯离线手写模式）"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = extra.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val ttftText = state.lastModelTtftMs?.let {
                                    "最近首字响应 ${it}ms"
                                } ?: if (state.aiConfig.isReady) "硬件密钥库已加密守护" else "下方 30 秒配好即可开启共创"
                                Text(ttftText, fontSize = 11.sp, color = extra.mutedInk)
                            }
                            if (state.aiConfig.isReady) {
                                SoftPill(
                                    text = if (modelEditorExpanded) "收起配置" else "切换/修改",
                                    modifier = Modifier.clickable { modelEditorExpanded = !modelEditorExpanded }
                                )
                            }
                        }

                        HorizontalDivider(color = extra.divider.copy(alpha = 0.65f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OverviewMetricBox(
                                label = "本机藏书",
                                value = "${state.books.size} 部",
                                sub = formatWordCount(totalWords),
                                modifier = Modifier.weight(1f)
                            )
                            OverviewMetricBox(
                                label = "近 60 次调用",
                                value = "$totalCalls 次",
                                sub = formatTokenCount(totalTokens),
                                modifier = Modifier.weight(1f)
                            )
                            OverviewMetricBox(
                                label = "数据守护",
                                value = if (state.externalBackup.hasPermission) "三重" else "双重",
                                sub = if (state.externalBackup.hasPermission) "含外部备份" else "本地+硬件库",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 1.5 Novice vs Full Mode Toggle Card (Phase 3a)
            item {
                MoyeCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("新手引导模式（推荐）", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text(
                                    if (state.prefs.noviceMode) {
                                        "已开启：聚焦六阶段流水线、导演模式、续写精修与账本，自动隐藏进阶按钮"
                                    } else {
                                        "已切至完整模式：显示 A/B 双版、冲刺计时、提示词包与逐角色路由配置"
                                    },
                                    fontSize = 11.5.sp,
                                    color = extra.mutedInk
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = state.prefs.noviceMode,
                                onCheckedChange = { enabled ->
                                    onUpdatePrefs { it.copy(noviceMode = enabled) }
                                }
                            )
                        }

                        HorizontalDivider(color = extra.divider.copy(alpha = 0.6f))

                        Text("账本变化确认频率（定稿后自动提取）", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                "every_chapter" to "每章定稿弹",
                                "every_3_chapters" to "每 3 章汇总",
                                "manual_only" to "仅手动触发"
                            ).forEach { (modeKey, modeLabel) ->
                                FilterChip(
                                    selected = state.prefs.ledgerConfirmMode == modeKey,
                                    onClick = { onUpdatePrefs { it.copy(ledgerConfirmMode = modeKey) } },
                                    label = { Text(modeLabel, fontSize = 11.5.sp) }
                                )
                            }
                        }

                        Text("定稿「亲手改写度」合规提醒线（仅温和提示，不阻断）", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                0 to "关闭提醒",
                                15 to "≥15%（推荐）",
                                30 to "≥30%（严格）"
                            ).forEach { (pct, pctLabel) ->
                                FilterChip(
                                    selected = state.prefs.authorshipThresholdPercent == pct,
                                    onClick = { onUpdatePrefs { it.copy(authorshipThresholdPercent = pct) } },
                                    label = { Text(pctLabel, fontSize = 11.5.sp) }
                                )
                            }
                        }
                    }
                }
            }

            // 2. Primary AI Model Config (Clean collapsible card when already configured)
            item {
                AnimatedVisibility(
                    visible = modelEditorExpanded || !state.aiConfig.isReady,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = "主力 AI 模型配置",
                            subtitle = "一套配通全书共创；密钥经 AndroidKeyStore 硬件加密仅存本机"
                        )
                        MoyeCard {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("服务商预设", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(ModelPresets.ALL, key = { it.id }) { preset ->
                                        FilterChip(
                                            selected = selectedPreset?.id == preset.id,
                                            onClick = {
                                                onClearModelTestStatus()
                                                if (preset.id != "custom") {
                                                    url = preset.baseUrl
                                                    model = preset.defaultModel
                                                }
                                            },
                                            label = { Text(preset.name) }
                                        )
                                    }
                                }

                                selectedPreset?.let { preset ->
                                    Text(preset.note, fontSize = 11.sp, color = extra.accent)
                                    if (preset.suggestedModels.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            items(preset.suggestedModels) { suggested ->
                                                FilterChip(
                                                    selected = model == suggested,
                                                    onClick = { model = suggested },
                                                    label = { Text(suggested, fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                    }
                                }

                                MoyeTextField(
                                    value = url,
                                    onValueChange = { url = it },
                                    label = "HTTPS 接口地址",
                                    placeholder = "https://api.deepseek.com/v1",
                                    singleLine = true
                                )

                                MoyeTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    label = "API 密钥（Key）",
                                    placeholder = "粘贴 sk-...",
                                    singleLine = true,
                                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                    leadingIcon = { Icon(Icons.Rounded.Key, null, tint = extra.mutedInk, modifier = Modifier.size(18.dp)) },
                                    trailingIcon = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = {
                                                    clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { apiKey = it }
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Rounded.ContentPaste, contentDescription = "粘贴", tint = extra.mutedInk, modifier = Modifier.size(17.dp))
                                            }
                                            IconButton(
                                                onClick = { showKey = !showKey },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = null,
                                                    tint = extra.mutedInk,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                        }
                                    }
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MoyeTextField(
                                        value = model,
                                        onValueChange = { model = it },
                                        label = "模型 ID",
                                        placeholder = "deepseek-chat",
                                        singleLine = true,
                                        modifier = Modifier.weight(1.6f)
                                    )
                                    MoyeTextField(
                                        value = outputLimit,
                                        onValueChange = { outputLimit = it.filter { c -> c.isDigit() }.take(5) },
                                        label = "输出上限",
                                        placeholder = "6000",
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                val draftConfig = ModelConfig(
                                    url = url.trim(),
                                    apiKey = apiKey.trim(),
                                    model = model.trim(),
                                    outputLimit = outputLimit.toIntOrNull()?.coerceIn(256, 16000) ?: 6000
                                )

                                // One-tap GET /models discovery
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (state.fetchedModels.isNotEmpty()) "已拉取 ${state.fetchedModels.size} 个可用模型（点击填入）" else "怕输错长模型 ID？",
                                        fontSize = 11.5.sp,
                                        color = extra.mutedInk
                                    )
                                    TextButton(
                                        onClick = { onFetchModels(draftConfig) },
                                        enabled = !state.fetchingModels && url.trim().startsWith("https://"),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        if (state.fetchingModels) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(5.dp))
                                            Text("拉取中…", fontSize = 12.sp)
                                        } else {
                                            Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("拉取模型列表", fontSize = 12.sp)
                                        }
                                    }
                                }

                                if (!state.fetchModelsError.isNullOrBlank()) {
                                    Text(state.fetchModelsError, fontSize = 11.sp, color = extra.diffRemovedText)
                                }

                                if (state.fetchedModels.isNotEmpty()) {
                                    if (state.fetchedModels.size > 10) {
                                        MoyeTextField(
                                            value = modelFilterQuery,
                                            onValueChange = { modelFilterQuery = it },
                                            placeholder = "筛选模型名（如 deepseek / claude / qwen）…",
                                            singleLine = true
                                        )
                                    }
                                    val shownModels = remember(state.fetchedModels, modelFilterQuery) {
                                        val q = modelFilterQuery.trim()
                                        val list = if (q.isEmpty()) state.fetchedModels else state.fetchedModels.filter { it.contains(q, ignoreCase = true) }
                                        list.take(24)
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        shownModels.forEach { m ->
                                            FilterChip(
                                                selected = model == m,
                                                onClick = { model = m },
                                                label = { Text(m, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            )
                                        }
                                    }
                                }

                                if (!state.modelTestStatus.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (state.modelTestStatus.startsWith("连接成功")) extra.accentSoft else extra.paperBg
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (state.modelTesting) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            }
                                            Text(
                                                text = state.modelTestStatus,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (state.modelTestStatus.startsWith("连接失败")) extra.diffRemovedText else extra.ink
                                            )
                                        }
                                    }
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = { onTestConnection(draftConfig) },
                                        enabled = !state.modelTesting,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("连通测试")
                                    }
                                    Button(
                                        onClick = {
                                            onSavePrimaryModel(draftConfig)
                                            modelEditorExpanded = false
                                        },
                                        modifier = Modifier.weight(1.35f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("加密保存配置")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2.5 Dual-Engine Hybrid Preset (DeepSeek V4.1-Flash + V4-Pro + Free Gemini 1M Context)
            item {
                val preset = state.prefs.teamPreset
                val presetBadge = when (preset) {
                    "hybrid" -> "DeepSeek 省钱"
                    "privacy" -> "只用 DeepSeek"
                    "gemini_free" -> "纯免费 Gemini"
                    else -> "一键搭配"
                }
                val presetSubtitle = when (preset) {
                    "hybrid" -> "已启用：DeepSeek 省钱（总纲/细纲 v4-pro，其余 flash + Gemini 兜底）"
                    "privacy" -> "已启用：只用 DeepSeek（全部 5 个角色均使用 DeepSeek）"
                    "gemini_free" -> "已启用：纯免费 Gemini（3.6-flash / 3.5-flash，无 lite）"
                    else -> "填一次 DeepSeek Key，一键让 5 个角色各司其职（启用前自动连通测试）"
                }
                MoyeExpandableCard(
                    title = "⚡ 团队预设分工（免费 Gemini / DeepSeek 省钱 / 只用 DeepSeek）",
                    subtitle = presetSubtitle,
                    badge = { SoftPill(presetBadge) },
                    expanded = showHybridCard,
                    onToggle = { showHybridCard = !showHybridCard }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = extra.paperBg,
                            border = BorderStroke(0.8.dp, extra.divider.copy(alpha = 0.7f))
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("推荐分工方案（DeepSeek 省钱）", style = MaterialTheme.typography.labelMedium, color = extra.accent)
                                Text("• 总纲策划 / 细纲编剧：${hybridBrainModel.ifBlank { "deepseek-v4-pro" }}（强推理、高张力反转）", fontSize = 11.5.sp, color = extra.ink)
                                Text("• 执笔主笔：${hybridWriterModel.ifBlank { "deepseek-flash" }} → gemini-3.6-flash", fontSize = 11.5.sp, color = extra.ink)
                                Text("• 前情记忆官 / 审稿编辑：${hybridWriterModel.ifBlank { "deepseek-flash" }} → gemini-3.5-flash", fontSize = 11.5.sp, color = extra.ink)
                            }
                        }

                        MoyeTextField(
                            value = hybridGeminiKey,
                            onValueChange = { hybridGeminiKey = it },
                            label = "Google AI Studio (Gemini) 免费层 Key（纯免费或混编记忆/审稿用）",
                            placeholder = "粘贴 AI Studio 免费 Key（若已保存可留空）",
                            singleLine = true,
                            visualTransformation = if (showHybridGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            leadingIcon = { Icon(Icons.Rounded.Key, null, tint = extra.mutedInk, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { hybridGeminiKey = it }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentPaste, contentDescription = "粘贴", tint = extra.mutedInk, modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(
                                        onClick = { showHybridGeminiKey = !showHybridGeminiKey },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            if (showHybridGeminiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = null,
                                            tint = extra.mutedInk,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        )

                        MoyeTextField(
                            value = hybridDsUrl,
                            onValueChange = { hybridDsUrl = it },
                            label = "DeepSeek 接口地址（若用中转站可修改）",
                            placeholder = "https://api.deepseek.com/v1",
                            singleLine = true
                        )

                        MoyeTextField(
                            value = hybridDsKey,
                            onValueChange = { hybridDsKey = it },
                            label = "DeepSeek API 密钥（混编 / 隐私优先必填）",
                            placeholder = "粘贴 sk-...",
                            singleLine = true,
                            visualTransformation = if (showHybridDsKey) VisualTransformation.None else PasswordVisualTransformation(),
                            leadingIcon = { Icon(Icons.Rounded.Key, null, tint = extra.mutedInk, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { hybridDsKey = it }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentPaste, contentDescription = "粘贴", tint = extra.mutedInk, modifier = Modifier.size(17.dp))
                                    }
                                    IconButton(
                                        onClick = { showHybridDsKey = !showHybridDsKey },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            if (showHybridDsKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = null,
                                            tint = extra.mutedInk,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        )

                        // Step 1: Fetch real GET /models list BEFORE selecting models (no hardcoded defaults)
                        OutlinedButton(
                            onClick = {
                                hybridFetchedByCard = true
                                onClearModelTestStatus()
                                onFetchModels(
                                    ModelConfig(
                                        url = hybridDsUrl.trim().ifBlank { "https://api.deepseek.com/v1" },
                                        apiKey = hybridDsKey.trim(),
                                        model = ""
                                    )
                                )
                            },
                            enabled = !state.fetchingModels && !state.modelTesting && hybridDsUrl.trim().startsWith("https://") && hybridDsKey.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (state.fetchingModels) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("正在拉取该接口真实模型列表…", fontSize = 12.sp)
                            } else {
                                Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    if (state.fetchedModels.isEmpty()) "可选：拉取该接口可用模型列表" else "重新拉取模型列表（已获取 ${state.fetchedModels.size} 个）",
                                    fontSize = 12.sp
                                )
                            }
                        }

                        if (!state.fetchModelsError.isNullOrBlank()) {
                            Text("拉取失败：${state.fetchModelsError}", fontSize = 11.sp, color = extra.diffRemovedText)
                        }

                        if (state.fetchedModels.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = extra.paperBg,
                                border = BorderStroke(0.8.dp, extra.divider)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("点选填入：", fontSize = 11.sp, color = extra.mutedInk)
                                        FilterChip(
                                            selected = hybridPickTarget == "writer",
                                            onClick = { hybridPickTarget = "writer" },
                                            label = { Text("执笔主笔", fontSize = 11.sp) }
                                        )
                                        FilterChip(
                                            selected = hybridPickTarget == "brain",
                                            onClick = { hybridPickTarget = "brain" },
                                            label = { Text("总纲/细纲", fontSize = 11.sp) }
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        state.fetchedModels.take(20).forEach { m ->
                                            val isChosen = if (hybridPickTarget == "writer") hybridWriterModel == m else hybridBrainModel == m
                                            FilterChip(
                                                selected = isChosen,
                                                onClick = {
                                                    if (hybridPickTarget == "writer") hybridWriterModel = m else hybridBrainModel = m
                                                },
                                                label = { Text(m, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MoyeTextField(
                                value = hybridWriterModel,
                                onValueChange = { hybridWriterModel = it },
                                label = "执笔主笔模型 ID",
                                placeholder = "deepseek-flash",
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            MoyeTextField(
                                value = hybridBrainModel,
                                onValueChange = { hybridBrainModel = it },
                                label = "总纲/细纲模型 ID",
                                placeholder = "deepseek-v4-pro",
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = hybridWriterModel == "deepseek-flash" && hybridBrainModel == "deepseek-v4-pro",
                                onClick = {
                                    onClearModelTestStatus()
                                    hybridWriterModel = "deepseek-flash"
                                    hybridBrainModel = "deepseek-v4-pro"
                                },
                                label = { Text("官方接口 (deepseek-flash + deepseek-v4-pro)", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = hybridWriterModel == "deepseek-chat" && hybridBrainModel == "deepseek-reasoner",
                                onClick = {
                                    onClearModelTestStatus()
                                    hybridWriterModel = "deepseek-chat"
                                    hybridBrainModel = "deepseek-reasoner"
                                },
                                label = { Text("兼容中转 (chat + reasoner)", fontSize = 11.sp) }
                            )
                        }

                        if (!state.modelTestStatus.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (state.modelTestStatus.contains("通过") || state.modelTestStatus.startsWith("连接成功")) extra.accentSoft else extra.paperBg
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (state.modelTesting) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    }
                                    Text(
                                        text = state.modelTestStatus,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (state.modelTestStatus.contains("失败")) extra.diffRemovedText else extra.ink
                                    )
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    onApplyGeminiFreeTeam(hybridGeminiKey.takeIf { it.isNotBlank() })
                                },
                                enabled = !state.modelTesting,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("纯免费 Gemini", fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    onApplyDeepSeekGeminiHybrid(
                                        hybridDsUrl,
                                        hybridDsKey,
                                        hybridWriterModel.trim(),
                                        hybridBrainModel.trim(),
                                        hybridGeminiKey.takeIf { it.isNotBlank() }
                                    )
                                },
                                enabled = hybridDsKey.isNotBlank() && hybridWriterModel.isNotBlank() && hybridBrainModel.isNotBlank() && !state.modelTesting,
                                modifier = Modifier.weight(1.45f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("一键启用双引擎", fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onApplyDeepSeekPrivacy(
                                    hybridDsUrl,
                                    hybridDsKey,
                                    hybridWriterModel.trim(),
                                    hybridBrainModel.trim()
                                )
                            },
                            enabled = hybridDsKey.isNotBlank() && hybridWriterModel.isNotBlank() && hybridBrainModel.isNotBlank() && !state.modelTesting,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("隐私优先（全部角色仅用 DeepSeek，不经免费层）", fontSize = 12.sp)
                        }
                    }
                }
            }

            // 2.6 Auto-Switch Model & Today Usage Card
            item {
                MoyeCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动切换备用模型（可见提示）", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text(
                                    "首字输出前遇到 429 限流、503 拥挤或超时，自动换下一个候选并弹出提示",
                                    fontSize = 11.5.sp,
                                    color = extra.mutedInk
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = state.prefs.autoSwitchModel,
                                onCheckedChange = { enabled ->
                                    onUpdatePrefs { it.copy(autoSwitchModel = enabled) }
                                }
                            )
                        }

                        HorizontalDivider(color = extra.divider.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("今日模型用量（按太平洋时间日界统计）", style = MaterialTheme.typography.labelLarge, color = extra.accent)
                            val totalReq = state.todayUsage.sumOf { it.requests }
                            SoftPill("今日 $totalReq 次")
                        }

                        if (state.todayUsage.isEmpty()) {
                            Text(
                                "今日暂无调用记录。开始写作后，这里会按模型显示调用次数、Token 与估算费用。",
                                fontSize = 12.sp,
                                color = extra.mutedInk
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                state.todayUsage.forEach { row ->
                                    val tokLabel = if (row.totalTokens >= 10_000L) {
                                        String.format(Locale.US, "%.1f万 tok", row.totalTokens / 10_000.0)
                                    } else {
                                        "${row.totalTokens} tok"
                                    }
                                    val costLabel = if (row.estimatedCostCny > 0.0001) {
                                        String.format(Locale.US, "¥%.3f", row.estimatedCostCny)
                                    } else {
                                        "¥0"
                                    }
                                    val limitNote = row.dailyLimit?.let { " / 上限 $it" }.orEmpty()
                                    val statusColor = when (row.limitStatus) {
                                        UsageLimitStatus.REACHED_100 -> MaterialTheme.colorScheme.error
                                        UsageLimitStatus.WARNING_80 -> extra.accent
                                        UsageLimitStatus.OK -> extra.mutedInk
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                row.model,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = extra.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "今日 ${row.requests} 次$limitNote · $tokLabel · $costLabel" +
                                                    if (row.rateLimitHits > 0) " · 限流 ${row.rateLimitHits}" else "",
                                                fontSize = 11.sp,
                                                color = statusColor
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                val nextLimit = when (row.dailyLimit) {
                                                    null -> 50
                                                    50 -> 100
                                                    100 -> 200
                                                    else -> null
                                                }
                                                onSetModelDailyLimit(row.model, nextLimit)
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                if (row.dailyLimit == null) "设上限" else "上限:${row.dailyLimit}",
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.adoptionSuggestions.isNotEmpty()) {
                            HorizontalDivider(color = extra.divider.copy(alpha = 0.6f))
                            Text("真实采纳率路由优化建议（样本 ≥ 20 次）", style = MaterialTheme.typography.labelLarge, color = extra.accent)
                            state.adoptionSuggestions.forEach { sug ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(sug.message, fontSize = 11.5.sp, color = extra.ink, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { onAcceptAdoptionSuggestion(sug) }) {
                                        Text("采纳调优", fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2.7 Externalized Prompt Pack Card (Redline 5) - shown in Full Mode
            if (!state.prefs.noviceMode) {
            item {
                val pack = state.promptPackStatus
                val overrideCount = pack.overriddenIds.size
                MoyeExpandableCard(
                    title = "📝 提示词模板包（免编译热更新）",
                    subtitle = if (overrideCount > 0) {
                        "内置 ${pack.builtInCount} 个模板 · 已覆盖 $overrideCount 个"
                    } else {
                        "当前全部使用内置默认模板（共 ${pack.builtInCount} 个，v${pack.packVersion}）"
                    },
                    badge = { SoftPill(if (overrideCount > 0) "已自定义" else "内置默认") },
                    expanded = showPromptPackCard,
                    onToggle = { showPromptPackCard = !showPromptPackCard }
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "复制 Gemini 生成的 prompt_pack.json 后点击下方导入，立刻生效，无需重新编译 APK。",
                            fontSize = 11.5.sp,
                            color = extra.mutedInk
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val clip = clipboard.getText()?.text.orEmpty()
                                    onImportPromptPack(clip)
                                },
                                modifier = Modifier.weight(1.4f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("从剪贴板导入 JSON", fontSize = 12.sp)
                            }
                            if (overrideCount > 0) {
                                OutlinedButton(
                                    onClick = onResetAllPromptOverrides,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("全部恢复默认", fontSize = 12.sp)
                                }
                            }
                        }
                        if (pack.templateSummaries.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                pack.templateSummaries.forEach { tpl ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "${tpl.id} · v${tpl.version}" + if (tpl.isOverridden) "（已覆盖）" else "（默认）",
                                            fontSize = 11.5.sp,
                                            color = if (tpl.isOverridden) extra.accent else extra.mutedInk
                                        )
                                        if (tpl.isOverridden) {
                                            TextButton(
                                                onClick = { onResetPromptTemplate(tpl.id) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                            ) {
                                                Text("恢复默认", fontSize = 11.sp)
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

            // 3. Per-Role Overrides using header-only MoyeExpandableCard (zero ripple bugs!) - shown in Full Mode
            if (!state.prefs.noviceMode) {
            item {
                val overrideCount = state.aiConfig.roleOverrides.size
                MoyeExpandableCard(
                    title = "按 5 个创作角色独立分配模型",
                    subtitle = if (overrideCount == 0) "当前全部角色共用主力模型（进阶可选）" else "已独立指定 $overrideCount 个角色的专属模型",
                    badge = if (overrideCount > 0) {
                        { SoftPill("$overrideCount 项覆盖") }
                    } else null,
                    expanded = showRoleOverrides,
                    onToggle = { showRoleOverrides = !showRoleOverrides }
                ) {
                    RoleSpecs.ALL.forEachIndexed { idx, spec ->
                        val override = state.aiConfig.roleOverrides[spec.key]
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spec.title, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text(
                                    if (override != null) "独立模型：${override.model}" else "跟随主力模型 · ${spec.subtitle}",
                                    fontSize = 11.sp,
                                    color = if (override != null) extra.accent else extra.mutedInk
                                )
                            }
                            TextButton(onClick = { editingRole = spec }) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("配置", fontSize = 12.sp)
                            }
                        }
                        if (idx < RoleSpecs.ALL.lastIndex) {
                            HorizontalDivider(color = extra.divider.copy(alpha = 0.5f))
                        }
                    }
                }
            }
            }

            // 4. WYSIWYG Paper, Typography & Writing Habits Preview Bench
            item {
                SectionHeader(
                    title = "纸张与阅读排版预览台",
                    subtitle = "实时预览所见即所得，写作页与阅读页同步生效"
                )
                MoyeCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // 4 True-Color Paper Swatches
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ReaderTheme.entries.forEach { t ->
                                val (swatchBg, swatchInk) = when (t) {
                                    ReaderTheme.PAPER -> Color(0xFFF7F5EF) to Color(0xFF1D2923)
                                    ReaderTheme.SEPIA -> Color(0xFFF4ECDC) to Color(0xFF2C2218)
                                    ReaderTheme.SAGE -> Color(0xFFE9F0EA) to Color(0xFF1B2B22)
                                    ReaderTheme.NIGHT -> Color(0xFF141917) to Color(0xFFE3E9E5)
                                }
                                val selected = state.prefs.theme == t
                                Surface(
                                    onClick = { onUpdatePrefs { it.copy(theme = t) } },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = swatchBg,
                                    border = BorderStroke(if (selected) 2.dp else 0.8.dp, if (selected) extra.accent else extra.divider)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "墨",
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = swatchInk
                                        )
                                        Text(
                                            text = t.label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = swatchInk
                                        )
                                    }
                                }
                            }
                        }

                        // Live 2-sentence novel prose preview
                        val indentPrefix = if (state.prefs.firstLineIndent) "\u3000\u3000" else ""
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = extra.paperBg,
                            border = BorderStroke(0.7.dp, extra.divider)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("实时样张", fontSize = 10.5.sp, color = extra.accent)
                                Text(
                                    text = "${indentPrefix}雨水顺着生锈的铁皮檐往下淌，砸在青石板上溅起细碎白沫。\n${indentPrefix}“这把旧锁，”他把铜钥匙压在桌角，抬眼笑了笑，“你真打算今晚拧开？”",
                                    color = extra.ink,
                                    fontFamily = if (state.prefs.useSerif) FontFamily.Serif else FontFamily.SansSerif,
                                    fontSize = state.prefs.fontSizeSp.sp,
                                    lineHeight = (state.prefs.fontSizeSp * state.prefs.lineHeightMultiplier).sp,
                                    letterSpacing = 0.35.sp
                                )
                            }
                        }

                        // Font size & Line height sliders
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("正文字号", style = MaterialTheme.typography.bodySmall, color = extra.ink)
                                Text("${state.prefs.fontSizeSp.roundToInt()} sp", fontSize = 12.sp, color = extra.accent)
                            }
                            Slider(
                                value = state.prefs.fontSizeSp,
                                onValueChange = { v -> onUpdatePrefs { it.copy(fontSizeSp = v.roundToInt().toFloat()) } },
                                valueRange = 14f..24f,
                                steps = 9
                            )
                        }

                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("行距呼吸感", style = MaterialTheme.typography.bodySmall, color = extra.ink)
                                Text(String.format(Locale.US, "%.2fx", state.prefs.lineHeightMultiplier), fontSize = 12.sp, color = extra.accent)
                            }
                            Slider(
                                value = state.prefs.lineHeightMultiplier,
                                onValueChange = { v -> onUpdatePrefs { it.copy(lineHeightMultiplier = (v * 20).roundToInt() / 20f) } },
                                valueRange = 1.4f..2.1f
                            )
                        }

                        HorizontalDivider(color = extra.divider.copy(alpha = 0.6f))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("衬线宋体纸书感", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = extra.ink)
                            Switch(checked = state.prefs.useSerif, onCheckedChange = { on -> onUpdatePrefs { it.copy(useSerif = on) } })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("排版与回车自动段首缩进两格", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = extra.ink)
                            Switch(checked = state.prefs.firstLineIndent, onCheckedChange = { on -> onUpdatePrefs { it.copy(firstLineIndent = on) } })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("新章节默认开启逐段共创", style = MaterialTheme.typography.bodyMedium, color = extra.ink)
                                Text("每次写约 420 字一段，可单独「换一版」减少 AI 腔", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            }
                            Switch(checked = state.prefs.segmentModeDefault, onCheckedChange = { on -> onUpdatePrefs { it.copy(segmentModeDefault = on) } })
                        }

                        // Daily word goal quick chips
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("每日码字打卡目标：${state.prefs.dailyWordGoal} 字", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf(1000, 2000, 3000, 4000, 6000)) { goal ->
                                    FilterChip(
                                        selected = state.prefs.dailyWordGoal == goal,
                                        onClick = { onUpdatePrefs { it.copy(dailyWordGoal = goal) } },
                                        label = { Text("${goal}字", fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Data Safety Vault (Triple-Guard Status Lights + SAF Backup)
            item {
                SectionHeader(title = "数据安全保险箱", subtitle = "所有外部备份写后自动回读校验 SHA-256，不含 API 密钥")
                MoyeCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val b = state.externalBackup
                        // Triple-Guard Pills
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SoftPill("● SQLite WAL 本地库", extra.accentSoft, extra.accent)
                            SoftPill("● KeyStore 硬件加密", extra.accentSoft, extra.accent)
                            SoftPill(
                                text = if (b.hasPermission) "● 外部 SHA-256 备份已通" else "○ 外部目录未授权",
                                containerColor = if (b.hasPermission) extra.accentSoft else extra.subtleSurface,
                                contentColor = if (b.hasPermission) extra.accent else extra.mutedInk
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(38.dp).clip(CircleShape).background(extra.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.CloudDone, null, tint = if (b.hasPermission) extra.accent else extra.mutedInk, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("外部目录定期备份", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text(
                                    if (b.hasPermission) "目录：${b.directoryName.ifBlank { "已授权" }} · 最近：${formatTimeShort(b.lastSuccessAt)}"
                                    else "建议选手机下载目录或云盘同步目录，卸载也不丢稿",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.mutedInk
                                )
                            }
                        }

                        if (b.lastError.isNotBlank()) {
                            Text("最近异常：${b.lastError}", fontSize = 11.sp, color = extra.diffRemovedText)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onPickBackupDirectory, shape = RoundedCornerShape(10.dp)) {
                                Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("选择目录", fontSize = 12.sp)
                            }
                            Button(
                                onClick = onRunBackupNow,
                                enabled = b.hasPermission && !state.busyBackup,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(if (state.busyBackup) "校验备份中…" else "立即备份", fontSize = 12.sp)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("每 24 小时前台保存时自动备份", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = extra.ink)
                            Switch(checked = b.enabled, enabled = b.hasPermission, onCheckedChange = onSetAutoBackup)
                        }

                        HorizontalDivider(color = extra.divider.copy(alpha = 0.65f))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onExportFullBackup, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                                Text("导出整库备份")
                            }
                            OutlinedButton(onClick = onPickRestoreBackup, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                                Text("从备份恢复")
                            }
                        }
                    }
                }
            }

            // 6. Grouped Utility List: Inbox & Trash with Circular Badges & Chevrons
            item {
                MoyeCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsActionRow(
                            icon = Icons.Rounded.Inbox,
                            iconBg = extra.accentSoft,
                            iconTint = extra.accent,
                            title = "生成结果收件箱与请求审计",
                            subtitle = "查看历次完整 AI 返回、Token 账单与中断记录",
                            badge = if (unhandledInbox > 0) "$unhandledInbox 未整理" else null,
                            onClick = { onNavigate(AppScreen.INBOX) }
                        )
                        HorizontalDivider(color = extra.divider.copy(alpha = 0.65f), modifier = Modifier.padding(horizontal = 16.dp))
                        SettingsActionRow(
                            icon = Icons.Rounded.DeleteOutline,
                            iconBg = extra.subtleSurface,
                            iconTint = extra.mutedInk,
                            title = "作品回收站",
                            subtitle = "恢复误删作品或彻底清理空间",
                            badge = if (state.trashBooks.isNotEmpty()) "${state.trashBooks.size} 部" else null,
                            onClick = { onNavigate(AppScreen.TRASH) }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Lock, null, tint = extra.mutedInk.copy(alpha = 0.7f), modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "墨页 $versionName · 每一页，都由你决定。",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedInk
                    )
                }
            }
        }
    }

    // Spacious ModalBottomSheet for Per-Role Model Override
    editingRole?.let { spec ->
        val existing = state.aiConfig.roleOverrides[spec.key]
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var rUrl by remember(spec.key) { mutableStateOf(existing?.url ?: state.aiConfig.primary.url) }
        var rKey by remember(spec.key) { mutableStateOf(existing?.apiKey ?: state.aiConfig.primary.apiKey) }
        var rModel by remember(spec.key) { mutableStateOf(existing?.model ?: state.aiConfig.primary.model) }
        var rPrompt by remember(spec.key) { mutableStateOf(existing?.prompt?.ifBlank { spec.defaultPrompt } ?: spec.defaultPrompt) }
        var rShowKey by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { editingRole = null },
            sheetState = sheetState,
            containerColor = extra.cardBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("独立配置 · ${spec.title}", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
                        Text(spec.subtitle, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                    }
                    if (existing != null) {
                        TextButton(onClick = { onSaveRoleOverride(spec.index, null); editingRole = null }) {
                            Text("恢复跟随主力")
                        }
                    }
                }

                MoyeTextField(value = rUrl, onValueChange = { rUrl = it }, label = "HTTPS 接口地址", singleLine = true)
                MoyeTextField(
                    value = rKey,
                    onValueChange = { rKey = it },
                    label = "API 密钥",
                    singleLine = true,
                    visualTransformation = if (rShowKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { rShowKey = !rShowKey }, modifier = Modifier.size(30.dp)) {
                            Icon(if (rShowKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, tint = extra.mutedInk, modifier = Modifier.size(17.dp))
                        }
                    }
                )
                MoyeTextField(value = rModel, onValueChange = { rModel = it }, label = "模型 ID", singleLine = true)
                MoyeTextField(
                    value = rPrompt,
                    onValueChange = { rPrompt = it },
                    label = "角色系统指令（System Prompt）",
                    minLines = 4,
                    maxLines = 8
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { editingRole = null },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("取消") }
                    Button(
                        onClick = {
                            onSaveRoleOverride(spec.index, ModelConfig(rUrl.trim(), rKey.trim(), rModel.trim(), rPrompt, isRoleOverride = true))
                            editingRole = null
                        },
                        modifier = Modifier.weight(1.4f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("保存角色覆盖") }
                }
            }
        }
    }
}

@Composable
private fun OverviewMetricBox(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    val extra = LocalMoyeColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = extra.paperBg,
        border = BorderStroke(0.6.dp, extra.divider.copy(alpha = 0.75f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 10.5.sp, color = extra.mutedInk, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleMedium, color = extra.ink, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, fontSize = 10.5.sp, color = extra.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    badge: String? = null,
    onClick: () -> Unit
) {
    val extra = LocalMoyeColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(CircleShape).background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                if (!badge.isNullOrBlank()) {
                    SoftPill(badge)
                }
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = extra.mutedInk, modifier = Modifier.size(20.dp))
    }
}

private fun formatTokenCount(tokens: Long): String = when {
    tokens <= 0L -> "0 tok"
    tokens >= 10000L -> String.format(Locale.US, "%.1fk tok", tokens / 1000.0)
    else -> "$tokens tok"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxAndRunsScreen(
    state: MoyeUiState,
    onBack: () -> Unit,
    onLoadContent: (String, (String) -> Unit) -> Unit,
    onMarkHandled: (String) -> Unit,
    onDeleteInbox: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val clipboard = LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var viewingItem by remember { mutableStateOf<Pair<GenerationInboxModel, String>?>(null) }
    var viewingCoreLog by remember { mutableStateOf<CoreRequestLogEntry?>(null) }
    val coreLogs = remember(tab) {
        if (tab == 2) CoreRequestLogStore.listRecent(context, 120) else emptyList()
    }

    Scaffold(
        containerColor = extra.paperBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = extra.paperBg),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = extra.ink)
                    }
                },
                title = { Text("生成结果收件箱", style = MaterialTheme.typography.titleLarge, color = extra.ink) }
            )
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab, containerColor = extra.paperBg) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("完整返回 (${state.inboxItems.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("请求审计 (${state.requestRuns.size})") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("查看完整请求") })
            }

            if (tab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.inboxItems.isEmpty()) {
                        item {
                            EmptyPlaceholder("收件箱还是空的", "每次 AI 生成的完整文本都会安全入库留存，哪怕半路切页或停笔也能在这里找回。")
                        }
                    }
                    items(state.inboxItems, key = { it.requestId }) { item ->
                        MoyeCard(onClick = {
                            onLoadContent(item.requestId) { fullText -> viewingItem = item to fullText }
                        }) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(item.requestType.ifBlank { "AI 生成" }, style = MaterialTheme.typography.titleSmall, color = extra.ink, modifier = Modifier.weight(1f))
                                    SoftPill(
                                        if (item.handled) "已整理" else "未整理",
                                        if (item.handled) extra.subtleSurface else extra.accentSoft,
                                        if (item.handled) extra.mutedInk else extra.accent
                                    )
                                }
                                Text(
                                    "${item.contentLength} 字 · ${item.model} · ${formatTimeShort(item.createdAt)}" +
                                        (item.totalTokens?.let { " · $it tok" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.mutedInk
                                )
                            }
                        }
                    }
                }
            } else if (tab == 1) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.requestRuns, key = { it.id }) { run ->
                        MoyeCard {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(run.type, style = MaterialTheme.typography.titleSmall, color = extra.ink, modifier = Modifier.weight(1f))
                                    SoftPill(run.status)
                                }
                                Text("${run.model} · ${formatTimeShort(run.createdAt)}" + (run.totalTokens?.let { " · $it tok" } ?: ""), fontSize = 11.sp, color = extra.mutedInk)
                                if (run.errorSummary.isNotBlank()) {
                                    Text(run.errorSummary, style = MaterialTheme.typography.bodySmall, color = extra.diffRemovedText)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (coreLogs.isEmpty()) {
                        item {
                            EmptyPlaceholder("暂无完整请求记录", "经由新内核 CoreGateway 发出的请求会按天留存 7 天，点开可查看完整 system/user/输出（已脱敏）。")
                        }
                    }
                    items(coreLogs.size) { idx ->
                        val entry = coreLogs[idx]
                        MoyeCard(onClick = { viewingCoreLog = entry }) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(entry.task, style = MaterialTheme.typography.titleSmall, color = extra.ink, modifier = Modifier.weight(1f))
                                    SoftPill(if (entry.error.isBlank()) "成功" else "异常")
                                }
                                val meta = buildString {
                                    append(entry.model)
                                    append(" · ")
                                    append(java.text.SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(java.util.Date(entry.time)))
                                    entry.ttftMs?.let { append(" · 首字 ${it}ms") }
                                    if (entry.promptTokens != null || entry.completionTokens != null) {
                                        append(" · in=${entry.promptTokens ?: 0}/out=${entry.completionTokens ?: 0}")
                                    }
                                }
                                Text(meta, fontSize = 11.sp, color = extra.mutedInk)
                                if (entry.error.isNotBlank()) {
                                    Text(entry.error, style = MaterialTheme.typography.bodySmall, color = extra.diffRemovedText, maxLines = 2)
                                } else {
                                    Text(
                                        "sys ${entry.system.length}字 · user ${entry.user.length}字 · out ${entry.output.length}字",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extra.mutedInk
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    viewingCoreLog?.let { entry ->
        val logSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val combinedText = buildString {
            appendLine("=== TASK: ${entry.task} | MODEL: ${entry.model} ===")
            appendLine("\n--- SYSTEM ---\n${entry.system}")
            appendLine("\n--- USER ---\n${entry.user}")
            appendLine("\n--- OUTPUT ---\n${entry.output}")
            if (entry.error.isNotBlank()) appendLine("\n--- ERROR ---\n${entry.error}")
        }
        ModalBottomSheet(
            onDismissRequest = { viewingCoreLog = null },
            sheetState = logSheetState,
            containerColor = extra.cardBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 340.dp, max = 640.dp)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${entry.task} · ${entry.model}", style = MaterialTheme.typography.titleMedium, color = extra.ink)
                HorizontalDivider(color = extra.divider)
                Surface(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = extra.paperBg
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("SYSTEM (${entry.system.length} 字)", style = MaterialTheme.typography.labelMedium, color = extra.accent)
                        Text(entry.system, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                        HorizontalDivider(color = extra.divider)
                        Text("USER (${entry.user.length} 字)", style = MaterialTheme.typography.labelMedium, color = extra.accent)
                        Text(entry.user, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                        HorizontalDivider(color = extra.divider)
                        Text("OUTPUT (${entry.output.length} 字)", style = MaterialTheme.typography.labelMedium, color = extra.accent)
                        Text(entry.output.ifBlank { entry.error.ifBlank { "（空）" } }, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                    }
                }
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(combinedText))
                        onShowMessage("已复制完整请求与输出")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("复制完整请求（system + user + 输出）")
                }
            }
        }
    }

    // Comfortable Reading BottomSheet instead of cramped AlertDialog
    viewingItem?.let { (item, fullText) ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewingItem = null },
            sheetState = sheetState,
            containerColor = extra.cardBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 300.dp, max = 600.dp)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.requestType.ifBlank { "AI 返回结果" }, style = MaterialTheme.typography.headlineSmall, color = extra.ink)
                        Text("${fullText.length} 字 · ${item.model} · ${formatTimeShort(item.createdAt)}", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                    }
                    IconButton(onClick = { onDeleteInbox(item.requestId); viewingItem = null }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = extra.mutedInk)
                    }
                }
                HorizontalDivider(color = extra.divider)
                Surface(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = extra.paperBg
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) {
                        Text(
                            text = fullText,
                            fontFamily = if (state.prefs.useSerif) FontFamily.Serif else FontFamily.SansSerif,
                            fontSize = 15.5.sp,
                            lineHeight = 26.sp,
                            color = extra.ink
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(fullText))
                            onShowMessage("已复制完整生成结果")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("复制全文")
                    }
                    if (!item.handled) {
                        Button(
                            onClick = { onMarkHandled(item.requestId); viewingItem = null },
                            modifier = Modifier.weight(1.2f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("标为已整理")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    state: MoyeUiState,
    onBack: () -> Unit,
    onRestore: (String) -> Unit,
    onDeleteForever: (String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val listState = rememberLazyListState()
    var purgingItem by remember { mutableStateOf<TrashBookModel?>(null) }
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    Scaffold(
        containerColor = extra.paperBg,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = extra.paperBg),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = extra.ink)
                        }
                    },
                    title = { Text("作品回收站", style = MaterialTheme.typography.titleLarge, color = extra.ink) }
                )
                MoyeTopBarDivider(scrolled = isScrolled)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.trashBooks.isEmpty()) {
                item {
                    EmptyPlaceholder("回收站是空的", "删除的作品会先暂存在这里，不会直接物理销毁。")
                }
            }
            items(state.trashBooks, key = { it.recordId }) { item ->
                MoyeCard {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = extra.ink)
                            Text("${item.chapterCount} 章 · 删除于 ${item.deletedAt.take(19)}", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                        }
                        TextButton(onClick = { onRestore(item.recordId) }) {
                            Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(16.dp))
                            Text("恢复")
                        }
                        TextButton(onClick = { purgingItem = item }) {
                            Text("永久清除", color = extra.diffRemovedText)
                        }
                    }
                }
            }
        }
    }

    purgingItem?.let { target ->
        CountdownConfirmDialog(
            title = "永久清除《${target.title}》？",
            message = "即将彻底销毁本书的全部章节、分支、设定与历史快照，清除后将无法找回。确认继续吗？",
            confirmLabel = "永久清除",
            countdownSeconds = 5,
            isDestructive = true,
            requireSecondStep = true,
            stepOneActionLabel = "继续最终确认",
            stepTwoTitle = "最终确认：永久销毁",
            stepTwoMessage = "请再次核对：即将彻底删除《${target.title}》（共 ${target.chapterCount} 章）。倒计时结束后点击「永久清除」将立即不可逆销毁。",
            onConfirm = {
                onDeleteForever(target.recordId)
                purgingItem = null
            },
            onDismiss = { purgingItem = null }
        )
    }
}
