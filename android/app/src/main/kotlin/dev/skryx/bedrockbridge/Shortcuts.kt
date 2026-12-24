package dev.skryx.bedrockbridge

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import java.nio.ByteBuffer
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.bridge_ffi.Scenery
import uniffi.bridge_ffi.renderScenery

/** The servers outside the app: held down on its icon, and with an icon of their own on the Home screen. */
class Shortcuts(private val context: Context, private val photos: Photos) {
    val canPin get() = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    suspend fun pin(server: SavedServer) {
        val shortcut = shortcut(server)
        ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    /** Keeps names and pictures the same as in the list, and turns off those of removed servers. */
    suspend fun follow(servers: List<SavedServer>) = withContext(Dispatchers.Default) {
        val pinned = ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED).map { it.id }
        val (known, gone) = pinned.partition { id -> servers.any { it.address == id } }
        val all = servers.withIndex()
            .filter { (index, server) -> index < IN_MENU || server.address in known }
            .map { shortcut(it.value) }
        if (gone.isNotEmpty()) {
            ShortcutManagerCompat.disableShortcuts(context, gone, context.getString(R.string.shortcut_gone))
        }
        val back = all.filter { it.id in known }
        if (back.isNotEmpty()) {
            ShortcutManagerCompat.enableShortcuts(context, back)
            ShortcutManagerCompat.updateShortcuts(context, back)
        }
        ShortcutManagerCompat.setDynamicShortcuts(context, all.take(min(IN_MENU, servers.size)))
        Unit
    }

    private suspend fun shortcut(server: SavedServer) = withContext(Dispatchers.Default) {
        ShortcutInfoCompat.Builder(context, server.address)
            .setShortLabel(server.title)
            .setIcon(IconCompat.createWithAdaptiveBitmap(icon(server)))
            .setIntent(
                Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).putExtra(EXTRA_PLAY, server.address),
            )
            .build()
    }

    /** The phone cuts a shape out of the middle: what matters must stay away from the edges. */
    private suspend fun icon(server: SavedServer): Bitmap {
        val icon = createBitmap(SIDE * SCALE, SIDE * SCALE)
        val canvas = Canvas(icon)
        val photo = server.photo?.let { photos.load(it) }
        if (photo != null) {
            val side = min(photo.width, photo.height)
            val left = (photo.width - side) / 2
            val top = (photo.height - side) / 2
            val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(photo, Rect(left, top, left + side, top + side), Rect(0, 0, icon.width, icon.height), smooth)
        } else {
            val picture = render(server.scenery)
            canvas.drawBitmap(picture, null, Rect(0, 0, icon.width, GROUND * SCALE), null)
            val floor = Rect(0, GROUND - 1, SIDE, GROUND)
            canvas.drawBitmap(picture, floor, Rect(0, GROUND * SCALE, icon.width, icon.height), null)
        }
        return icon
    }

    private fun render(scenery: Scenery) = createBitmap(SIDE, GROUND).apply {
        copyPixelsFromBuffer(ByteBuffer.wrap(renderScenery(scenery, SIDE.toUInt(), GROUND.toUInt())))
    }

    companion object {
        const val EXTRA_PLAY = "play"

        /** Phones show about four when the app's icon is held down. */
        private const val IN_MENU = 4

        /** The drawing's side, where its ground ends and how much it is enlarged. */
        private const val SIDE = 72
        private const val GROUND = 60
        private const val SCALE = 6
    }
}
