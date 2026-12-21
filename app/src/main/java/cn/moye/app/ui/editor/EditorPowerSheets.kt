package cn.moye.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.BookWorkspaceData
import cn.moye.app.InspirationDeck
import cn.moye.app.MoyeDomainBridge
import cn.moye.app.CoreLint
import cn.moye.app.LintHit
import cn.moye.app.ui.components.EmptyPlaceholder
import cn.moye.app.ProseRadar
import cn.moye.app.SprintReport
import cn.moye.app.SprintState
import cn.moye.app.StreamState
import cn.moye.app.StreamTaskKind
import cn.moye.app.TtsState
import cn.moye.app.ui.components.PulsingInkDot
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.theme.LocalMoyeColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CoWriterChatSheet(
    workspace: BookWorkspaceData,
    streamState: StreamState,
    onDismiss: () -> Unit,
    onSendMessage: (String) -> Unit,
    onCancelStream: () -> Unit,
    onClearHistory: () -> Unit,
    onApplyToGoal: (String) -> Unit,
    onSaveAsSceneBeat: (title: String, detail: String) -> Unit,
    onSaveAsForeshadowing: (title: String, detail: String) -> Unit,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current

    var input by remember { mutableStateOf("") }

    val activeStreaming = (streamState as? StreamState.Streaming)?.takeIf {
        it.kind == StreamTaskKind.CO_WRITER_CHAT
    }
    val activeError = (streamState as? StreamState.Error)?.takeIf {
        it.kind == StreamTaskKind.CO_WRITER_CHAT
    }
    val isOtherStreaming = streamState is StreamState.Streaming && streamState.kind != StreamTaskKind.CO_WRITER_CHAT

    LaunchedEffect(workspace.chatHistory.size, activeStreaming?.accumulated?.length) {
        val total = workspace.chatHistory.size + (if (activeStreaming != null) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    val starterPrompts = listOf(
        "这一章怎么收尾更有悬念？",
        "帮我挑挑当前草稿的逻辑漏洞",
        "让在场两个角色怎么吵架最带感？",
        "给这段设计一个意料之外的反转"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = extra.cardBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 380.dp, max = 600.dp)
                .imePadding()
                .padding(bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Forum, null, tint = extra.accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("随身编剧室", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
                    Text("已载入全书人物口吻、前情摘要、伏笔与当前草稿", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                }
                if (workspace.chatHistory.isNotEmpty() && activeStreaming == null) {
                    IconButton(onClick = onClearHistory) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "清空对话", tint = extra.mutedInk)
                    }
                }
            }

            HorizontalDivider(color = extra.divider)

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (workspace.chatHistory.isEmpty() && activeStreaming == null) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = extra.paperBg,
                            border = BorderStroke(1.dp, extra.divider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    "卡剧情、盘反转、对人设、挑漏洞，都可以直接在这里跟编剧聊——聊出好点子可以一键塞进本章目标、场景卡或伏笔库。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.mutedInk
                                )
                                Text("点一个直接开聊：", style = MaterialTheme.typography.labelMedium, color = extra.accent)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    starterPrompts.forEach { prompt ->
                                        Surface(
                                            onClick = { if (!isOtherStreaming) onSendMessage(prompt) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = extra.cardBg,
                                            border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.3f))
                                        ) {
                                            Text(text = prompt, style = MaterialTheme.typography.bodySmall, color = extra.ink, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                items(workspace.chatHistory, key = { it.id }) { msg ->
                    val isUser = msg.role == "user"
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 14.dp,
                                topEnd = 14.dp,
                                bottomStart = if (isUser) 14.dp else 4.dp,
                                bottomEnd = if (isUser) 4.dp else 14.dp
                            ),
                            color = if (isUser) extra.accent else extra.paperBg,
                            border = if (isUser) null else BorderStroke(1.dp, extra.divider),
                            modifier = Modifier.fillMaxWidth(if (isUser) 0.86f else 0.96f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(text = msg.content, style = MaterialTheme.typography.bodyMedium, color = if (isUser) Color.White else extra.ink)
                                if (!isUser) {
                                    HorizontalDivider(color = extra.divider.copy(alpha = 0.7f))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ChatActionPill("写入本章目标", Icons.Rounded.Flag) { onApplyToGoal(msg.content.take(260)) }
                                        ChatActionPill("存为场景卡", Icons.Rounded.Add) {
                                            val firstLine = msg.content.lines()
                                                .map { it.trim().trimStart('#', '*', '-', '·', ' ') }
                                                .firstOrNull { it.length >= 3 }
                                                ?: "编剧讨论场景"
                                            onSaveAsSceneBeat(firstLine.take(22), msg.content.take(220))
                                        }
                                        ChatActionPill("记进伏笔库", Icons.Rounded.BookmarkAdd) {
                                            val firstLine = msg.content.lines()
                                                .map { it.trim().trimStart('#', '*', '-', '·', ' ') }
                                                .firstOrNull { it.length >= 3 }
                                                ?: "编剧灵感伏笔"
                                            onSaveAsForeshadowing(firstLine.take(24), msg.content.take(280))
                                        }
                                        ChatActionPill("复制", Icons.Rounded.ContentCopy) {
                                            clipboard.setText(AnnotatedString(msg.content))
                                            onShowMessage("已复制编剧回复")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (activeStreaming != null) {
                    item(key = "streaming_reply") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = extra.paperBg,
                            border = BorderStroke(1.2.dp, extra.accent.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(0.96f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PulsingInkDot()
                                    Text("随身编剧正在思索…", style = MaterialTheme.typography.labelMedium, color = extra.accent)
                                }
                                Text(
                                    text = activeStreaming.accumulated.ifBlank { "正在翻阅全书人物、前情与伏笔……" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = extra.ink
                                )
                            }
                        }
                    }
                }

                if (activeError != null) {
                    item(key = "chat_error") {
                        Surface(shape = RoundedCornerShape(12.dp), color = extra.diffRemovedBg, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(activeError.message, style = MaterialTheme.typography.bodySmall, color = extra.diffRemovedText)
                                if (activeError.message.contains("配置")) {
                                    Button(
                                        onClick = { onDismiss(); onOpenSettings() },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) { Text("去配置模型", fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = extra.divider)

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    maxLines = 4,
                    textStyle = TextStyle(color = extra.ink, fontSize = 14.sp, lineHeight = 20.sp),
                    cursorBrush = SolidColor(extra.accent),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(extra.paperBg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    decorationBox = { inner ->
                        if (input.isEmpty()) Text("问编剧任何剧情、人设、伏笔问题…", color = extra.mutedInk, fontSize = 13.sp)
                        inner()
                    }
                )
                if (activeStreaming != null) {
                    OutlinedButton(
                        onClick = onCancelStream,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("停止", fontSize = 12.sp)
                    }
                } else {
                    Button(
                        onClick = {
                            val clean = input.trim()
                            if (clean.isNotEmpty()) {
                                input = ""
                                onSendMessage(clean)
                            }
                        },
                        enabled = input.isNotBlank() && !isOtherStreaming,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "发送", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val extra = LocalMoyeColors.current
    Surface(onClick = onClick, shape = RoundedCornerShape(8.dp), color = extra.accentSoft) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, null, tint = extra.accent, modifier = Modifier.size(13.dp))
            Text(label, fontSize = 11.sp, color = extra.accent, fontWeight = FontWeight.Medium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProseRadarSheet(
    draftText: String,
    workspace: BookWorkspaceData,
    onDismiss: () -> Unit,
    onFindWord: (String) -> Unit,
    onNaturalizeWithCliches: (String) -> Unit,
    onOpenStudio: () -> Unit,
    onSelectRange: (Int, Int) -> Unit = { _, _ -> },
    onReviseHit: (LintHit) -> Unit = {}
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lintReport = remember(draftText) { CoreLint.analyze(draftText) }
    val severeCount = remember(lintReport) { lintReport.hits.count { it.severity >= 2 } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Analytics, null, tint = extra.accent)
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI 腔雷达（CoreLint）", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
                    Text(
                        String.format(Locale.US, "AI 腔分数 %.1f / 千字 · 命中 %d 处（红橙 %d 处）", lintReport.scorePer1k, lintReport.hits.size, severeCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (lintReport.scorePer1k >= 10.0) extra.diffRemovedText else extra.mutedInk
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RadarMetricTile(
                    label = "句长标准差",
                    value = String.format(Locale.US, "%.1f", lintReport.stats["sentenceStd"] ?: 0.0),
                    sub = if ((lintReport.stats["sentenceStd"] ?: 0.0) < 4.0) "偏单调 · 宜加短句" else "节奏有起伏",
                    highlight = (lintReport.stats["sentenceStd"] ?: 0.0) < 4.0,
                    modifier = Modifier.weight(1f)
                )
                RadarMetricTile(
                    label = "对话占比",
                    value = String.format(Locale.US, "%.0f%%", (lintReport.stats["dialogueRatio"] ?: 0.0) * 100.0),
                    sub = "均段 ${(lintReport.stats["avgParagraphLen"] ?: 0.0).roundToInt()} 字",
                    highlight = false,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val dePct = (lintReport.stats["deRatio"] ?: 0.0) * 100.0
                RadarMetricTile(
                    label = "“的”字密度",
                    value = String.format(Locale.US, "%.1f%%", dePct),
                    sub = if (dePct > 5.5) "偏高（建议 ≤ 5.5%）" else "清爽自然",
                    highlight = dePct > 5.5,
                    modifier = Modifier.weight(1f)
                )
                RadarMetricTile(
                    label = "每千字扣分",
                    value = String.format(Locale.US, "%.1f", lintReport.scorePer1k),
                    sub = when {
                        lintReport.scorePer1k < 3.0 -> "白描干净"
                        lintReport.scorePer1k < 10.0 -> "轻微机器味"
                        else -> "建议局部改写"
                    },
                    highlight = lintReport.scorePer1k >= 10.0,
                    modifier = Modifier.weight(1f)
                )
            }

            if (lintReport.hits.isEmpty()) {
                EmptyPlaceholder("本章未检出 AI 腔命中", "节奏和用词都很自然，可直接继续推进或定稿。")
            } else {
                Text("命中清单（按严重度排序 · 点击选中原文）", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
                lintReport.hits.take(30).forEach { hit ->
                    val snippet = remember(draftText, hit) {
                        CoreLint.sentenceContaining(draftText, hit.start, hit.end)
                    }
                    val badgeBg = when (hit.severity) {
                        3 -> extra.diffRemovedText.copy(alpha = 0.16f)
                        2 -> extra.brass.copy(alpha = 0.16f)
                        else -> extra.subtleSurface
                    }
                    val badgeFg = when (hit.severity) {
                        3 -> extra.diffRemovedText
                        2 -> extra.brass
                        else -> extra.mutedInk
                    }
                    Surface(
                        onClick = {
                            onDismiss()
                            onSelectRange(hit.start, hit.end)
                            val anchor = draftText.substring(
                                hit.start.coerceIn(0, draftText.length),
                                hit.end.coerceIn(0, draftText.length)
                            ).take(12)
                            if (anchor.isNotEmpty()) onFindWord(anchor)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = extra.paperBg,
                        border = BorderStroke(1.dp, extra.divider)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SoftPill(hit.rule, badgeBg, badgeFg)
                                Text(hit.message, style = MaterialTheme.typography.bodySmall, color = extra.ink, modifier = Modifier.weight(1f))
                                TextButton(
                                    onClick = { onDismiss(); onReviseHit(hit) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("改这句", fontSize = 12.sp)
                                }
                            }
                            if (snippet.isNotBlank()) {
                                Text(snippet, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (severeCount > 0) {
                Button(
                    onClick = {
                        onDismiss()
                        onNaturalizeWithCliches("")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("一键改红橙（局部替换 $severeCount 处）")
                }
            }
        }
    }
}

@Composable
private fun RadarMetricTile(
    label: String,
    value: String,
    sub: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    val extra = LocalMoyeColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = extra.paperBg,
        border = BorderStroke(1.dp, if (highlight) extra.brass.copy(alpha = 0.5f) else extra.divider)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, fontSize = 11.sp, color = extra.mutedInk)
            Text(text = value, style = MaterialTheme.typography.titleLarge, color = if (highlight) extra.brass else extra.ink, fontWeight = FontWeight.Bold)
            Text(sub, fontSize = 11.sp, color = extra.mutedInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SprintActiveBar(
    sprintState: SprintState,
    onStopEarly: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalMoyeColors.current
    val mins = sprintState.remainingSeconds / 60
    val secs = sprintState.remainingSeconds % 60
    val timeText = String.format(Locale.US, "%02d:%02d", mins, secs)

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = extra.accentSoft,
        border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Timer, null, tint = extra.accent, modifier = Modifier.size(16.dp))
            Text(text = "冲刺 $timeText", style = MaterialTheme.typography.titleSmall, color = extra.accent, fontWeight = FontWeight.Bold)
            Text(text = "· 本轮净产 +${sprintState.netWords} 字", style = MaterialTheme.typography.bodySmall, color = extra.ink, modifier = Modifier.weight(1f))
            TextButton(onClick = onStopEarly, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text("结束结算", fontSize = 12.sp, color = extra.accent)
            }
        }
    }
}

@Composable
fun TtsControlBar(
    ttsState: TtsState,
    onCycleRate: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalMoyeColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = extra.cardBg,
        border = BorderStroke(1.dp, extra.brass.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Headphones, null, tint = extra.brass, modifier = Modifier.size(17.dp))
            PulsingInkDot()
            Text(text = "正在离线朗读听稿", style = MaterialTheme.typography.bodySmall, color = extra.ink, modifier = Modifier.weight(1f))
            Surface(onClick = onCycleRate, shape = RoundedCornerShape(8.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.divider)) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.Speed, null, tint = extra.ink, modifier = Modifier.size(13.dp))
                    Text(String.format(Locale.US, "%.1fx", ttsState.rate), fontSize = 12.sp, color = extra.ink)
                }
            }
            TextButton(onClick = onStop, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(15.dp), tint = extra.brass)
                Spacer(Modifier.width(2.dp))
                Text("停", fontSize = 12.sp, color = extra.brass)
            }
        }
    }
}

@Composable
fun SprintPickerDialog(
    onDismiss: () -> Unit,
    onStartSprint: (minutes: Int) -> Unit
) {
    val extra = LocalMoyeColors.current
    val presets = listOf(
        Triple(15, "15 分钟 · 快速破冰", "先不管好不好，写完这 15 分钟进入心流"),
        Triple(25, "25 分钟 · 经典番茄", "冲刺一节黄金节奏，结束后自动算时速"),
        Triple(45, "45 分钟 · 深度码字", "一鼓作气啃下一整章核心剧情")
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Timer, null, tint = extra.accent)
                Text("开启码字冲刺")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("计时期间会实时统计净增字数，搭配「专注模式」效果最佳。", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                presets.forEach { (mins, title, desc) ->
                    Surface(
                        onClick = { onStartSprint(mins) },
                        shape = RoundedCornerShape(12.dp),
                        color = extra.paperBg,
                        border = BorderStroke(1.dp, extra.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                            Text(desc, fontSize = 11.sp, color = extra.mutedInk)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("暂不开启") } }
    )
}

@Composable
fun SprintReportDialog(
    report: SprintReport,
    onDismiss: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val encouragement = when {
        report.netWords >= 1000 -> "手感火热！这一轮直接写出了半章以上的扎实正文。"
        report.netWords >= 400 -> "稳扎稳打的推进，节奏已经热起来了！"
        report.netWords > 0 -> "每写下一段，故事就往前走了一步，干得漂亮。"
        else -> "这一轮专注打磨了思路与修改，也是很棒的沉淀。"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("本轮码字冲刺完成！") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RadarMetricTile("专注时长", "${report.durationMinutes} 分钟", "无打断写作", false, Modifier.weight(1f))
                    RadarMetricTile("净产字数", "+${report.netWords} 字", "约 ${report.wordsPerHour} 字/时", true, Modifier.weight(1f))
                }
                Text(encouragement, style = MaterialTheme.typography.bodySmall, color = extra.ink)
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("收下战绩") } }
    )
}

/**
 * Offline Zero-Latency Novelist's Inspiration & Craft Deck Sheet ("灵感锦囊"):
 * Tab 0: 突发变故签  Tab 1: 人物微动作  Tab 2: 环境五感  Tab 3: 大神心法 (Beginner-to-Pro Guide!)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspirationDeckSheet(
    aiReady: Boolean,
    onDismiss: () -> Unit,
    onInsertPhrase: (String) -> Unit,
    onUseTwistForAi: (String) -> Unit,
    onSaveTwistAsBeat: (title: String, detail: String) -> Unit,
    onRequestAiDirections: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(0) }
    var drawSeed by remember { mutableIntStateOf(1) }
    var actionCatIdx by remember { mutableIntStateOf(0) }
    var sensoryCatIdx by remember { mutableIntStateOf(0) }

    val drawnTwists = remember(drawSeed) { InspirationDeck.drawRandomTwists(3, seed = drawSeed * 7919 + 17) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("创作灵感锦囊", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
                    Text("离线零延迟 · 摇变故签、查微动作、翻大神心法", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                }
                if (aiReady) {
                    TextButton(onClick = { onDismiss(); onRequestAiDirections() }) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("AI 定制推演", fontSize = 12.sp)
                    }
                }
            }

            ScrollableTabRow(selectedTabIndex = tab, containerColor = extra.cardBg, edgePadding = 12.dp) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("突发变故签") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("人物微动作") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("环境五感") })
                Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("大神心法") })
            }

            when (tab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 280.dp, max = 470.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("卡文时挑一张变故直接往剧情里扔：", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            OutlinedButton(
                                onClick = { drawSeed++ },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.Casino, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("换三支签", fontSize = 12.sp)
                            }
                        }

                        drawnTwists.forEach { card ->
                            Surface(shape = RoundedCornerShape(14.dp), color = extra.paperBg, border = BorderStroke(0.8.dp, extra.divider)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SoftPill(card.tag, extra.brass.copy(alpha = 0.16f), extra.brass)
                                        Text(card.title, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                    }
                                    Text(card.detail, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(
                                            onClick = { onSaveTwistAsBeat(card.title.take(20), card.detail); onDismiss() },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("存为场景卡", fontSize = 12.sp)
                                        }
                                        if (aiReady) {
                                            TextButton(
                                                onClick = { onDismiss(); onUseTwistForAi("${card.title}：${card.detail}") },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                            ) {
                                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("按此续写一段", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val groups = InspirationDeck.MICRO_ACTIONS
                    val current = groups[actionCatIdx.coerceIn(0, groups.lastIndex)]
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp, max = 470.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text("告别“微微一笑/眼神一冷”，点击动作直接插入光标处：", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(groups.indices.toList()) { idx ->
                                    FilterChip(selected = actionCatIdx == idx, onClick = { actionCatIdx = idx }, label = { Text(groups[idx].category, fontSize = 12.sp) })
                                }
                            }
                        }
                        items(current.items) { phrase ->
                            Surface(
                                onClick = { onInsertPhrase(phrase); onDismiss() },
                                shape = RoundedCornerShape(12.dp),
                                color = extra.paperBg,
                                border = BorderStroke(0.7.dp, extra.divider)
                            ) {
                                Text(text = phrase, style = MaterialTheme.typography.bodyMedium, color = extra.ink, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp))
                            }
                        }
                    }
                }

                2 -> {
                    val groups = InspirationDeck.SENSORY_ANCHORS
                    val current = groups[sensoryCatIdx.coerceIn(0, groups.lastIndex)]
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp, max = 470.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text("点击任意五感描写直接插入当前光标处（可随意改字）：", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(groups.indices.toList()) { idx ->
                                    FilterChip(selected = sensoryCatIdx == idx, onClick = { sensoryCatIdx = idx }, label = { Text(groups[idx].category, fontSize = 12.sp) })
                                }
                            }
                        }
                        items(current.items) { sentence ->
                            Surface(
                                onClick = { onInsertPhrase(sentence); onDismiss() },
                                shape = RoundedCornerShape(12.dp),
                                color = extra.paperBg,
                                border = BorderStroke(0.7.dp, extra.divider)
                            ) {
                                Text(text = sentence, style = MaterialTheme.typography.bodyMedium, color = extra.ink, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp))
                            }
                        }
                    }
                }

                3 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp, max = 470.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text("卡文或觉得写得平淡时翻两眼，边写边练成大神手感：", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                        }
                        items(MoyeDomainBridge.masterCraftCards, key = { it.title }) { card ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extra.paperBg,
                                border = BorderStroke(0.8.dp, extra.accent.copy(alpha = 0.28f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SoftPill(card.tag)
                                        Text(card.title, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                    }
                                    Text(card.formula, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                                    Surface(shape = RoundedCornerShape(8.dp), color = extra.cardBg) {
                                        Text(
                                            text = "示范：${card.example}",
                                            fontSize = 11.5.sp,
                                            lineHeight = 18.sp,
                                            color = extra.brass,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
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
