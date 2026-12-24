package dev.skryx.bedrockbridge.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.SavedServer
import dev.skryx.bedrockbridge.ServerCheck
import dev.skryx.bedrockbridge.Stage

/** What can be done from the list. */
class ListActions(
    val onPlay: (SavedServer) -> Unit,
    val onMenu: (SavedServer) -> Unit,
    /** Puts a server in the place of another one: both are addresses. */
    val onMove: (from: String, to: String) -> Unit,
    val onAdd: () -> Unit,
    val onSettings: () -> Unit,
)

@Composable
fun ServerListPage(
    servers: List<SavedServer>,
    checks: Map<String, ServerCheck>,
    /** The address of the server the bridge is up for, if there is one. */
    active: String?,
    scroll: LazyGridState,
    actions: ListActions,
) {
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    val wholeLine: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    val reorder = rememberReorder(scroll, with(LocalDensity.current) { 72.dp.toPx() }, actions.onMove)
    Box(Modifier.fillMaxSize().background(Night.bedrock)) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 300.dp),
            state = scroll,
            contentPadding = PaddingValues(
                start = safe.calculateStartPadding(direction) + 16.dp,
                end = safe.calculateEndPadding(direction) + 16.dp,
                top = safe.calculateTopPadding() + 12.dp,
                bottom = safe.calculateBottomPadding() + 20.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = wholeLine) { Header(actions) }
            if (servers.isEmpty()) {
                item(span = wholeLine) { Empty(actions.onAdd) }
            } else {
                itemsIndexed(servers, key = { _, server -> server.address }) { index, server ->
                    val lifted = reorder.lifted == server.address
                    val growth by animateFloatAsState(if (lifted) 1.03f else 1f, label = "lifted")
                    val place = if (lifted) Modifier.zIndex(1f) else Modifier.animateItem()
                    ServerCard(
                        server, checks[server.address], active == server.address, actions,
                        above = servers.getOrNull(index - 1), below = servers.getOrNull(index + 1),
                        place.graphicsLayer {
                            val shift = reorder.shift(server.address)
                            translationX = shift.x
                            translationY = shift.y
                            scaleX = growth
                            scaleY = growth
                        },
                        Modifier.liftable(server.address, reorder, actions.onMove) { actions.onMenu(server) },
                    )
                }
                item(span = wholeLine) {
                    Text(
                        stringResource(R.string.list_hint),
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Night.hint,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        // Cards scrolling away must not end up under the clock.
        Spacer(
            Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                .background(Night.bedrock.copy(alpha = 0.92f)),
        )
    }
}

@Composable
private fun Header(actions: ListActions) {
    Row(
        Modifier.padding(start = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.list_title),
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            color = Night.text,
        )
        IconTile(Icons.Gear, stringResource(R.string.settings_title), actions.onSettings, tint = Night.textOnPicture)
        IconTile(Icons.Plus, stringResource(R.string.add_title), actions.onAdd, tint = Night.lantern)
    }
}

@Composable
private fun Empty(onAdd: () -> Unit) {
    Column {
        BridgeScene(Stage.Idle, SceneFrame.Card, Modifier.padding(top = 8.dp).clip(RoundedCornerShape(22.dp)))
        Text(
            stringResource(R.string.empty_title),
            Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp),
            style = MaterialTheme.typography.titleLarge,
            color = Night.text,
        )
        Text(
            stringResource(R.string.empty_body, LocalConsole.current.look.shortName),
            Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 20.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = Night.textSoft,
        )
        MainButton(stringResource(R.string.add_title), onAdd)
    }
}

@Composable
private fun ServerCard(
    server: SavedServer, check: ServerCheck?, active: Boolean, actions: ListActions,
    above: SavedServer?, below: SavedServer?, modifier: Modifier, hold: Modifier,
) {
    val shape = RoundedCornerShape(22.dp)
    val offline = check is ServerCheck.Offline && !active
    val menu = stringResource(R.string.card_menu)
    val up = stringResource(R.string.card_up)
    val down = stringResource(R.string.card_down)
    val lines = if (hasLargeText()) 2 else 1
    Box(
        // All on a single layer: clipped one by one, the layers would leave a light thread in the corners.
        modifier.graphicsLayer { clip = true; this.shape = shape; compositingStrategy = CompositingStrategy.Offscreen }
            .then(if (active) Modifier.border(2.dp, Night.lantern, shape) else Modifier)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(if (active) R.string.card_reopen else R.string.card_play, LocalConsole.current.look.shortName),
                onClick = { actions.onPlay(server) },
            )
            // Whoever does not see the screen moves the cards with these.
            .semantics {
                onLongClick(menu) { actions.onMenu(server); true }
                customActions = listOfNotNull(
                    above?.let { CustomAccessibilityAction(up) { actions.onMove(server.address, it.address); true } },
                    below?.let { CustomAccessibilityAction(down) { actions.onMove(server.address, it.address); true } },
                )
            }
            .then(hold),
    ) {
        Landscape(server.scenery, server.photo, Modifier.matchParentSize(), asleep = offline)
        Spacer(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    (if (lines > 1) 0.15f else 0.48f) to Color.Transparent, (if (lines > 1) 0.5f else 0.72f) to Night.shade.copy(alpha = 0.55f), 1f to Night.shade.copy(alpha = 0.9f),
                ),
            ),
        )
        Column(Modifier.heightIn(min = 158.dp).padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            StatusChip(check, active)
            Row(
                Modifier.padding(start = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        server.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Night.text,
                        maxLines = lines,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (server.title != server.shownAddress) {
                        Text(
                            server.shownAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = Night.textOnPicture,
                            maxLines = lines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    Modifier.size(56.dp).background(
                        if (offline) Color.White.copy(alpha = 0.16f) else Night.lantern, RoundedCornerShape(18.dp),
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Play, null, Modifier.size(26.dp), if (offline) Night.textOnPicture else Night.onLantern)
                }
            }
        }
    }
}

@Composable
private fun StatusChip(check: ServerCheck?, active: Boolean) {
    val (text, color) = when {
        active -> stringResource(R.string.status_active) to Night.lantern
        check is ServerCheck.Online ->
            stringResource(R.string.status_players, check.info.players, check.info.maxPlayers) to Night.grass
        check is ServerCheck.Offline -> stringResource(R.string.status_offline) to Night.alarm
        else -> stringResource(R.string.status_checking) to Night.textOnPicture
    }
    Text(
        text,
        Modifier.background(Night.shade.copy(alpha = 0.78f), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = color,
    )
}
