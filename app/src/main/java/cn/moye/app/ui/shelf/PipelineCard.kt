package cn.moye.app.ui.shelf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import cn.moye.app.AppScreen
import cn.moye.app.BookPipelineState
import cn.moye.app.PipelineStage
import cn.moye.app.ui.components.MoyeCard
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.theme.LocalMoyeColors

/**
 * Six-stage pipeline guide card on the home screen (Phase 3b).
 * Tells the novice exactly where the book is, what's missing, and what button to tap next.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PipelineNextStepCard(
    pipeline: BookPipelineState,
    onExecuteNextStep: (targetScreen: AppScreen, openDirector: Boolean) -> Unit,
    onToggleManualChecklistItem: (itemId: String, done: Boolean) -> Unit
) {
    val extra = LocalMoyeColors.current
    var expanded by remember { mutableStateOf(false) }

    MoyeCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SoftPill(pipeline.activeStage.title)
                    Text(
                        "进度 ${pipeline.completedStagesCount}/6 阶段",
                        fontSize = 11.5.sp,
                        color = extra.mutedInk
                    )
                }
                IconButton(onClick = { expanded = !expanded }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = "展开六阶段过关清单",
                        tint = extra.mutedInk
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "下一步建议",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = extra.accent
                    )
                    Text(
                        pipeline.nextActionTitle,
                        fontSize = 12.5.sp,
                        color = extra.ink
                    )
                }
                Button(
                    onClick = { onExecuteNextStep(pipeline.targetScreen, pipeline.openDirectorOnNavigate) },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(pipeline.nextActionButton, fontSize = 12.sp)
                }
            }

            // Compact stage pills
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PipelineStage.entries.forEach { st ->
                    val items = pipeline.stageChecklists[st].orEmpty()
                    val isDone = items.isNotEmpty() && items.filterNot { it.optional }.all { it.done }
                    val isCurrent = st == pipeline.activeStage
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            isCurrent -> extra.accentSoft
                            isDone -> extra.paperBg
                            else -> extra.subtleSurface.copy(alpha = 0.6f)
                        },
                        border = BorderStroke(
                            0.7.dp,
                            if (isCurrent) extra.accent.copy(alpha = 0.45f) else extra.divider.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.clickable { expanded = !expanded }
                    ) {
                        Text(
                            text = (if (isDone) "✓ " else "") + st.shortTitle,
                            fontSize = 11.sp,
                            color = if (isCurrent) extra.accent else if (isDone) extra.ink else extra.mutedInk,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PipelineStage.entries.forEach { st ->
                        val items = pipeline.stageChecklists[st].orEmpty()
                        if (items.isNotEmpty()) {
                            Text(st.title, style = MaterialTheme.typography.labelMedium, color = extra.accent)
                            items.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = item.manualToggleable) {
                                            onToggleManualChecklistItem(item.id, !item.done)
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (item.done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (item.done) extra.accent else extra.mutedInk,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = item.label + if (item.manualToggleable) "（点击可勾选）" else "",
                                        fontSize = 11.5.sp,
                                        color = if (item.done) extra.ink else extra.mutedInk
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
