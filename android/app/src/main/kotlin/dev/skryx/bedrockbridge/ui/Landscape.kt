package dev.skryx.bedrockbridge.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import dev.skryx.bedrockbridge.Photos
import java.nio.ByteBuffer
import kotlin.math.ceil
import uniffi.bridge_ffi.Scenery
import uniffi.bridge_ffi.renderScenery

val LocalPhotos = staticCompositionLocalOf<Photos> { error("mancano le foto") }

/** Un server spento perde colore e luce. */
private val Asleep = ColorFilter.colorMatrix(
    ColorMatrix().apply {
        setToSaturation(0.15f)
        timesAssign(ColorMatrix().apply { setToScale(0.6f, 0.6f, 0.6f, 1f) })
    },
)

/** Lo sfondo di un server: la foto scelta, se c'è, altrimenti il suo paesaggio. */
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
        if (photo == null) {
            Spacer(
                Modifier.fillMaxSize().drawWithCache {
                    val unit = pixel.roundToPx().coerceAtLeast(1)
                    val columns = ceil(size.width / unit).toInt().coerceAtLeast(1)
                    val rows = ceil(size.height / unit).toInt().coerceAtLeast(1)
                    val picture = picture(scenery, columns, rows)
                    onDrawBehind {
                        drawImage(
                            picture,
                            // Se avanza mezzo pixel resta fuori metà per parte; il terreno resta intero.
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
        } else {
            val photos = LocalPhotos.current
            val image by produceState<ImageBitmap?>(null, photo) { value = photos.load(photo)?.asImageBitmap() }
            image?.let {
                Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = filter)
            }
        }
    }
}

private fun picture(scenery: Scenery, columns: Int, rows: Int): ImageBitmap {
    val pixels = renderScenery(scenery, columns.toUInt(), rows.toUInt())
    return Bitmap.createBitmap(columns, rows, Bitmap.Config.ARGB_8888)
        .apply { copyPixelsFromBuffer(ByteBuffer.wrap(pixels)) }
        .asImageBitmap()
}
