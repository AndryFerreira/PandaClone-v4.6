package com.example.engine

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.model.AppCompatibilityTier
import com.example.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Escáner de aplicaciones instaladas en el perfil normal de Android usando PackageManager + <queries>.
 */
class InstalledAppScanner(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    suspend fun scanInstalledApps(
        existingClonesBySource: Map<String, Int>,
    ): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                mainIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(mainIntent, 0)
        }

        val seenPackages = HashSet<String>()
        val results = mutableListOf<InstalledAppInfo>()

        for (resolveInfo in resolveInfos) {
            val activityInfo = resolveInfo.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == context.packageName) continue
            // No listar los propios clones generados por Panda Clone como apps fuente
            if (pkg.startsWith("panda.c")) continue
            if (!seenPackages.add(pkg)) continue

            val appInfo = activityInfo.applicationInfo
            val packageInfo = getPackageInfoCompat(pkg) ?: continue

            val label = resolveInfo.loadLabel(packageManager).toString().trim()
                .takeIf { it.isNotEmpty() }
                ?: appInfo.loadLabel(packageManager).toString()

            val versionName = packageInfo.versionName ?: "1.0"
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }

            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

            val splitCount = appInfo.splitSourceDirs?.size ?: 0
            val apkBytes = calculateApkFootprintBytes(appInfo)
            val isSignatureSensitive = pkg in SIGNATURE_SENSITIVE_PACKAGES ||
                pkg.startsWith("com.google.android.")

            val (tier, note) = when {
                isSystem -> AppCompatibilityTier.SYSTEM_RESTRICTED to
                    "Aplicación de sistema: algunas integraciones privilegiadas no se pueden re-firmar."
                isSignatureSensitive -> AppCompatibilityTier.SIGNATURE_WARNING to
                    "Esta app verifica la firma de Play Store / Play Integrity en sus servidores. Puede bloquear el inicio de sesión al clonarse en perfil normal."
                splitCount > 0 -> AppCompatibilityTier.DIRECT_COMPATIBLE to
                    "App Bundle ($splitCount splits). Se reescriben base + splits y se firman con APKv2 en el perfil normal."
                else -> AppCompatibilityTier.DIRECT_COMPATIBLE to
                    "APK estándar compatible para clonar múltiples veces en el perfil normal."
            }

            results.add(
                InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    versionName = versionName,
                    versionCode = versionCode,
                    targetSdkVersion = appInfo.targetSdkVersion,
                    isSystemApp = isSystem,
                    splitApkCount = splitCount,
                    apkSizeBytes = apkBytes,
                    compatibilityTier = tier,
                    compatibilityNote = note,
                    existingClonesCount = existingClonesBySource[pkg] ?: 0,
                )
            )
        }

        results.sortedWith(
            compareBy<InstalledAppInfo> { it.isSystemApp }.thenBy { it.label.lowercase() }
        )
    }

    private fun getPackageInfoCompat(packageName: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
    }.getOrNull()

    fun calculateApkFootprintBytes(appInfo: ApplicationInfo): Long {
        var total = 0L
        appInfo.sourceDir?.let { path ->
            val file = File(path)
            if (file.exists()) total += file.length()
        }
        appInfo.splitSourceDirs?.forEach { splitPath ->
            val splitFile = File(splitPath)
            if (splitFile.exists()) total += splitFile.length()
        }
        return total
    }

    companion object {
        private val SIGNATURE_SENSITIVE_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.android.vending",
            "com.google.android.gms",
        )
    }
}
