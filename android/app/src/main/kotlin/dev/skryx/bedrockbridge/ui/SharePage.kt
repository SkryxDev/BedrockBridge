package dev.skryx.bedrockbridge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.SavedServer
import uniffi.bridge_ffi.qrPicture
import uniffi.bridge_ffi.shareLink

/** Passes a server to a friend: a code to point the camera at, or a link to send. */
@Composable
fun SharePage(server: SavedServer, onSend: (String) -> Unit) {
    val link = remember(server.address) { shareLink(server.address) }
    PanelPage(stringResource(R.string.share_title, server.title), stringResource(R.string.share_detail)) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) {
            QrCode(link, stringResource(R.string.share_code, server.title))
        }
        val message = stringResource(R.string.share_message, server.title, server.shownAddress, link)
        MainButton(stringResource(R.string.share_send), { onSend(message) }, Modifier.padding(top = 18.dp, bottom = 6.dp))
    }
}

@Composable
private fun QrCode(text: String, description: String) {
    val (side, picture) = remember(text) {
        val code = qrPicture(text) ?: return@remember null
        val side = code.side.toInt()
        side to picture(code.pixels, side, side)
    } ?: return
    Canvas(
        Modifier.size(248.dp).clip(RoundedCornerShape(22.dp)).background(Paper)
            .semantics { contentDescription = description; role = Role.Image },
    ) {
        // Whole blocks only: a blurred edge makes the code harder to read.
        val shown = (size.minDimension / side).toInt() * side
        val margin = ((size.minDimension - shown) / 2).toInt()
        drawImage(
            picture, dstOffset = IntOffset(margin, margin), dstSize = IntSize(shown, shown), filterQuality = FilterQuality.None,
        )
    }
}

/** The same light color as the code. */
private val Paper = Color(0xFFF2F5FA)
