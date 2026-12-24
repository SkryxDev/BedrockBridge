package dev.skryx.bedrockbridge

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.skryx.bedrockbridge.ui.App
import dev.skryx.bedrockbridge.ui.BridgeTheme
import dev.skryx.bedrockbridge.ui.PhoneActions
import kotlinx.coroutines.launch
import uniffi.bridge_ffi.readLink
import uniffi.bridge_ffi.setLanguage

class MainActivity : ComponentActivity() {
    private val model by viewModels<AppModel>()

    private val askToPlay =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (canUseLocalNetwork()) {
                model.chosen?.let(::launchService)
            } else {
                model.notice = NetworkNotice.PermissionDenied
                model.panelOpen = true
            }
        }

    private val askToAdd =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { model.edit(null, model.linked) }

    private val askToInstall =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (model.updater.mayInstall()) model.installUpdate()
        }

    private val actions = PhoneActions(
        onPlay = ::play,
        onStop = ::stop,
        onAdd = { add() },
        onShare = ::share,
        onUpdate = ::update,
        onOpenPage = { open(Intent(Intent.ACTION_VIEW, it.toUri())) },
        onOpenSettings = {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        },
        onPhotoFailed = { Toast.makeText(this, R.string.background_failed, Toast.LENGTH_LONG).show() },
    )

    /** What the app was opened with, until it is in front. */
    private var arriving: Intent? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setLanguage(getString(R.string.core_language))
        // The app is dark only: the system icons stay light whatever the phone's theme.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        // Opening the app from the notification goes back to where the bridge is active.
        if (savedInstanceState == null && BridgeState.ui.value.running) model.panelOpen = true
        val old = savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!old) arriving = intent
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                LocalNetwork(this@MainActivity).follow().collect {
                    if (model.notice != NetworkNotice.PermissionDenied) model.notice = it.notice
                }
            }
        }
        setContent { BridgeTheme { App(model, actions) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        arriving = intent
    }

    override fun onResume() {
        super.onResume()
        arriving?.let(::arrived)
        arriving = null
        if (model.notice == NetworkNotice.PermissionDenied && canUseLocalNetwork()) model.notice = checkNetwork()
        model.lookForUpdate()
    }

    /** From an icon on the Home screen or from a link. A link only fills in the page: the user decides. */
    private fun arrived(intent: Intent) {
        intent.getStringExtra(Shortcuts.EXTRA_PLAY)?.let(model.list::find)?.let(::play)
        if (intent.action == Intent.ACTION_VIEW) intent.dataString?.let(::readLink)?.let(::add)
    }

    private fun play(server: SavedServer) {
        val state = BridgeState.ui.value
        if (state.running && state.address == server.address) {
            model.panelOpen = true
            return
        }
        model.chosen = server
        model.notice = checkNetwork()
        val missing = wantedPermissions().filterNot(::isGranted)
        if (missing.isEmpty()) launchService(server) else askToPlay.launch(missing.toTypedArray())
    }

    private fun launchService(server: SavedServer) {
        BridgeState.opening(server.address)
        model.panelOpen = true
        BridgeService.start(this, server.address)
    }

    private fun stop() {
        model.panelOpen = false
        BridgeState.dismissed()
        BridgeService.stop(this)
    }

    /** Without the permission a home server would look offline already while adding it. */
    private fun add(address: String = "") {
        model.linked = address
        model.held = null
        model.panelOpen = false
        if (canUseLocalNetwork()) model.edit(null, address) else askToAdd.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
    }

    private fun update(page: String) {
        when {
            model.update?.apk == null -> open(Intent(Intent.ACTION_VIEW, page.toUri()))
            model.updater.mayInstall() -> model.installUpdate()
            else -> try {
                val app = Uri.fromParts("package", packageName, null)
                askToInstall.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, app))
            } catch (_: ActivityNotFoundException) {
                open(Intent(Intent.ACTION_VIEW, page.toUri()))
            }
        }
    }

    private fun checkNetwork() = LocalNetwork(this).now().notice

    private fun wantedPermissions() = buildList {
        if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_API) add(Manifest.permission.ACCESS_LOCAL_NETWORK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Notifications are optional, the local network is not. */
    private fun canUseLocalNetwork() =
        Build.VERSION.SDK_INT < LOCAL_NETWORK_API || isGranted(Manifest.permission.ACCESS_LOCAL_NETWORK)

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.nothing_opens_it, Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val LOCAL_NETWORK_API = 37
    }
}
