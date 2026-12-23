package dev.skryx.bedrockbridge.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.Stage
import kotlin.random.Random
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay

private const val TICK_MS = 70L
private const val LAY_BRIDGE_MS = 1_100

/**
 * La scena del banner, viva: il ponte si costruisce man mano che i passi riescono. A destra quando
 * il server risponde, a sinistra quando il telefono trova la console.
 */
@Composable
fun BridgeScene(stage: Stage, modifier: Modifier = Modifier) {
    val serverSide by animateFloatAsState(
        if (stage.serverReached) 1f else 0f, tween(LAY_BRIDGE_MS, easing = LinearEasing), label = "server",
    )
    val consoleSide by animateFloatAsState(
        if (stage.consoleReached) 1f else 0f, tween(LAY_BRIDGE_MS, easing = LinearEasing), label = "console",
    )
    val tick by rememberTicks()
    val density = LocalDensity.current
    val inset = WindowInsets.statusBars.getTop(density)
    val description = stringResource(R.string.scene_description)

    BoxWithConstraints(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        val width = constraints.maxWidth
        val unit = with(density) { Pixel.roundToPx() }.coerceAtMost(width / Scene.MIN_COLUMNS).coerceAtLeast(1)
        val scene = remember(width, unit, inset) {
            Scene(columns = (width + unit - 1) / unit, skyInset = (inset + unit - 1) / unit)
        }
        Canvas(Modifier.fillMaxWidth().height(with(density) { (scene.rows * unit).toDp() })) {
            drawImage(
                scene.render(stage, serverSide, consoleSide, tick),
                dstOffset = IntOffset((width - scene.columns * unit) / 2, 0),
                dstSize = IntSize(scene.columns * unit, scene.rows * unit),
                filterQuality = FilterQuality.None,
            )
        }
    }
}

/** Il battito della scena. Si ferma in secondo piano e quando le animazioni sono disattivate. */
@Composable
private fun rememberTicks(): State<Int> {
    val ticks = remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        if (currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(TICK_MS)
                ticks.intValue++
            }
        }
    }
    return ticks
}

private val Stage.serverReached get() = this > Stage.ServerDown
private val Stage.consoleReached get() = this > Stage.WaitingConsole

private fun rgb(value: Int) = value or (0xFF shl 24)

private object Ink {
    val sky = intArrayOf(rgb(0x121A2B), rgb(0x23405A), rgb(0xE39A5B))
    val star = rgb(0xDBE7F3)
    val moon = rgb(0xE9EEF3)
    val crater = rgb(0xC3CDD8)
    val titleLight = rgb(0xF4F7FA)
    val titleWarm = rgb(0xFFB36B)
    val titleLightSide = rgb(0x8093AB)
    val titleWarmSide = rgb(0xA9612B)
    val stone = intArrayOf(rgb(0x39465A), rgb(0x334053), rgb(0x3F4D62), rgb(0x2E3A4C))
    val stoneTop = rgb(0x4C5B72)
    val grass = rgb(0x4FAE8B)
    val grassTop = rgb(0x7ED3B1)
    val water = rgb(0x1B3550)
    val ripple = rgb(0x3D6B8F)
    val plank = intArrayOf(rgb(0x8A5A3C), rgb(0x7D5136), rgb(0x94633F))
    val plankTop = rgb(0xB98154)
    val rail = rgb(0x94633F)
    val post = rgb(0x6B4530)
    val bedrock = intArrayOf(rgb(0x2A3240), rgb(0x1C2330), rgb(0x3A4454), rgb(0x141A25))
    val green = rgb(0x4FD39B)
    val amber = rgb(0xFFB36B)
    val red = rgb(0xFF6B5E)
    val ledOff = rgb(0x4A586B)
    val packet = rgb(0xFFD9A8)
    val packetCore = rgb(0xFFF6E8)
}

/** Tutte le misure sono in pixel della scena; [cx] è la colonna del telefono, [deck] il piano del ponte. */
private class Scene(val columns: Int, skyInset: Int) {
    private val cx = columns / 2
    private val title = skyInset + 5
    private val deck = title + 40
    private val bedrock = deck + 4 * BLOCK
    val rows = bedrock + 2 * BLOCK

    private val random = Random(7)
    private val stars = List(columns / 2) {
        Star(random.nextInt(columns), random.nextInt(deck - 14), random.nextInt(64), 0.3f + random.nextInt(3) * 0.2f)
    }.filterNot { (x, y) ->
        val behindTitle = y in title - 2..title + 9 && x in cx - 42..cx + 42
        val behindMoon = y in title + 11..title + 22 && x in cx - 27..cx - 15
        val behindThings = y >= deck - 23 && (x in cx - 8..cx + 8 || y >= deck - 17)
        behindTitle || behindMoon || behindThings
    }
    private val ripples = List(8) {
        Ripple(random.nextInt(18), bedrock - 1 - random.nextInt(5), 3 + random.nextInt(5), random.nextInt(40))
    }
    private val backdrop = PixelBuffer(columns, rows).apply {
        sky()
        moon()
        wordmark()
        rect(0, bedrock - WATER, columns, WATER, Ink.water)
        land()
        bedrock()
        console()
        server()
    }

    private data class Star(val x: Int, val y: Int, val phase: Int, val glow: Float)
    private class Ripple(val x: Int, val y: Int, val width: Int, val phase: Int)

    fun render(stage: Stage, serverSide: Float, consoleSide: Float, tick: Int) = backdrop.copy().apply {
        for (star in stars) {
            val twinkle = (tick / 4 + star.phase) % 32 < 2
            dot(star.x, star.y, Ink.star, if (twinkle) star.glow * 0.25f else star.glow)
        }
        ripples(tick)
        lights(stage, tick)
        // Le assi partono dal telefono verso il server e dalla console verso il telefono.
        for (index in 0 until PLANKS) {
            plank(cx + PIER + index * BLOCK, index, serverSide, stage == Stage.Contacting, index, tick)
            plank(cx - PIER - (index + 1) * BLOCK, index, consoleSide, stage == Stage.WaitingConsole, PLANKS - 1 - index, tick)
        }
        traffic(stage, tick)
        phone(stage, tick)
    }.toImage()

    private fun PixelBuffer.sky() {
        val horizon = bedrock - WATER
        for (y in 0 until horizon) {
            // Fasce di colore con retino, come nei vecchi videogiochi.
            val level = y * SKY_BANDS / horizon.toFloat()
            for (x in 0 until columns) {
                val step = if (level - level.toInt() > BAYER[y % 4][x % 4] / 16f) 1 else 0
                val t = (level.toInt() + step) / SKY_BANDS.toFloat()
                dot(x, y, if (t < 0.62f) mix(Ink.sky[0], Ink.sky[1], t / 0.62f) else mix(Ink.sky[1], Ink.sky[2], (t - 0.62f) / 0.38f))
            }
        }
    }

    private fun PixelBuffer.moon() {
        val x = cx - 24
        val y = title + 13
        rect(x - 1, y - 1, 9, 9, Ink.moon, 0.08f)
        rect(x, y, 7, 7, Ink.moon)
        rect(x + 1, y + 1, 2, 2, Ink.crater)
        rect(x + 4, y + 3, 2, 2, Ink.crater)
        dot(x + 2, y + 5, Ink.crater)
    }

    private fun PixelBuffer.wordmark() {
        val text = "BEDROCKBRIDGE"
        val start = cx - (text.length * 6 - 1) / 2
        text.forEachIndexed { index, letter ->
            val x = start + index * 6
            val rows = Letters.getValue(letter)
            val warm = index >= 7
            // Ogni lettera ha uno spessore sotto, come i pulsanti.
            glyph(x, title + 1, rows, if (warm) Ink.titleWarmSide else Ink.titleLightSide)
            glyph(x, title, rows, if (warm) Ink.titleWarm else Ink.titleLight)
        }
    }

    private fun PixelBuffer.block(x: Int, y: Int, grass: Boolean = false) {
        rect(x, y, BLOCK, BLOCK, if (grass) Ink.grass else Ink.stone.random(random))
        rect(x, y, BLOCK, 1, if (grass) Ink.grassTop else Ink.stoneTop)
        if (grass) {
            rect(x, y + 3, BLOCK, 2, Ink.stone[0])
            dot(x + random.nextInt(BLOCK), y + 3, Ink.grass)
        }
    }

    private fun PixelBuffer.land() {
        for (level in 0 until 4) {
            val y = deck + level * BLOCK
            for (x in cx - BANK - BLOCK downTo -BLOCK step BLOCK) block(x, y, grass = level == 0)
            for (x in cx + BANK..columns step BLOCK) block(x, y, grass = level == 0)
            block(cx - PIER, y)
            block(cx - PIER + BLOCK, y)
        }
        // Le spalle dell'arco.
        block(cx - BANK, deck + BLOCK)
        block(cx + BANK - BLOCK, deck + BLOCK)
        rect(cx - PIER, deck, 2 * PIER, 1, Ink.stone[2])
    }

    private fun PixelBuffer.bedrock() {
        val floor = Night.bedrock.toArgb()
        for (y in 0 until 2 * BLOCK) {
            var x = 0
            while (x < columns) {
                val run = 1 + random.nextInt(3)
                val fades = random.nextFloat() < (y - 2) / (2f * BLOCK - 3)
                rect(x, bedrock + y, run, 1, if (fades) floor else Ink.bedrock.random(random))
                x += run
            }
        }
    }

    private fun PixelBuffer.console() {
        val x = cx - CONSOLE
        rect(x, deck - 12, 19, 12, rgb(0xE9EEF3))
        rect(x, deck - 12, 19, 1, rgb(0xFFFFFF))
        rect(x, deck - 2, 19, 2, rgb(0xC3CDD8))
        rect(x + 3, deck - 9, 9, 1, rgb(0x8896A6))
    }

    private fun PixelBuffer.server() {
        val x = cx + CONSOLE - 19
        for (unit in 0 until 3) {
            val y = deck - 5 * (unit + 1)
            rect(x, y, 19, 5, rgb(0x1A2433))
            rect(x, y, 19, 1, rgb(0x3A4C66))
            rect(x + 2, y + 2, 8, 1, rgb(0x5F7288))
        }
    }

    private fun PixelBuffer.ripples(tick: Int) {
        ripples.forEachIndexed { index, ripple ->
            val sway = if ((tick / 9 + ripple.phase) % 4 < 2) 0 else 1
            val channel = if (index % 2 == 0) cx - BANK else cx + PIER
            val from = channel + (ripple.x + sway) % (BANK - PIER)
            rect(from, ripple.y, ripple.width.coerceAtMost(channel + BANK - PIER - from), 1, Ink.ripple, 0.7f)
        }
    }

    private fun PixelBuffer.lights(stage: Stage, tick: Int) {
        val blink = tick / 6 % 2 == 0
        val console = when {
            stage.consoleReached -> Ink.green
            stage == Stage.WaitingConsole && blink -> Ink.amber
            else -> Ink.crater
        }
        rect(cx - CONSOLE + 14, deck - 9, 2, 2, console)
        for (unit in 0 until 3) {
            val y = deck - 5 * (unit + 1) + 2
            val status = when {
                stage.serverReached -> Ink.green
                stage == Stage.ServerDown -> Ink.red
                stage == Stage.Contacting && (tick / 4) % 3 == unit -> Ink.amber
                else -> Ink.ledOff
            }
            val busy = stage.serverReached && (tick / 3 + unit * 5) % 7 < 4
            rect(cx + CONSOLE - 7, y, 2, 2, status)
            rect(cx + CONSOLE - 4, y, 2, 2, if (busy) Ink.amber else Ink.ledOff)
        }
    }

    /** Un'asse che cade al suo posto quando [progress] raggiunge il suo turno; prima se ne vede la traccia. */
    private fun PixelBuffer.plank(x: Int, index: Int, progress: Float, next: Boolean, turn: Int, tick: Int) {
        val share = (progress * PLANKS - turn).coerceIn(0f, 1f)
        if (share <= 0f) {
            val glow = if (next && (tick / 3 - turn).mod(PLANKS + 2) == 0) 0.75f else 0.3f
            for (dx in 0 until BLOCK step 2) {
                dot(x + dx, deck, Ink.packet, glow)
                dot(x + dx, deck + 3, Ink.packet, glow)
            }
            return
        }
        val y = deck - ((1f - share * share) * 14).toInt()
        rect(x, y, BLOCK, 4, Ink.plank[index % Ink.plank.size])
        rect(x, y, BLOCK, 1, Ink.plankTop)
        dot(x + 1 + index % 3, y + 2, Ink.post)
        rect(x + 2, y - 4, 1, 4, Ink.post)
        rect(x, y - 5, BLOCK, 1, Ink.rail)
    }

    private fun PixelBuffer.traffic(stage: Stage, tick: Int) {
        val (from, length, count) = when (stage) {
            Stage.Joining -> Triple(cx - 27, 24, 1)
            Stage.Transferred -> Triple(cx - 27, 52, 3)
            else -> return
        }
        repeat(count) { index ->
            val x = from + (tick + index * length / count) % length
            val hop = HOP[(tick + index) % HOP.size]
            rect(x, deck - 3 - hop, 3, 3, Ink.packet)
            dot(x + 1, deck - 2 - hop, Ink.packetCore)
        }
    }

    private fun PixelBuffer.phone(stage: Stage, tick: Int) {
        val on = stage != Stage.Idle
        val top = deck - 21
        rect(cx - 6, top, 13, 21, rgb(0x3A4C66))
        rect(cx - 6, top + 1, 13, 20, rgb(0x0A0F18))
        rect(cx - 5, top + 2, 11, 15, if (on) rgb(0x2A6F8F) else rgb(0x182636))
        rect(cx - 1, deck - 3, 3, 1, rgb(0x5F7288))
        if (stage == Stage.Transferred) {
            glyph(cx - 3, top + 6, CheckMark, Ink.grassTop)
            return
        }
        val calling = stage == Stage.WaitingConsole
        val lit = if (calling) tick / 5 % 4 else 3
        for (bar in 0 until 3) {
            val height = 3 + bar * 3
            val color = if (!on) rgb(0x2B3D52) else if (bar < lit) Ink.amber else rgb(0x4B86A2)
            rect(cx - 4 + bar * 3, top + 13 - height, 3 - 1, height, color)
        }
        rect(cx - 4, top + 14, 8, 1, if (on) Ink.star else rgb(0x2B3D52))
        if (calling) {
            for (wave in 0 until lit) {
                val half = 2 + wave * 2
                val x = cx - 9 - wave * 3
                rect(x, deck - 13 - half, 1, half * 2 + 1, Ink.amber)
                dot(x + 1, deck - 14 - half, Ink.amber)
                dot(x + 1, deck - 12 + half, Ink.amber)
            }
        }
    }

    companion object {
        const val MIN_COLUMNS = 96
        private const val BLOCK = 5
        private const val PLANKS = 4
        private const val PIER = 5
        private const val BANK = PIER + PLANKS * BLOCK
        private const val CONSOLE = 47
        private const val WATER = 6
        private const val SKY_BANDS = 30
        private val HOP = intArrayOf(0, 0, 1, 2, 2, 1)
        private val BAYER = arrayOf(
            intArrayOf(0, 8, 2, 10), intArrayOf(12, 4, 14, 6), intArrayOf(3, 11, 1, 9), intArrayOf(15, 7, 13, 5),
        )
    }
}
