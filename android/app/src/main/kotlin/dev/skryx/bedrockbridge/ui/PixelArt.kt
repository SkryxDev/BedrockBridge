package dev.skryx.bedrockbridge.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A canvas where one unit is one pixel of the drawing, to be enlarged without smoothing. */
internal class PixelBuffer private constructor(
    val width: Int,
    val height: Int,
    private val pixels: IntArray,
) {
    constructor(width: Int, height: Int) : this(width, height, IntArray(width * height))

    fun copy() = PixelBuffer(width, height, pixels.copyOf())

    fun toImage(): ImageBitmap =
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

    /** With [opacity] below 1 the color blends with what is already there. */
    fun rect(x: Int, y: Int, w: Int, h: Int, color: Int, opacity: Float = 1f) {
        for (row in y.coerceAtLeast(0) until (y + h).coerceAtMost(height)) {
            for (column in x.coerceAtLeast(0) until (x + w).coerceAtMost(width)) {
                val index = row * width + column
                pixels[index] = if (opacity >= 1f) color else mix(pixels[index], color, opacity)
            }
        }
    }

    fun dot(x: Int, y: Int, color: Int, opacity: Float = 1f) = rect(x, y, 1, 1, color, opacity)

    /** Draws a pattern made of text rows: every `#` is a pixel. */
    fun glyph(x: Int, y: Int, rows: List<String>, color: Int) {
        rows.forEachIndexed { row, line ->
            line.forEachIndexed { column, mark -> if (mark == '#') dot(x + column, y + row, color) }
        }
    }
}

internal fun mix(from: Int, to: Int, amount: Float): Int {
    fun channel(shift: Int): Int {
        val a = from ushr shift and 0xFF
        val b = to ushr shift and 0xFF
        return (a + (b - a) * amount).toInt() shl shift
    }
    return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

/** The letters of “BedrockBridge”, the same as the banner's. */
private val Letters: Map<Char, List<String>> = mapOf(
    'B' to listOf("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
    'E' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
    'D' to listOf("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
    'R' to listOf("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
    'O' to listOf(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
    'C' to listOf(".####", "#....", "#....", "#....", "#....", "#....", ".####"),
    'K' to listOf("#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"),
    'I' to listOf("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"),
    'G' to listOf(".####", "#....", "#....", "#.###", "#...#", "#...#", ".####"),
)

internal val CheckMark = listOf(
    "......#",
    ".....##",
    "#...##.",
    "##.##..",
    ".###...",
    "..#....",
)

internal val ServerIcon = listOf(
    "#########",
    "#......##",
    "#########",
    ".........",
    "#########",
    "#......##",
    "#########",
)

internal val ConsoleIcon = listOf(
    "###########",
    "#.........#",
    "#.####..#.#",
    "#.........#",
    "###########",
)

internal val PadIcon = listOf(
    "..#.....#..",
    ".#########.",
    "###.###.###",
    "##...##.###",
    "###.###.###",
    "####...####",
    "##.......##",
)

/** A pixel pattern as an icon. */
@Composable
fun PixelIcon(rows: List<String>, color: Color, modifier: Modifier = Modifier, pixel: Dp = 2.dp) {
    Canvas(modifier.size(pixel * rows.first().length, pixel * rows.size)) { motif(rows, 0f, 0f, size.height / rows.size, color) }
}

/** The app's name as on the banner: every letter has some thickness below. */
@Composable
fun Wordmark(modifier: Modifier = Modifier, pixel: Dp = 3.dp) {
    val letters = remember { "BEDROCKBRIDGE".map(Letters::getValue) }
    Canvas(modifier.size(pixel * (letters.size * 6 - 1), pixel * 8)) {
        val dot = size.height / 8
        letters.forEachIndexed { index, rows ->
            val warm = index >= 7
            motif(rows, index * 6 * dot, dot, dot, if (warm) Color(0xFFA9612B) else Color(0xFF8093AB))
            motif(rows, index * 6 * dot, 0f, dot, if (warm) Night.lantern else Color(0xFFF4F7FA))
        }
    }
}

private fun DrawScope.motif(rows: List<String>, x: Float, y: Float, dot: Float, color: Color) {
    rows.forEachIndexed { row, line ->
        // One stroke for every run of adjacent pixels, so that no gaps are left.
        Regex("#+").findAll(line).forEach { run ->
            drawRect(color, Offset(x + run.range.first * dot, y + row * dot), Size(run.value.length * dot, dot))
        }
    }
}
