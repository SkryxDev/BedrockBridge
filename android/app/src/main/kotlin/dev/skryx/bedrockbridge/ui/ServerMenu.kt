package dev.skryx.bedrockbridge.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.SavedServer
import uniffi.bridge_ffi.Scenery
import uniffi.bridge_ffi.allScenery
import uniffi.bridge_ffi.sceneryLabel

/** Opens the gallery and returns the photo already copied into the app. */
typealias PhotoPicker = (onPicked: (String) -> Unit) -> Unit

private enum class MenuPart { Choices, Background, Share, Remove }

/** The panel that opens when a server is held down. */
@Composable
fun ServerMenu(
    server: SavedServer?,
    onDismiss: () -> Unit,
    onEdit: (SavedServer) -> Unit,
    onChange: (SavedServer) -> Unit,
    onRemove: (SavedServer) -> Unit,
    onShare: (String) -> Unit,
    /** Null if the phone's Home screen does not take icons from apps. */
    onPin: ((SavedServer) -> Unit)?,
    pickPhoto: PhotoPicker,
) {
    // While the panel goes down the chosen server is already gone.
    var last by remember { mutableStateOf(server) }
    var part by remember { mutableStateOf(MenuPart.Choices) }
    if (server != null && server != last) {
        last = server
        part = MenuPart.Choices
    }
    val shown = last ?: return
    val close = { part = MenuPart.Choices; onDismiss() }
    BottomPanel(server != null, close) {
        AnimatedContent(
            part,
            transitionSpec = { (fadeIn() togetherWith fadeOut()).using(SizeTransform(clip = false)) },
            label = "menu",
        ) { visible ->
            when (visible) {
                MenuPart.Choices -> Choices(
                    shown,
                    onEdit = { close(); onEdit(shown) },
                    onBackground = { part = MenuPart.Background },
                    onShare = { part = MenuPart.Share },
                    onPin = onPin?.let { { close(); it(shown) } },
                    onRemove = { part = MenuPart.Remove },
                )
                MenuPart.Background -> BackgroundPicker(
                    shown.scenery, shown.photo,
                    onScenery = { onChange(shown.copy(scenery = it, photo = null)); close() },
                    onPhoto = { pickPhoto { photo -> onChange(shown.copy(photo = photo)); close() } },
                )
                MenuPart.Share -> SharePage(shown, onShare)
                MenuPart.Remove -> Remove(
                    shown.title,
                    onKeep = { part = MenuPart.Choices },
                    onRemove = { onRemove(shown); close() },
                )
            }
        }
    }
}

/** What a panel holds: a title, a line below it and the rest. */
@Composable
fun PanelPage(title: String, detail: String?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).panelBottom()) {
        PanelHandle(Modifier.align(Alignment.CenterHorizontally))
        Text(
            title,
            Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = Night.text,
            maxLines = if (hasLargeText()) 4 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (detail != null) {
            Text(
                detail,
                Modifier.padding(horizontal = 6.dp).padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Night.textSoft,
            )
        }
        Spacer(Modifier.height(16.dp))
        content()
    }
}

@Composable
private fun Choices(
    server: SavedServer,
    onEdit: () -> Unit,
    onBackground: () -> Unit,
    onShare: () -> Unit,
    onPin: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    PanelPage(server.title, server.shownAddress.takeIf { it != server.title }) {
        Group {
            GroupRow(
                stringResource(R.string.menu_edit), stringResource(R.string.menu_edit_detail),
                Modifier.clickable(role = Role.Button, onClick = onEdit), first = true,
                lead = { Icon(Icons.Pencil, null, Modifier.size(22.dp), Night.lantern) },
            )
            GroupRow(
                stringResource(R.string.menu_background), stringResource(R.string.menu_background_detail),
                Modifier.clickable(role = Role.Button, onClick = onBackground),
                lead = { Icon(Icons.Picture, null, Modifier.size(22.dp), Night.lantern) },
            )
            GroupRow(
                stringResource(R.string.menu_share), stringResource(R.string.menu_share_detail),
                Modifier.clickable(role = Role.Button, onClick = onShare),
                lead = { Icon(Icons.Share, null, Modifier.size(22.dp), Night.lantern) },
            )
            if (onPin != null) {
                GroupRow(
                    stringResource(R.string.menu_pin), stringResource(R.string.menu_pin_detail),
                    Modifier.clickable(role = Role.Button, onClick = onPin),
                    lead = { Icon(Icons.Home, null, Modifier.size(22.dp), Night.lantern) },
                )
            }
            GroupRow(
                stringResource(R.string.menu_remove), null,
                Modifier.clickable(role = Role.Button, onClick = onRemove), tint = Night.alarm,
                lead = { Icon(Icons.Trash, null, Modifier.size(22.dp), Night.alarm) },
            )
        }
    }
}

@Composable
private fun Remove(title: String, onKeep: () -> Unit, onRemove: () -> Unit) {
    PanelPage(stringResource(R.string.remove_title, title), stringResource(R.string.remove_detail)) {
        Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SoftButton(stringResource(R.string.remove_keep), onKeep, Modifier.weight(1f))
            SoftButton(stringResource(R.string.remove_confirm), onRemove, Modifier.weight(1f), tint = Night.alarm)
        }
    }
}

/** The app's landscapes and, first of all, a photo of the user's own. */
@Composable
fun BackgroundPicker(scenery: Scenery, photo: String?, onScenery: (Scenery) -> Unit, onPhoto: () -> Unit) {
    val choices = remember { listOf<Scenery?>(null) + allScenery() }
    PanelPage(stringResource(R.string.background_title), stringResource(R.string.background_detail)) {
        Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            choices.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { choice ->
                        val picked = if (choice == null) photo != null else photo == null && choice == scenery
                        Tile(
                            label = if (choice == null) stringResource(R.string.background_photo) else sceneryLabel(choice),
                            picked = picked,
                            onClick = { if (choice == null) onPhoto() else onScenery(choice) },
                            modifier = Modifier.weight(1f),
                        ) {
                            when {
                                choice != null -> Landscape(choice, null, Modifier.fillMaxSize(), pixel = 2.dp)
                                photo != null -> Landscape(scenery, photo, Modifier.fillMaxSize())
                                else -> Box(Modifier.fillMaxSize().background(Night.tile), Alignment.Center) {
                                    Icon(Icons.Picture, null, Modifier.size(26.dp), Night.lantern)
                                }
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Tile(
    label: String, picked: Boolean, onClick: () -> Unit, modifier: Modifier, picture: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.selectable(picked, role = Role.RadioButton, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(66.dp).clip(shape)) {
            picture()
            if (picked) {
                Box(Modifier.fillMaxSize().border(3.dp, Night.lantern, shape))
                Box(
                    Modifier.align(Alignment.TopEnd).padding(7.dp).size(20.dp).background(Night.lantern, CircleShape),
                    Alignment.Center,
                ) { Icon(Icons.Check, null, Modifier.size(13.dp), Night.onLantern) }
            }
        }
        Text(
            label,
            Modifier.padding(start = 4.dp, top = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (picked) Night.lantern else Night.textSoft,
            maxLines = 1,
        )
    }
}
