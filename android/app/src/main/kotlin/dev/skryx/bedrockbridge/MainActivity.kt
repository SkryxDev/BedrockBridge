package dev.skryx.bedrockbridge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.skryx.bedrockbridge.ui.BridgeScreen
import dev.skryx.bedrockbridge.ui.BridgeTheme
import dev.skryx.bedrockbridge.ui.NetworkNotice
import uniffi.bridge_ffi.BridgeException
import uniffi.bridge_ffi.normalizeAddress

class MainActivity : ComponentActivity() {
    private val preferences by lazy { getSharedPreferences("bridge", MODE_PRIVATE) }
    private var address by mutableStateOf("")
    private var addressError by mutableStateOf<String?>(null)
    private var notice by mutableStateOf<NetworkNotice?>(null)
    private var pending: String? = null

    private val askPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            val server = pending
            pending = null
            if (canUseLocalNetwork()) server?.let(::launchService) else notice = NetworkNotice.PermissionDenied
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        address = savedInstanceState?.getString(KEY_ADDRESS)
            ?: preferences.getString(KEY_ADDRESS, "").orEmpty()
        setContent {
            val state by BridgeState.ui.collectAsStateWithLifecycle()
            val log by BridgeState.log.collectAsStateWithLifecycle()
            BridgeTheme {
                BridgeScreen(
                    state = state,
                    log = log,
                    address = address,
                    addressError = addressError,
                    notice = notice,
                    onAddressChange = { address = it; addressError = null },
                    onStart = ::start,
                    onStop = { BridgeService.stop(this) },
                    onShareLog = ::shareLog,
                    onOpenSettings = ::openSettings,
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
        outState.putString(KEY_ADDRESS, address)
    }

    private fun start() {
        val server = try {
            normalizeAddress(address)
        } catch (error: BridgeException) {
            addressError = error.message
            return
        }
        address = server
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
