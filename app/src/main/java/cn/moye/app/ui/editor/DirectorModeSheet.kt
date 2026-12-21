package cn.moye.app.ui.editor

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.DirectorPlotCard
import cn.moye.app.DirectorTone
import cn.moye.app.ui.components.MoyeTextField
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.theme.LocalMoyeColors

/**
 * Thumb-friendly Director Mode sheet (Phase 3c):
 * Step 1: Pick 1 of 3 differentiated plot cards (or reroll 3 new cards)
 * Step 2: Pick an emotional tone + optional director's note
 * Step 3: Draft 300~600 words directly into the editor
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DirectorModeSheet(
    cards: List<DirectorPlotCard>,
    loadingCards: Boolean,
    cardsError: String?,
    targetWords: Int,
    onUpdateTargetWords: (Int) -> Unit = {},
    onDismiss: () -> Unit,
    onGenerateCards: (extraHint: String) -> Unit,
    onDraftWithCard: (card: DirectorPlotCard, tone: DirectorTone, extraNote: String) -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedIdx by remember(cards) { mutableIntStateOf(0) }
    var selectedTone by remember { mutableStateOf(DirectorTone.NONE) }
    var directorNote by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (cards.isEmpty() && !loadingCards) {
            onGenerateCards("")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = extra.cardBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Movie, null, tint = extra.accent, modifier = Modifier.size(20.dp))
                    Text("🎬 导演模式 · 选卡推进", style = MaterialTheme.typography.titleMedium, color = extra.ink)
                }
                OutlinedButton(
                    onClick = { onGenerateCards(directorNote.trim()) },
                    enabled = !loadingCards,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("换一批", fontSize = 12.sp)
                }
            }

            Text(
                "你只负责拍板选方向和基调，AI 起草约 $targetWords 字初稿，落笔后随时可一键改写或润色。",
                fontSize = 12.sp,
                color = extra.mutedInk
            )

            // Step 1: 3 Plot Cards
            if (loadingCards) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extra.paperBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("编剧正在构思 3 条不同走向的剧情卡…", fontSize = 12.5.sp, color = extra.ink)
                    }
                }
            } else if (!cardsError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = extra.diffRemovedBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(cardsError, fontSize = 12.sp, color = extra.diffRemovedText)
                        TextButton(onClick = { onGenerateCards(directorNote.trim()) }) {
                            Text("重试生成剧情卡", fontSize = 12.sp)
                        }
                    }
                }
            } else if (cards.isNotEmpty()) {
                Text("第一步：选一张本段剧情卡", style = MaterialTheme.typography.labelLarge, color = extra.accent)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    cards.forEachIndexed { idx, card ->
                        val isSelected = selectedIdx == idx
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) extra.accentSoft else extra.paperBg,
                            border = BorderStroke(
                                if (isSelected) 1.5.dp else 0.8.dp,
                                if (isSelected) extra.accent else extra.divider
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedIdx = idx }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${idx + 1}. ${card.title}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) extra.accent else extra.ink
                                    )
                                    SoftPill(if (isSelected) "已拍板" else "点击选择")
                                }
                                Text(card.direction, fontSize = 12.5.sp, color = extra.ink)
                                Text("爽点/回报：${card.payoff} · 钩子：${card.hook}", fontSize = 11.5.sp, color = extra.mutedInk)
                                Text("⚠️ 避坑提示：${card.risk}", fontSize = 11.sp, color = extra.brass)
                            }
                        }
                    }
                }
            }

            // Step 2: Tone selector & Target Words (D6)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("第二步：定情绪基调与单段字数", style = MaterialTheme.typography.labelLarge, color = extra.accent)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(300, 450, 600).forEach { words ->
                        FilterChip(
                            selected = targetWords == words,
                            onClick = { onUpdateTargetWords(words) },
                            label = { Text("${words}字", fontSize = 11.sp) }
                        )
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DirectorTone.entries.forEach { tone ->
                    FilterChip(
                        selected = selectedTone == tone,
                        onClick = { selectedTone = tone },
                        label = { Text(tone.label, fontSize = 12.sp) }
                    )
                }
            }

            MoyeTextField(
                value = directorNote,
                onValueChange = { directorNote = it },
                label = "补充一句导演要求（可留空，支持输入法语音转文字）",
                placeholder = "例：多写两句反派的心理活动，结尾留半句话打断",
                singleLine = true
            )

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    val chosen = cards.getOrNull(selectedIdx)
                    if (chosen != null) {
                        onDismiss()
                        onDraftWithCard(chosen, selectedTone, directorNote.trim())
                    }
                },
                enabled = cards.isNotEmpty() && !loadingCards,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("🎬 拍板起草本段（约 $targetWords 字）", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
