package cn.moye.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private data class CoverPalette(
    val skyTop: Color,
    val skyBottom: Color,
    val sun: Color,
    val farMountain: Color,
    val midMountain: Color,
    val nearMountain: Color,
    val seal: Color
)

private val COVER_PALETTES = listOf(
    // Pine ink
    CoverPalette(
        Color(0xFF3A5950), Color(0xFF233B34), Color(0xFFF2E3BE),
        Color(0xFF304E45), Color(0xFF223932), Color(0xFF172923), Color(0xFFB04333)
    ),
    // Misty indigo
    CoverPalette(
        Color(0xFF3C4F67), Color(0xFF243143), Color(0xFFF2E6CA),
        Color(0xFF304258), Color(0xFF223042), Color(0xFF172230), Color(0xFFB34839)
    ),
    // Autumn ochre
    CoverPalette(
        Color(0xFF6E563E), Color(0xFF453322), Color(0xFFF7E8C6),
        Color(0xFF5A4430), Color(0xFF402F1F), Color(0xFF2B1E13), Color(0xFFA83E2E)
    ),
    // Celadon mountain
    CoverPalette(
        Color(0xFF4A645C), Color(0xFF2C443E), Color(0xFFF3E7CC),
        Color(0xFF3B554D), Color(0xFF293F39), Color(0xFF1B2D28), Color(0xFFB14A38)
    ),
    // Plum twilight
    CoverPalette(
        Color(0xFF554355), Color(0xFF322534), Color(0xFFF2E3C8),
        Color(0xFF463546), Color(0xFF302332), Color(0xFF201622), Color(0xFFB64B3B)
    )
)

/**
 * Thread-bound Eastern edition book cover (古籍线装水墨封面):
 * Features layered mountain washes, moon halo, 4-hole classical thread-bound spine stitching,
 * a vertical rice-paper title slip (竖排题签), and a cinnabar seal stamp.
 */
@Composable
fun InkBookCover(
    title: String,
    seed: String,
    genre: String = "",
    modifier: Modifier = Modifier,
    width: Dp = 84.dp,
    height: Dp = 122.dp
) {
    val hash = remember(seed) { abs(seed.hashCode()) }
    val palette = COVER_PALETTES[hash % COVER_PALETTES.size]
    val sunXFactor = 0.70f + ((hash % 15) / 100f)
    val sunYFactor = 0.21f + (((hash / 7) % 9) / 100f)
    val isCompact = width < 64.dp

    Surface(
        modifier = modifier.size(width = width, height = height),
        shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp),
        shadowElevation = 3.dp,
        border = BorderStroke(0.6.dp, Color.Black.copy(alpha = 0.18f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Sky ink wash
                drawRect(
                    brush = Brush.verticalGradient(listOf(palette.skyTop, palette.skyBottom))
                )

                // Moon / sun disc with misty halo
                val sunCenter = Offset(w * sunXFactor, h * sunYFactor)
                drawCircle(
                    color = palette.sun.copy(alpha = 0.16f),
                    radius = w * 0.22f,
                    center = sunCenter
                )
                drawCircle(
                    color = palette.sun.copy(alpha = 0.90f),
                    radius = w * 0.11f,
                    center = sunCenter
                )

                // Far mountain range
                val far = Path().apply {
                    moveTo(0f, h * 0.61f)
                    quadraticTo(w * 0.28f, h * 0.44f, w * 0.55f, h * 0.57f)
                    quadraticTo(w * 0.80f, h * 0.46f, w, h * 0.55f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(far, palette.farMountain)

                // Mid mountain range
                val mid = Path().apply {
                    moveTo(0f, h * 0.74f)
                    quadraticTo(w * 0.36f, h * 0.56f, w * 0.67f, h * 0.71f)
                    quadraticTo(w * 0.87f, h * 0.61f, w, h * 0.68f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(mid, palette.midMountain)

                // Near ridge
                val near = Path().apply {
                    moveTo(0f, h * 0.86f)
                    quadraticTo(w * 0.44f, h * 0.73f, w * 0.79f, h * 0.84f)
                    lineTo(w, h * 0.79f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(near, palette.nearMountain)

                // Classical 4-eye thread-bound spine (四眼线装订线)
                val spineX = w * 0.11f
                drawRect(
                    color = Color.Black.copy(alpha = 0.16f),
                    topLeft = Offset(0f, 0f),
                    size = androidx.compose.ui.geometry.Size(spineX, h)
                )
                drawLine(
                    color = Color(0xFFEADDC4).copy(alpha = 0.42f),
                    start = Offset(spineX, 0f),
                    end = Offset(spineX, h),
                    strokeWidth = 1.1f
                )
                val knots = floatArrayOf(0.18f, 0.39f, 0.61f, 0.82f)
                for (ky in knots) {
                    val y = h * ky
                    drawLine(
                        color = Color(0xFFEADDC4).copy(alpha = 0.55f),
                        start = Offset(0f, y),
                        end = Offset(spineX, y),
                        strokeWidth = 1.1f
                    )
                }
            }

            // Vertical rice-paper title slip (竖排宣纸题签)
            val cleanTitle = title.trim()
                .replace(Regex("[《》\\s·:：]+"), "")
                .ifEmpty { "墨页" }
            val verticalChars = cleanTitle.take(if (isCompact) 3 else 5).toCharArray().joinToString("\n")

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = if (isCompact) 9.dp else 13.dp, top = if (isCompact) 7.dp else 10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFF6F0E2).copy(alpha = 0.93f))
                    .border(0.5.dp, Color(0xFF8B775C).copy(alpha = 0.45f), RoundedCornerShape(2.dp))
                    .padding(horizontal = if (isCompact) 3.dp else 4.5.dp, vertical = if (isCompact) 3.dp else 5.dp)
            ) {
                Text(
                    text = verticalChars,
                    color = Color(0xFF212B25),
                    fontSize = if (isCompact) 8.sp else 10.sp,
                    lineHeight = if (isCompact) 10.sp else 12.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }

            // Cinnabar red seal stamp at bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(if (isCompact) 4.dp else 7.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(palette.seal)
                    .padding(horizontal = if (isCompact) 3.dp else 4.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = genre.take(1).ifEmpty { "墨" },
                    color = Color(0xFFFAF4EA),
                    fontSize = if (isCompact) 7.sp else 8.sp,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
