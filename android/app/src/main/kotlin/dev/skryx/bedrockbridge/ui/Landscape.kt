package dev.skryx.bedrockbridge.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import dev.skryx.bedrockbridge.Photos
import java.nio.ByteBuffer
import kotlin.math.ceil
import uniffi.bridge_ffi.Scenery
import uniffi.bridge_ffi.renderScenery

val LocalPhotos = staticCompositionLocalOf<Photos> { error("photos are missing") }

/** An offline server loses color and light. */
private val Asleep = ColorFilter.colorMatrix(
    ColorMatrix().apply {
        setToSaturation(0.15f)
        timesAssign(ColorMatrix().apply { setToScale(0.6f, 0.6f, 0.6f, 1f) })
    },
)

/** A server's background: the chosen photo, if there is one, otherwise its landscape. */
@Composable
fun Landscape(
    scenery: Scenery,
    photo: String?,
    modifier: Modifier = Modifier,
    asleep: Boolean = false,
    pixel: Dp = PixelSize,
) {
    val filter = if (asleep) Asleep else null
    Box(modifier.clipToBounds().background(Night.slot)) {
        if (photo == null) SceneryPicture(scenery, pixel, filter) else PhotoPicture(photo, scenery, pixel, filter)
    }
}

@Composable
private fun PhotoPicture(photo: String, scenery: Scenery, pixel: Dp, filter: ColorFilter?) {
    val photos = LocalPhotos.current
    var missing by remember(photo) { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, photo) {
        value = photos.load(photo)?.asImageBitmap()
        missing = value == null
    }
    image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = filter) }
    // The photo's file is gone: the landscape takes its place.
    if (missing) SceneryPicture(scenery, pixel, filter)
}

@Composable
private fun SceneryPicture(scenery: Scenery, pixel: Dp, filter: ColorFilter?) =
    CorePicture(pixel, filter) { columns, rows -> renderScenery(scenery, columns, rows) }

/** A drawing made by the core, as large as the space available. */
@Composable
fun CorePicture(pixel: Dp = PixelSize, filter: ColorFilter? = null, render: (columns: UInt, rows: UInt) -> ByteArray) {
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val unit = pixel.roundToPx().coerceAtLeast(1)
            val columns = ceil(size.width / unit).toInt().coerceAtLeast(1)
            val rows = ceil(size.height / unit).toInt().coerceAtLeast(1)
            val picture = picture(render(columns.toUInt(), rows.toUInt()), columns, rows)
            onDrawBehind {
                drawImage(
                    picture,
                    // If half a pixel is left over, half stays out on each side; the ground stays whole.
                    dstOffset = IntOffset(
                        ((size.width - columns * unit) / 2).toInt(), (size.height - rows * unit).toInt(),
                    ),
                    dstSize = IntSize(columns * unit, rows * unit),
                    colorFilter = filter,
                    filterQuality = FilterQuality.None,
                )
            }
        },
    )
}

/** A drawing as it comes from the core. */
fun picture(pixels: ByteArray, columns: Int, rows: Int): ImageBitmap =
    createBitmap(columns, rows).apply { copyPixelsFromBuffer(ByteBuffer.wrap(pixels)) }.asImageBitmap()
