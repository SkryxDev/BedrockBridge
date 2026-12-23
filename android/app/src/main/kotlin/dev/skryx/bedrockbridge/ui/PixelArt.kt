package dev.skryx.bedrockbridge.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** Una tela in cui un'unità è un pixel del disegno, da ingrandire senza sfumature. */
internal class PixelBuffer private constructor(
    val width: Int,
    val height: Int,
    private val pixels: IntArray,
) {
    constructor(width: Int, height: Int) : this(width, height, IntArray(width * height))

    fun copy() = PixelBuffer(width, height, pixels.copyOf())

    fun toImage(): ImageBitmap =
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

    /** Con [opacity] sotto 1 il colore si mescola a ciò che c'è già. */
    fun rect(x: Int, y: Int, w: Int, h: Int, color: Int, opacity: Float = 1f) {
        for (row in y.coerceAtLeast(0) until (y + h).coerceAtMost(height)) {
            for (column in x.coerceAtLeast(0) until (x + w).coerceAtMost(width)) {
                val index = row * width + column
                pixels[index] = if (opacity >= 1f) color else mix(pixels[index], color, opacity)
            }
        }
    }

    fun dot(x: Int, y: Int, color: Int, opacity: Float = 1f) = rect(x, y, 1, 1, color, opacity)

    /** Disegna un motivo a righe di testo: ogni `#` è un pixel. */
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

/** Le lettere di «BedrockBridge», le stesse del banner. */
internal val Letters: Map<Char, List<String>> = mapOf(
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
