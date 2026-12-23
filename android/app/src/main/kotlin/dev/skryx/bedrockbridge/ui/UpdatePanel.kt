package dev.skryx.bedrockbridge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.BuildConfig
import dev.skryx.bedrockbridge.R
import uniffi.bridge_ffi.Update

/** Tells that a newer version is out. [onOpen] hands an address to the browser. */
@Composable
fun UpdatePanel(update: Update?, visible: Boolean, onLater: () -> Unit, onOpen: (String) -> Unit) {
    if (update == null) return
    BottomPanel(visible, onLater) {
        PanelPage(
            stringResource(R.string.update_title, update.version),
            stringResource(R.string.update_detail, BuildConfig.VERSION_NAME),
        ) {
            Group {
                LinkRow(stringResource(R.string.update_news), "GitHub", { onOpen(update.page) }, first = true, external = true)
            }
            Row(Modifier.padding(top = 14.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton(stringResource(R.string.update_later), onLater, Modifier.weight(1f))
                SoftButton(
                    stringResource(R.string.update_download), { onOpen(update.apk ?: update.page) },
                    Modifier.weight(1f), tint = Night.lantern,
                )
            }
        }
    }
}
