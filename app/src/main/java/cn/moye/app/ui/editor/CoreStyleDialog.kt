package cn.moye.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.CoreStyleSample
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.theme.LocalMoyeColors

private val STYLE_TYPES = listOf("打斗", "对话交锋", "情感", "日常", "悬疑", "爽点", "过渡", "其他")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StyleSamplesSheet(
    title: String,
    portrait: String,
    samples: List<CoreStyleSample>,
    analyzing: Boolean,
    showPortrait: Boolean = true,
    onAnalyzePaste: (String) -> Unit,
    onSavePortrait: (String) -> Unit,
    onDeleteSample: (String) -> Unit,
    onChangeSampleType: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pasteText by remember { mutableStateOf("") }
    var portraitDraft by remember(portrait) { mutableStateOf(portrait) }
    var editingTypeForId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = extra.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = extra.ink)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = extra.accentSoft.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, extra.accent.copy(alpha = 0.25f))
            ) {
                Text(
                    "文风样本决定 AI 写得像不像你本人，建议至少 3000 字。",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.accent,
                    modifier = Modifier.fillMaxWidth().padding(10.dp)
                )
            }

            OutlinedTextField(
                value = pasteText,
                onValueChange = { pasteText = it },
                label = { Text("粘贴你的满意正文样本（按空行自动切为 300–800 字片段）") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val raw = pasteText.trim()
                    if (raw.isNotEmpty()) {
                        onAnalyzePaste(raw)
                        pasteText = ""
                    }
                },
                enabled = !analyzing && pasteText.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (analyzing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("正在切分并分析文风…")
                } else {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("分析并加入样本库")
                }
            }

            if (showPortrait) {
                HorizontalDivider(color = extra.divider)
                Text("文风画像（可手动修改）", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                OutlinedTextField(
                    value = portraitDraft,
                    onValueChange = { portraitDraft = it },
                    placeholder = { Text("例如：白描、短句多、对话直接、少形容词……") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onSavePortrait(portraitDraft) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("保存文风画像")
                }
            }

            HorizontalDivider(color = extra.divider)
            val totalChars = samples.sumOf { it.text.length }
            Text("已收录样本（${samples.size} 段 · 共 $totalChars 字）", style = MaterialTheme.typography.titleSmall, color = extra.ink)
            samples.forEach { sample ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = extra.paperBg,
                    border = BorderStroke(1.dp, extra.divider)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                onClick = { editingTypeForId = if (editingTypeForId == sample.id) null else sample.id },
                                shape = RoundedCornerShape(8.dp),
                                color = extra.accentSoft
                            ) {
                                Text(
                                    sample.type,
                                    fontSize = 11.sp,
                                    color = extra.accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            if (sample.source == "edited") {
                                SoftPill("改稿沉淀")
                            }
                            Text(
                                "${sample.text.length}字",
                                fontSize = 11.sp,
                                color = extra.mutedInk,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onDeleteSample(sample.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = extra.mutedInk, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(
                            sample.text.take(40).replace("\n", " "),
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (editingTypeForId == sample.id) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                STYLE_TYPES.forEach { t ->
                                    FilterChip(
                                        selected = sample.type == t,
                                        onClick = {
                                            onChangeSampleType(sample.id, t)
                                            editingTypeForId = null
                                        },
                                        label = { Text(t, fontSize = 11.sp) }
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
