package dev.skryx.bedrockbridge.ui

import android.animation.ValueAnimator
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
import uniffi.bridge_ffi.Console

/** What the pages ask of the phone. */
class PhoneActions(
    val onPlay: (SavedServer) -> Unit,
    val onStop: () -> Unit,
    /** Talking to a home server may need a permission first. */
    val onAdd: () -> Unit,
    /** Hands a text to another app. */
    val onShare: (String) -> Unit,
    /** Installs the new version, or opens its page if there is nothing to install. */
    val onUpdate: (page: String) -> Unit,
    /** Opens a page on GitHub. */
    val onOpenPage: (String) -> Unit,
    val onOpenSettings: () -> Unit,
    val onPhotoFailed: () -> Unit,
)

@Composable
fun App(model: AppModel, phone: PhoneActions) = CompositionLocalProvider(
    LocalPhotos provides model.photos,
    // The phone's own "remove animations" counts too.
    LocalAnimations provides (model.settings.animations && ValueAnimator.areAnimatorsEnabled()),
    LocalConsole provides (model.settings.console ?: Console.XBOX),
) {
    val state by BridgeState.ui.collectAsStateWithLifecycle()
    val log by BridgeState.log.collectAsStateWithLifecycle()
    val scroll = rememberLazyGridState()
    val pickPhoto = rememberPhotoPicker(model, phone.onPhotoFailed)
    val scope = rememberCoroutineScope()
    val alreadyThere = stringResource(R.string.add_already_there)
    val depth = model.pages.size
    val openCode = { phone.onOpenPage(CODE_URL) }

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
        label = "pages",
    ) { (_, page) ->
        when (page) {
            Page.List -> {
                Watch(model)
                ServerListPage(
                    model.list.servers, model.checks, state.address.takeIf { state.running }, scroll,
                    ListActions(phone.onPlay, { model.held = it }, model.list::move, phone.onAdd, { model.open(Page.Settings) }),
                )
            }
            Page.Edit -> model.draft?.let { draft ->
                EditPage(draft, model::back, { model.saveDraft(alreadyThere) }, pickPhoto)
            }
            Page.Console -> ConsolePage(model.settings.console, model::back) {
                model.settings.console = it
                model.back()
            }
            Page.Settings -> SettingsPage(
                model.settings, model.update, { model.updateOpen = true }, model::open, openCode, model::back,
            )
            Page.Guide -> GuidePage(model::back)
            Page.Log -> LogPage(log, phone.onShare, model::back)
            Page.Credits -> CreditsPage(model::open, openCode, model::back)
            Page.License -> LicensePage(model::back)
            Page.Libraries -> LibrariesPage(model::back)
        }
    }

    ServerMenu(
        model.held,
        onDismiss = { model.held = null },
        onEdit = { model.edit(it) },
        onChange = { model.list.replace(it.address, it) },
        onRemove = model::remove,
        onShare = phone.onShare,
        onPin = if (model.shortcuts.canPin) ({ scope.launch { model.shortcuts.pin(it) } }) else null,
        pickPhoto = pickPhoto,
    )
    PlayPanel(
        open = model.panelOpen,
        state = state,
        title = (model.list.find(state.address) ?: model.chosen)?.title ?: state.address,
        notice = model.notice,
        // Dragging it down leaves the bridge up: the server's card says so and opens it again.
        onHide = { model.panelOpen = false; BridgeState.dismissed() },
        onStop = phone.onStop,
        onOpenSettings = phone.onOpenSettings,
    )
    UpdatePanel(
        model.update,
        // It must not cover what the user is doing: it waits for the list or the settings.
        visible = model.updateOpen && !model.panelOpen && model.held == null && model.pages.last() in AnnouncesUpdates,
        updater = model.updater,
        onLater = model::postponeUpdate,
        onUpdate = phone.onUpdate,
        onOpen = phone.onOpenPage,
    )
}

private const val CODE_URL = "https://github.com/SkryxDev/BedrockBridge"
private val AnnouncesUpdates = setOf(Page.List, Page.Settings)

@Composable
private fun Watch(model: AppModel) {
    val addresses = model.list.servers.mapTo(mutableSetOf(), SavedServer::address)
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
