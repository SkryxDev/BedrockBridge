package dev.skryx.bedrockbridge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.skryx.bedrockbridge.ui.BridgeActions
import dev.skryx.bedrockbridge.ui.BridgeScreen
import dev.skryx.bedrockbridge.ui.BridgeTheme
import dev.skryx.bedrockbridge.ui.NetworkNotice
import uniffi.bridge_ffi.BridgeException
import uniffi.bridge_ffi.normalizeAddress

class MainActivity : ComponentActivity() {
    private val preferences by lazy { getSharedPreferences("bridge", MODE_PRIVATE) }
    private val history by lazy { ServerHistory(preferences) }
    private lateinit var address: TextFieldState

    /** L'ultimo indirizzo rifiutato e il perché: vale finché il testo non cambia. */
    private var rejected by mutableStateOf<Pair<String, String>?>(null)
    private var notice by mutableStateOf<NetworkNotice?>(null)
    private var pending: String? = null

    private val askPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            val server = pending
            pending = null
            if (canUseLocalNetwork()) server?.let(::launchService) else notice = NetworkNotice.PermissionDenied
        }

    private val actions = BridgeActions(
        onStart = ::start,
        onStartSaved = { address.setTextAndPlaceCursorAtEnd(it.address); start() },
        onForget = { history.forget(it) },
        onStop = { BridgeService.stop(this) },
        onShareLog = ::shareLog,
        onOpenSettings = ::openSettings,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // L'app è solo scura: le icone di sistema restano chiare qualunque sia il tema del telefono.
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        address = TextFieldState(
            savedInstanceState?.getString(KEY_ADDRESS) ?: preferences.getString(KEY_ADDRESS, "").orEmpty(),
        )
        setContent {
            val state by BridgeState.ui.collectAsStateWithLifecycle()
            val log by BridgeState.log.collectAsStateWithLifecycle()
            LaunchedEffect(state.address, state.server?.name) {
                state.server?.let { history.remember(SavedServer(state.address, it.name)) }
            }
            BridgeTheme {
                BridgeScreen(
                    state = state,
                    log = log,
                    address = address,
                    addressError = rejected?.takeIf { (input, _) -> address.text.contentEquals(input) }?.second,
                    recent = history.servers,
                    notice = notice,
                    actions = actions,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = notice != NetworkNotice.PermissionDenied || canUseLocalNetwork()
        if (granted) notice = checkNetwork()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_ADDRESS, address.text.toString())
    }

    private fun start() {
        val input = address.text.toString()
        val server = try {
            normalizeAddress(input)
        } catch (error: BridgeException) {
            rejected = input to error.message.orEmpty()
            return
        }
        address.setTextAndPlaceCursorAtEnd(server)
        preferences.edit { putString(KEY_ADDRESS, server) }
        notice = checkNetwork()

        val missing = wantedPermissions().filterNot(::isGranted)
        if (missing.isEmpty()) {
            launchService(server)
        } else {
            pending = server
            askPermissions.launch(missing.toTypedArray())
        }
    }

    private fun launchService(server: String) = BridgeService.start(this, server)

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

    /** Le notifiche sono facoltative, la rete locale no. */
    private fun canUseLocalNetwork() =
        Build.VERSION.SDK_INT < LOCAL_NETWORK_API || isGranted(Manifest.permission.ACCESS_LOCAL_NETWORK)

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun shareLog(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, null))
    }

    private fun openSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
        )
    }

    private companion object {
        const val KEY_ADDRESS = "address"
        const val LOCAL_NETWORK_API = 37
    }
}
