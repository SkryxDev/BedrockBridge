package dev.skryx.bedrockbridge

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The photos chosen as backgrounds: shrunken copies, which stay even if the original goes away. */
class Photos(private val context: Context) {
    /** Called this way since 0.2.0: another name would lose the photos already chosen. */
    private val folder = File(context.filesDir, "sfondi")

    /** Copies the photo into the app and returns the file's name. */
    suspend fun import(source: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val photo = decode(source) ?: return@withContext null
            folder.mkdirs()
            val name = "${UUID.randomUUID()}.jpg"
            File(folder, name).outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            name
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    suspend fun load(name: String): Bitmap? = withContext(Dispatchers.IO) {
        BitmapFactory.decodeFile(File(folder, name).path)
    }

    /** Deletes the photos no server uses any more. */
    suspend fun keepOnly(used: Set<String>) = withContext(Dispatchers.IO) {
        folder.listFiles()?.filterNot { it.name in used }?.forEach(File::delete)
    }

    private fun decode(source: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
                val scale = MAX_SIDE / max(info.size.width, info.size.height).toFloat()
                if (scale < 1f) {
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val open = { context.contentResolver.openInputStream(source) }
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, size) }
        val options = BitmapFactory.Options()
        options.inSampleSize = (max(size.outWidth, size.outHeight) / MAX_SIDE).coerceAtLeast(1)
        val photo = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        // Before Android 9, photos taken upright must be straightened by hand.
        val turn = when (open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return photo
        }
        return Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, Matrix().apply { postRotate(turn) }, true)
    }

    private companion object {
        const val MAX_SIDE = 1440
        const val QUALITY = 88
    }
}
