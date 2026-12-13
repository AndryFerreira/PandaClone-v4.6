package com.example.engine

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import com.example.model.CloneStorageBreakdown
import java.io.File

/**
 * Mide el almacenamiento real (App + Datos aislados + Caché) de cada clon instalado
 * en el perfil normal mediante StorageStatsManager.
 */
class StorageInspector(private val context: Context) {

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    fun queryStorageForPackage(packageName: String): CloneStorageBreakdown {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasUsageStatsPermission()) {
            val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            if (statsManager != null) {
                val stats = runCatching {
                    statsManager.queryStatsForPackage(
                        StorageManager.UUID_DEFAULT,
                        packageName,
                        Process.myUserHandle(),
                    )
                }.getOrNull()
                if (stats != null) {
                    return CloneStorageBreakdown(
                        appBytes = stats.appBytes,
                        dataBytes = stats.dataBytes,
                        cacheBytes = stats.cacheBytes,
                        isExactFromSystemStats = true,
                    )
                }
            }
        }

        val apkSize = resolveApkBytesFromPackageManager(packageName)
        return CloneStorageBreakdown(
            appBytes = apkSize,
            dataBytes = 0L,
            cacheBytes = 0L,
            isExactFromSystemStats = false,
        )
    }

    private fun resolveApkBytesFromPackageManager(packageName: String): Long = runCatching {
        val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getApplicationInfo(
                packageName,
                PackageManager.ApplicationInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getApplicationInfo(packageName, 0)
        }
        var total = 0L
        appInfo.sourceDir?.let { path ->
            val file = File(path)
            if (file.exists()) total += file.length()
        }
        appInfo.splitSourceDirs?.forEach { path ->
            val file = File(path)
            if (file.exists()) total += file.length()
        }
        total
    }.getOrDefault(0L)

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> String.format("%.2f GB", gb)
                mb >= 1.0 -> String.format("%.1f MB", mb)
                else -> String.format("%.0f KB", kb)
            }
        }
    }
}
