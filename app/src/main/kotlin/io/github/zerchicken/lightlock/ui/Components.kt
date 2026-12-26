package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/** Title of a tab: one line, with an optional small grey note next to it (the version, say). */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, note: String? = null) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        if (!note.isNullOrEmpty()) Muted(text = note)
    }
}

/** Secondary text: smaller and grey. */
@Composable
fun Muted(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodySmall) {
    Text(text = text, modifier = modifier, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A small chevron, pointing down (a menu that can be opened) or up (one that can be closed). */
@Composable
fun Chevron(up: Boolean, modifier: Modifier = Modifier, color: Color = LocalContentColor.current) {
    Canvas(modifier.size(20.dp)) {
        val near = if (up) size.height * 0.65f else size.height * 0.35f
        val far = if (up) size.height * 0.35f else size.height * 0.65f
        val path = Path().apply {
            moveTo(size.width * 0.2f, near)
            lineTo(size.width * 0.5f, far)
            lineTo(size.width * 0.8f, near)
        }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Three dots in a row: there is more below. */
@Composable
fun MoreDots(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Canvas(modifier.width(30.dp).height(8.dp)) {
        val radius = size.height / 2
        for (n in 0..2) drawCircle(color, radius, Offset(radius + n * (size.width - 2 * radius) / 2, radius))
    }
}

// The logo's two materials. Ice is angular and tiled; snow is soft, round and uneven.

private val IceShape = CutCornerShape(topStart = 20.dp, bottomEnd = 20.dp)

private val SnowShapes = listOf(
    RoundedCornerShape(topStart = 30.dp, topEnd = 14.dp, bottomEnd = 34.dp, bottomStart = 18.dp),
    RoundedCornerShape(topStart = 16.dp, topEnd = 32.dp, bottomEnd = 16.dp, bottomStart = 30.dp),
    RoundedCornerShape(topStart = 34.dp, topEnd = 18.dp, bottomEnd = 24.dp, bottomStart = 14.dp),
    RoundedCornerShape(topStart = 14.dp, topEnd = 28.dp, bottomEnd = 18.dp, bottomStart = 34.dp),
)

/** A block of snow: a lifted surface with its own uneven rounded corners ([index] picks one of four). */
@Composable
fun SnowBlock(index: Int, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, SnowShapes[index % SnowShapes.size])
            .padding(horizontal = 16.dp, vertical = 12.dp),
        content = content,
    )
}

/** A slab of ice: irregular tiles in the logo's blues with pale seams, cut corners. Drawn once, never animated. */
@Composable
fun IceSlab(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val dark = isSystemInDarkTheme()
    val mesh = remember { IceMesh() }
    val palette = if (dark) IceTonesDark else IceTonesLight
    val seam = if (dark) Color(0x338F9EFF) else Color(0x99FFFFFF)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(IceShape)
            .drawBehind { drawIce(mesh, palette, seam) },
        content = content,
    )
}

private const val ICE_COLS = 9
private const val ICE_ROWS = 3
private const val ICE_TONES = 5

// Light: from the logo, all dark enough for navy text (contrast 6.6 and above). Dark: the same hue at night.
private val IceTonesLight = listOf(0xFFD0D6FF, 0xFFBCC5FF, 0xFFABB6FF, 0xFF9EABFF, 0xFF97A5FF).map { Color(it) }
private val IceTonesDark = listOf(0xFF2B3480, 0xFF323C90, 0xFF3D48A8, 0xFF4A56BC, 0xFF343E94).map { Color(it) }

/**
 * A grid whose inner vertices are shaken, in unit coordinates: the slab keeps straight borders and
 * irregular tiles inside. Each cell is cut along a diagonal into two facets with a tone each.
 * Fixed seed, so the ice is the same on every launch.
 */
private class IceMesh {
    private val random = Random(11)
    private val xs = FloatArray((ICE_COLS + 1) * (ICE_ROWS + 1))
    private val ys = FloatArray(xs.size)
    val tones = IntArray(ICE_COLS * ICE_ROWS * 2) { random.nextInt(ICE_TONES) }

    // The outlines of the facets, in the order of [tones], for the size they were last built at.
    private val facets = Array(tones.size) { Path() }
    private var builtWidth = -1f
    private var builtHeight = -1f

    init {
        for (r in 0..ICE_ROWS) {
            for (c in 0..ICE_COLS) {
                val i = r * (ICE_COLS + 1) + c
                val dx = if (c in 1 until ICE_COLS) random.nextFloat() * 0.7f - 0.35f else 0f
                val dy = if (r in 1 until ICE_ROWS) random.nextFloat() * 0.7f - 0.35f else 0f
                xs[i] = (c + dx) / ICE_COLS
                ys[i] = (r + dy) / ICE_ROWS
            }
        }
    }

    /** The facets' outlines for a slab of this size: built again only when the size changes, not at every draw. */
    fun outlines(width: Float, height: Float): Array<Path> {
        if (width != builtWidth || height != builtHeight) {
            builtWidth = width
            builtHeight = height
            for (r in 0 until ICE_ROWS) {
                for (c in 0 until ICE_COLS) {
                    val topLeft = r * (ICE_COLS + 1) + c
                    val topRight = topLeft + 1
                    val bottomLeft = topLeft + ICE_COLS + 1
                    val bottomRight = bottomLeft + 1
                    val cell = (r * ICE_COLS + c) * 2
                    triangle(facets[cell], topLeft, topRight, bottomRight)
                    triangle(facets[cell + 1], topLeft, bottomRight, bottomLeft)
                }
            }
        }
        return facets
    }

    private fun triangle(path: Path, i: Int, j: Int, k: Int) {
        path.reset()
        path.moveTo(xs[i] * builtWidth, ys[i] * builtHeight)
        path.lineTo(xs[j] * builtWidth, ys[j] * builtHeight)
        path.lineTo(xs[k] * builtWidth, ys[k] * builtHeight)
        path.close()
    }
}

/** The colours are read at every draw (the theme can change); only the geometry is kept. */
private fun DrawScope.drawIce(mesh: IceMesh, palette: List<Color>, seam: Color) {
    val stroke = Stroke(width = 1.dp.toPx())
    val outlines = mesh.outlines(size.width, size.height)
    for (n in outlines.indices) {
        drawPath(outlines[n], palette[mesh.tones[n]])
        drawPath(outlines[n], seam, style = stroke)
    }
}
