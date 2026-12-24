package dev.skryx.bedrockbridge

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.PendingIntentCompat
import androidx.core.content.IntentCompat
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.bridge_ffi.BridgeException
import uniffi.bridge_ffi.DownloadListener
import uniffi.bridge_ffi.Package
import uniffi.bridge_ffi.downloadPackage

/** How far the app's update has got. */
sealed interface UpdateStep {
    data object Offered : UpdateStep
    data object Downloading : UpdateStep

    /** Android is asking the user whether to go ahead. */
    data object Confirming : UpdateStep
    data class Failed(val reason: String) : UpdateStep
}

/** Downloads a new version and hands it to Android, which checks its signature and asks to confirm. */
class AppUpdater(private val context: Context, private val scope: CoroutineScope) {
    private val folder = File(context.cacheDir, "updates")
    private var job: Job? = null

    /** The bytes downloaded so far. */
    var done by mutableLongStateOf(0)
        private set

    /** The first time the user has to allow it in Android's settings. */
    fun mayInstall() = context.packageManager.canRequestPackageInstalls()

    fun start(version: String, apk: Package) {
        if (job?.isActive == true) return
        done = 0
        step = UpdateStep.Downloading
        job = scope.launch {
            step = try {
                withContext(Dispatchers.IO) {
                    // The file only exists if it is whole: whoever changed their mind does not download it again.
                    val file = File(folder, "BedrockBridge-$version.apk")
                    if (!file.exists()) download(apk, file)
                    install(file)
                }
                UpdateStep.Confirming
            } catch (error: BridgeException) {
                UpdateStep.Failed(error.message.orEmpty())
            } catch (error: IOException) {
                UpdateStep.Failed(context.getString(R.string.update_refused, error.message))
            }
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        step = UpdateStep.Offered
    }

    /** Throws away what is left of past updates. */
    suspend fun tidy() = withContext(Dispatchers.IO) {
        folder.deleteRecursively()
        val installer = context.packageManager.packageInstaller
        for (session in installer.mySessions) runCatching { installer.abandonSession(session.sessionId) }
    }

    private fun CoroutineScope.download(apk: Package, file: File) {
        val listener = object : DownloadListener {
            override fun onProgress(done: ULong): Boolean {
                if (isActive) this@AppUpdater.done = done.toLong()
                return isActive
            }
        }
        downloadPackage(apk, file.path, listener)
    }

    private fun install(file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(file.length())
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("app", 0, file.length()).use { target ->
                file.inputStream().use { it.copyTo(target) }
                session.fsync(target)
            }
            val answer = PendingIntentCompat.getBroadcast(
                context, id, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT, true,
            )
            session.commit(checkNotNull(answer).intentSender)
        }
    }

    companion object {
        /** Shared with [InstallReceiver], which Android creates on its own. */
        var step by mutableStateOf<UpdateStep>(UpdateStep.Offered)
    }
}

/** Hears from Android how the installation is going. If it goes well, the app is already closed. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val question = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> AppUpdater.step = UpdateStep.Offered
            else -> {
                val reason = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: status.toString()
                AppUpdater.step = UpdateStep.Failed(context.getString(R.string.update_refused, reason))
            }
        }
    }
}
