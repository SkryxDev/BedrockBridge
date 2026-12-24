package dev.skryx.bedrockbridge.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.skryx.bedrockbridge.Draft
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.ServerCheck

/** Adds a server or edits one. */
@Composable
fun EditPage(draft: Draft, onClose: () -> Unit, onSave: () -> Unit, pickPhoto: PhotoPicker) {
    LaunchedEffect(draft) { draft.follow() }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val save = { focus.clearFocus(); onSave() }
    Column(Modifier.fillMaxSize().background(Night.bedrock).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            Crossfade(draft.scenery to draft.photo, label = "background") { (scenery, photo) ->
                Landscape(scenery, photo, Modifier.fillMaxWidth().height(217.dp))
            }
            Spacer(
                Modifier.fillMaxWidth().height(294.dp).background(
                    Brush.verticalGradient(
                        0f to Night.shade.copy(alpha = 0.45f), 0.3f to Color.Transparent, 0.4f to Color.Transparent,
                        0.72f to Night.bedrock.copy(alpha = 0.86f), 0.74f to Night.bedrock,
                    ),
                ),
            )
            Column(Modifier.widthIn(max = 600.dp).windowInsetsPadding(sides()).padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(206.dp))
                Headline(draft)
                Fields(draft, save)
                Text(
                    stringResource(if (draft.original == null) R.string.add_note else R.string.edit_note, LocalConsole.current.look.shortName),
                    Modifier.padding(top = 18.dp, bottom = 24.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Night.textSoft,
                )
            }
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(sides())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconTile(Icons.Close, stringResource(R.string.close), onClose, size = 46.dp, color = Night.shade.copy(alpha = 0.72f))
                BackgroundButton { focus.clearFocus(); choosing = true }
            }
        }
        MainButton(
            stringResource(if (draft.original == null) R.string.add_confirm else R.string.edit_confirm),
            save,
            Modifier.widthIn(max = 600.dp).windowInsetsPadding(sides())
                .windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 20.dp, vertical = 14.dp),
        )
    }
    BottomPanel(choosing, { choosing = false }) {
        BackgroundPicker(
            draft.scenery, draft.photo,
            onScenery = { draft.choose(it); choosing = false },
            onPhoto = { pickPhoto { photo -> draft.choose(photo); choosing = false } },
        )
    }
}

@Composable
private fun sides() = WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal)

@Composable
private fun BackgroundButton(onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(15.dp)).background(Night.shade.copy(alpha = 0.72f))
            .clickable(role = Role.Button, onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Picture, null, Modifier.size(20.dp), Night.text)
        Text(stringResource(R.string.background), style = MaterialTheme.typography.labelMedium, color = Night.text)
    }
}

/** What the server answered, and what it is called. */
@Composable
private fun Headline(draft: Draft) {
    val check = draft.check
    val (status, color) = when (check) {
        null -> stringResource(R.string.found_nothing_yet) to Night.textOnPicture
        ServerCheck.Running -> stringResource(R.string.found_searching) to Night.textOnPicture
        is ServerCheck.Online ->
            stringResource(R.string.found_online, check.info.players, check.info.maxPlayers) to Night.grass
        is ServerCheck.Offline -> sentence(check.reason) to Night.alarm
    }
    val fallback = stringResource(if (draft.original == null) R.string.add_untitled else R.string.edit_untitled)
    val name = draft.nickname.text.trim().toString().ifEmpty { draft.name }.ifEmpty { fallback }
    Column(Modifier.animateContentSize().semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(status, style = MaterialTheme.typography.bodySmall, color = color)
        Text(
            name,
            Modifier.padding(bottom = 20.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            color = Night.text,
            maxLines = if (hasLargeText()) 4 else 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Fields(draft: Draft, onSubmit: () -> Unit) {
    val focus = LocalFocusManager.current
    val next = { focus.moveFocus(FocusDirection.Next); Unit }
    var hostHadFocus by remember { mutableStateOf(false) }
    if (draft.original != null) {
        Field(
            draft.nickname, stringResource(R.string.name_label), draft.name.ifEmpty { stringResource(R.string.name_hint) },
            KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next), next,
            Modifier.padding(bottom = 14.dp), filter = InputTransformation.maxLengthTrim(40),
        )
    }
    val host = @Composable { modifier: Modifier ->
        Field(
            draft.host, stringResource(R.string.address_label), stringResource(R.string.address_hint),
            KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, KeyboardType.Uri, ImeAction.Next), next,
            modifier.onFocusChanged {
                if (hostHadFocus && !it.hasFocus) draft.splitHost()
                hostHadFocus = it.hasFocus
            },
            error = draft.error,
        )
    }
    val port = @Composable { modifier: Modifier ->
        Field(
            draft.port, stringResource(R.string.port_label), "19132",
            KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), onSubmit,
            modifier, filter = InputTransformation.maxLengthTrim(5),
        )
    }
    if (hasLargeText()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            host(Modifier.fillMaxWidth())
            port(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            host(Modifier.weight(1f))
            port(Modifier.width(104.dp))
        }
    }
    Text(
        draft.error?.let(::sentence) ?: stringResource(R.string.port_note),
        Modifier.padding(top = 10.dp),
        style = MaterialTheme.typography.bodySmall,
        color = if (draft.error != null) Night.alarm else Night.textSoft,
    )
}
