package com.rustide.android.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class TermuxNotInstalledException : Exception("Termux belum terpasang")
class TermuxPermissionException : Exception("Izin menjalankan perintah di Termux belum diberikan")

data class TermuxResult(
    val stdout: String = "",
    val stderr: String = "",
    val exitCode: Int = 0,
    val error: String? = null,
    val stdoutTruncated: Boolean = false,
    val stderrTruncated: Boolean = false,
)

/** Penghubung hasil: receiver menerima balasan Termux dan menuntaskan deferred milik permintaan. */
internal object TermuxResults {
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<TermuxResult>>()

    fun register(id: Int): CompletableDeferred<TermuxResult> =
        CompletableDeferred<TermuxResult>().also { pending[id] = it }

    fun complete(id: Int, result: TermuxResult) {
        pending[id]?.complete(result)
    }

    fun unregister(id: Int) {
        pending.remove(id)
    }
}

/** Menerima hasil perintah dari Termux (lewat PendingIntent yang kita kirim bersama permintaan). */
class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, -1)
        val bundle = intent.getBundleExtra("result")
        val result = if (bundle == null) {
            TermuxResult(exitCode = -1, error = "Termux tidak mengirim hasil perintah.")
        } else {
            val stdout = bundle.getString("stdout").orEmpty()
            val stderr = bundle.getString("stderr").orEmpty()
            TermuxResult(
                stdout = stdout,
                stderr = stderr,
                exitCode = (bundle.get("exitCode") as? Number)?.toInt() ?: -1,
                error = bundle.getString("errmsg")?.takeIf { it.isNotBlank() },
                stdoutTruncated = originalLength(bundle.get("stdout_original_length")) > stdout.length,
                stderrTruncated = originalLength(bundle.get("stderr_original_length")) > stderr.length,
            )
        }
        TermuxResults.complete(id, result)
    }

    private fun originalLength(value: Any?): Int = value?.toString()?.toIntOrNull() ?: 0

    companion object {
        const val EXTRA_ID = "rustide.termux.request_id"
    }
}

/** Mengirim perintah ke Termux lewat intent `com.termux.RUN_COMMAND`. */
object TermuxBridge {
    const val PACKAGE = "com.termux"
    const val PERMISSION = "com.termux.permission.RUN_COMMAND"
    private const val BASH = "/data/data/com.termux/files/usr/bin/bash"
    private const val HOME = "/data/data/com.termux/files/home"

    private val ids = AtomicInteger(1000)

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Menjalankan [script] di latar belakang Termux dan menunggu hasilnya. */
    suspend fun run(context: Context, script: String, timeoutMs: Long = 15 * 60_000L): TermuxResult {
        val app = context.applicationContext
        if (!isInstalled(app)) throw TermuxNotInstalledException()
        if (!hasPermission(app)) throw TermuxPermissionException()

        val id = ids.incrementAndGet()
        val deferred = TermuxResults.register(id)
        try {
            val resultIntent = Intent(app, TermuxResultReceiver::class.java).putExtra(TermuxResultReceiver.EXTRA_ID, id)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_MUTABLE
            val pending = PendingIntent.getBroadcast(app, id, resultIntent, flags)

            val intent = commandIntent(script, background = true)
                .putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pending)
            send(app, intent)

            return withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: TermuxResult(exitCode = -1, error = "Waktu habis menunggu Termux (${timeoutMs / 60_000} menit).")
        } finally {
            TermuxResults.unregister(id)
        }
    }

    /** Membuka sesi Termux yang terlihat untuk menjalankan [script] (tanpa menunggu hasil). */
    fun launchInTerminal(context: Context, script: String) {
        val app = context.applicationContext
        if (!isInstalled(app)) throw TermuxNotInstalledException()
        if (!hasPermission(app)) throw TermuxPermissionException()
        send(app, commandIntent(script, background = false))
    }

    private fun commandIntent(script: String, background: Boolean): Intent =
        Intent("com.termux.RUN_COMMAND")
            .setClassName(PACKAGE, "com.termux.app.RunCommandService")
            .putExtra("com.termux.RUN_COMMAND_PATH", BASH)
            .putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", script))
            .putExtra("com.termux.RUN_COMMAND_WORKDIR", HOME)
            .putExtra("com.termux.RUN_COMMAND_BACKGROUND", background)
            .putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")

    private fun send(context: Context, intent: Intent) {
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: SecurityException) {
            throw TermuxPermissionException()
        }
    }
}
