package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.model.CloneStorageBreakdown
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.env.BEnvironment
import java.io.File

/**
 * Motor de instancias virtuales (Blacks-BlackBox).
 *
 * Cada instancia se instala desde el APK binario ya presente en el
 * teléfono (base + splits) dentro de su propio usuario virtual.
 * Cada usuario virtual tiene su espacio único y separado: datos,
 * sesión, caché y archivos propios, sin mezclarse con las demás
 * instancias ni con la app original.
 */
class VirtualCloneEngine(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager
    private val core: BlackBoxCore get() = BlackBoxCore.get()

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun buildUnknownSourcesSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** ¿La app original existe en el teléfono? */
    fun isPackageInstalled(packageName: String): Boolean = runCatching {
        packageManager.getPackageInfo(packageName, 0)
        true
    }.getOrDefault(false)

    /** ¿Esta instancia concreta existe en su espacio virtual? */
    fun isInstanceInstalled(sourcePackage: String, virtualUserId: Int): Boolean =
        runCatching { core.isInstalled(sourcePackage, virtualUserId) }.getOrDefault(false)

    fun buildClonedPackageName(sourcePackage: String, slotNumber: Int): String {
        val sanitized = sourcePackage
            .lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .trim('_')
            .take(42)
        return "panda.c$slotNumber.$sanitized"
    }

    /**
     * Crea la instancia: usuario virtual nuevo y exclusivo para ella,
     * e instala dentro el APK binario original (con sus splits).
     */
    suspend fun buildAndInstallClone(
        sourcePackage: String,
        clonedPackage: String,
        customLabel: String,
        slotNumber: Int,
        virtualUserId: Int,
        onProgress: (String, Float) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress("Creando espacio virtual separado para $customLabel...", 0.2f)
            if (core.users.none { it.id == virtualUserId }) {
                core.createUser(virtualUserId)
            }
            // Los Servicios de Google Play no se instalan dentro: la
            // instancia usa los del propio telefono (paquete abierto
            // del sistema en el motor), asi ninguna app pide
            // instalarlos.
            onProgress("Instalando el APK original en su instancia virtual...", 0.55f)
            val result = core.installPackageAsUser(sourcePackage, virtualUserId)
            check(result.success) {
                result.msg ?: "El motor virtual no pudo instalar $sourcePackage."
            }
            onProgress("Instancia lista en su espacio separado.", 1.0f)
        }
    }


    // Registro persistente de instancias lanzadas. No se usa
    // BlackBoxCore.isRunningApplication: lee el ActivityStack del
    // proceso servidor (:black) desde el proceso principal y
    // siempre devuelve false ahi.
    private val runningPrefs by lazy {
        context.getSharedPreferences("panda_running_instances", Context.MODE_PRIVATE)
    }

    private fun runningKey(sourcePackage: String, virtualUserId: Int): String =
        "$virtualUserId|$sourcePackage"

    private fun registerRunning(sourcePackage: String, virtualUserId: Int) {
        runCatching {
            val keys = runningPrefs.getStringSet("keys", emptySet())!!.toMutableSet()
            keys.add(runningKey(sourcePackage, virtualUserId))
            runningPrefs.edit().putStringSet("keys", keys).apply()
        }
    }

    private fun unregisterRunning(sourcePackage: String, virtualUserId: Int) {
        runCatching {
            val keys = runningPrefs.getStringSet("keys", emptySet())!!.toMutableSet()
            keys.remove(runningKey(sourcePackage, virtualUserId))
            runningPrefs.edit().putStringSet("keys", keys).apply()
        }
    }

    /** Limpia todo el registro de instancias lanzadas. */
    fun clearRunningRegistry() {
        runCatching { runningPrefs.edit().clear().apply() }
    }

    /** ¿Queda algún proceso stub (:pN) del host vivo? */
    private fun hasLiveStubProcess(): Boolean = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val prefix = context.packageName + ":p"
        am.runningAppProcesses?.any { it.processName.startsWith(prefix) } == true
    }.getOrDefault(false)

    /** Abre la instancia en su espacio virtual. */
    fun launchInstance(sourcePackage: String, virtualUserId: Int): Result<Unit> = runCatching {
        check(core.launchApk(sourcePackage, virtualUserId)) {
            "La instancia aún no está instalada en su espacio virtual o no tiene actividad principal."
        }
        registerRunning(sourcePackage, virtualUserId)
    }

    /**
     * True si la instancia fue lanzada y sigue habiendo procesos
     * stub vivos. Si ya no queda ninguno, el registro esta
     * obsoleto: se limpia y ninguna instancia cuenta como activa.
     */
    fun isInstanceRunning(sourcePackage: String, virtualUserId: Int): Boolean =
        runCatching {
            if (!hasLiveStubProcess()) {
                clearRunningRegistry()
                false
            } else {
                runningPrefs.getStringSet("keys", emptySet())!!
                    .contains(runningKey(sourcePackage, virtualUserId))
            }
        }.getOrDefault(false)

    /** Cierra la instancia si esta abierta en segundo plano. */
    fun stopInstance(sourcePackage: String, virtualUserId: Int): Boolean {
        unregisterRunning(sourcePackage, virtualUserId)
        return runCatching {
            core.stopPackage(sourcePackage, virtualUserId)
            true
        }.getOrDefault(false)
    }

    /** Borra la instancia y todo su espacio virtual (datos incluidos). */
    fun uninstallInstance(sourcePackage: String, virtualUserId: Int): Result<Unit> = runCatching {
        unregisterRunning(sourcePackage, virtualUserId)
        core.uninstallPackageAsUser(sourcePackage, virtualUserId)
        core.deleteUser(virtualUserId)
    }

    /** Tamaño real del espacio virtual de esta instancia. */
    fun queryInstanceStorage(sourcePackage: String, virtualUserId: Int): CloneStorageBreakdown {
        fun dirSize(dir: File?): Long =
            if (dir != null && dir.exists()) {
                dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            } else {
                0L
            }
        val appBytes = dirSize(BEnvironment.getAppDir(sourcePackage))
        val dataDir = BEnvironment.getDataDir(sourcePackage, virtualUserId)
        val cacheBytes = dirSize(File(dataDir, "cache")) +
            dirSize(BEnvironment.getDataCacheDir(sourcePackage, virtualUserId))
        val dataBytes = (dirSize(dataDir) - cacheBytes).coerceAtLeast(0L)
        return CloneStorageBreakdown(
            appBytes = appBytes,
            dataBytes = dataBytes,
            cacheBytes = cacheBytes,
            isExactFromSystemStats = false,
        )
    }

    /**
     * Tamaño ocupado por el espacio virtual de la instancia:
     * blackbox/data/user/<virtualUserId>/<sourcePackage>.
     * Si el directorio no existe, 0.
     */
    fun instanceDataSizeBytes(sourcePackage: String, virtualUserId: Int): Long =
        runCatching {
            val dataDir = BEnvironment.getDataDir(sourcePackage, virtualUserId)
            if (dataDir != null && dataDir.exists()) {
                dataDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            } else {
                0L
            }
        }.getOrDefault(0L)

    fun openPackageAppDetails(packageName: String): Result<Unit> = runCatching {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun clearStagedApkCache(): Long {
        val dir = File(context.cacheDir, "cloned_apks")
        if (!dir.exists()) return 0L
        val bytes = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        dir.deleteRecursively()
        return bytes
    }
}
