package dev.skryx.bedrockbridge.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import dev.skryx.bedrockbridge.AppModel
import dev.skryx.bedrockbridge.BridgeState
import dev.skryx.bedrockbridge.Page
import dev.skryx.bedrockbridge.R
import dev.skryx.bedrockbridge.SavedServer
import kotlinx.coroutines.launch

/** Ciò che le pagine chiedono al telefono. */
class PhoneActions(
    val onPlay: (SavedServer) -> Unit,
    val onStop: () -> Unit,
    /** Prima di parlare con un server di casa può servire un permesso. */
    val onAdd: () -> Unit,
    val onShareLog: (String) -> Unit,
    val onOpenCode: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onPhotoFailed: () -> Unit,
)

@Composable
fun App(model: AppModel, phone: PhoneActions) = CompositionLocalProvider(
    LocalPhotos provides model.photos,
    LocalAnimations provides model.settings.animations,
) {
    val state by BridgeState.ui.collectAsStateWithLifecycle()
    val log by BridgeState.log.collectAsStateWithLifecycle()
    val scroll = rememberLazyGridState()
    val pickPhoto = rememberPhotoPicker(model, phone.onPhotoFailed)
    var menu by remember { mutableStateOf<SavedServer?>(null) }
    val alreadyThere = stringResource(R.string.add_already_there)
    val depth = model.pages.size

    BackHandler(depth > 1, model::back)
    AnimatedContent(
        depth to model.pages.last(),
        transitionSpec = {
            val side = if (targetState.first > initialState.first) 1 else -1
            if (!model.settings.animations) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                (fadeIn() + slideInHorizontally { side * it / 5 }) togetherWith
                    (fadeOut() + slideOutHorizontally { -side * it / 5 })
            }
        },
        label = "pagine",
    ) { (_, page) ->
        when (page) {
            Page.List -> {
                Watch(model)
                ServerListPage(
                    model.list.servers, model.checks, state.address.takeIf { state.running }, scroll,
                    ListActions(phone.onPlay, { menu = it }, phone.onAdd, { model.open(Page.Settings) }),
                )
            }
            Page.Edit -> model.draft?.let { draft ->
                EditPage(draft, model::back, { model.saveDraft(alreadyThere) }, pickPhoto)
            }
            Page.Settings -> SettingsPage(model.settings, model::open, phone.onOpenCode, model::back)
            Page.Guide -> GuidePage(model::back)
            Page.Log -> LogPage(log, phone.onShareLog, model::back)
            Page.Credits -> CreditsPage(model::open, phone.onOpenCode, model::back)
            Page.Licence -> LicencePage(model::back)
            Page.Libraries -> LibrariesPage(model::back)
        }
    }

    ServerMenu(
        menu,
        onDismiss = { menu = null },
        onEdit = model::edit,
        onChange = { model.list.replace(it.address, it) },
        onRemove = model::remove,
        pickPhoto = pickPhoto,
    )
    PlayPanel(
        open = model.panelOpen,
        state = state,
        title = (model.list.find(state.address) ?: model.chosen)?.title ?: state.address,
        notice = model.notice,
        // Trascinandolo giù il ponte resta attivo: la scheda del server lo dice e lo riapre.
        onHide = { model.panelOpen = false; BridgeState.dismissed() },
        onStop = phone.onStop,
        onOpenSettings = phone.onOpenSettings,
    )
}

@Composable
private fun Watch(model: AppModel) {
    val addresses = model.list.servers.map(SavedServer::address)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(addresses, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.watch(addresses) }
    }
}

@Composable
private fun rememberPhotoPicker(model: AppModel, onFailed: () -> Unit): PhotoPicker {
    val scope = rememberCoroutineScope()
    var waiting by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { source ->
        val onPicked = waiting
        waiting = null
        if (source != null && onPicked != null) {
            scope.launch { model.importPhoto(source)?.let(onPicked) ?: onFailed() }
        }
    }
    return remember(gallery) {
        { onPicked ->
            waiting = onPicked
            gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        }
    }
}
