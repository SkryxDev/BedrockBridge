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
import dev.skryx.bedrockbridge.ui.App
import dev.skryx.bedrockbridge.ui.BridgeTheme
import dev.skryx.bedrockbridge.ui.PhoneActions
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
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { model.edit(null) }

    private val askToInstall =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (model.updater.mayInstall()) model.installUpdate()
        }

    private val actions = PhoneActions(
        onPlay = ::play,
        onStop = ::stop,
        onAdd = ::add,
        onShareLog = ::shareLog,
        onUpdate = ::update,
        onOpenPage = { open(Intent(Intent.ACTION_VIEW, it.toUri())) },
        onOpenSettings = {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        },
        onPhotoFailed = { Toast.makeText(this, R.string.background_failed, Toast.LENGTH_LONG).show() },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setLanguage(getString(R.string.core_language))
        // The app is dark only: the system icons stay light whatever the phone's theme.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        // Opening the app from the notification goes back to where the bridge is active.
        if (savedInstanceState == null && BridgeState.ui.value.running) model.panelOpen = true
        setContent { BridgeTheme { App(model, actions) } }
    }

    override fun onResume() {
        super.onResume()
        val granted = model.notice != NetworkNotice.PermissionDenied || canUseLocalNetwork()
        if (granted) model.notice = checkNetwork()
        model.lookForUpdate()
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
    private fun add() {
        if (canUseLocalNetwork()) model.edit(null) else askToAdd.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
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

    private fun checkNetwork(): NetworkNotice? {
        val network = LocalNetwork(this)
        return when {
            network.home() == null -> NetworkNotice.NoWifi
            network.hasVpn() -> NetworkNotice.Vpn
            else -> null
        }
    }

    private fun wantedPermissions() = buildList {
        if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_API) add(Manifest.permission.ACCESS_LOCAL_NETWORK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Notifications are optional, the local network is not. */
    private fun canUseLocalNetwork() =
        Build.VERSION.SDK_INT < LOCAL_NETWORK_API || isGranted(Manifest.permission.ACCESS_LOCAL_NETWORK)

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun shareLog(text: String) {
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
