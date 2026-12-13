package com.example.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import com.example.data.local.PandaCloneDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

sealed interface InstallSessionEvent {
    data class PendingUserConfirmation(
        val clonedPackage: String,
        val confirmIntent: Intent,
    ) : InstallSessionEvent

    data class Installed(val clonedPackage: String) : InstallSessionEvent
    data class Failed(val clonedPackage: String, val reason: String) : InstallSessionEvent
}

object InstallSessionBus {
    private val _events = MutableSharedFlow<InstallSessionEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<InstallSessionEvent> = _events.asSharedFlow()

    fun emit(event: InstallSessionEvent) {
        _events.tryEmit(event)
    }
}

/**
 * Recibe los resultados reales de PackageInstaller.Session en el perfil normal de Android.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        val clonedPkg = intent.getStringExtra(EXTRA_CLONED_PACKAGE).orEmpty()
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    InstallSessionBus.emit(
                        InstallSessionEvent.PendingUserConfirmation(clonedPkg, confirmIntent)
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                Log.i(TAG, "Clon instalado correctamente en perfil normal: $clonedPkg")
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        PandaCloneDatabase.getInstance(context)
                            .pandaCloneDao()
                            .markInstalledByClonedPkg(clonedPkg, true)
                    } finally {
                        pending.finish()
                    }
                }
                InstallSessionBus.emit(InstallSessionEvent.Installed(clonedPkg))
            }

            else -> {
                val reason = humanReadableError(status, message)
                Log.w(TAG, "Fallo instalando $clonedPkg: $reason")
                InstallSessionBus.emit(InstallSessionEvent.Failed(clonedPkg, reason))
            }
        }
    }

    private fun humanReadableError(status: Int, rawMessage: String?): String {
        val msg = rawMessage.orEmpty()
        return when {
            status == PackageInstaller.STATUS_FAILURE_ABORTED ->
                "Instalación cancelada por el usuario."
            status == PackageInstaller.STATUS_FAILURE_CONFLICT || msg.contains("CONFLICTING_PROVIDER") ->
                "Conflicto de paquete o proveedor con otra instancia ($msg)."
            status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                "APK incompatible con la arquitectura o versión de Android ($msg)."
            status == PackageInstaller.STATUS_FAILURE_STORAGE ->
                "Almacenamiento insuficiente en el dispositivo."
            msg.isNotBlank() -> msg
            else -> "El sistema rechazó la instalación (código $status)."
        }
    }

    companion object {
        private const val TAG = "PandaInstallReceiver"
        const val EXTRA_CLONED_PACKAGE = "extra_cloned_package"
    }
}
