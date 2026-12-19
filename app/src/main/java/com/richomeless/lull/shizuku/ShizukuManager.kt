package com.richomeless.lull.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.richomeless.lull.ILullService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku

/** Coarse Shizuku availability, as shown on the status screen. */
enum class ShizukuStatus {
    NOT_INSTALLED,
    NOT_RUNNING,
    NO_PERMISSION,
    READY,
}

/** Result of one shell command run through the UserService. */
data class ShellResult(val exitCode: Int, val output: String) {
    val isSuccess: Boolean get() = exitCode == 0
}

/**
 * Owns the Shizuku binder lifecycle and the bound [ILullService].
 *
 * The UserService is bound as a daemon with a stable tag and version, so
 * Shizuku keeps one instance around and replaces it when the version changes.
 * No reflection into Shizuku internals is used anywhere.
 */
class ShizukuManager(private val context: Context) {

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val PERMISSION_REQUEST_CODE = 1001
        private const val SERVICE_TAG = "lull"
        private const val SERVICE_VERSION = 1
        private const val BIND_TIMEOUT_MS = 10_000L
    }

    private val bindMutex = Mutex()
    @Volatile private var service: ILullService? = null
    @Volatile private var pendingBind: CompletableDeferred<ILullService>? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val bound = ILullService.Stub.asInterface(binder)
            service = bound
            runCatching {
                binder.linkToDeath({ clearService() }, 0)
            }
            pendingBind?.complete(bound)
            pendingBind = null
        }

        override fun onServiceDisconnected(name: ComponentName) {
            clearService()
        }
    }

    private fun clearService() {
        service = null
        pendingBind?.completeExceptionally(IllegalStateException("Shizuku UserService disconnected"))
        pendingBind = null
    }

    /** Current availability. Safe to call at any time; never throws. */
    fun status(): ShizukuStatus {
        if (!isShizukuInstalled()) return ShizukuStatus.NOT_INSTALLED
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            clearService()
            return ShizukuStatus.NOT_RUNNING
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuStatus.READY else ShizukuStatus.NO_PERMISSION
    }

    fun isShizukuInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    }.getOrDefault(false)

    /**
     * Ask Shizuku for permission. [onResult] is invoked once with the grant
     * outcome; the caller should re-check [status] afterwards either way.
     */
    fun requestPermission(onResult: (Boolean) -> Unit) {
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode != PERMISSION_REQUEST_CODE) return
                Shizuku.removeRequestPermissionResultListener(this)
                onResult(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        runCatching { Shizuku.requestPermission(PERMISSION_REQUEST_CODE) }
            .onFailure {
                Shizuku.removeRequestPermissionResultListener(listener)
                onResult(false)
            }
    }

    /** Register for binder arrival/death so the UI can refresh its status. */
    fun addBinderListeners(onChange: () -> Unit) {
        Shizuku.addBinderReceivedListener { onChange() }
        Shizuku.addBinderDeadListener {
            clearService()
            onChange()
        }
    }

    private suspend fun ensureService(): ILullService {
        service?.let { existing ->
            if (existing.asBinder().isBinderAlive) return existing
            clearService()
        }
        return bindMutex.withLock {
            service?.let { existing ->
                if (existing.asBinder().isBinderAlive) return@withLock existing
                clearService()
            }
            val deferred = CompletableDeferred<ILullService>()
            pendingBind = deferred
            val args = Shizuku.UserServiceArgs(
                ComponentName(context.packageName, LullUserService::class.java.name)
            )
                .daemon(true)
                .tag(SERVICE_TAG)
                .version(SERVICE_VERSION)
                .processNameSuffix(SERVICE_TAG)
            try {
                Shizuku.bindUserService(args, connection)
                withTimeout(BIND_TIMEOUT_MS) { deferred.await() }
            } catch (e: Exception) {
                pendingBind = null
                throw IllegalStateException("Could not bind Shizuku UserService: ${e.message}", e)
            }
        }
    }

    /**
     * Run [command] in the privileged shell. Throws only when the service
     * itself is unreachable; a failing command is reported via
     * [ShellResult.exitCode] and its real output.
     */
    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        val bound = ensureService()
        val raw = try {
            bound.exec(command)
        } catch (e: Exception) {
            clearService()
            throw IllegalStateException("Shizuku UserService call failed: ${e.message}", e)
        }
        val newline = raw.indexOf('\n')
        if (newline < 0) {
            ShellResult(raw.toIntOrNull() ?: -1, "")
        } else {
            ShellResult(
                exitCode = raw.substring(0, newline).toIntOrNull() ?: -1,
                output = raw.substring(newline + 1),
            )
        }
    }
}
