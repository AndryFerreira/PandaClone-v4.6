package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.example.data.local.PandaCloneDatabase
import com.example.engine.VirtualCloneEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Abre directamente una instancia en su espacio virtual desde
 * accesos directos o notificaciones.
 */
class CloneLaunchActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val cloneId = intent?.getStringExtra(EXTRA_CLONE_ID)
        val clonedPackage = intent?.getStringExtra(EXTRA_CLONED_PACKAGE)

        if (cloneId.isNullOrBlank() && clonedPackage.isNullOrBlank()) {
            finish()
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            val dao = PandaCloneDatabase.getInstance(applicationContext).pandaCloneDao()
            val clone = when {
                !cloneId.isNullOrBlank() -> dao.getCloneById(cloneId)
                else -> dao.findCloneByClonedPackage(clonedPackage!!)
            }
            val result = if (clone != null) {
                VirtualCloneEngine(applicationContext)
                    .launchInstance(clone.sourcePackageName, clone.virtualUserId)
            } else {
                Result.failure(IllegalStateException("Instancia no encontrada."))
            }
            if (result.isSuccess && clone != null) {
                dao.recordLaunch(clone.id, System.currentTimeMillis())
                dao.clearActiveForClone(clone.id)
            } else if (result.isFailure) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@CloneLaunchActivity,
                        result.exceptionOrNull()?.message
                            ?: "No se pudo abrir la instancia virtual.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
            withContext(Dispatchers.Main) { finish() }
        }
    }

    companion object {
        const val ACTION_LAUNCH_CLONE = "com.example.action.LAUNCH_CLONE"
        const val EXTRA_CLONE_ID = "extra_clone_id"
        const val EXTRA_CLONED_PACKAGE = "extra_cloned_package"
    }
}
