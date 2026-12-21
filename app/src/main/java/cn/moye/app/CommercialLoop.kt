package cn.moye.app

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.sqrt

/* ---------- 4a: Platform Mode (Editable, D8) & Stockpile / Daily Streak ---------- */

@Immutable
data class PlatformConfig(
    val modeName: String = "免费阅读快节奏",
    val minChapterWords: Int = 1800,
    val maxChapterWords: Int = 2600,
    val dailyTargetChapters: Int = 2,
    val contractMilestoneWords: Int = 30_000,
    val pacingDirective: String = "免费平台节奏：前3章必须立住金手指与核心冲突，每章结尾留明确钩子，每2~3章给一次小爽点或打脸回报。",
    val rulesMemo: String = ""
)

@Immutable
data class StockpileStats(
    val confirmedChapters: Int = 0,
    val publishedChapters: Int = 0,
    val unpublishedStockpile: Int = 0,
    val dailyTargetChapters: Int = 2,
    val stockpileDays: Double = 0.0,
    val consecutivePublishDays: Int = 0,
    val lowStockpileWarning: Boolean = false
)

object StockpileCalculator {
    fun calculate(
        confirmedChapterCount: Int,
        publishedChapterDates: Map<Int, Long>,
        dailyTargetChapters: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): StockpileStats {
        val safeTarget = dailyTargetChapters.coerceIn(1, 20)
        val publishedCount = publishedChapterDates.keys.count { it in 0 until confirmedChapterCount }
        val stockpile = (confirmedChapterCount - publishedCount).coerceAtLeast(0)
        val days = stockpile.toDouble() / safeTarget.toDouble()

        val publishDates = publishedChapterDates.values
            .filter { it > 0L }
            .map { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
            .toSet()

        var streak = 0
        var cursor = if (today in publishDates) today else today.minusDays(1)
        while (cursor in publishDates) {
            streak++
            cursor = cursor.minusDays(1)
        }

        return StockpileStats(
            confirmedChapters = confirmedChapterCount,
            publishedChapters = publishedCount,
            unpublishedStockpile = stockpile,
            dailyTargetChapters = safeTarget,
            stockpileDays = days,
            consecutivePublishDays = streak,
            lowStockpileWarning = confirmedChapterCount > 0 && days < 2.0
        )
    }
}

/* ---------- 4b: Benchmark Structure Deconstruction & 8-Gram Similarity Check ---------- */

@Immutable
data class BenchmarkBeatRow(
    val chapter: Int,
    val words: Int,
    val function: String, // 铺垫 | 冲突 | 打脸 | 升级 | 获得 | 悬念 | 感情 | 过渡
    val beats: List<String>,
    val hook: String,
    val payoff: String,
    val tension: Int
)

@Immutable
data class BenchmarkRhythmSummary(
    val bookLabel: String = "",
    val rows: List<BenchmarkBeatRow> = emptyList(),
    val summaryStats: String = "",
    val sourceTextRetained: Boolean = false
)

object BenchmarkAnalyzer {

    fun parseBeatsJson(validatedJson: JSONObject?, rawFallback: String): List<BenchmarkBeatRow> {
        val obj = validatedJson ?: try {
            JSONObject(JsonShape.stripCodeFence(rawFallback))
        } catch (_: Exception) {
            null
        } ?: return emptyList()

        val arr = obj.optJSONArray("chapters") ?: obj.optJSONArray("beats") ?: return emptyList()
        val out = mutableListOf<BenchmarkBeatRow>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val ch = item.optInt("chapter", i + 1)
            val fn = item.optString("function").trim().ifEmpty { "推进" }
            val beatsArr = item.optJSONArray("beats") ?: JSONArray()
            val beats = (0 until beatsArr.length()).mapNotNull { beatsArr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
            out += BenchmarkBeatRow(
                chapter = ch,
                words = item.optInt("words", 2000),
                function = fn,
                beats = beats,
                hook = item.optString("hook").trim(),
                payoff = item.optString("payoff").trim(),
                tension = item.optInt("tension", 3).coerceIn(1, 5)
            )
        }
        return out.sortedBy { it.chapter }
    }

    fun summarizeRhythm(rows: List<BenchmarkBeatRow>): String {
        if (rows.isEmpty()) return "暂无节奏数据"
        val total = rows.size
        val firstConflict = rows.firstOrNull { it.function.contains("冲突") }?.chapter
        val firstGain = rows.firstOrNull { it.function.contains("获得") || it.function.contains("升级") }?.chapter
        val payoffCount = rows.count { it.function.contains("打脸") || it.payoff.isNotBlank() }
        val hookCount = rows.count { it.hook.isNotBlank() }
        val avgTension = rows.map { it.tension }.average()

        return buildString {
            append("共拆解 $total 章")
            if (firstConflict != null) append(" · 第${firstConflict}章出核心冲突")
            if (firstGain != null) append(" · 第${firstGain}章获关键机缘/升级")
            if (payoffCount > 0) {
                val freq = total.toDouble() / payoffCount.toDouble()
                append(String.format(java.util.Locale.US, " · 平均每 %.1f 章一次爽点回报", freq))
            }
            append(" · 章末钩子覆盖 $hookCount/$total 章")
            append(String.format(java.util.Locale.US, " · 平均张力 %.1f/5", avgTension))
        }
    }

    /**
     * Local character n-gram overlap check (D7 copyright boundary protection).
     * Returns overlap ratio in [0.0, 1.0]. Default alert threshold: 0.03 (3%).
     */
    fun computeNgramOverlap(candidateText: String, referenceText: String, n: Int = 8): Double {
        val cleanCand = candidateText.replace(Regex("\\s+"), "")
        val cleanRef = referenceText.replace(Regex("\\s+"), "")
        if (cleanCand.length < n || cleanRef.length < n) return 0.0

        val refGrams = HashSet<String>((cleanRef.length - n + 1).coerceAtLeast(16))
        for (i in 0..(cleanRef.length - n)) {
            refGrams.add(cleanRef.substring(i, i + n))
        }
        if (refGrams.isEmpty()) return 0.0

        val totalCandGrams = cleanCand.length - n + 1
        var hits = 0
        for (i in 0 until totalCandGrams) {
            if (cleanCand.substring(i, i + n) in refGrams) {
                hits++
            }
        }
        return hits.toDouble() / totalCandGrams.toDouble()
    }
}

/* ---------- 4c: Real Reader Metrics Paste Parser & Retention Diagnostics ---------- */

@Immutable
data class ChapterMetricRow(
    val chapterIndex: Int, // 1-based chapter number
    val readers: Int,
    val completionRate: Double? = null, // 0..100 (%)
    val favorites: Int? = null,
    val comments: Int? = null
)

@Immutable
data class RetentionDiagnosis(
    val points: List<Pair<Int, Double>> = emptyList(), // chapterNumber -> retentionRatio (0..1)
    val dropOffChapters: List<Int> = emptyList(),
    val lowCompletionChapters: List<Int> = emptyList(),
    val summaryText: String = ""
)

object RetentionAnalyzer {

    /**
     * Parses tab-separated or comma-separated metrics pasted from author backend spreadsheets.
     * Supports optional header row. Columns: Chapter, Readers, [CompletionRate%], [Favorites], [Comments].
     */
    fun parsePastedMetrics(raw: String): List<ChapterMetricRow> {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()
        val out = mutableListOf<ChapterMetricRow>()
        var autoChapter = 1

        for (line in lines) {
            val cols = line.split('\t', ',', '，', '|').map { it.trim() }.filter { it.isNotEmpty() }
            if (cols.isEmpty()) continue
            val firstDigits = cols[0].replace(Regex("[^0-9]"), "").toIntOrNull()
            val secondDigits = cols.getOrNull(1)?.replace(Regex("[^0-9.]"), "")?.toDoubleOrNull()
            // Skip header rows like "章节\t阅读人数\t读完率"
            if (firstDigits == null && secondDigits == null) continue

            val chapterNum: Int
            val readerVal: Int
            val offset: Int
            if (firstDigits != null && secondDigits != null && cols.size >= 2) {
                chapterNum = firstDigits.coerceAtLeast(1)
                readerVal = secondDigits.toInt().coerceAtLeast(0)
                offset = 2
            } else if (firstDigits != null && cols.size == 1) {
                chapterNum = autoChapter
                readerVal = firstDigits.coerceAtLeast(0)
                offset = 1
            } else {
                continue
            }
            autoChapter = chapterNum + 1

            val comp = cols.getOrNull(offset)?.removeSuffix("%")?.trim()?.toDoubleOrNull()
            val fav = cols.getOrNull(offset + 1)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()
            val com = cols.getOrNull(offset + 2)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()
            out += ChapterMetricRow(
                chapterIndex = chapterNum,
                readers = readerVal,
                completionRate = comp,
                favorites = fav,
                comments = com
            )
        }
        return out.distinctBy { it.chapterIndex }.sortedBy { it.chapterIndex }
    }

    fun analyze(rows: List<ChapterMetricRow>, dropThreshold: Double = 0.15): RetentionDiagnosis {
        if (rows.isEmpty()) return RetentionDiagnosis()
        val sorted = rows.sortedBy { it.chapterIndex }
        val baseReaders = sorted.first().readers.coerceAtLeast(1).toDouble()
        val points = sorted.map { it.chapterIndex to (it.readers.toDouble() / baseReaders).coerceIn(0.0, 2.0) }

        val dropOffs = mutableListOf<Int>()
        for (i in 1 until sorted.size) {
            val windowStart = (i - 3).coerceAtLeast(0)
            val prevAvg = sorted.subList(windowStart, i).map { it.readers.toDouble() }.average()
            if (prevAvg > 0.0) {
                val drop = (prevAvg - sorted[i].readers.toDouble()) / prevAvg
                if (drop > dropThreshold) {
                    dropOffs += sorted[i].chapterIndex
                }
            }
        }

        val compRows = sorted.mapNotNull { r -> r.completionRate?.let { r.chapterIndex to it } }
        val lowComp = mutableListOf<Int>()
        if (compRows.size >= 3) {
            val mean = compRows.map { it.second }.average()
            val variance = compRows.map { (it.second - mean) * (it.second - mean) }.average()
            val std = sqrt(variance)
            if (std > 0.0) {
                for ((ch, rate) in compRows) {
                    if (rate < mean - std) lowComp += ch
                }
            }
        }

        val latestRetention = (points.last().second * 100.0).toInt()
        val summary = buildString {
            append("共录入 ${sorted.size} 章数据，最新相对首章留存约 $latestRetention%")
            if (dropOffs.isNotEmpty()) append("；明显流失章节：第 ${dropOffs.joinToString("、")} 章")
            if (lowComp.isNotEmpty()) append("；读完率偏低：第 ${lowComp.joinToString("、")} 章")
            if (dropOffs.isEmpty() && lowComp.isEmpty()) append("；整体留存曲线平稳，无陡降断层")
        }

        return RetentionDiagnosis(
            points = points,
            dropOffChapters = dropOffs,
            lowCompletionChapters = lowComp,
            summaryText = summary
        )
    }
}

/* ---------- 4d: Market Topic Cards & Model Adoption Stats (D9) ---------- */

@Immutable
data class MarketTopicCard(
    val genre: String,
    val pitch: String,
    val benchmarkTitle: String,
    val risk: String
)

object MarketTopicParser {
    fun parse(validatedJson: JSONObject?, rawFallback: String): List<MarketTopicCard> {
        val obj = validatedJson ?: try {
            JSONObject(JsonShape.stripCodeFence(rawFallback))
        } catch (_: Exception) {
            null
        } ?: return emptyList()

        val arr = obj.optJSONArray("topics") ?: obj.optJSONArray("cards") ?: return emptyList()
        val out = mutableListOf<MarketTopicCard>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val genre = item.optString("genre").trim()
            val pitch = item.optString("pitch").trim()
            if (genre.isEmpty() || pitch.isEmpty()) continue
            out += MarketTopicCard(
                genre = genre,
                pitch = pitch,
                benchmarkTitle = item.optString("benchmark").trim().ifEmpty { "近期榜单热书" },
                risk = item.optString("risk").trim().ifEmpty { "注意避免开篇套路同质化" }
            )
        }
        return out.take(5)
    }
}

@Immutable
data class ModelOutcomeRow(
    val taskId: String,
    val model: String,
    val adopted: Boolean,
    val editRatio: Double
)

@Immutable
data class ModelAdoptionSuggestion(
    val taskId: String,
    val currentModel: String,
    val betterModel: String,
    val currentRatePercent: Int,
    val betterRatePercent: Int,
    val sampleCount: Int,
    val message: String
)

object AdoptionAdvisor {
    const val MIN_SAMPLES = 20

    fun evaluate(
        rows: List<ModelOutcomeRow>,
        currentPreferredByTask: Map<String, String> = emptyMap()
    ): List<ModelAdoptionSuggestion> {
        if (rows.isEmpty()) return emptyList()
        val byTask = rows.groupBy { it.taskId }
        val suggestions = mutableListOf<ModelAdoptionSuggestion>()

        for ((taskId, taskRows) in byTask) {
            val byModel = taskRows.groupBy { it.model }
                .filterValues { it.size >= MIN_SAMPLES }
            if (byModel.size < 2) continue

            val ranked = byModel.map { (model, list) ->
                val rate = list.count { it.adopted }.toDouble() / list.size.toDouble()
                Triple(model, rate, list.size)
            }.sortedByDescending { it.second }

            val best = ranked.first()
            val currentPref = currentPreferredByTask[taskId]?.trim().orEmpty()
            // Do not keep prompting if the best-performing model is already the active primary choice!
            if (currentPref.isNotEmpty() && currentPref.equals(best.first, ignoreCase = true)) {
                continue
            }
            val baseline = if (currentPref.isNotEmpty()) {
                ranked.firstOrNull { it.first.equals(currentPref, ignoreCase = true) } ?: ranked.last()
            } else {
                ranked.last()
            }
            if (best.second - baseline.second >= 0.15) {
                val bestPct = (best.second * 100.0).toInt()
                val worstPct = (baseline.second * 100.0).toInt()
                val taskLabel = when (taskId) {
                    "chapter.continue" -> "续写"
                    "director.write" -> "导演起草"
                    "text.polish" -> "局部润色"
                    else -> taskId
                }
                suggestions += ModelAdoptionSuggestion(
                    taskId = taskId,
                    currentModel = baseline.first,
                    betterModel = best.first,
                    currentRatePercent = worstPct,
                    betterRatePercent = bestPct,
                    sampleCount = best.third + baseline.third,
                    message = "$taskLabel：${best.first} 采纳率 $bestPct%，明显高于 ${baseline.first}（$worstPct%），建议将 ${best.first} 设为首选"
                )
            }
        }
        return suggestions
    }
}
