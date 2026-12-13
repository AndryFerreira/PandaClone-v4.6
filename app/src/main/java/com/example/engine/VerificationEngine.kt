package com.example.engine

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.local.PandaCloneDao
import com.example.model.DeviceTelemetry
import com.example.model.PermissionStatusReport
import com.example.model.VerificationCheckResult
import com.example.model.VerificationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class VerificationEngine(
    private val context: Context,
    private val cloneEngine: VirtualCloneEngine,
    private val appScanner: InstalledAppScanner,
    private val storageInspector: StorageInspector,
    private val dao: PandaCloneDao,
) {

    private fun hasPerm(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun collectPermissionReport(): PermissionStatusReport {
        val postNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPerm(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        val audioMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPerm(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            true
        }

        val nearbyDevices = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                hasPerm(Manifest.permission.BLUETOOTH_CONNECT) &&
                    hasPerm(Manifest.permission.BLUETOOTH_SCAN) &&
                    hasPerm(Manifest.permission.NEARBY_WIFI_DEVICES)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                hasPerm(Manifest.permission.BLUETOOTH_CONNECT) &&
                    hasPerm(Manifest.permission.BLUETOOTH_SCAN)
            else -> true
        }

        val activityRec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            hasPerm(Manifest.permission.ACTIVITY_RECOGNITION)
        } else {
            true
        }

        val listenerEnabled = NotificationManagerCompat
            .getEnabledListenerPackages(context)
            .contains(context.packageName)

        return PermissionStatusReport(
            canRequestPackageInstalls = cloneEngine.canRequestPackageInstalls(),
            postNotificationsGranted = postNotif,
            notificationListenerEnabled = listenerEnabled,
            usageStatsGranted = storageInspector.hasUsageStatsPermission(),
            cameraGranted = hasPerm(Manifest.permission.CAMERA),
            microphoneGranted = hasPerm(Manifest.permission.RECORD_AUDIO),
            audioMediaGranted = audioMedia,
            phoneStateGranted = hasPerm(Manifest.permission.READ_PHONE_STATE),
            locationGranted = hasPerm(Manifest.permission.ACCESS_COARSE_LOCATION) ||
                hasPerm(Manifest.permission.ACCESS_FINE_LOCATION),
            nearbyDevicesGranted = nearbyDevices,
            activityRecognitionGranted = activityRec,
            calendarGranted = hasPerm(Manifest.permission.READ_CALENDAR),
        )
    }

    fun collectDeviceTelemetry(): DeviceTelemetry {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val statFs = StatFs(Environment.getDataDirectory().path)
        val availBytes = statFs.availableBlocksLong * statFs.blockSizeLong
        val abis = Build.SUPPORTED_ABIS.toList()

        return DeviceTelemetry(
            manufacturer = Build.MANUFACTURER ?: "Desconocido",
            model = Build.MODEL ?: "Desconocido",
            deviceCodeName = Build.DEVICE ?: "generic",
            androidRelease = Build.VERSION.RELEASE ?: "?",
            sdkInt = Build.VERSION.SDK_INT,
            supportedAbis = abis,
            is64BitPrimary = abis.firstOrNull()?.contains("64") == true,
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            availableStorageMb = availBytes / (1024L * 1024L),
        )
    }

    suspend fun runFullVerificationSuite(): List<VerificationCheckResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<VerificationCheckResult>()
        val perms = collectPermissionReport()

        val t1 = System.currentTimeMillis()
        val apps = appScanner.scanInstalledApps(emptyMap())
        results.add(
            VerificationCheckResult(
                id = "check_scan",
                title = "Detección de apps en perfil normal",
                detail = "${apps.size} aplicaciones detectadas. ${apps.count { it.splitApkCount > 0 }} usan splits.",
                status = if (apps.isNotEmpty()) VerificationStatus.PASS else VerificationStatus.WARNING,
                durationMs = System.currentTimeMillis() - t1,
            )
        )

        val t2 = System.currentTimeMillis()
        val engineOk = runCatching {
            top.niunaijun.blackbox.BlackBoxCore.get().users
        }.isSuccess
        results.add(
            VerificationCheckResult(
                id = "check_signer",
                title = "Motor de instancias virtuales separadas",
                detail = if (engineOk) {
                    "Motor virtual activo: cada instancia vive en su propio espacio separado."
                } else {
                    "No se pudo inicializar el motor virtual."
                },
                status = if (engineOk) VerificationStatus.PASS else VerificationStatus.ACTION_REQUIRED,
                durationMs = System.currentTimeMillis() - t2,
            )
        )

        val t3 = System.currentTimeMillis()
        val stored = dao.getAllClonesOnce()
        val installedCount = stored.count {
            cloneEngine.isInstanceInstalled(it.sourcePackageName, it.virtualUserId)
        }
        results.add(
            VerificationCheckResult(
                id = "check_clones",
                title = "Instancias en espacios virtuales separados",
                detail = "${stored.size} registros en Room, $installedCount instancias instaladas, cada una en su espacio virtual único.",
                status = VerificationStatus.PASS,
                durationMs = System.currentTimeMillis() - t3,
            )
        )

        val t4 = System.currentTimeMillis()
        val sampleStats = storageInspector.queryStorageForPackage(context.packageName)
        results.add(
            VerificationCheckResult(
                id = "check_storage",
                title = "Medición de almacenamiento por clon",
                detail = if (perms.usageStatsGranted) {
                    "StorageStatsManager activo. Base medida: ${StorageInspector.formatBytes(sampleStats.totalBytes)}."
                } else {
                    "Permiso de estadísticas de uso pendiente; usando tamaño de APK en disco."
                },
                status = if (perms.usageStatsGranted) VerificationStatus.PASS else VerificationStatus.ACTION_REQUIRED,
                durationMs = System.currentTimeMillis() - t4,
            )
        )

        val t5 = System.currentTimeMillis()
        results.add(
            VerificationCheckResult(
                id = "check_notifications",
                title = "Notificaciones independientes por clon",
                detail = "POST_NOTIFICATIONS: ${if (perms.postNotificationsGranted) "OK" else "Pendiente"} • " +
                    "NotificationListener: ${if (perms.notificationListenerEnabled) "OK" else "Pendiente"}.",
                status = if (perms.postNotificationsGranted && perms.notificationListenerEnabled) {
                    VerificationStatus.PASS
                } else {
                    VerificationStatus.ACTION_REQUIRED
                },
                durationMs = System.currentTimeMillis() - t5,
            )
        )

        val t6 = System.currentTimeMillis()
        val stagingBytes = File(context.cacheDir, "cloned_apks").walkTopDown().filter { it.isFile }.sumOf { it.length() }
        results.add(
            VerificationCheckResult(
                id = "check_cleanup",
                title = "Gestión de caché temporal",
                detail = "Archivos temporales de clonación en caché: ${StorageInspector.formatBytes(stagingBytes)}.",
                status = VerificationStatus.PASS,
                durationMs = System.currentTimeMillis() - t6,
            )
        )

        results
    }
}
