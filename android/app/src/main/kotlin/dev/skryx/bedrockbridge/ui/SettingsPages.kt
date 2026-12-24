package dev.skryx.bedrockbridge.ui

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.AppSettings
import dev.skryx.bedrockbridge.BuildConfig
import dev.skryx.bedrockbridge.Page
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.Stage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uniffi.bridge_ffi.Update

@Composable
fun SettingsPage(
    settings: AppSettings,
    update: Update?,
    onUpdate: () -> Unit,
    onOpen: (Page) -> Unit,
    onCode: () -> Unit,
    onBack: () -> Unit,
) {
    SubPage(stringResource(R.string.settings_title), onBack) {
        SectionLabel(stringResource(R.string.settings_general))
        val console = LocalConsole.current.look
        Group {
            GroupRow(
                stringResource(R.string.console_title), console.name,
                Modifier.clickable(role = Role.Button) { onOpen(Page.Console) }, first = true,
            ) {
                PixelIcon(console.icon, Night.lantern)
                Icon(Icons.Forward, null, Modifier.size(18.dp), Night.hint)
            }
            SwitchRow(
                stringResource(R.string.setting_stops), stringResource(R.string.setting_stops_detail, console.shortName),
                settings.stopsByItself, { settings.stopsByItself = it },
            )
            SwitchRow(
                stringResource(R.string.setting_animations), stringResource(R.string.setting_animations_detail),
                settings.animations, { settings.animations = it },
            )
            SwitchRow(
                stringResource(R.string.setting_vibration), stringResource(R.string.setting_vibration_detail),
                settings.vibration, { settings.vibration = it },
            )
            SwitchRow(
                stringResource(R.string.setting_updates), stringResource(R.string.setting_updates_detail),
                settings.looksForUpdates, { settings.looksForUpdates = it },
            )
        }
        SectionLabel(stringResource(R.string.settings_help))
        Group {
            LinkRow(stringResource(R.string.guide_title), stringResource(R.string.guide_detail), { onOpen(Page.Guide) }, first = true)
            LinkRow(stringResource(R.string.log_title), stringResource(R.string.log_detail), { onOpen(Page.Log) })
        }
        SectionLabel(stringResource(R.string.settings_about))
        Group {
            if (update != null) {
                LinkRow(
                    stringResource(R.string.update_title, update.version), stringResource(R.string.update_now),
                    onUpdate, first = true,
                )
            }
            LinkRow("GitHub", stringResource(R.string.code_place), onCode, first = update == null, external = true)
            LinkRow(stringResource(R.string.credits_title), "GPL 3.0", { onOpen(Page.Credits) })
        }
        Text(
            stringResource(R.string.settings_footer, BuildConfig.VERSION_NAME),
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = Night.hint,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun GuidePage(onBack: () -> Unit) {
    val look = LocalConsole.current.look
    val console = look.shortName
    SubPage(stringResource(R.string.guide_title), onBack) {
        GuideStep(stringResource(R.string.guide_1_title), stringResource(R.string.guide_1_body), Stage.Idle)
        GuideStep(stringResource(R.string.guide_2_title), stringResource(R.string.guide_2_body, console), Stage.WaitingConsole)
        GuideStep(
            stringResource(R.string.guide_3_title, console), stringResource(R.string.guide_3_body, console), Stage.Transferred,
        )
        SectionLabel(stringResource(R.string.guide_online))
        Group { Hint(Icons.Check, stringResource(R.string.guide_subscription, look.subscription), first = true) }
        SectionLabel(stringResource(R.string.guide_trouble, console))
        Group {
            Hint(Icons.Check, stringResource(R.string.guide_trouble_wifi, console), first = true)
            Hint(Icons.Check, stringResource(R.string.guide_trouble_vpn))
            Hint(Icons.Check, stringResource(R.string.guide_trouble_wait))
            Hint(Icons.Check, stringResource(R.string.guide_trouble_version, console, look.minecraft))
        }
        SectionLabel(stringResource(R.string.guide_more))
        Group { Hint(Icons.Pencil, stringResource(R.string.guide_more_edit), first = true) }
    }
}

@Composable
private fun GuideStep(title: String, body: String, stage: Stage) {
    Group {
        BridgeScene(stage, SceneFrame.Card)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title, Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium, color = Night.text,
            )
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Night.textSoft)
        }
    }
}

@Composable
private fun Hint(icon: ImageVector, text: String, first: Boolean = false) {
    GroupRow(
        text, null, first = first,
        lead = { Icon(icon, null, Modifier.size(18.dp), Night.grass) },
    )
}

@Composable
fun LogPage(lines: List<String>, onShare: (String) -> Unit, onBack: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    val text = lines.joinToString("\n")
    SubPage(stringResource(R.string.log_title), onBack) {
        Text(
            stringResource(R.string.log_privacy),
            Modifier.padding(horizontal = 6.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = Night.textSoft,
        )
        if (lines.isNotEmpty()) {
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton(
                    stringResource(if (copied) R.string.log_copied else R.string.log_copy),
                    {
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("BedrockBridge", text)))
                            copied = true
                        }
                    },
                    Modifier.weight(1f),
                )
                SoftButton(stringResource(R.string.log_share), { onShare(text) }, Modifier.weight(1f), tint = Night.lantern)
            }
        }
        Box(
            Modifier.padding(top = 16.dp).fillMaxWidth()
                .background(Night.slot, RoundedCornerShape(22.dp)).padding(16.dp),
            Alignment.TopStart,
        ) {
            SelectionContainer {
                Text(
                    text.ifEmpty { stringResource(R.string.log_empty) },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize * 0.88f),
                    color = Night.textSoft,
                )
            }
        }
    }
}
