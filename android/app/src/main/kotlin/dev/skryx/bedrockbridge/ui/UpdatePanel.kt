package dev.skryx.bedrockbridge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.AppUpdater
import dev.skryx.bedrockbridge.BuildConfig
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.UpdateStep
import uniffi.bridge_ffi.Update

/** Tells that a newer version is out, downloads it and hands it to Android. */
@Composable
fun UpdatePanel(
    update: Update?,
    visible: Boolean,
    updater: AppUpdater,
    onLater: () -> Unit,
    onUpdate: (page: String) -> Unit,
    onOpen: (page: String) -> Unit,
) {
    if (update == null) return
    BottomPanel(visible, onLater) {
        when (val step = AppUpdater.step) {
            UpdateStep.Offered -> PanelPage(
                stringResource(R.string.update_title, update.version),
                stringResource(R.string.update_detail, BuildConfig.VERSION_NAME),
            ) {
                Group {
                    LinkRow(stringResource(R.string.update_news), "GitHub", { onOpen(update.page) }, first = true, external = true)
                }
                if (update.apk != null && !updater.mayInstall()) {
                    Text(
                        stringResource(R.string.update_permission), Modifier.padding(horizontal = 6.dp),
                        style = MaterialTheme.typography.bodySmall, color = Night.textSoft,
                    )
                }
                Buttons(R.string.update_later, onLater, R.string.update_install) { onUpdate(update.page) }
            }
            UpdateStep.Downloading -> {
                val size = update.apk?.size?.toLong() ?: 0
                PanelPage(
                    stringResource(R.string.update_downloading, update.version),
                    stringResource(R.string.update_progress, updater.done / MB, size / MB),
                ) {
                    BlockBar(if (size > 0) updater.done.toFloat() / size else 0f)
                    Buttons(R.string.update_cancel, onLater)
                }
            }
            UpdateStep.Confirming -> PanelPage(
                stringResource(R.string.update_confirm_title), stringResource(R.string.update_confirm_detail),
            ) {
                Buttons(R.string.close, onLater)
            }
            is UpdateStep.Failed -> PanelPage(stringResource(R.string.update_failed_title), sentence(step.reason)) {
                Group { LinkRow("GitHub", null, { onOpen(update.page) }, first = true, external = true) }
                Buttons(R.string.update_later, onLater, R.string.update_retry) { onUpdate(update.page) }
            }
        }
    }
}

private const val MB = 1_000_000

@Composable
private fun Buttons(back: Int, onBack: () -> Unit, go: Int? = null, onGo: () -> Unit = {}) {
    Row(Modifier.padding(top = 14.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SoftButton(stringResource(back), onBack, Modifier.weight(1f))
        if (go != null) SoftButton(stringResource(go), onGo, Modifier.weight(1f), tint = Night.lantern)
    }
}

/** Progress in blocks, like everything the app builds. */
@Composable
private fun BlockBar(share: Float) {
    val progress = share.coerceIn(0f, 1f)
    Canvas(
        Modifier.fillMaxWidth().height(14.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) },
    ) {
        val gap = 3.dp.toPx()
        val width = (size.width - gap * (BLOCKS - 1)) / BLOCKS
        repeat(BLOCKS) { index ->
            val color = if (index < progress * BLOCKS) Night.lantern else Night.button
            drawRect(color, Offset(index * (width + gap), 0f), Size(width, size.height))
        }
    }
}

private const val BLOCKS = 24
