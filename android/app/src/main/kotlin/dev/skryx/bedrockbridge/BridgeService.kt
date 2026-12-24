package dev.skryx.bedrockbridge

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Network
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import uniffi.bridge_ffi.Bridge
import uniffi.bridge_ffi.BridgeEvent
import uniffi.bridge_ffi.BridgeException
import uniffi.bridge_ffi.BridgeListener
import uniffi.bridge_ffi.coreVersion
import uniffi.bridge_ffi.setLanguage

/** Keeps the host alive while the user looks at the console and not at the phone. */
class BridgeService : Service() {
    private var bridge: Bridge? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val watching = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var followingNetwork: Job? = null

    override fun onCreate() {
        super.onCreate()
        setLanguage(getString(R.string.core_language))
        watching.launch {
            BridgeState.ui.map { it.stage }.distinctUntilChanged().collectLatest(::reached)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val address = intent?.getStringExtra(EXTRA_ADDRESS)
        if (address == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification(address),
            // Before Android 10 the type did not exist and this value is ignored.
            @SuppressLint("InlinedApi") ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        inTurn { start(address) }
        return START_NOT_STICKY
    }

    private fun start(address: String) {
        val network = LocalNetwork(this)
        BridgeState.started(
            address,
            listOf("BedrockBridge ${BuildConfig.VERSION_NAME}, core ${coreVersion()}") + network.describe(),
        )
        val home = network.home()
        open(address, home)
        followingNetwork?.cancel()
        followingNetwork = watching.launch { follow(network, address, home) }
    }

    /** Whatever was open belongs to the network it was opened on: on another one it hears nothing. */
    private suspend fun follow(network: LocalNetwork, address: String, opened: Network?) {
        var home = opened
        network.follow().collect { now ->
            if (now.home == null) BridgeState.log("Wi-Fi lost, waiting for it to come back")
            if (now.home == null || now.home == home) return@collect
            home = now.home
            inTurn {
                BridgeState.reopened()
                network.describe().drop(1).forEach(BridgeState::log)
                open(address, now.home)
            }
        }
    }

    private fun open(address: String, home: Network?) {
        release()
        LocalNetwork(this).use(home)
        acquireLocks()
        try {
            bridge = Bridge.start(listOf(address), sweep = false, Listener)
            BridgeState.log("Listening for $address")
        } catch (error: BridgeException) {
            BridgeState.failed(error.message.orEmpty())
            stopSelf()
        }
    }

    /** Whoever is watching the television feels the steps in their hand. */
    private suspend fun reached(stage: Stage) {
        val settings = AppSettings(AppSettings.preferences(this))
        val pattern = when (stage) {
            Stage.WaitingConsole, Stage.ConsoleFound -> longArrayOf(0, 35)
            Stage.Transferred -> longArrayOf(0, 45, 90, 45, 90, 120)
            else -> null
        }
        if (pattern != null && settings.vibration) {
            getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(pattern, -1))
        }
        if (stage == Stage.Transferred && settings.stopsByItself) {
            delay(STOP_AFTER_MS)
            BridgeState.log("Stopped by itself")
        } else {
            delay(MAX_AWAKE_MS)
            BridgeState.log("Nothing happened for an hour: stopped by itself")
        }
        stopSelf()
    }

    private fun acquireLocks() {
        multicastLock = applicationContext.getSystemService(WifiManager::class.java)
            .createMulticastLock("bedrockbridge:lan")
            .apply { setReferenceCounted(false); acquire() }
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bedrockbridge:host")
            .apply { setReferenceCounted(false); acquire(WAKE_LOCK_MS) }
    }

    private fun release() {
        bridge?.run { stop(); close() }
        bridge = null
        multicastLock?.release()
        multicastLock = null
        wakeLock?.release()
        wakeLock = null
        LocalNetwork(this).use(null)
    }

    override fun onDestroy() {
        watching.cancel()
        inTurn {
            release()
            BridgeState.stopped()
        }
        super.onDestroy()
    }

    private fun notification(address: String): Notification {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(address)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private object Listener : BridgeListener {
        override fun onEvent(event: BridgeEvent) = BridgeState.on(event)
        override fun onLog(line: String) = BridgeState.log(line)
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val turn = Mutex()

        /**
         * Starts and stops work away from the interface's thread and one at a time, in the order they
         * arrive, even across two instances of the service: the port must be freed before reopening it.
         */
        private fun inTurn(work: () -> Unit) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                turn.withLock { withContext(Dispatchers.IO) { work() } }
            }
        }

        private const val EXTRA_ADDRESS = "address"
        private const val CHANNEL_ID = "host"
        private const val NOTIFICATION_ID = 1

        /** After an hour without news someone has forgotten about it: the battery matters more. */
        private const val MAX_AWAKE_MS = 60 * 60 * 1000L

        /** Only a safety net: the service lets go of it when it stops. */
        private const val WAKE_LOCK_MS = 12 * 60 * 60 * 1000L
        private const val STOP_AFTER_MS = 60 * 1000L

        fun start(context: Context, address: String) {
            val intent = Intent(context, BridgeService::class.java).putExtra(EXTRA_ADDRESS, address)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BridgeService::class.java))
        }
    }
}
