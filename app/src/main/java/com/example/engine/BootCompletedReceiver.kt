package com.example.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.local.PandaCloneDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Sincroniza el estado real de las instancias clonadas en el perfil normal tras reiniciar el teléfono.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        Log.i(TAG, "Evento recibido: $action")
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = PandaCloneDatabase.getInstance(context).pandaCloneDao()
                val engine = VirtualCloneEngine(context)
                dao.getAllClonesOnce().forEach { clone ->
                    val installed = engine.isInstanceInstalled(
                        clone.sourcePackageName,
                        clone.virtualUserId,
                    )
                    if (clone.isInstalled != installed) {
                        dao.markInstalledByClonedPkg(clone.clonedPackageName, installed)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error verificando clones tras $action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "PandaBootReceiver"
    }
}
