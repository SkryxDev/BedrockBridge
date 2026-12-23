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

/** Le foto scelte come sfondo: copie rimpicciolite, che restano anche se l'originale sparisce. */
class Photos(private val context: Context) {
    private val folder = File(context.filesDir, "sfondi")

    /** Copia la foto nell'app e restituisce il nome del file. */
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

    /** Elimina le foto che nessun server usa più. */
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
        // Prima di Android 9 bisogna raddrizzare a mano le foto scattate in verticale.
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
