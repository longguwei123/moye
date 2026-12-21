package cn.moye.app.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.LedgerAuditIssue
import cn.moye.app.LedgerChangeOp
import cn.moye.app.LedgerEntityType
import cn.moye.app.LedgerIssueSeverity
import cn.moye.app.LedgerSnapshot
import cn.moye.app.ui.components.EmptyPlaceholder
import cn.moye.app.ui.components.MoyeCard
import cn.moye.app.ui.components.MoyeExpandableCard
import cn.moye.app.ui.components.MoyeTextField
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.theme.LocalMoyeColors
import kotlin.math.roundToInt

/**
 * Story State Ledger tab inside StoryStudioScreen (Phase 2d).
 * Strictly follows Redline 1: only imports public Kotlin models from cn.moye.app.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LedgerStudioTab(
    snapshot: LedgerSnapshot,
    auditIssues: List<LedgerAuditIssue>,
    currentChapterNumber: Int,
    onSelectChapterCursor: (Int) -> Unit,
    onImportFromLegacy: () -> Unit,
    onRunLocalAudit: () -> Unit,
    onAddLadder: (name: String, levelsCsv: String) -> Unit,
    onAddManualChange: (op: LedgerChangeOp, entity: String, field: String, toValue: String, target: String, dueChapter: Int?) -> Unit,
    onAddEntity: (type: LedgerEntityType, name: String, detail: String) -> Unit
) {
    val extra = LocalMoyeColors.current
    var sectionIndex by remember { mutableIntStateOf(0) } // 0=人物, 1=物品, 2=秘密, 3=线索, 4=等级体系
    var showAddLadderDialog by remember { mutableStateOf(false) }
    var showAddEntityDialog by remember { mutableStateOf(false) }
    var showAddChangeDialog by remember { mutableStateOf(false) }
    var expandedCharId by remember { mutableStateOf<String?>(null) }

    val maxCh = maxOf(snapshot.maxChapterInLedger, currentChapterNumber, 1)
    val viewingCh = if (snapshot.upToChapter <= 0 || snapshot.upToChapter > maxCh) maxCh else snapshot.upToChapter

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Header summary + chapter time-travel slider + quick actions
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
                            Text("故事状态账本（事件溯源）", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                            Text(
                                "人物 ${snapshot.characters.size} · 物品 ${snapshot.items.size} · 秘密 ${snapshot.secrets.size} · 线索 ${snapshot.threads.size} · 记录 ${snapshot.totalChanges} 条",
                                fontSize = 11.5.sp,
                                color = extra.mutedInk
                            )
                        }
                        SoftPill("第 $viewingCh 章状态")
                    }

                    if (maxCh > 1) {
                        Column {
                            Text(
                                "回看任意章节时的状态（滑块拖动）：第 $viewingCh / $maxCh 章",
                                fontSize = 11.5.sp,
                                color = extra.accent
                            )
                            Slider(
                                value = viewingCh.toFloat(),
                                onValueChange = { onSelectChapterCursor(it.roundToInt().coerceIn(1, maxCh)) },
                                valueRange = 1f..maxCh.toFloat(),
                                steps = (maxCh - 2).coerceAtLeast(0)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onImportFromLegacy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("导入旧人物/伏笔", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onRunLocalAudit,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.FactCheck, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("纯代码查矛盾", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { showAddChangeDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("记一条变化", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { showAddEntityDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("+ 新实体", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { showAddLadderDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("+ 等级体系", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 2. Local deterministic audit results (if any)
        if (auditIssues.isNotEmpty()) {
            item {
                MoyeCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                            Text("本章账本体检（${auditIssues.size} 处提示）", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                        }
                        auditIssues.forEach { issue ->
                            val badgeColor = when (issue.severity) {
                                LedgerIssueSeverity.HARD -> MaterialTheme.colorScheme.error
                                LedgerIssueSeverity.SUSPECT -> extra.accent
                                LedgerIssueSeverity.REMINDER -> extra.mutedInk
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = extra.paperBg,
                                border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text("[${issue.severity.label}] ${issue.title}", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = badgeColor)
                                    Text(issue.detail, fontSize = 11.5.sp, color = extra.ink)
                                    if (issue.quote.isNotBlank()) {
                                        Text("原文：「${issue.quote}」", fontSize = 11.sp, color = extra.mutedInk)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Sub-section filter chips
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tabs = listOf(
                    "人物(${snapshot.characters.size})",
                    "物品(${snapshot.items.size})",
                    "秘密(${snapshot.secrets.size})",
                    "线索(${snapshot.threads.size})",
                    "等级体系(${snapshot.ladders.size})"
                )
                tabs.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = sectionIndex == idx,
                        onClick = { sectionIndex = idx },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
        }

        // 4. Section body
        when (sectionIndex) {
            0 -> {
                if (snapshot.characters.isEmpty()) {
                    item { EmptyPlaceholder("暂无人物账本", "可点击上方「导入旧人物/伏笔」一键同步，或定稿章节后自动提取。") }
                } else {
                    items(snapshot.characters, key = { it.entityId }) { ch ->
                        val sub = buildList {
                            add(ch.status)
                            if (ch.levels.isNotEmpty()) add(ch.levels.values.joinToString("/"))
                            if (ch.location.isNotBlank()) add(ch.location)
                        }.joinToString(" · ")
                        MoyeExpandableCard(
                            title = ch.name,
                            subtitle = sub.ifBlank { "暂无状态记录" },
                            badge = { SoftPill("${ch.timeline.size} 变动") },
                            expanded = expandedCharId == ch.entityId,
                            onToggle = {
                                expandedCharId = if (expandedCharId == ch.entityId) null else ch.entityId
                            }
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (ch.items.isNotEmpty()) {
                                    Text("持有物品：${ch.items.joinToString("、")}", fontSize = 12.sp, color = extra.ink)
                                }
                                if (ch.knownSecrets.isNotEmpty()) {
                                    Text("已知秘密：${ch.knownSecrets.joinToString("、")}", fontSize = 12.sp, color = extra.ink)
                                }
                                if (ch.relations.isNotEmpty()) {
                                    val rel = ch.relations.entries.joinToString("、") { "${it.key}(${it.value})" }
                                    Text("人物关系：$rel", fontSize = 12.sp, color = extra.ink)
                                }
                                if (ch.timeline.isNotEmpty()) {
                                    HorizontalDivider(color = extra.divider.copy(alpha = 0.6f))
                                    Text("状态时间线", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = extra.accent)
                                    ch.timeline.forEach { ev ->
                                        Text("• 第${ev.chapterIndex}章：${ev.summaryText()}", fontSize = 11.5.sp, color = extra.mutedInk)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                if (snapshot.items.isEmpty()) {
                    item { EmptyPlaceholder("暂无物品账本", "法宝、关键证物、功法或重要钱款都可以登记在这里，防止写错归属。") }
                } else {
                    items(snapshot.items, key = { it.entityId }) { itm ->
                        MoyeCard {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(itm.name, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                    Text("当前持有：${itm.holder.ifBlank { "无主/未指定" }} · 状态：${itm.status}", fontSize = 12.sp, color = extra.mutedInk)
                                }
                                SoftPill(itm.status)
                            }
                        }
                    }
                }
            }
            2 -> {
                if (snapshot.secrets.isEmpty()) {
                    item { EmptyPlaceholder("暂无秘密知情边界", "登记核心秘密与关键词后，代码会自动检查配角是否提前说漏嘴。") }
                } else {
                    items(snapshot.secrets, key = { it.entityId }) { sec ->
                        MoyeCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(sec.name, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text("触发关键词：${sec.keywords.joinToString("、")}", fontSize = 12.sp, color = extra.mutedInk)
                                Text("知情人：${sec.knowers.ifEmpty { setOf("暂无") }.joinToString("、")}", fontSize = 12.sp, color = extra.accent)
                            }
                        }
                    }
                }
            }
            3 -> {
                if (snapshot.threads.isEmpty()) {
                    item { EmptyPlaceholder("暂无线索/伏笔", "可从旧故事记忆一键导入，或定稿时自动提取。") }
                } else {
                    items(snapshot.threads, key = { it.entityId }) { th ->
                        MoyeCard {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(th.name, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                    val due = th.dueChapter?.let { " · 预计第${it}章回收" }.orEmpty()
                                    Text("第${th.openedChapter}章埋下$due", fontSize = 11.5.sp, color = extra.mutedInk)
                                    if (th.detail.isNotBlank()) {
                                        Text(th.detail, fontSize = 12.sp, color = extra.ink)
                                    }
                                }
                                SoftPill(th.status)
                            }
                        }
                    }
                }
            }
            else -> {
                if (snapshot.ladders.isEmpty()) {
                    item { EmptyPlaceholder("暂无等级体系", "点击上方「+ 等级体系」添加（支持修为、炼丹、职级等多条并行）。") }
                } else {
                    items(snapshot.ladders, key = { it.ladderId }) { lad ->
                        MoyeCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(lad.name, style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                Text(lad.levels.joinToString(" → "), fontSize = 12.sp, color = extra.mutedInk)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddLadderDialog) {
        var name by remember { mutableStateOf("修为体系") }
        var levels by remember { mutableStateOf("练气一层,练气二层,练气三层,练气四层,筑基一层,金丹一层") }
        AlertDialog(
            onDismissRequest = { showAddLadderDialog = false },
            title = { Text("新增等级体系（支持多条并行）") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoyeTextField(value = name, onValueChange = { name = it }, label = "体系名称（如：修为 / 炼丹 / 职级）", singleLine = true)
                    MoyeTextField(value = levels, onValueChange = { levels = it }, label = "有序等级（用逗号隔开，从低到高）")
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && levels.isNotBlank()) {
                        onAddLadder(name.trim(), levels.trim())
                        showAddLadderDialog = false
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showAddLadderDialog = false }) { Text("取消") } }
        )
    }

    if (showAddEntityDialog) {
        var type by remember { mutableStateOf(LedgerEntityType.ITEM) }
        var name by remember { mutableStateOf("") }
        var detail by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddEntityDialog = false },
            title = { Text("新增账本实体") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(LedgerEntityType.CHARACTER, LedgerEntityType.ITEM, LedgerEntityType.SECRET, LedgerEntityType.THREAD).forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label, fontSize = 11.5.sp) })
                        }
                    }
                    MoyeTextField(value = name, onValueChange = { name = it }, label = "名称", singleLine = true)
                    MoyeTextField(
                        value = detail,
                        onValueChange = { detail = it },
                        label = when (type) {
                            LedgerEntityType.SECRET -> "关键词（逗号隔开）"
                            LedgerEntityType.ITEM -> "初始持有者"
                            else -> "简短说明"
                        }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddEntity(type, name.trim(), detail.trim())
                        showAddEntityDialog = false
                    }
                }) { Text("加入账本") }
            },
            dismissButton = { TextButton(onClick = { showAddEntityDialog = false }) { Text("取消") } }
        )
    }

    if (showAddChangeDialog) {
        var op by remember { mutableStateOf(LedgerChangeOp.SET) }
        var entity by remember { mutableStateOf("") }
        var toValue by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        var dueStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddChangeDialog = false },
            title = { Text("手动记录第 $currentChapterNumber 章变化") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            LedgerChangeOp.SET,
                            LedgerChangeOp.STATUS,
                            LedgerChangeOp.GIVE,
                            LedgerChangeOp.LEARN,
                            LedgerChangeOp.RELATE,
                            LedgerChangeOp.OPEN,
                            LedgerChangeOp.CLOSE
                        ).forEach { candidate ->
                            FilterChip(selected = op == candidate, onClick = { op = candidate }, label = { Text(candidate.label, fontSize = 11.sp) })
                        }
                    }
                    MoyeTextField(value = entity, onValueChange = { entity = it }, label = "主体（如：林凡 / 血玉佩 / 三年之约）", singleLine = true)
                    MoyeTextField(value = toValue, onValueChange = { toValue = it }, label = "新值 / 状态 / 关系标签", singleLine = true)
                    if (op == LedgerChangeOp.LEARN || op == LedgerChangeOp.RELATE || op == LedgerChangeOp.GIVE) {
                        MoyeTextField(value = target, onValueChange = { target = it }, label = "对象人物名", singleLine = true)
                    }
                    if (op == LedgerChangeOp.OPEN) {
                        MoyeTextField(value = dueStr, onValueChange = { dueStr = it }, label = "预计回收章节号（可选）", singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (entity.isNotBlank()) {
                        onAddManualChange(op, entity.trim(), if (op == LedgerChangeOp.SET) "level" else "", toValue.trim(), target.trim(), dueStr.toIntOrNull())
                        showAddChangeDialog = false
                    }
                }) {
                    Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("写入账本")
                }
            },
            dismissButton = { TextButton(onClick = { showAddChangeDialog = false }) { Text("取消") } }
        )
    }
}
