package cn.moye.app.ui.workspace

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.BenchmarkRhythmSummary
import cn.moye.app.ChapterItem
import cn.moye.app.ChapterMetricRow
import cn.moye.app.MarketTopicCard
import cn.moye.app.PlatformConfig
import cn.moye.app.RetentionDiagnosis
import cn.moye.app.StockpileStats
import cn.moye.app.ui.components.EmptyPlaceholder
import cn.moye.app.ui.components.MoyeCard
import cn.moye.app.ui.components.MoyeTextField
import cn.moye.app.ui.components.SoftPill
import cn.moye.app.ui.theme.LocalMoyeColors
import java.util.Locale

/**
 * Phase 4 Commercial & Operations Tab inside StoryStudioScreen:
 * 4a: Stockpile, Daily Streak & Editable Platform Rules
 * 4b: Benchmark Book Deconstruction & 8-Gram Similarity Check
 * 4c: Real Reader Metrics & Retention Curve Diagnostics
 * 4d: Market Ranking Topic Analysis
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommercialStudioTab(
    chapters: List<ChapterItem>,
    publishedChapters: Map<Int, Long>,
    stockpile: StockpileStats,
    platformConfig: PlatformConfig,
    benchmarkSummary: BenchmarkRhythmSummary,
    benchmarkLoading: Boolean,
    benchmarkError: String?,
    ngramOverlapRatio: Double?,
    marketTopics: List<MarketTopicCard>,
    marketLoading: Boolean,
    marketError: String?,
    metricsRows: List<ChapterMetricRow>,
    retentionDiagnosis: RetentionDiagnosis,
    dataDiagnoseReport: String?,
    dataDiagnoseLoading: Boolean,
    onToggleChapterPublished: (chapterIndex: Int, published: Boolean) -> Unit,
    onSavePlatformConfig: (PlatformConfig) -> Unit,
    onAnalyzeBenchmark: (label: String, sampleChapters: String, retainSource: Boolean) -> Unit,
    onMapBenchmarkToOutline: (directionHint: String) -> Unit,
    onCheckDraftSimilarity: () -> Unit,
    onAnalyzeMarketTopics: (rankListText: String) -> Unit,
    onApplyTopicToBookIntent: (MarketTopicCard) -> Unit,
    onImportMetricsPaste: (pastedTable: String) -> Unit,
    onRunAiDataDiagnose: () -> Unit
) {
    val extra = LocalMoyeColors.current
    var subTab by remember { mutableIntStateOf(0) } // 0=存稿与平台, 1=对标拆书, 2=数据复盘, 3=榜单选题

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "存稿与平台",
                    "对标拆书",
                    "数据复盘",
                    "榜单选题"
                ).forEachIndexed { idx, label ->
                    FilterChip(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }
        }

        when (subTab) {
            0 -> {
                // 4a: Stockpile & Daily Streak Card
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
                                Text("存稿余量与日更追踪", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                                val daysLabel = String.format(Locale.US, "存稿够 %.1f 天", stockpile.stockpileDays)
                                SoftPill(
                                    text = daysLabel,
                                    containerColor = if (stockpile.lowStockpileWarning) extra.diffRemovedBg else extra.accentSoft,
                                    contentColor = if (stockpile.lowStockpileWarning) extra.diffRemovedText else extra.accent
                                )
                            }
                            Text(
                                "已定稿 ${stockpile.confirmedChapters} 章 · 已发布 ${stockpile.publishedChapters} 章 · 未发存稿 ${stockpile.unpublishedStockpile} 章 · 连续日更 ${stockpile.consecutivePublishDays} 天",
                                fontSize = 12.sp,
                                color = extra.mutedInk
                            )
                            if (stockpile.lowStockpileWarning) {
                                Text(
                                    "⚠️ 存稿不足 2 天（按每日 ${stockpile.dailyTargetChapters} 章计算），建议先攒稿再集中发章。",
                                    fontSize = 11.5.sp,
                                    color = extra.diffRemovedText
                                )
                            }

                            if (chapters.isEmpty()) {
                                Text("暂无已定稿章节，完章后可在此一键标记「已发布」。", fontSize = 12.sp, color = extra.mutedInk)
                            } else {
                                HorizontalDivider(color = extra.divider.copy(alpha = 0.6f))
                                Text("点击章节切换「已发布」状态：", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = extra.accent)
                                chapters.takeLast(12).asReversed().forEach { ch ->
                                    val isPub = publishedChapters.containsKey(ch.index)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleChapterPublished(ch.index, !isPub) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                if (isPub) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (isPub) extra.accent else extra.mutedInk,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text("第${ch.index + 1}章 ${ch.title}", fontSize = 12.sp, color = extra.ink)
                                        }
                                        SoftPill(if (isPub) "已发布" else "存稿中")
                                    }
                                }
                            }
                        }
                    }
                }

                // Editable Platform Mode Card (D8)
                item {
                    var modeName by remember(platformConfig) { mutableStateOf(platformConfig.modeName) }
                    var dailyChapters by remember(platformConfig) { mutableStateOf(platformConfig.dailyTargetChapters.toString()) }
                    var minWords by remember(platformConfig) { mutableStateOf(platformConfig.minChapterWords.toString()) }
                    var maxWords by remember(platformConfig) { mutableStateOf(platformConfig.maxChapterWords.toString()) }
                    var milestone by remember(platformConfig) { mutableStateOf(platformConfig.contractMilestoneWords.toString()) }
                    var pacingDirective by remember(platformConfig) { mutableStateOf(platformConfig.pacingDirective) }
                    var rulesMemo by remember(platformConfig) { mutableStateOf(platformConfig.rulesMemo) }

                    MoyeCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("平台模式与规则备忘（可自由编辑，自动注入写作规范）", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = modeName.contains("免费"),
                                    onClick = {
                                        modeName = "免费阅读快节奏"
                                        minWords = "1800"; maxWords = "2600"; dailyChapters = "2"; milestone = "30000"
                                        pacingDirective = "免费平台节奏：前3章必须立住金手指与核心冲突，每章结尾留明确钩子，每2~3章给一次小爽点或打脸回报。"
                                    },
                                    label = { Text("免费阅读平台模板", fontSize = 11.5.sp) }
                                )
                                FilterChip(
                                    selected = modeName.contains("付费"),
                                    onClick = {
                                        modeName = "付费订阅强铺垫"
                                        minWords = "2500"; maxWords = "3500"; dailyChapters = "2"; milestone = "100000"
                                        pacingDirective = "付费订阅节奏：人物动机与世界质感扎实，铺垫递进清晰，上架节点前蓄满大高潮与核心悬念。"
                                    },
                                    label = { Text("付费订阅平台模板", fontSize = 11.5.sp) }
                                )
                            }
                            MoyeTextField(value = modeName, onValueChange = { modeName = it }, label = "当前平台模式名称", singleLine = true)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MoyeTextField(
                                    value = dailyChapters,
                                    onValueChange = { dailyChapters = it.filter(Char::isDigit).take(2) },
                                    label = "日更章数目标",
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                MoyeTextField(
                                    value = milestone,
                                    onValueChange = { milestone = it.filter(Char::isDigit).take(7) },
                                    label = "签约/考核字数节点",
                                    singleLine = true,
                                    modifier = Modifier.weight(1.3f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MoyeTextField(
                                    value = minWords,
                                    onValueChange = { minWords = it.filter(Char::isDigit).take(5) },
                                    label = "单章最低字数",
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                MoyeTextField(
                                    value = maxWords,
                                    onValueChange = { maxWords = it.filter(Char::isDigit).take(5) },
                                    label = "单章上限字数",
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            MoyeTextField(
                                value = pacingDirective,
                                onValueChange = { pacingDirective = it },
                                label = "平台节奏写作指令（自动挂载到续写与导演模式）",
                                minLines = 2,
                                maxLines = 3
                            )
                            MoyeTextField(
                                value = rulesMemo,
                                onValueChange = { rulesMemo = it },
                                label = "平台作者后台规则备忘（可粘贴官方新规）",
                                placeholder = "例：2万字申请签约，首秀期间保持每日4000字以上不断更",
                                minLines = 2,
                                maxLines = 4
                            )
                            Button(
                                onClick = {
                                    onSavePlatformConfig(
                                        platformConfig.copy(
                                            modeName = modeName.trim().ifEmpty { "自定义平台模式" },
                                            dailyTargetChapters = (dailyChapters.toIntOrNull() ?: 2).coerceIn(1, 20),
                                            minChapterWords = (minWords.toIntOrNull() ?: 1800).coerceIn(500, 10000),
                                            maxChapterWords = (maxWords.toIntOrNull() ?: 2600).coerceIn(800, 20000),
                                            contractMilestoneWords = (milestone.toIntOrNull() ?: 30000).coerceIn(1000, 1000000),
                                            pacingDirective = pacingDirective.trim(),
                                            rulesMemo = rulesMemo.trim()
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("保存平台参数")
                            }
                        }
                    }
                }
            }

            1 -> {
                // 4b: Benchmark Book Deconstruction & Rhythm Mapping
                item {
                    var bookLabel by remember(benchmarkSummary.bookLabel) { mutableStateOf(benchmarkSummary.bookLabel) }
                    var sampleText by remember { mutableStateOf("") }
                    var retainSource by remember { mutableStateOf(false) }
                    var mapDirection by remember { mutableStateOf("") }

                    MoyeCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("对标爆款拆结构（只借节奏，绝不抄句）", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                            Text(
                                "粘贴同题材爆款前 5~30 章正文（或章节标题+每章剧情梗概），AI 拆出节奏表后默认自动删除原文。",
                                fontSize = 11.5.sp,
                                color = extra.mutedInk
                            )
                            MoyeTextField(value = bookLabel, onValueChange = { bookLabel = it }, label = "对标书代号/书名", placeholder = "例：某榜一都市异能前10章", singleLine = true)
                            MoyeTextField(
                                value = sampleText,
                                onValueChange = { sampleText = it },
                                label = "粘贴对标样章正文或章纲（建议 3000~15000 字）",
                                minLines = 4,
                                maxLines = 8
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("保留原文用于本地防撞句检测（默认关，拆完即删）", fontSize = 11.5.sp, color = extra.mutedInk, modifier = Modifier.weight(1f))
                                Switch(checked = retainSource, onCheckedChange = { retainSource = it })
                            }
                            Button(
                                onClick = {
                                    if (sampleText.isNotBlank()) {
                                        onAnalyzeBenchmark(bookLabel.trim().ifEmpty { "对标书" }, sampleText, retainSource)
                                        if (!retainSource) sampleText = ""
                                    }
                                },
                                enabled = sampleText.isNotBlank() && !benchmarkLoading,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                if (benchmarkLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = extra.paperBg)
                                    Spacer(Modifier.width(6.dp))
                                    Text("正在拆解节奏结构…")
                                } else {
                                    Icon(Icons.Rounded.Analytics, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("拆解节奏时间轴")
                                }
                            }
                            if (!benchmarkError.isNullOrBlank()) {
                                Text(benchmarkError, fontSize = 12.sp, color = extra.diffRemovedText)
                            }

                            if (benchmarkSummary.rows.isNotEmpty()) {
                                HorizontalDivider(color = extra.divider.copy(alpha = 0.6f))
                                Text(benchmarkSummary.summaryStats, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = extra.accent)
                                benchmarkSummary.rows.take(15).forEach { r ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = extra.paperBg,
                                        border = BorderStroke(0.6.dp, extra.divider)
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("第${r.chapter}章 · [${r.function}] · 张力 ${r.tension}/5", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = extra.ink)
                                            if (r.beats.isNotEmpty()) Text("节拍：${r.beats.joinToString(" → ")}", fontSize = 11.sp, color = extra.mutedInk)
                                            if (r.hook.isNotBlank()) Text("钩子：${r.hook}", fontSize = 11.sp, color = extra.accent)
                                        }
                                    }
                                }

                                MoyeTextField(
                                    value = mapDirection,
                                    onValueChange = { mapDirection = it },
                                    label = "映射到本书的补充要求（可选）",
                                    placeholder = "例：主角金手指改为听见遗物遗言，开局在夜班停尸间",
                                    singleLine = true
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onMapBenchmarkToOutline(mapDirection.trim()) },
                                        enabled = !benchmarkLoading,
                                        modifier = Modifier.weight(1.3f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("映射为我的细纲", fontSize = 12.sp)
                                    }
                                    if (benchmarkSummary.sourceTextRetained) {
                                        OutlinedButton(
                                            onClick = onCheckDraftSimilarity,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.Shield, null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("8字防撞句", fontSize = 12.sp)
                                        }
                                    }
                                }
                                ngramOverlapRatio?.let { ratio ->
                                    val pct = String.format(Locale.US, "%.2f%%", ratio * 100.0)
                                    val high = ratio > 0.03
                                    Text(
                                        text = if (high) "⚠️ 当前草稿与对标原文 8 字重合度为 $pct（超过 3% 警戒线），建议改写句式！" else "✅ 本地防撞句通过：8 字重合度仅 $pct（安全原创）。",
                                        fontSize = 11.5.sp,
                                        color = if (high) extra.diffRemovedText else extra.accent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // 4c: Real Reader Metrics & Retention Diagnostics
                item {
                    var pastedData by remember { mutableStateOf("") }
                    MoyeCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("真实后台数据复盘与流失诊断", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                            Text(
                                "从作家后台复制各章数据粘贴进来（每行：章号 阅读人数 读完率% 追读 评论，支持空格/Tab/逗号分隔）：",
                                fontSize = 11.5.sp,
                                color = extra.mutedInk
                            )
                            MoyeTextField(
                                value = pastedData,
                                onValueChange = { pastedData = it },
                                label = "粘贴后台章节数据表格",
                                placeholder = "1\t10000\t72%\t1200\t45\n2\t8900\t68%\t1100\t30\n3\t6200\t42%\t950\t10",
                                minLines = 4,
                                maxLines = 7
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (pastedData.isNotBlank()) {
                                            onImportMetricsPaste(pastedData)
                                            pastedData = ""
                                        }
                                    },
                                    enabled = pastedData.isNotBlank(),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("录入并画留存曲线", fontSize = 12.sp)
                                }
                                if (metricsRows.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = onRunAiDataDiagnose,
                                        enabled = !dataDiagnoseLoading,
                                        modifier = Modifier.weight(1.2f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.TrendingUp, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (dataDiagnoseLoading) "诊断中…" else "AI 诊断流失原因", fontSize = 12.sp)
                                    }
                                }
                            }

                            if (metricsRows.isEmpty()) {
                                EmptyPlaceholder("暂未录入后台数据", "发书后把后台前几章的阅读与读完率贴进来，即可自动标出流失断层。")
                            } else {
                                HorizontalDivider(color = extra.divider.copy(alpha = 0.6f))
                                Text(retentionDiagnosis.summaryText, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = extra.accent)

                                // Compact visual bar chart for chapter retention curve
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    retentionDiagnosis.points.take(20).forEach { (chNum, ratio) ->
                                        val isDrop = chNum in retentionDiagnosis.dropOffChapters
                                        val isLowComp = chNum in retentionDiagnosis.lowCompletionChapters
                                        val pct = (ratio * 100.0).toInt().coerceIn(0, 100)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("第${chNum}章", fontSize = 11.sp, color = extra.mutedInk, modifier = Modifier.width(46.dp))
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(10.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(extra.subtleSurface)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth((ratio.toFloat()).coerceIn(0.03f, 1f))
                                                        .height(10.dp)
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(if (isDrop || isLowComp) extra.diffRemovedText else extra.accent)
                                                )
                                            }
                                            Text(
                                                text = "$pct%" + if (isDrop) " 流失" else if (isLowComp) " 读完低" else "",
                                                fontSize = 11.sp,
                                                color = if (isDrop || isLowComp) extra.diffRemovedText else extra.ink,
                                                modifier = Modifier.width(68.dp)
                                            )
                                        }
                                    }
                                }

                                if (!dataDiagnoseReport.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = extra.paperBg,
                                        border = BorderStroke(0.8.dp, extra.accent.copy(alpha = 0.35f))
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("AI 运营诊断与后续改稿建议", style = MaterialTheme.typography.labelLarge, color = extra.accent)
                                            Text(dataDiagnoseReport, fontSize = 12.sp, color = extra.ink)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // 4d: Market Ranking Topic Analysis
                item {
                    var rankText by remember { mutableStateOf("") }
                    MoyeCard {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("榜单热书选题归纳", style = MaterialTheme.typography.titleSmall, color = extra.ink)
                            Text(
                                "从目标平台新书榜/飙升榜复制 5~15 本热书的书名和简介粘贴进来，AI 帮你提炼高转化卖点组合与差异化空白点。",
                                fontSize = 11.5.sp,
                                color = extra.mutedInk
                            )
                            MoyeTextField(
                                value = rankText,
                                onValueChange = { rankText = it },
                                label = "粘贴榜单书名 + 简介",
                                minLines = 4,
                                maxLines = 8
                            )
                            Button(
                                onClick = { if (rankText.isNotBlank()) onAnalyzeMarketTopics(rankText) },
                                enabled = rankText.isNotBlank() && !marketLoading,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (marketLoading) "正在提炼选题方向…" else "归纳 3~5 个差异化选题卡")
                            }
                            if (!marketError.isNullOrBlank()) {
                                Text(marketError, fontSize = 12.sp, color = extra.diffRemovedText)
                            }
                            marketTopics.forEach { card ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = extra.paperBg,
                                    border = BorderStroke(0.8.dp, extra.divider)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            SoftPill(card.genre)
                                            Text("参考：${card.benchmarkTitle}", fontSize = 11.sp, color = extra.mutedInk)
                                        }
                                        Text(card.pitch, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = extra.ink)
                                        Text("⚠️ 避坑：${card.risk}", fontSize = 11.sp, color = extra.brass)
                                        OutlinedButton(
                                            onClick = { onApplyTopicToBookIntent(card) },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("填入本书核心卖点", fontSize = 11.5.sp)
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
