package cn.moye.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.LedgerPendingProposal
import cn.moye.app.ui.theme.LocalMoyeColors

/**
 * Lightweight bottom confirmation bar for per-chapter ledger changes (Phase 2b).
 * Defaults to all-selected one-tap accept; tap expand to inspect quotes or toggle individual items.
 */
@Composable
fun LedgerProposalConfirmBar(
    proposal: LedgerPendingProposal,
    onToggleChange: (Int) -> Unit,
    onToggleNewEntity: (Int) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalMoyeColors.current
    var expanded by remember(proposal.chapterIndex) { mutableStateOf(false) }

    val selectedChanges = proposal.changes.count { it.selected }
    val selectedEntities = proposal.newEntities.count { it.selected }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = extra.cardBg,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "账本变化清单 · 第${proposal.chapterIndex}章",
                        style = MaterialTheme.typography.titleSmall,
                        color = extra.ink
                    )
                    val sub = when {
                        proposal.loading -> "记忆官正在提取本章状态变化…"
                        proposal.error != null -> proposal.error
                        proposal.changes.isEmpty() && proposal.newEntities.isEmpty() -> "本章未检测到新的状态变化"
                        else -> "已选 $selectedChanges 条变化 · $selectedEntities 个新实体（默认全选）"
                    }
                    Text(sub, fontSize = 11.5.sp, color = extra.mutedInk)
                }
                if (proposal.loading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "展开/收起详情",
                            tint = extra.mutedInk
                        )
                    }
                }
            }

            if (expanded && !proposal.loading) {
                HorizontalDivider(color = extra.divider.copy(alpha = 0.6f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (proposal.changes.isNotEmpty()) {
                        Text("状态变化", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = extra.accent)
                        proposal.changes.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Checkbox(
                                    checked = item.selected,
                                    onCheckedChange = { onToggleChange(idx) },
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.change.summaryText(), fontSize = 12.sp, color = extra.ink)
                                    if (item.change.evidence.isNotBlank()) {
                                        Text("原文：「${item.change.evidence}」", fontSize = 11.sp, color = extra.mutedInk)
                                    }
                                }
                            }
                        }
                    }

                    if (proposal.newEntities.isNotEmpty()) {
                        Text("新出场实体（是否加入账本）", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = extra.accent)
                        proposal.newEntities.forEachIndexed { idx, ent ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = ent.selected,
                                    onCheckedChange = { onToggleNewEntity(idx) },
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "[${ent.type.label}] ${ent.name}" + if (ent.detail.isNotBlank()) " · ${ent.detail}" else "",
                                    fontSize = 12.sp,
                                    color = extra.ink
                                )
                            }
                        }
                    }

                    if (!proposal.rawFallbackText.isNullOrBlank()) {
                        Text("原始返回内容：", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = extra.accent)
                        Text(proposal.rawFallbackText.take(600), fontSize = 11.sp, color = extra.mutedInk)
                    }
                }
            }

            if (!proposal.loading) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("跳过", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { expanded = !expanded },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(if (expanded) "收起明细" else "查看/微调", fontSize = 12.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onConfirm,
                        enabled = selectedChanges > 0 || selectedEntities > 0,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("一键写入账本", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
