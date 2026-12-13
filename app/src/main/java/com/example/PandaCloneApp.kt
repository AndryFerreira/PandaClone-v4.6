package com.example

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.app.configuration.ClientConfiguration

/**
 * Inicializa el motor de instancias virtuales antes que nada.
 * Sin esto no existe el sistema virtual donde vive cada instancia
 * en su espacio único y separado.
 */
class PandaCloneApp : Application() {
    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        if (base == null) return
        // Antes que el motor: si una restauración quedó a mitad por
        // muerte del proceso, devolver los datos apartados a su sitio.
        runCatching {
            com.example.engine.BackupManager.recoverInterruptedRestore(base.dataDir)
        }
        BlackBoxCore.get().doAttachBaseContext(
            base,
            object : ClientConfiguration() {
                override fun getHostPackageName(): String = base.packageName
                override fun getLogSenderChatId(): String = ""
                override fun isEnableDaemonService(): Boolean = false
            },
        )
    }

    override fun onCreate() {
        super.onCreate()
        BlackBoxCore.get().doCreate()
        instalarGuardiaAntiCierre()
    }

    /**
     * Causa real de los cierres (bugreport 2026-12-11, 17 trazas
     * identicas): al abrirse, la app de la instancia llama a Google
     * Play Services identificandose con su paquete; GMS lo rechaza
     * con SecurityException "Unknown calling package name" porque el
     * proceso real es Panda Clone, y ese rechazo en el hilo principal
     * cerraba la instancia. La llamada viaja en un Parcel crudo de
     * binder, asi que ningun proxy de metodos la intercepta.
     * Esta guardia mantiene vivo el hilo principal ante ese rechazo
     * concreto (la medicion de Google simplemente no se registra) y
     * deja pasar cualquier otro error como siempre.
     */
    private fun instalarGuardiaAntiCierre() {
        Handler(Looper.getMainLooper()).post {
            while (true) {
                try {
                    Looper.loop()
                } catch (e: Throwable) {
                    if (!esRechazoDeIdentidad(e)) throw e
                }
            }
        }
        instalarGuardiaHilos()
        // El motor y la app invitada reemplazan el handler despues;
        // se reinstala periodicamente para quedar siempre encima.
        val handler = Handler(Looper.getMainLooper())
        handler.postDelayed(object : Runnable {
            override fun run() {
                instalarGuardiaHilos()
                handler.postDelayed(this, 5000)
            }
        }, 5000)
    }
}

private fun esRechazoDeIdentidad(error: Throwable): Boolean {
    var actual: Throwable? = error
    while (actual != null) {
        val mensaje = actual.message ?: ""
        if (actual is SecurityException &&
            (mensaje.contains("Unknown calling package") ||
                mensaje.contains("does not belong to uid"))
        ) return true
        actual = actual.cause
    }
    return false
}

private var guardiaHilos: Thread.UncaughtExceptionHandler? = null

private fun instalarGuardiaHilos() {
    val actual = Thread.getDefaultUncaughtExceptionHandler()
    if (actual === guardiaHilos) return
    val anterior = actual
    val guardia = Thread.UncaughtExceptionHandler { hilo, error ->
        val nombre = hilo.name ?: ""
        val esHiloDeAnuncios = nombre.contains("AdWorker") ||
            nombre.contains("LooperProvider") ||
            nombre.contains("GassClient") ||
            nombre.contains("GoogleApiHandler")
        if (esRechazoDeIdentidad(error) || esHiloDeAnuncios) {
            // Rechazo de identidad de GMS o hilo de anuncios/medicion:
            // no debe cerrar la instancia (logcat 2026-12-11).
        } else {
            anterior?.uncaughtException(hilo, error)
        }
    }
    guardiaHilos = guardia
    Thread.setDefaultUncaughtExceptionHandler(guardia)
}
