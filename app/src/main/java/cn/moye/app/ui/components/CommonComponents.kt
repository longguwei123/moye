package cn.moye.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.ModelConfig
import cn.moye.app.ModelPresets
import cn.moye.app.ui.theme.LocalMoyeColors
import java.util.Locale

/**
 * Tactile rice-paper card: replaces harsh Material 3 circular gray ripple with
 * restrained physical press micro-scale (0.985f) and gentle surface tone shift.
 */
@Composable
fun MoyeCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val extra = LocalMoyeColors.current
    val elevation = if (extra.isDark) 0.dp else 0.8.dp
    val shape = RoundedCornerShape(18.dp)
    val border = BorderStroke(0.7.dp, extra.divider.copy(alpha = 0.85f))

    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) 0.985f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "moyeCardScale"
        )
        val containerColor by animateColorAsState(
            targetValue = if (pressed) {
                if (extra.isDark) extra.subtleSurface else extra.paperBg
            } else {
                extra.cardBg
            },
            animationSpec = tween(durationMillis = 120),
            label = "moyeCardBg"
        )

        Surface(
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                ),
            shape = shape,
            color = containerColor,
            shadowElevation = elevation,
            border = border,
            content = content
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = extra.cardBg,
            shadowElevation = elevation,
            border = border,
            content = content
        )
    }
}

/**
 * Collapsible card where ONLY the header row responds to toggle clicks, eliminating
 * accidental collapses and Material ripple artifacts during height animation.
 */
@Composable
fun MoyeExpandableCard(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    badge: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val extra = LocalMoyeColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val headerBg by animateColorAsState(
        targetValue = if (pressed) extra.subtleSurface.copy(alpha = 0.5f) else Color.Transparent,
        animationSpec = tween(durationMillis = 110),
        label = "expandableHeaderBg"
    )
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "expandableArrow"
    )

    MoyeCard(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onToggle
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = extra.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (badge != null) badge()
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = extra.mutedInk,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = extra.mutedInk,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(arrowRotation)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(190)) + fadeOut(tween(140))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 15.dp)
                ) {
                    HorizontalDivider(color = extra.divider.copy(alpha = 0.7f))
                    Spacer(Modifier.height(12.dp))
                    content()
                }
            }
        }
    }
}

/**
 * Soft rice-paper embedded text field replacing harsh Material OutlinedTextField boxes.
 */
@Composable
fun MoyeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    placeholder: String = "",
    helperText: String = "",
    maxChars: Int? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    enabled: Boolean = true,
    useSerif: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val extra = LocalMoyeColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> extra.divider.copy(alpha = 0.35f)
            focused -> extra.accent.copy(alpha = 0.65f)
            else -> extra.divider.copy(alpha = 0.55f)
        },
        animationSpec = tween(durationMillis = 150),
        label = "moyeFieldBorder"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> extra.subtleSurface.copy(alpha = 0.35f)
            focused -> if (extra.isDark) extra.subtleSurface else extra.paperBg
            else -> if (extra.isDark) extra.subtleSurface.copy(alpha = 0.65f) else extra.paperBg.copy(alpha = 0.85f)
        },
        animationSpec = tween(durationMillis = 150),
        label = "moyeFieldBg"
    )

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (label.isNotBlank() || maxChars != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (label.isNotBlank()) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (focused) extra.accent else extra.mutedInk
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                if (maxChars != null) {
                    Text(
                        text = "${value.length}/$maxChars",
                        fontSize = 11.sp,
                        color = if (value.length > maxChars) extra.diffRemovedText else extra.mutedInk.copy(alpha = 0.8f)
                    )
                }
            }
        }

        val shape = RoundedCornerShape(13.dp)
        val minHeightDp = if (singleLine) 46.dp else (24 * minLines.coerceAtLeast(1) + 22).dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minHeightDp)
                .clip(shape)
                .background(bgColor)
                .border(
                    width = if (focused) 1.15.dp else 0.75.dp,
                    color = borderColor,
                    shape = shape
                )
                .padding(
                    start = if (leadingIcon != null) 10.dp else 13.dp,
                    end = if (trailingIcon != null) 6.dp else 13.dp,
                    top = if (singleLine) 10.dp else 11.dp,
                    bottom = if (singleLine) 10.dp else 11.dp
                ),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top
        ) {
            if (leadingIcon != null) {
                Box(modifier = Modifier.padding(end = 8.dp)) {
                    leadingIcon()
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                BasicTextField(
                    value = value,
                    onValueChange = { next ->
                        onValueChange(if (maxChars != null) next.take(maxChars) else next)
                    },
                    enabled = enabled,
                    singleLine = singleLine,
                    minLines = minLines,
                    maxLines = maxLines,
                    interactionSource = interactionSource,
                    visualTransformation = visualTransformation,
                    keyboardOptions = keyboardOptions,
                    textStyle = TextStyle(
                        color = if (enabled) extra.ink else extra.mutedInk,
                        fontSize = 14.5.sp,
                        lineHeight = 22.sp,
                        fontFamily = if (useSerif) FontFamily.Serif else FontFamily.SansSerif
                    ),
                    cursorBrush = SolidColor(extra.accent),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        if (value.isEmpty() && placeholder.isNotEmpty()) {
                            Text(
                                text = placeholder,
                                color = extra.mutedInk.copy(alpha = 0.58f),
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                maxLines = if (singleLine) 1 else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                )
            }
            if (trailingIcon != null) {
                Box(modifier = Modifier.padding(start = 4.dp)) {
                    trailingIcon()
                }
            }
        }

        if (helperText.isNotBlank()) {
            Text(
                text = helperText,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = extra.mutedInk
            )
        }
    }
}

/**
 * Scroll-aware hairline divider & soft paper veil below TopAppBar so scrolled cards
 * transition smoothly instead of looking harshly chopped off.
 */
@Composable
fun MoyeTopBarDivider(
    scrolled: Boolean,
    modifier: Modifier = Modifier
) {
    val extra = LocalMoyeColors.current
    val alpha by animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "topBarDividerAlpha"
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.8.dp)
                .alpha(alpha)
                .background(extra.divider)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .alpha(alpha * 0.7f)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            extra.paperBg.copy(alpha = 0.9f),
                            Color.Transparent
                        )
                    )
                )
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    trailing: (@Composable () -> Unit)? = null
) {
    val extra = LocalMoyeColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = extra.ink
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.mutedInk
                )
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun SoftPill(
    text: String,
    containerColor: Color = LocalMoyeColors.current.accentSoft,
    contentColor: Color = LocalMoyeColors.current.accent,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis
) {
    Text(
        text = text,
        color = contentColor,
        style = MaterialTheme.typography.labelMedium,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 3.5.dp)
    )
}

@Composable
fun DailyProgressRing(
    todayWords: Int,
    goalWords: Int,
    modifier: Modifier = Modifier,
    size: Dp = 62.dp
) {
    val extra = LocalMoyeColors.current
    val ratio = (todayWords.toFloat() / goalWords.coerceAtLeast(1)).coerceIn(0f, 1f)
    val pct = (ratio * 100).toInt()
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = Stroke(width = 5.5.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = extra.divider,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = if (ratio >= 1f) extra.brass else extra.accent,
                startAngle = -90f,
                sweepAngle = 360f * ratio,
                useCenter = false,
                style = stroke
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$pct%",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (ratio >= 1f) extra.brass else extra.accent,
                fontFamily = FontFamily.Serif
            )
            Text(
                text = "日更",
                fontSize = 9.sp,
                color = extra.mutedInk
            )
        }
    }
}

/**
 * 14-day Pine-Ink writing contribution strip ("近两周笔耕墨迹"):
 * Every day you write stains a rice-paper tile deeper jade/pine ink.
 */
@Composable
fun InkHeatmapStrip(
    dailyHistory: List<Pair<String, Int>>,
    dailyGoal: Int,
    modifier: Modifier = Modifier
) {
    val extra = LocalMoyeColors.current
    val history = if (dailyHistory.isEmpty()) {
        List(14) { "" to 0 }
    } else {
        dailyHistory.takeLast(14)
    }
    val activeDays = history.count { it.second > 0 }
    val safeGoal = dailyGoal.coerceAtLeast(500)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "近 14 日笔耕墨迹",
                fontSize = 11.sp,
                color = extra.mutedInk
            )
            Text(
                text = if (activeDays > 0) "动笔 $activeDays 天" else "今日落笔点亮第一格",
                fontSize = 11.sp,
                color = if (activeDays > 0) extra.accent else extra.mutedInk
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            history.forEachIndexed { idx, (_, words) ->
                val levelColor = when {
                    words <= 0 -> extra.subtleSurface
                    words < safeGoal * 0.35 -> extra.accent.copy(alpha = 0.28f)
                    words < safeGoal * 0.85 -> extra.accent.copy(alpha = 0.56f)
                    words < safeGoal * 1.3 -> extra.accent.copy(alpha = 0.85f)
                    else -> extra.accent
                }
                val isToday = idx == history.lastIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(3.5.dp))
                        .background(levelColor)
                ) {
                    if (isToday && words == 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(3.5.dp)
                                .clip(CircleShape)
                                .background(extra.mutedInk.copy(alpha = 0.45f))
                        )
                    }
                }
            }
        }
    }
}

/**
 * 30-second Inline Quick AI Model Setup BottomSheet so writers never get bounced out of their flow!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAiSetupSheet(
    initialConfig: ModelConfig,
    testing: Boolean,
    testStatus: String?,
    onDismiss: () -> Unit,
    onTestConnection: (ModelConfig) -> Unit,
    onSave: (ModelConfig) -> Unit,
    onOpenFullSettings: () -> Unit
) {
    val extra = LocalMoyeColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

    var url by remember { mutableStateOf(initialConfig.url.ifBlank { ModelPresets.ALL[0].baseUrl }) }
    var apiKey by remember { mutableStateOf(initialConfig.apiKey) }
    var model by remember { mutableStateOf(initialConfig.model.ifBlank { ModelPresets.ALL[0].defaultModel }) }
    var showKey by remember { mutableStateOf(false) }

    val selectedPreset = remember(url) {
        ModelPresets.ALL.firstOrNull { it.id != "custom" && url.startsWith(it.baseUrl) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("30 秒接入 AI 共创模型", style = MaterialTheme.typography.headlineSmall, color = extra.ink)
                    Text("选一家服务商，粘贴 Key 即可在原地续写、拆场与精修", style = MaterialTheme.typography.bodySmall, color = extra.mutedInk)
                }
                TextButton(onClick = { onDismiss(); onOpenFullSettings() }) {
                    Text("高级设置 →", fontSize = 12.sp)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ModelPresets.ALL, key = { it.id }) { preset ->
                    FilterChip(
                        selected = selectedPreset?.id == preset.id,
                        onClick = {
                            if (preset.id != "custom") {
                                url = preset.baseUrl
                                model = preset.defaultModel
                            } else {
                                url = "https://"
                                model = ""
                            }
                        },
                        label = { Text(preset.name) }
                    )
                }
            }

            selectedPreset?.let { preset ->
                Text(preset.note, fontSize = 11.sp, color = extra.accent)
                if (preset.suggestedModels.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(preset.suggestedModels) { m ->
                            FilterChip(
                                selected = model == m,
                                onClick = { model = m },
                                label = { Text(m, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            }

            MoyeTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = "API Key（密钥仅硬件加密存本机）",
                placeholder = "粘贴 sk-...（支持点右侧一键粘贴）",
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                leadingIcon = { Icon(Icons.Rounded.Key, null, tint = extra.mutedInk, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let { pasted ->
                                    apiKey = pasted
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "粘贴", tint = extra.mutedInk, modifier = Modifier.size(17.dp))
                        }
                        IconButton(
                            onClick = { showKey = !showKey },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showKey) "隐藏密钥" else "显示密钥",
                                tint = extra.mutedInk,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            )

            if (selectedPreset == null || selectedPreset.id == "custom" || selectedPreset.id == "volcengine") {
                MoyeTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = "HTTPS 接口地址",
                    placeholder = "https://api.example.com/v1",
                    singleLine = true
                )
                MoyeTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = "模型名称 / Endpoint ID",
                    placeholder = "例如：deepseek-chat",
                    singleLine = true
                )
            }

            if (!testStatus.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (testStatus.startsWith("连接成功")) extra.accentSoft else extra.paperBg
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (testing) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = testStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (testStatus.startsWith("连接失败")) extra.diffRemovedText else extra.ink
                        )
                    }
                }
            }

            val draft = ModelConfig(
                url = url.trim(),
                apiKey = apiKey.trim(),
                model = model.trim(),
                outputLimit = initialConfig.outputLimit.coerceIn(256, 16000)
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onTestConnection(draft) },
                    enabled = !testing && apiKey.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Text("测试连通")
                }
                Button(
                    onClick = {
                        onSave(draft)
                        onDismiss()
                    },
                    enabled = url.trim().startsWith("https://") && model.isNotBlank() && apiKey.isNotBlank(),
                    modifier = Modifier.weight(1.45f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Text("保存并立即使用")
                }
            }
        }
    }
}

@Composable
fun PulsingInkDot(color: Color = LocalMoyeColors.current.accent) {
    val transition = rememberInfiniteTransition(label = "inkPulse")
    val alpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotAlpha"
    )
    Box(
        modifier = Modifier
            .size(9.dp)
            .alpha(alpha)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun EmptyPlaceholder(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val extra = LocalMoyeColors.current
    MoyeCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = extra.ink,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = extra.mutedInk,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(18.dp))
                Button(onClick = onAction, shape = RoundedCornerShape(12.dp)) {
                    Text(actionLabel)
                }
            }
        }
    }
}

fun formatWordCount(count: Long): String = when {
    count >= 10000L -> String.format(Locale.CHINA, "%.1f 万字", count / 10000.0)
    else -> "$count 字"
}

fun formatTimeShort(millis: Long): String {
    if (millis <= 0L) return "未记录"
    val fmt = java.text.SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
    return fmt.format(java.util.Date(millis))
}

@Composable
fun CountdownConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    countdownSeconds: Int = 3,
    isDestructive: Boolean = true,
    requireSecondStep: Boolean = false,
    stepOneActionLabel: String = "继续确认",
    stepTwoTitle: String = "最终确认",
    stepTwoMessage: String = message
) {
    val extra = LocalMoyeColors.current
    var step by remember(title, requireSecondStep) { mutableIntStateOf(if (requireSecondStep) 1 else 2) }
    var remaining by remember(title, step, countdownSeconds) {
        mutableIntStateOf(if (step == 2) countdownSeconds.coerceAtLeast(0) else 0)
    }

    LaunchedEffect(step, title, countdownSeconds) {
        if (step == 2 && countdownSeconds > 0) {
            remaining = countdownSeconds
            while (remaining > 0) {
                delay(1000L)
                remaining -= 1
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (isDestructive) {
            {
                Icon(
                    Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = extra.diffRemovedText,
                    modifier = Modifier.size(28.dp)
                )
            }
        } else null,
        title = {
            Text(
                text = if (step == 1) title else stepTwoTitle.ifBlank { title },
                style = MaterialTheme.typography.titleLarge,
                color = if (isDestructive) extra.diffRemovedText else extra.ink
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (step == 1) message else stepTwoMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = extra.ink
                )
                if (step == 2 && remaining > 0) {
                    Text(
                        text = "防误触保护：请等待 ${remaining} 秒后再确认操作。",
                        style = MaterialTheme.typography.bodySmall,
                        color = extra.mutedInk
                    )
                }
            }
        },
        confirmButton = {
            if (step == 1) {
                Button(
                    onClick = { step = 2 },
                    colors = if (isDestructive) {
                        ButtonDefaults.buttonColors(
                            containerColor = extra.diffRemovedText,
                            contentColor = Color.White
                        )
                    } else ButtonDefaults.buttonColors()
                ) {
                    Text(stepOneActionLabel)
                }
            } else {
                Button(
                    onClick = onConfirm,
                    enabled = remaining <= 0,
                    colors = if (isDestructive) {
                        ButtonDefaults.buttonColors(
                            containerColor = extra.diffRemovedText,
                            contentColor = Color.White,
                            disabledContainerColor = extra.diffRemovedText.copy(alpha = 0.28f),
                            disabledContentColor = Color.White.copy(alpha = 0.85f)
                        )
                    } else ButtonDefaults.buttonColors()
                ) {
                    Text(if (remaining > 0) "$confirmLabel (${remaining}s)" else confirmLabel)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
