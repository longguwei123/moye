package cn.moye.app.ui.editor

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.BookWorkspaceData
import cn.moye.app.ChapterFinishState
import cn.moye.app.DraftVersionItem
import cn.moye.app.EditorPrefs
import cn.moye.app.MoyeDomainBridge
import cn.moye.app.PacingModel
import cn.moye.app.ProseFormatter
import cn.moye.app.ProseRadar
import cn.moye.app.ReaderTheme
import cn.moye.app.ScratchpadNote
import cn.moye.app.StoryFactModel
import cn.moye.app.StreamState
import cn.moye.app.StreamTaskKind
import cn.moye.app.ui.components.DailyProgressRing
import cn.moye.app.ui.components.EmptyPlaceholder
import cn.moye.app.ui.components.MoyeTextField
import cn.moye.app.ui.components.ProseDiffView
import cn.moye.app.ui.components.PulsingInkDot
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.theme.LocalMoyeColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReferenceCheatSheet(
    workspace: BookWorkspaceData,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onInsertCharacterName: (String) -> Unit,
    onInsertSensorySeed: (String) -> Unit,
    onQuickAddCharacter: () -> Unit,
    onUpdateDraftMeta: (instruction: String?, colloquial: String?, segmenting: Boolean?, pacing: PacingModel?) -> Unit,
    onToggleFactResolved: (String, Boolean) -> Unit,
    onRecallForeshadowing: (StoryFactModel) -> Unit,
    onAddScratchpad: (text: String, tag: String) -> Unit,
    onDeleteScratchpad: (String) -> Unit,
    onPromoteScratchpadToFact: (ScratchpadNote) -> Unit,
    onOpenStudio: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("创作小抄", style = MaterialTheme.typography.headlineSmall, color = extra.ink, modifier = Modifier.weight(1f))
                TextButton(onClick = { onDismiss(); onOpenStudio() }) { Text("完整资料页 →") }
            }

            ScrollableTabRow(selectedTabIndex = tab, containerColor = extra.cardBg, edgePadding = 12.dp) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("人物口吻") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("铁律设定") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("前文伏笔") })
                Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("本章目标") })
                Tab(
                    selected = tab == 4,
                    onClick = { tab = 4 },
                    text = { Text(if (workspace.scratchpad.isEmpty()) "灵感便签" else "灵感(${workspace.scratchpad.size})") }
                )
            }

            when (tab) {
                0 -> {
                    val voiceAlerts = remember(workspace.characters) { ProseRadar.checkCastVoices(workspace.characters) }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp, max = 460.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("点击人物名可直接插入光标处", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                                TextButton(onClick = { onDismiss(); onQuickAddCharacter() }) {
                                    Icon(Icons.Rounded.PersonAdd, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("新增人物")
                                }
                            }
                        }
                        if (voiceAlerts.isNotEmpty()) {
                            item {
                                Surface(shape = RoundedCornerShape(12.dp), color = extra.accentSoft.copy(alpha = 0.6f), border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.25f))) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Rounded.WarningAmber, null, tint = extra.accent, modifier = Modifier.size(15.dp))
                                            Text(voiceAlerts.first().title, style = MaterialTheme.typography.labelMedium, color = extra.accent)
                                        }
                                        Text(voiceAlerts.first().detail, fontSize = 11.sp, color = extra.mutedInk)
                                    }
                                }
                            }
                        }
                        if (workspace.characters.isEmpty()) {
                            item { EmptyPlaceholder(title = "还没有人物卡", body = "添加人物并写一句「说话口吻」，AI 写对话时就能分清谁在说话。") }
                        } else {
                            items(workspace.characters, key = { it.id }) { ch ->
                                Surface(
                                    onClick = { onInsertCharacterName(ch.name); onDismiss() },
                                    shape = RoundedCornerShape(14.dp),
                                    color = extra.paperBg,
                                    border = BorderStroke(1.dp, extra.divider)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(modifier = Modifier.size(32.dp).clip(CircleShape).background(extra.accentSoft), contentAlignment = Alignment.Center) {
                                                Text(text = ch.name.take(1), color = extra.accent, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif)
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(ch.name, style = MaterialTheme.typography.titleMedium, color = extra.ink)
                                                    if (ch.faction.isNotBlank()) SoftPill(ch.faction)
                                                }
                                                if (ch.aliases.isNotEmpty()) Text("别名：${ch.aliases.joinToString("、")}", fontSize = 11.sp, color = extra.mutedInk)
                                            }
                                            SoftPill(text = MoyeDomainBridge.characterStatusLabel(ch.dynamicStatus), containerColor = extra.subtleSurface, contentColor = extra.mutedInk)
                                        }
                                        if (ch.voice.isNotBlank()) {
                                            Text(
                                                text = "口吻：${ch.voice}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = extra.accent,
                                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(extra.accentSoft.copy(alpha = 0.65f)).padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }
                                        Text(text = ch.details, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val staticRules = workspace.worldRules.filter { it.kind == "static" }
                    val dynamicRules = workspace.worldRules.filter { it.kind != "static" }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp, max = 460.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (workspace.worldRules.isEmpty()) {
                            item { EmptyPlaceholder(title = "暂无世界设定", body = "静态铁律会随每次 AI 生成强制携带，保证世界观不崩。") }
                        }
                        if (staticRules.isNotEmpty()) {
                            item { Text("静态铁律（每次生成必守）", style = MaterialTheme.typography.labelMedium, color = extra.accent) }
                            items(staticRules, key = { it.id }) { r ->
                                Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.25f))) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Rounded.Shield, null, tint = extra.accent, modifier = Modifier.size(16.dp))
                                            Text(r.name, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(r.details, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                                    }
                                }
                            }
                        }
                        if (dynamicRules.isNotEmpty()) {
                            item { Text("动态设定", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk) }
                            items(dynamicRules, key = { it.id }) { r ->
                                Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.divider)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                        Text(r.name, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                        Spacer(Modifier.height(4.dp))
                                        Text(r.details, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val lastChapter = workspace.chapters.lastOrNull()
                    val threads = workspace.facts.filter { it.group == "threads" || it.kind == "thread" }
                    val starterSeeds = workspace.starter?.seeds.orEmpty()
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp, max = 460.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (lastChapter != null) {
                            item {
                                Text("上一章结尾衔接（${lastChapter.title}）", style = MaterialTheme.typography.labelMedium, color = extra.accent)
                                Spacer(Modifier.height(6.dp))
                                Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.divider)) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (lastChapter.summary.isNotBlank()) {
                                            Text("摘要：${lastChapter.summary}", style = MaterialTheme.typography.bodySmall, color = extra.accent)
                                            HorizontalDivider(color = extra.divider)
                                        }
                                        val tail = if (lastChapter.text.length > 500) "……" + lastChapter.text.takeLast(500) else lastChapter.text
                                        Text(text = tail, fontFamily = FontFamily.Serif, fontSize = 14.sp, lineHeight = 23.sp, color = extra.ink)
                                    }
                                }
                            }
                        }
                        if (threads.isNotEmpty()) {
                            val activeCount = threads.count { !it.resolved }
                            item { Text(text = "伏笔线索雷达（未回收 $activeCount / 共 ${threads.size}）", style = MaterialTheme.typography.labelMedium, color = extra.brass) }
                            items(threads.sortedBy { it.resolved }, key = { it.id }) { t ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (t.resolved) extra.subtleSurface.copy(alpha = 0.6f) else extra.paperBg,
                                    border = BorderStroke(1.dp, if (!t.resolved && t.hangingChapters >= 3) extra.brass.copy(alpha = 0.55f) else extra.divider)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(text = t.name, style = MaterialTheme.typography.titleSmall, color = if (t.resolved) extra.mutedInk else extra.ink, modifier = Modifier.weight(1f))
                                            if (t.resolved) SoftPill("已回收", extra.subtleSurface, extra.mutedInk)
                                            else if (t.hangingChapters > 0) SoftPill("已悬置${t.hangingChapters}章", extra.brass.copy(alpha = if (t.hangingChapters >= 3) 0.22f else 0.12f), extra.brass)
                                        }
                                        Text(t.details, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                                        if (t.payoff.isNotBlank()) Text("预期回收：${t.payoff}", fontSize = 11.sp, color = extra.brass)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            if (!t.resolved) {
                                                TextButton(onClick = { onRecallForeshadowing(t); onDismiss() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                                    Icon(Icons.Rounded.Flag, null, modifier = Modifier.size(14.dp))
                                                    Spacer(Modifier.width(3.dp))
                                                    Text("在本章回收", fontSize = 12.sp)
                                                }
                                            }
                                            TextButton(onClick = { onToggleFactResolved(t.id, !t.resolved) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                                Text(if (t.resolved) "取消回收" else "标已回收", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (starterSeeds.isNotEmpty()) {
                            item { Text("感官细节素材库（点击直接插入光标处）", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk) }
                            items(starterSeeds) { seed ->
                                Surface(
                                    onClick = { clipboard.setText(AnnotatedString(seed)); onInsertSensorySeed(seed); onDismiss() },
                                    shape = RoundedCornerShape(10.dp),
                                    color = extra.paperBg,
                                    border = BorderStroke(1.dp, extra.divider)
                                ) {
                                    Text(text = "· $seed", style = MaterialTheme.typography.bodySmall, color = extra.ink, modifier = Modifier.fillMaxWidth().padding(10.dp))
                                }
                            }
                        }
                        if (lastChapter == null && threads.isEmpty() && starterSeeds.isEmpty()) {
                            item { EmptyPlaceholder(title = "这是故事的第一章", body = "写完并定稿后，上一章末尾和提取出的伏笔线索会自动出现在这里方便查阅。") }
                        }
                    }
                }

                3 -> {
                    var goal by remember(workspace.draft.id) { mutableStateOf(workspace.draft.instruction) }
                    var colloquial by remember(workspace.draft.id) { mutableStateOf(workspace.draft.colloquial) }
                    var segmenting by remember(workspace.draft.id) { mutableStateOf(workspace.draft.segmenting) }
                    var pacing by remember(workspace.draft.id) { mutableStateOf(workspace.draft.pacing) }
                    var showContext by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MoyeTextField(
                            value = goal,
                            onValueChange = { goal = it },
                            label = "本章目标与核心场景（可选）",
                            placeholder = "主角这一章想得到什么？遇到什么阻力？结尾留下什么悬念？",
                            minLines = 3,
                            maxLines = 6
                        )
                        MoyeTextField(value = colloquial, onValueChange = { colloquial = it }, label = "本章想顺手带入的口语 / 梗（可选）", maxChars = 200, singleLine = true)
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("逐段共创模式", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text("每次只写约 420 字一段，可单独「换一版」，减少 AI 腔", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            }
                            Switch(checked = segmenting, onCheckedChange = { segmenting = it })
                        }
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("本章情绪与节奏目标", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text("指定铺垫/压迫/反转/爽点及章末钩子", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            }
                            Switch(checked = pacing.enabled, onCheckedChange = { pacing = pacing.copy(enabled = it) })
                        }
                        if (pacing.enabled) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(MoyeDomainBridge.pacingBeats) { (key, label) ->
                                    FilterChip(selected = pacing.beat == key, onClick = { pacing = pacing.copy(beat = key) }, label = { Text(label) })
                                }
                            }
                            Text("紧张度 ${pacing.tension}/5", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            Slider(value = pacing.tension.toFloat(), onValueChange = { pacing = pacing.copy(tension = it.roundToInt()) }, valueRange = 0f..5f, steps = 4)
                            Text("期待值 ${pacing.expectation}/5", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                            Slider(value = pacing.expectation.toFloat(), onValueChange = { pacing = pacing.copy(expectation = it.roundToInt()) }, valueRange = 0f..5f, steps = 4)
                            MoyeTextField(value = pacing.payoff, onValueChange = { pacing = pacing.copy(payoff = it) }, label = "本章兑现与代价（可选）", maxChars = 500, singleLine = true)
                            MoyeTextField(value = pacing.emotionalGoal, onValueChange = { pacing = pacing.copy(emotionalGoal = it) }, label = "情绪落点（可选）", maxChars = 500, singleLine = true)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(MoyeDomainBridge.pacingHooks) { (key, label) ->
                                    FilterChip(selected = pacing.hookType == key, onClick = { pacing = pacing.copy(hookType = key) }, label = { Text(label) })
                                }
                            }
                        }

                        TextButton(onClick = { showContext = !showContext }) {
                            Text(if (showContext) "收起本次发给 AI 的上下文预览" else "查看本次发给 AI 的上下文与 Token 预算")
                        }
                        if (showContext) {
                            Surface(shape = RoundedCornerShape(10.dp), color = extra.paperBg) {
                                Text(text = workspace.contextPreview, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk, modifier = Modifier.padding(10.dp))
                            }
                        }

                        Button(
                            onClick = { onUpdateDraftMeta(goal, colloquial, segmenting, pacing); onDismiss() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("保存本章设置") }
                    }
                }

                4 -> {
                    var noteText by remember { mutableStateOf("") }
                    var noteTag by remember { mutableStateOf("灵感") }
                    val tags = listOf("灵感", "金句台词", "反转点子", "待查细节")
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 260.dp, max = 480.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.divider)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MoyeTextField(value = noteText, onValueChange = { noteText = it }, label = "随手记一句灵感、台词或待写点子", maxChars = 500, minLines = 2, maxLines = 4)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(tags) { tg ->
                                            FilterChip(selected = noteTag == tg, onClick = { noteTag = tg }, label = { Text(tg, fontSize = 12.sp) })
                                        }
                                    }
                                    Button(
                                        onClick = { if (noteText.isNotBlank()) { onAddScratchpad(noteText.trim(), noteTag); noteText = "" } },
                                        enabled = noteText.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp)
                                    ) { Text("放进本书灵感夹") }
                                }
                            }
                        }

                        if (workspace.scratchpad.isEmpty()) {
                            item { EmptyPlaceholder(title = "本书灵感夹还是空的", body = "写到一半忽然蹦出好台词、未来反转或删掉可惜的句子，都可以随手丢进这里，点击便签可随时插回正文。") }
                        } else {
                            items(workspace.scratchpad, key = { it.id }) { note ->
                                Surface(
                                    onClick = { onInsertSensorySeed(note.text); onDismiss() },
                                    shape = RoundedCornerShape(12.dp),
                                    color = extra.paperBg,
                                    border = BorderStroke(1.dp, extra.divider)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            SoftPill(note.tag)
                                            Spacer(Modifier.weight(1f))
                                            Text(note.createdAt.take(16).replace('T', ' '), fontSize = 10.sp, color = extra.mutedInk)
                                        }
                                        Text(note.text, style = MaterialTheme.typography.bodySmall, color = extra.ink)
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(onClick = { onPromoteScratchpadToFact(note) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                                Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("转伏笔", fontSize = 12.sp)
                                            }
                                            IconButton(onClick = { onDeleteScratchpad(note.id) }, modifier = Modifier.size(30.dp)) {
                                                Icon(Icons.Rounded.DeleteOutline, null, tint = extra.mutedInk, modifier = Modifier.size(16.dp))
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
}

/**
 * Selection Polish & Whole-Draft Naturalize Sheet with live streaming, Red/Green Diff,
 * and collapsible 「为什么这么改（大神技法拆解）」 to train writers while polishing!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionPolishSheet(
    selectedText: String,
    selectionStart: Int,
    selectionEnd: Int,
    isWholeDraft: Boolean,
    streamState: StreamState,
    useSerif: Boolean,
    onDismiss: () -> Unit,
    onRunSelection: (start: Int, end: Int, instruction: String) -> Unit,
    onRunNaturalize: (instruction: String) -> Unit,
    onStopStream: () -> Unit,
    onAdoptSelection: (String) -> Unit,
    onAdoptWholeDraft: (String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val presets = listOf(
        "去 AI 腔自然化" to "删去套话、空洞总结和直接命名情绪的句子，改用具体动作、停顿和感官细节，保留原事件和人物关系",
        "扩写感官细节" to "扩写这一段：补充环境声音、光线、温度和人物手上细微动作，让画面更有现场感，不改变事件结果",
        "精简加快节奏" to "精简冗余描写与重复表达，句子更利落紧凑，保留全部关键信息与伏笔",
        "强化角色口吻" to "重点打磨这段里的对白与反应，让不同人物说话长短、语气、称谓有明显差异，允许停顿和答非所问",
        "增强戏剧张力" to "拉高这段的心理压迫与潜台词张力，把情绪藏在动作和留白里，不要直白说破"
    )
    var customInstruction by remember { mutableStateOf("") }
    var editableResult by remember { mutableStateOf("") }
    var editMode by remember { mutableStateOf(false) }
    var coachExpanded by remember { mutableStateOf(true) }

    val activeStreaming = streamState as? StreamState.Streaming
    val activeReady = (streamState as? StreamState.Ready)?.takeIf {
        it.kind == StreamTaskKind.SELECTION_POLISH || it.kind == StreamTaskKind.NATURALIZE
    }
    val activeError = (streamState as? StreamState.Error)?.takeIf {
        it.kind == StreamTaskKind.SELECTION_POLISH || it.kind == StreamTaskKind.NATURALIZE
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isWholeDraft) "整章去 AI 腔精修" else "局部润色（选中 ${ProseFormatter.countWords(selectedText)} 字）",
                style = MaterialTheme.typography.headlineSmall,
                color = extra.ink
            )

            if (activeStreaming != null &&
                (activeStreaming.kind == StreamTaskKind.SELECTION_POLISH || activeStreaming.kind == StreamTaskKind.NATURALIZE)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PulsingInkDot()
                    Text("${activeStreaming.label} · 已生成 ${activeStreaming.accumulated.length} 字", style = MaterialTheme.typography.bodySmall, color = extra.accent)
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(onClick = onStopStream, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("停笔")
                    }
                }
                Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = activeStreaming.accumulated.ifBlank { "正在推敲措辞与动作细节……" },
                        fontFamily = if (useSerif) FontFamily.Serif else FontFamily.SansSerif,
                        fontSize = 16.sp,
                        lineHeight = 27.sp,
                        color = extra.ink,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else if (activeReady != null) {
                LaunchedEffect(activeReady.requestId, activeReady.text) {
                    editableResult = activeReady.text
                }

                // Beginner-to-Pro Craft Breakdown ("为什么这么改")
                if (activeReady.coachNote.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extra.brass.copy(alpha = 0.11f),
                        border = BorderStroke(0.8.dp, extra.brass.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { coachExpanded = !coachExpanded }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Lightbulb, null, tint = extra.brass, modifier = Modifier.size(16.dp))
                                Text("为什么这么改（大神技法拆解）", style = MaterialTheme.typography.titleSmall, color = extra.brass, modifier = Modifier.weight(1f))
                                Icon(
                                    if (coachExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = extra.brass,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            AnimatedVisibility(visible = coachExpanded) {
                                Text(
                                    text = activeReady.coachNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extra.ink,
                                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !editMode, onClick = { editMode = false }, label = { Text("红绿对比 Diff") })
                    FilterChip(selected = editMode, onClick = { editMode = true }, label = { Text("手改后采纳") })
                    Spacer(Modifier.weight(1f))
                    if (activeReady.totalTokens != null) {
                        Text("${activeReady.totalTokens} tok", fontSize = 11.sp, color = extra.mutedInk)
                    }
                }

                if (!editMode) {
                    ProseDiffView(
                        original = activeReady.originalText.ifEmpty { selectedText },
                        revised = editableResult,
                        useSerif = useSerif
                    )
                } else {
                    MoyeTextField(value = editableResult, onValueChange = { editableResult = it }, minLines = 6, maxLines = 12, useSerif = useSerif)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            editableResult = ""
                            if (activeReady.kind == StreamTaskKind.NATURALIZE) {
                                onRunNaturalize(activeReady.instruction)
                            } else {
                                onRunSelection(activeReady.selectionStart, activeReady.selectionEnd, activeReady.instruction)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("换一版") }
                    Button(
                        onClick = {
                            val chosen = editableResult.trim()
                            if (chosen.isNotEmpty()) {
                                if (activeReady.kind == StreamTaskKind.NATURALIZE) onAdoptWholeDraft(chosen)
                                else onAdoptSelection(chosen)
                                onDismiss()
                            }
                        },
                        modifier = Modifier.weight(1.4f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Check, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("采纳替换原文")
                    }
                }
            } else {
                if (activeError != null) {
                    Surface(shape = RoundedCornerShape(12.dp), color = extra.diffRemovedBg) {
                        Text(activeError.message, color = extra.diffRemovedText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
                Surface(shape = RoundedCornerShape(12.dp), color = extra.paperBg, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = selectedText.take(260) + if (selectedText.length > 260) "……" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedInk,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Text("快捷修改方式（生成红绿 Diff 并附「大神技法拆解」）", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
                presets.forEach { (title, prompt) ->
                    Surface(
                        onClick = {
                            editableResult = ""
                            if (isWholeDraft) onRunNaturalize(if (title.startsWith("去 AI")) "" else prompt)
                            else onRunSelection(selectionStart, selectionEnd, prompt)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = extra.paperBg,
                        border = BorderStroke(1.dp, extra.divider)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = extra.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text(prompt, fontSize = 11.sp, color = extra.mutedInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                MoyeTextField(
                    value = customInstruction,
                    onValueChange = { customInstruction = it },
                    label = "或者输入自定义修改意见",
                    placeholder = "比如：让女主态度更冷淡一点，删掉心理独白",
                    minLines = 2,
                    maxLines = 4
                )
                Button(
                    onClick = {
                        if (customInstruction.isNotBlank()) {
                            editableResult = ""
                            if (isWholeDraft) onRunNaturalize(customInstruction.trim())
                            else onRunSelection(selectionStart, selectionEnd, customInstruction.trim())
                        }
                    },
                    enabled = customInstruction.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("按我的要求改这段") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceAndPenSheet(
    prefs: EditorPrefs,
    currentPenLevel: String,
    currentGenre: String,
    currentStyleId: String,
    currentStyleNote: String,
    currentScale: String,
    onDismiss: () -> Unit,
    onUpdatePrefs: ((EditorPrefs) -> EditorPrefs) -> Unit,
    onUpdatePenLevel: (String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("纸张、排版与笔法", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
            Text("写作纸张主题", style = MaterialTheme.typography.labelMedium, color = extra.mutedInk)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReaderTheme.entries.forEach { t ->
                    val swatch = when (t) {
                        ReaderTheme.PAPER -> Color(0xFFF7F5EF)
                        ReaderTheme.SEPIA -> Color(0xFFF4ECDC)
                        ReaderTheme.SAGE -> Color(0xFFE9F0EA)
                        ReaderTheme.NIGHT -> Color(0xFF141917)
                    }
                    val selected = prefs.theme == t
                    Surface(
                        onClick = { onUpdatePrefs { it.copy(theme = t) } },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = swatch,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) extra.accent else extra.divider)
                    ) {
                        Column(modifier = Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = t.label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (t == ReaderTheme.NIGHT) Color(0xFFE3E9E5) else Color(0xFF1D2923)
                            )
                        }
                    }
                }
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("正文字号", style = MaterialTheme.typography.bodyMedium, color = extra.ink)
                    Text("${prefs.fontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.bodySmall, color = extra.accent)
                }
                Slider(value = prefs.fontSizeSp, onValueChange = { v -> onUpdatePrefs { it.copy(fontSizeSp = v.roundToInt().toFloat()) } }, valueRange = 14f..24f, steps = 9)
            }

            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("行距疏密", style = MaterialTheme.typography.bodyMedium, color = extra.ink)
                    Text(String.format(Locale.US, "%.2fx", prefs.lineHeightMultiplier), style = MaterialTheme.typography.bodySmall, color = extra.accent)
                }
                Slider(value = prefs.lineHeightMultiplier, onValueChange = { v -> onUpdatePrefs { it.copy(lineHeightMultiplier = (v * 20).roundToInt() / 20f) } }, valueRange = 1.4f..2.1f)
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("衬线宋体纸书感", modifier = Modifier.weight(1f), color = extra.ink)
                Switch(checked = prefs.useSerif, onCheckedChange = { on -> onUpdatePrefs { it.copy(useSerif = on) } })
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("一键排版时自动段首缩进两格", modifier = Modifier.weight(1f), color = extra.ink)
                Switch(checked = prefs.firstLineIndent, onCheckedChange = { on -> onUpdatePrefs { it.copy(firstLineIndent = on) } })
            }

            HorizontalDivider(color = extra.divider)

            Text("文风样本与文风画像", style = MaterialTheme.typography.titleSmall, color = extra.ink)
            Text(
                "文风样本决定 AI 写得像不像你本人，建议至少 3000 字。粘贴你满意的段落，由 AI 分析语感作为正面示范。",
                style = MaterialTheme.typography.bodySmall,
                color = extra.mutedInk
            )
            OutlinedButton(
                onClick = { onUpdatePenLevel("__open_style_samples__") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("管理本书文风样本")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DraftHistorySheet(
    versions: List<DraftVersionItem>,
    currentDraftText: String,
    useSerif: Boolean = true,
    onDismiss: () -> Unit,
    onRestore: (String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    var expandedDiffId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.History, null, tint = extra.accent)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("本章草稿历史（${versions.size}）", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
                    Text("点击「对比」可直观看到旧版与当前稿的红绿差异", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (versions.isEmpty()) {
                    item { EmptyPlaceholder("暂无草稿历史", "每次 AI 续写、换一版、局部润色前，墨页都会自动留存一份快照。") }
                }
                items(versions, key = { it.id }) { item ->
                    val showingDiff = expandedDiffId == item.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = extra.paperBg,
                        border = BorderStroke(1.dp, if (showingDiff) extra.accent.copy(alpha = 0.5f) else extra.divider)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.reason, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                    Text("${item.wordCount} 字 · ${item.time.take(19).replace('T', ' ')}", fontSize = 11.sp, color = extra.mutedInk)
                                    if (!showingDiff && item.preview.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(item.preview, style = MaterialTheme.typography.bodySmall, color = extra.mutedInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { expandedDiffId = if (showingDiff) null else item.id }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.CompareArrows, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (showingDiff) "收起 Diff" else "对比当前稿", fontSize = 12.sp)
                                }
                                if (item.fullText.isNotBlank()) {
                                    TextButton(onClick = { clipboard.setText(AnnotatedString(item.fullText)) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text("复制", fontSize = 12.sp)
                                    }
                                }
                                TextButton(onClick = { onRestore(item.id); onDismiss() }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                                    Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("恢复", fontSize = 12.sp)
                                }
                            }
                            if (showingDiff) {
                                HorizontalDivider(color = extra.divider)
                                Text("红底删除线 = 该旧版原有文字 · 绿底 = 当前稿新增文字", fontSize = 11.sp, color = extra.mutedInk)
                                ProseDiffView(original = item.fullText, revised = currentDraftText, useSerif = useSerif)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Celebratory Chapter Finish Ceremony Sheet with zero-cost local ProseRadar Growth Coaching!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterFinishSheet(
    finish: ChapterFinishState,
    dailyGoal: Int,
    authorshipThresholdPercent: Int = 15,
    onDismiss: () -> Unit,
    onCopyForPublish: () -> Unit,
    onRunMemoryWrapUp: () -> Unit,
    onStartNextChapter: () -> Unit,
    onOpenStudioMemory: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val radar = remember(finish.chapterText) { ProseRadar.analyze(finish.chapterText) }

    val highlightText = remember(radar) {
        when {
            radar.totalCliches == 0 && radar.longParagraphs.isEmpty() -> "措辞干净且段落呼吸感极佳，读起来已有成熟作者的手感！"
            radar.dialogueRatio >= 0.22 -> "对白占比 ${(radar.dialogueRatio * 100).roundToInt()}%，人物互动很有现场画面感。"
            radar.sentenceStdDev >= 6.5 -> "长短句起伏自然（标准差 ${String.format(Locale.US, "%.1f", radar.sentenceStdDev)}），节奏流畅不闷。"
            else -> "扎实推进了 ${radar.wordCount} 字正文，故事又往前迈了一大步。"
        }
    }
    val nextPracticeText = remember(radar) {
        when {
            radar.clicheHits.isNotEmpty() -> {
                val top = radar.clicheHits.take(3).joinToString("、") { "「${it.word}」" }
                "下章刻意练习：把 $top 替换成具体手上动作或停顿，彻底摆脱 AI 腔。"
            }
            radar.longParagraphs.isNotEmpty() -> "下章刻意练习：有 ${radar.longParagraphs.size} 个超 160 字长段，试试在动作转折处多敲一次回车。"
            radar.flatRhythmWarning || (radar.sentenceCount >= 8 && radar.sentenceStdDev < 5.5) -> "下章刻意练习：每写 5 句刻意插一句 6 字以内短句，拉出电影剪辑感。"
            radar.wordCount >= 400 && radar.dialogueRatio < 0.10 -> "下章刻意练习：试着让人物多用短对话交锋，少用旁白直接交代。"
            else -> "下章刻意练习：在章末留一个“刚推开门/话被打断”的悬念钩子再停笔。"
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DailyProgressRing(todayWords = finish.todayWords, goalWords = dailyGoal, size = 64.dp)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = extra.accent, modifier = Modifier.size(20.dp))
                        Text("这一章，写完了！", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(text = "${finish.chapterTitle} · ${finish.chapterWords} 字", style = MaterialTheme.typography.bodyMedium, color = extra.accent)
                    Text(
                        text = "今日累计 ${finish.todayWords} 字" + if (finish.streakDays > 0) " · 连续创作 ${finish.streakDays} 天" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedInk
                    )
                }
            }

            // Local Zero-Cost Writer Growth Card (1 Highlight + 1 Deliberate Practice)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extra.brass.copy(alpha = 0.10f),
                border = BorderStroke(0.8.dp, extra.brass.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Lightbulb, null, tint = extra.brass, modifier = Modifier.size(16.dp))
                        Text("本章功力成长复盘（离线 0 流量）", style = MaterialTheme.typography.titleSmall, color = extra.brass)
                    }
                    Text("✨ 本章亮点：$highlightText", style = MaterialTheme.typography.bodySmall, color = extra.ink)
                    Text("🎯 $nextPracticeText", style = MaterialTheme.typography.bodySmall, color = extra.ink)
                }
            }

            finish.authorshipStats?.let { auth ->
                if (auth.usedAi) {
                    val isLow = authorshipThresholdPercent > 0 && auth.percentInt < authorshipThresholdPercent
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isLow) extra.diffRemovedBg else extra.accentSoft,
                        border = BorderStroke(
                            0.8.dp,
                            if (isLow) extra.diffRemovedText.copy(alpha = 0.35f) else extra.accent.copy(alpha = 0.35f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "✍️ 本章亲手改写度：${auth.percentInt}%（共 ${auth.finalChars} 字）",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isLow) extra.diffRemovedText else extra.accent
                            )
                            Text(
                                text = if (isLow) {
                                    "温馨提醒：各平台对 AI 辅助内容有原创合规要求，建议回改至少把开头、结尾与关键对白润色成自己的语气（仅提醒，不阻止发布）。"
                                } else {
                                    "改写扎实！已融入个人叙事语感，可直接复制发书。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.ink
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onCopyForPublish,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("一键复制发书格式（已自动首行缩进排版）")
            }

            Surface(shape = RoundedCornerShape(14.dp), color = extra.paperBg, border = BorderStroke(1.dp, extra.divider)) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("自动整理本章前情与伏笔", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                    Text(
                        "让记忆官提炼本章摘要，并把新事件、人物变化和埋下的伏笔送进待核列表，写后续章节不吃书。",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedInk
                    )
                    if (finish.extracting) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("正在提炼摘要与提取伏笔证据…", style = MaterialTheme.typography.bodySmall, color = extra.accent)
                        }
                    } else if (finish.extractedSummary != null || finish.extractedFactsAdded != null) {
                        if (finish.extractedSummary != null) {
                            Text("✓ 已写入本章摘要：${finish.extractedSummary.take(100)}…", style = MaterialTheme.typography.bodySmall, color = extra.accent)
                        }
                        if (finish.extractedFactsAdded != null) {
                            Text("✓ 提取出 ${finish.extractedFactsAdded} 条带原文证据的候选事实/伏笔", style = MaterialTheme.typography.bodySmall, color = extra.accent)
                            if (finish.extractedFactsAdded > 0) {
                                TextButton(onClick = { onDismiss(); onOpenStudioMemory() }) { Text("去记忆库一键勾选确认 →") }
                            }
                        }
                    } else {
                        OutlinedButton(onClick = onRunMemoryWrapUp, shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("一键提炼摘要与伏笔")
                        }
                    }
                    if (!finish.extractError.isNullOrBlank()) {
                        Text(finish.extractError, style = MaterialTheme.typography.bodySmall, color = extra.diffRemovedText)
                    }
                }
            }

            Button(
                onClick = onStartNextChapter,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 13.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(6.dp))
                val nextLabel = if (!finish.nextPlannedTitle.isNullOrBlank()) {
                    "载入下一章细纲：${finish.nextPlannedTitle}"
                } else {
                    "直接开始写下一章"
                }
                Text(nextLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
