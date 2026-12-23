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

/** Tiene vivo l'host mentre l'utente guarda la console e non il telefono. */
class BridgeService : Service() {
    private var bridge: Bridge? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val watching = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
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
            // Prima di Android 10 il tipo non esisteva e questo valore viene ignorato.
            @SuppressLint("InlinedApi") ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        inTurn { start(address) }
        return START_NOT_STICKY
    }

    private fun start(address: String) {
        release()
        val network = LocalNetwork(this)
        BridgeState.started(
            address,
            listOf("BedrockBridge ${BuildConfig.VERSION_NAME}, core ${coreVersion()}") + network.describe(),
        )
        network.use(network.home())
        acquireLocks()
        try {
            bridge = Bridge.start(listOf(address), sweep = false, Listener)
            BridgeState.log("In ascolto per $address")
        } catch (error: BridgeException) {
            BridgeState.failed(error.message.orEmpty())
            stopSelf()
        }
    }

    /** Chi sta guardando la televisione sente i passaggi nella mano. */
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
            BridgeState.log("Fermata da sola")
            stopSelf()
        }
    }

    private fun acquireLocks() {
        multicastLock = applicationContext.getSystemService(WifiManager::class.java)
            .createMulticastLock("bedrockbridge:lan")
            .apply { setReferenceCounted(false); acquire() }
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bedrockbridge:host")
            .apply { setReferenceCounted(false); acquire(MAX_AWAKE_MS) }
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
         * Avvii e arresti lavorano fuori dal thread dell'interfaccia e uno alla volta, nell'ordine in
         * cui arrivano, anche tra due istanze del servizio: la porta va liberata prima di riaprirla.
         */
        private fun inTurn(work: () -> Unit) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                turn.withLock { withContext(Dispatchers.IO) { work() } }
            }
        }

        private const val EXTRA_ADDRESS = "address"
        private const val CHANNEL_ID = "host"
        private const val NOTIFICATION_ID = 1

        /** Dopo un'ora qualcuno se n'è dimenticato: la batteria conta di più. */
        private const val MAX_AWAKE_MS = 60 * 60 * 1000L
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
