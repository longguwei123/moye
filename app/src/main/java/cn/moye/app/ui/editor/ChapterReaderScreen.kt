package cn.moye.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.BookWorkspaceData
import cn.moye.app.EditorPrefs
import cn.moye.app.ProseFormatter
import cn.moye.app.ui.components.MoyeTextField
import cn.moye.app.ui.theme.LocalMoyeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterReaderScreen(
    workspace: BookWorkspaceData,
    chapterIndex: Int,
    prefs: EditorPrefs,
    isPublished: Boolean = false,
    onTogglePublished: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onEditChapter: (index: Int, title: String, text: String, instruction: String) -> Unit,
    onCopied: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val clipboard = LocalClipboardManager.current
    val chapter = workspace.chapters.getOrNull(chapterIndex)
    var editing by remember(chapterIndex) { mutableStateOf(false) }

    if (chapter == null) {
        onBack()
        return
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
                title = {
                    Column {
                        Text(
                            text = chapter.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = extra.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "第 ${chapterIndex + 1} / ${workspace.chapters.size} 章 · ${chapter.wordCount} 字 · 定稿只读",
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedInk
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onTogglePublished(!isPublished) }) {
                        Icon(
                            if (isPublished) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (isPublished) "已发布（点此取消）" else "标记已发布",
                            tint = if (isPublished) extra.accent else extra.mutedInk
                        )
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(ProseFormatter.formatForPublishing(chapter.title, chapter.text)))
                        onCopied()
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "复制发书格式", tint = extra.ink)
                    }
                    IconButton(onClick = { editing = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "修改本章（自动开分支）", tint = extra.ink)
                    }
                }
            )
        },
        bottomBar = {
            if (workspace.chapters.size > 1) {
                Surface(color = extra.cardBg, shadowElevation = 2.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { onSelectChapter(chapterIndex - 1) }, enabled = chapterIndex > 0) {
                            Icon(Icons.Rounded.ChevronLeft, null)
                            Text("上一章")
                        }
                        Text(text = "${chapterIndex + 1} / ${workspace.chapters.size}", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                        TextButton(onClick = { onSelectChapter(chapterIndex + 1) }, enabled = chapterIndex + 1 < workspace.chapters.size) {
                            Text("下一章")
                            Icon(Icons.Rounded.ChevronRight, null)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            Text(text = chapter.title, style = MaterialTheme.typography.headlineSmall, color = extra.ink)
            if (chapter.summary.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(10.dp), color = extra.cardBg) {
                    Text(
                        text = "本章摘要：${chapter.summary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedInk,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = extra.divider)
            Spacer(Modifier.height(18.dp))
            SelectionContainer {
                Text(
                    text = chapter.text,
                    color = extra.ink,
                    fontFamily = if (prefs.useSerif) FontFamily.Serif else FontFamily.SansSerif,
                    fontSize = prefs.fontSizeSp.sp,
                    lineHeight = (prefs.fontSizeSp * prefs.lineHeightMultiplier).sp
                )
            }
            Spacer(Modifier.height(60.dp))
        }
    }

    if (editing) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var title by remember(chapter.id) { mutableStateOf(chapter.title) }
        var body by remember(chapter.id) { mutableStateOf(chapter.text) }
        var goal by remember(chapter.id) { mutableStateOf(chapter.instruction) }

        ModalBottomSheet(
            onDismissRequest = { editing = false },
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
                Text("修改定稿章节", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
                Text(
                    "修改已定稿正文会自动开启一条独立剧情分支，原后续章节完整保留在旧分支里不会丢失；仅改标题或细纲不会分叉。",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.mutedInk
                )
                MoyeTextField(value = title, onValueChange = { title = it }, label = "章节标题", singleLine = true)
                MoyeTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = "正文（${ProseFormatter.countWords(body)} 字）",
                    minLines = 10,
                    maxLines = 18,
                    useSerif = prefs.useSerif
                )
                MoyeTextField(value = goal, onValueChange = { goal = it }, label = "本章细纲", minLines = 2, maxLines = 4)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { editing = false }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("取消") }
                    Button(
                        onClick = {
                            onEditChapter(chapterIndex, title.trim(), body, goal)
                            editing = false
                        },
                        enabled = title.isNotBlank() && body.isNotBlank(),
                        modifier = Modifier.weight(1.4f),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("保存修改") }
                }
            }
        }
    }
}
