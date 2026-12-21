package cn.moye.app.ui.cocreate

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.AiTeamConfig
import cn.moye.app.CoCreateApplyProposal
import cn.moye.app.CoCreateEngine
import cn.moye.app.CoCreateMessage
import cn.moye.app.CoCreateScope
import cn.moye.app.CoCreateUiState
import cn.moye.app.RoleSpecs
import cn.moye.app.ui.components.ProseDiffView
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.theme.LocalMoyeColors

private val SELECTABLE_ROLE_INDICES = listOf(0, 1, 3, 4)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoCreateChatScreen(
    uiState: CoCreateUiState,
    aiConfig: AiTeamConfig,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGenerating: () -> Unit,
    onSelectRole: (Int) -> Unit,
    onResetTopic: () -> Unit,
    onTriggerExtract: () -> Unit,
    onDismissProposal: () -> Unit,
    onConfirmApplyProposal: (andImmediateAction: Boolean) -> Unit,
    onDismissRawFallback: () -> Unit,
    onRetryExtract: () -> Unit,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val clipboard = LocalClipboardManager.current
    val session = uiState.session
    val listState = rememberLazyListState()

    var inputText by remember(session?.sessionKey) { mutableStateOf("") }
    var anchorExpanded by remember(session?.sessionKey) { mutableStateOf(false) }
    var showRoleMenu by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val activeRoleSpec = RoleSpecs.ALL[uiState.selectedRoleIndex.coerceIn(0, RoleSpecs.ALL.lastIndex)]
    val activeModelName = aiConfig.effectiveFor(activeRoleSpec.index).model.ifBlank { "未配置模型" }
    val greeting = remember(session?.sessionKey, session?.focusField) {
        session?.let { CoCreateEngine.buildOpeningGreeting(it) }.orEmpty()
    }

    LaunchedEffect(uiState.messages.size, uiState.streamingReply.length, uiState.isSending) {
        val totalItems = uiState.messages.size + 1 + (if (uiState.isSending) 1 else 0)
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Scaffold(
        containerColor = extra.paperBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = extra.cardBg,
                    titleContentColor = extra.ink
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = extra.ink
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = session?.scope?.title ?: "AI 商量室",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${activeRoleSpec.title} · $activeModelName",
                            fontSize = 11.sp,
                            color = extra.mutedInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    Box {
                        TextButton(
                            onClick = { showRoleMenu = true },
                            enabled = !uiState.isSending && !uiState.isExtracting,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(16.dp), tint = extra.accent)
                            Spacer(Modifier.width(3.dp))
                            Text("切模型", fontSize = 12.sp, color = extra.accent)
                        }
                        DropdownMenu(
                            expanded = showRoleMenu,
                            onDismissRequest = { showRoleMenu = false }
                        ) {
                            SELECTABLE_ROLE_INDICES.forEach { roleIdx ->
                                val spec = RoleSpecs.ALL[roleIdx]
                                val model = aiConfig.effectiveFor(roleIdx).model.ifBlank { "未配置" }
                                val selected = uiState.selectedRoleIndex == roleIdx
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = if (selected) "✓ ${spec.title}" else spec.title,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) extra.accent else extra.ink,
                                                fontSize = 13.sp
                                            )
                                            Text(model, fontSize = 11.sp, color = extra.mutedInk)
                                        }
                                    },
                                    onClick = {
                                        showRoleMenu = false
                                        onSelectRole(roleIdx)
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("前往模型与 API 设置…", fontSize = 12.5.sp, color = extra.accent) },
                                onClick = {
                                    showRoleMenu = false
                                    onOpenSettings()
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = { showResetConfirm = true },
                        enabled = uiState.messages.isNotEmpty() && !uiState.isSending && !uiState.isExtracting
                    ) {
                        Icon(
                            Icons.Rounded.RestartAlt,
                            contentDescription = "新开话题",
                            tint = if (uiState.messages.isNotEmpty()) extra.ink else extra.mutedInk.copy(alpha = 0.4f)
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (session != null) {
                Surface(
                    color = extra.cardBg,
                    border = BorderStroke(0.7.dp, extra.divider),
                    shadowElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Quick prompt suggestions when conversation is fresh or user wants inspiration
                        if (uiState.messages.size <= 4 && !uiState.isSending && !uiState.isExtracting) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(session.scope.quickPrompts) { chipText ->
                                    Surface(
                                        onClick = {
                                            if (aiConfig.isReady) {
                                                onSendMessage(chipText)
                                            } else {
                                                inputText = chipText
                                                onOpenSettings()
                                            }
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        color = extra.subtleSurface,
                                        border = BorderStroke(0.6.dp, extra.divider)
                                    ) {
                                        Text(
                                            text = chipText,
                                            fontSize = 11.5.sp,
                                            color = extra.ink,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Action bar: Apply / Extract consensus button
                        if (uiState.messages.isNotEmpty()) {
                            Button(
                                onClick = onTriggerExtract,
                                enabled = !uiState.isSending && !uiState.isExtracting && aiConfig.isReady,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(vertical = 10.dp)
                            ) {
                                if (uiState.isExtracting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("正在整理对话共识并生成改动对比…", fontSize = 13.sp)
                                } else {
                                    Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(session.scope.applyButtonLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        // Error banner
                        if (uiState.error.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = extra.diffRemovedBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.error,
                                    color = extra.diffRemovedText,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }

                        // Chat Input Row
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = {
                                    Text(
                                        text = if (!aiConfig.isReady) "请先在右上角配置 AI 模型…" else "用大白话直接说想法或修改意见…",
                                        fontSize = 13.sp,
                                        color = extra.mutedInk
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                minLines = 1,
                                maxLines = 4,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = extra.paperBg,
                                    unfocusedContainerColor = extra.paperBg,
                                    focusedBorderColor = extra.accent,
                                    unfocusedBorderColor = extra.divider
                                )
                            )

                            if (uiState.isSending) {
                                Surface(
                                    onClick = onStopGenerating,
                                    shape = CircleShape,
                                    color = extra.diffRemovedText,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Stop, contentDescription = "停止", tint = Color.White, modifier = Modifier.size(20.dp))
                                    }
                                }
                            } else {
                                val canSend = inputText.isNotBlank() && !uiState.isExtracting
                                Surface(
                                    onClick = {
                                        if (!aiConfig.isReady) {
                                            onOpenSettings()
                                        } else if (canSend) {
                                            val msg = inputText.trim()
                                            inputText = ""
                                            onSendMessage(msg)
                                        }
                                    },
                                    shape = CircleShape,
                                    color = if (canSend) extra.accent else extra.subtleSurface,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = "发送",
                                            tint = if (canSend) Color.White else extra.mutedInk,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (session == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("未指定商量对象，请返回重试", color = extra.mutedInk)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Collapsible Context Anchor Card
            Surface(
                color = extra.cardBg,
                border = BorderStroke(0.6.dp, extra.divider),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { anchorExpanded = !anchorExpanded }
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Forum, null, tint = extra.accent, modifier = Modifier.size(15.dp))
                        Text(
                            text = "正在商量：${session.anchorTitle}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = extra.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (session.focusField.isNotBlank()) {
                            SoftPill("聚焦：${session.focusField}")
                        }
                        Icon(
                            imageVector = if (anchorExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "展开上下文",
                            tint = extra.mutedInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    AnimatedVisibility(visible = anchorExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = session.scope.subtitle,
                                fontSize = 11.5.sp,
                                color = extra.mutedInk
                            )
                            if (session.anchorSummary.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = extra.paperBg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = session.anchorSummary,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        color = extra.ink,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Chat Message List
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Opening AI greeting card
                item(key = "opening_greeting") {
                    AssistantBubble(
                        content = greeting,
                        modelName = "墨页创作搭档",
                        showCopy = false,
                        onCopy = {}
                    )
                }

                items(uiState.messages, key = { it.id }) { msg ->
                    if (msg.role == "user") {
                        UserBubble(content = msg.content)
                    } else {
                        AssistantBubble(
                            content = msg.content,
                            modelName = msg.modelName.ifBlank { activeModelName },
                            showCopy = true,
                            onCopy = {
                                clipboard.setText(AnnotatedString(msg.content))
                                onShowMessage("已复制这条回复")
                            }
                        )
                    }
                }

                if (uiState.isSending) {
                    item(key = "streaming_bubble") {
                        StreamingAssistantBubble(
                            content = uiState.streamingReply,
                            reasoningChars = uiState.streamingReasoningChars,
                            modelName = uiState.streamingModel.ifBlank { activeModelName }
                        )
                    }
                }
            }
        }
    }

    // Confirmation Dialog with Red/Green Field Diff Preview
    uiState.proposal?.let { proposal ->
        CoCreateProposalDiffDialog(
            proposal = proposal,
            onDismiss = onDismissProposal,
            onConfirm = { immediate -> onConfirmApplyProposal(immediate) }
        )
    }

    // Redline 6: Raw JSON Fallback Dialog
    if (uiState.extractRawFallback.isNotBlank()) {
        AlertDialog(
            onDismissRequest = onDismissRawFallback,
            title = { Text("结构化整理未能自动解析", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "模型返回的内容未通过本地 JSON 校验（已按规则完整保留原文，不会静默丢弃）。你可以复制原文、点击重试整理，或返回继续商量。",
                        fontSize = 12.5.sp,
                        color = extra.mutedInk
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = extra.paperBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                text = uiState.extractRawFallback,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = extra.ink,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(uiState.extractRawFallback))
                        onShowMessage("已复制原始返回内容")
                    }) {
                        Text("复制原文")
                    }
                    Button(onClick = onRetryExtract) {
                        Text("重试整理")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRawFallback) {
                    Text("返回商量")
                }
            }
        )
    }

    // Reset Topic Confirmation Dialog
    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("新开话题？") },
            text = { Text("会清空当前对象的历史聊天记录（不会改动已保存的表单内容），并重新载入最新表单快照开启新对话。") },
            confirmButton = {
                Button(onClick = {
                    showResetConfirm = false
                    onResetTopic()
                }) {
                    Text("清空并新开")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun UserBubble(content: String) {
    val extra = LocalMoyeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
            color = extra.accent,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            SelectionContainer {
                Text(
                    text = content,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    lineHeight = 22.sp,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun AssistantBubble(
    content: String,
    modelName: String,
    showCopy: Boolean,
    onCopy: () -> Unit
) {
    val extra = LocalMoyeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
            color = extra.cardBg,
            border = BorderStroke(0.7.dp, extra.divider),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = extra.accent, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = modelName,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = extra.mutedInk,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showCopy) {
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = "复制",
                                tint = extra.mutedInk,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                SelectionContainer {
                    Text(
                        text = content,
                        color = extra.ink,
                        fontSize = 14.5.sp,
                        lineHeight = 23.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantBubble(
    content: String,
    reasoningChars: Int,
    modelName: String
) {
    val extra = LocalMoyeColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
            color = extra.cardBg,
            border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 2.dp,
                        color = extra.accent
                    )
                    Text(
                        text = when {
                            content.isNotBlank() -> "$modelName 正在回复…"
                            reasoningChars > 0 -> "$modelName 深度思考中（已推演 $reasoningChars 字）…"
                            else -> "$modelName 正在构思回应…"
                        },
                        fontSize = 11.5.sp,
                        color = extra.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (content.isNotBlank()) {
                    Text(
                        text = content,
                        color = extra.ink,
                        fontSize = 14.5.sp,
                        lineHeight = 23.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CoCreateProposalDiffDialog(
    proposal: CoCreateApplyProposal,
    onDismiss: () -> Unit,
    onConfirm: (andImmediateAction: Boolean) -> Unit
) {
    val extra = LocalMoyeColors.current
    val isStarterPack = proposal.scope == CoCreateScope.STARTER_PACK_NEW || proposal.scope == CoCreateScope.STARTER_PACK_REFINE
    val isChapterPlot = proposal.scope == CoCreateScope.CHAPTER_PLOT

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("确认把商量结果写入表单", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(proposal.summary, fontSize = 12.sp, color = extra.accent)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (proposal.diffs.isEmpty()) {
                    Text(
                        "对比当前草稿，本次整理没有实质字段变动。你可以返回继续商量，或直接覆盖确认。",
                        fontSize = 13.sp,
                        color = extra.mutedInk
                    )
                } else {
                    proposal.diffs.forEach { diff ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = diff.fieldLabel,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = extra.ink
                            )
                            ProseDiffView(
                                original = diff.before,
                                revised = diff.after,
                                useSerif = false
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isStarterPack) {
                    Button(
                        onClick = { onConfirm(true) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("直接用这套建书开写第 1 章", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { onConfirm(false) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("回填到开局包卡片（可继续改）", fontSize = 12.5.sp)
                    }
                } else if (isChapterPlot) {
                    Button(
                        onClick = { onConfirm(true) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("写入指令并立即 AI 续写", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { onConfirm(false) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("仅写入本章续写指令", fontSize = 12.5.sp)
                    }
                } else {
                    Button(
                        onClick = { onConfirm(false) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("确认回填（支持一键撤回）", fontSize = 13.sp)
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("继续商量，暂不写入", color = extra.mutedInk)
                }
            }
        }
    )
}
