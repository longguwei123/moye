package cn.moye.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cn.moye.app.DiffOp
import cn.moye.app.TextDiff
import cn.moye.app.ui.theme.LocalMoyeColors

/**
 * Character-level Red/Green inline prose diff viewer so writers can inspect exact AI edits at a glance.
 */
@Composable
fun ProseDiffView(
    original: String,
    revised: String,
    modifier: Modifier = Modifier,
    useSerif: Boolean = true
) {
    val extra = LocalMoyeColors.current
    val diff = remember(original, revised) { TextDiff.compute(original, revised) }

    val annotated = remember(diff, extra) {
        buildAnnotatedString {
            for (seg in diff.segments) {
                when (seg.op) {
                    DiffOp.EQUAL -> append(seg.text)
                    DiffOp.REMOVED -> withStyle(
                        SpanStyle(
                            background = extra.diffRemovedBg,
                            color = extra.diffRemovedText,
                            textDecoration = TextDecoration.LineThrough
                        )
                    ) {
                        append(seg.text)
                    }
                    DiffOp.ADDED -> withStyle(
                        SpanStyle(
                            background = extra.diffAddedBg,
                            color = extra.diffAddedText
                        )
                    ) {
                        append(seg.text)
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (diff.addedChars > 0) {
                Text(
                    text = "+${diff.addedChars} 字",
                    color = extra.diffAddedText,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(extra.diffAddedBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            if (diff.removedChars > 0) {
                Text(
                    text = "-${diff.removedChars} 字",
                    color = extra.diffRemovedText,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(extra.diffRemovedBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            if (!diff.hasChanges) {
                Text(
                    text = "内容无实质变动",
                    color = extra.mutedInk,
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        SelectionContainer {
            Text(
                text = annotated,
                color = extra.ink,
                fontFamily = if (useSerif) FontFamily.Serif else FontFamily.SansSerif,
                fontSize = 16.sp,
                lineHeight = 27.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(extra.paperBg)
                    .padding(14.dp)
            )
        }
    }
}
