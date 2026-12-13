package com.example.data

import android.content.Context
import android.net.Uri
import com.example.data.local.CloneInstanceEntity
import com.example.data.local.CloneNotificationEntity
import com.example.data.local.PandaCloneDao
import com.example.engine.CloneIconRenderer
import com.example.engine.InstalledAppScanner
import com.example.engine.VirtualCloneEngine
import com.example.engine.ShortcutHelper
import com.example.engine.StorageInspector
import com.example.engine.VerificationEngine
import com.example.model.CloneIconStyle
import com.example.model.CloneInstance
import com.example.model.CloneNotificationRecord
import com.example.model.DeviceTelemetry
import com.example.model.InstalledAppInfo
import com.example.model.PermissionStatusReport
import com.example.model.VerificationCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class PandaCloneRepository(
    private val context: Context,
    private val dao: PandaCloneDao,
    val cloneEngine: VirtualCloneEngine,
    val appScanner: InstalledAppScanner,
    val storageInspector: StorageInspector,
    val verificationEngine: VerificationEngine,
    val preferences: PandaClonePreferences,
) {

    fun observeClonesWithLiveStats(): Flow<List<CloneInstance>> =
        combine(
            dao.observeAllClones(),
            dao.observeRecentNotifications(),
        ) { entities, notifications ->
            val activeNotifs = notifications.filter { it.isActive }.groupBy { it.cloneId }
            val latestNotifs = notifications.groupBy { it.cloneId }

            entities.map { entity ->
                val isInstalled = cloneEngine.isInstanceInstalled(
                    entity.sourcePackageName,
                    entity.virtualUserId,
                )
                val storage = cloneEngine.queryInstanceStorage(
                    entity.sourcePackageName,
                    entity.virtualUserId,
                )
                val iconStyle = runCatching { CloneIconStyle.valueOf(entity.iconStyle) }
                    .getOrDefault(CloneIconStyle.GRADIENT_RING)
                val latest = latestNotifs[entity.id]?.firstOrNull()

                CloneInstance(
                    id = entity.id,
                    slotNumber = entity.slotNumber,
                    virtualUserId = entity.virtualUserId,
                    spaceId = entity.spaceId,
                    badgeText = entity.badgeText,
                    sourcePackageName = entity.sourcePackageName,
                    clonedPackageName = entity.clonedPackageName,
                    originalAppName = entity.originalAppName,
                    customName = entity.customName,
                    badgeColorHex = entity.badgeColorHex,
                    iconStyle = iconStyle,
                    customIconPath = entity.customIconPath,
                    isInstalled = isInstalled,
                    storage = storage,
                    unreadNotificationsCount = activeNotifs[entity.id].orEmpty().size,
                    lastNotificationPreview = latest?.let {
                        if (it.title.isNotBlank()) "${it.title}: ${it.body}".trim() else it.body
                    },
                    launchCount = entity.launchCount,
                    lastLaunchedAt = entity.lastLaunchedAt,
                    createdAt = entity.createdAt,
                    notificationsEnabled = entity.notificationsEnabled,
                    mirrorNotifications = entity.mirrorNotifications,
                )
            }
        }

    fun observeNotifications(): Flow<List<CloneNotificationRecord>> =
        dao.observeRecentNotifications().map { list -> list.map { it.toDomain() } }

    suspend fun scanInstalledApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val countsBySource = dao.getAllClonesOnce()
            .groupingBy { it.sourcePackageName }
            .eachCount()
        appScanner.scanInstalledApps(countsBySource)
    }

    suspend fun createAndInstallClone(
        app: InstalledAppInfo,
        customName: String?,
        badgeColorHex: Long,
        iconStyle: CloneIconStyle,
        pickedImageUri: Uri?,
        notificationsEnabled: Boolean,
        mirrorNotifications: Boolean,
        spaceId: Int = 1,
        badgeText: String? = null,
        onProgress: (String, Float) -> Unit,
    ): Result<CloneInstance> = withContext(Dispatchers.IO) {
        val nextSlot = (dao.getMaxSlotForSource(app.packageName) ?: 0) + 1
        // Cada instancia recibe un usuario virtual unico y exclusivo:
        // su espacio queda separado del de todas las demas instancias.
        val virtualUserId = (dao.getMaxVirtualUserId() ?: 0) + 1
        val clonedPkg = cloneEngine.buildClonedPackageName(app.packageName, nextSlot)
        val cloneId = clonedPkg
        val finalName = customName?.trim()?.takeIf { it.isNotEmpty() }
            ?: "${app.label}$nextSlot"

        val savedIconPath = pickedImageUri?.let {
            CloneIconRenderer.savePickedIconImage(context, cloneId, it)
        }

        val entity = CloneInstanceEntity(
            id = cloneId,
            slotNumber = nextSlot,
            virtualUserId = virtualUserId,
            spaceId = spaceId,
            badgeText = badgeText?.trim()?.takeIf { it.isNotEmpty() },
            sourcePackageName = app.packageName,
            clonedPackageName = clonedPkg,
            originalAppName = app.label,
            customName = finalName,
            badgeColorHex = badgeColorHex,
            iconStyle = iconStyle.name,
            customIconPath = savedIconPath,
            isInstalled = false,
            launchCount = 0,
            lastLaunchedAt = null,
            createdAt = System.currentTimeMillis(),
            notificationsEnabled = notificationsEnabled,
            mirrorNotifications = mirrorNotifications,
        )
        dao.upsertClone(entity)

        val installRes = cloneEngine.buildAndInstallClone(
            sourcePackage = app.packageName,
            clonedPackage = clonedPkg,
            customLabel = finalName,
            slotNumber = nextSlot,
            virtualUserId = virtualUserId,
            onProgress = onProgress,
        )

        if (installRes.isFailure) {
            dao.deleteCloneById(cloneId)
            CloneIconRenderer.deleteCustomIconFile(savedIconPath)
            return@withContext Result.failure(
                installRes.exceptionOrNull() ?: IllegalStateException("Error al crear el clon.")
            )
        }

        Result.success(
            CloneInstance(
                id = entity.id,
                slotNumber = nextSlot,
                virtualUserId = virtualUserId,
                spaceId = spaceId,
                badgeText = entity.badgeText,
                sourcePackageName = entity.sourcePackageName,
                clonedPackageName = entity.clonedPackageName,
                originalAppName = entity.originalAppName,
                customName = entity.customName,
                badgeColorHex = entity.badgeColorHex,
                iconStyle = iconStyle,
                customIconPath = savedIconPath,
                isInstalled = true,
                storage = cloneEngine.queryInstanceStorage(app.packageName, virtualUserId),
                unreadNotificationsCount = 0,
                lastNotificationPreview = null,
                launchCount = 0,
                lastLaunchedAt = null,
                createdAt = entity.createdAt,
                notificationsEnabled = notificationsEnabled,
                mirrorNotifications = mirrorNotifications,
            )
        )
    }

    suspend fun retryInstallPendingClone(
        clone: CloneInstance,
        onProgress: (String, Float) -> Unit,
    ): Result<Unit> = cloneEngine.buildAndInstallClone(
        sourcePackage = clone.sourcePackageName,
        clonedPackage = clone.clonedPackageName,
        customLabel = clone.customName,
        slotNumber = clone.slotNumber,
        virtualUserId = clone.virtualUserId,
        onProgress = onProgress,
    )

    suspend fun updateCloneCustomization(
        clone: CloneInstance,
        customName: String,
        badgeColorHex: Long,
        iconStyle: CloneIconStyle,
        pickedImageUri: Uri?,
        notificationsEnabled: Boolean,
        mirrorNotifications: Boolean,
        badgeText: String? = null,
    ) = withContext(Dispatchers.IO) {
        val finalIconPath = if (pickedImageUri != null) {
            CloneIconRenderer.deleteCustomIconFile(clone.customIconPath)
            CloneIconRenderer.savePickedIconImage(context, clone.id, pickedImageUri)
        } else {
            clone.customIconPath
        }

        dao.updateCustomization(
            id = clone.id,
            customName = customName.trim().ifEmpty { clone.originalAppName },
            badgeColorHex = badgeColorHex,
            iconStyle = iconStyle.name,
            customIconPath = finalIconPath,
            notificationsEnabled = notificationsEnabled,
            mirrorNotifications = mirrorNotifications,
            badgeText = badgeText?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    suspend fun launchClone(clone: CloneInstance): Result<Unit> {
        val res = cloneEngine.launchInstance(clone.sourcePackageName, clone.virtualUserId)
        if (res.isSuccess) {
            withContext(Dispatchers.IO) {
                dao.recordLaunch(clone.id, System.currentTimeMillis())
                dao.clearActiveForClone(clone.id)
            }
        }
        return res
    }

    suspend fun syncInstallStates() = withContext(Dispatchers.IO) {
        dao.getAllClonesOnce().forEach { entity ->
            val installed = cloneEngine.isInstanceInstalled(
                entity.sourcePackageName,
                entity.virtualUserId,
            )
            if (entity.isInstalled != installed) {
                dao.markInstalledByClonedPkg(entity.clonedPackageName, installed)
            }
        }
    }

    suspend fun deleteCloneRecordAndCleanup(clone: CloneInstance) = withContext(Dispatchers.IO) {
        CloneIconRenderer.deleteCustomIconFile(clone.customIconPath)
        ShortcutHelper.disableCloneShortcut(context, clone.id)
        dao.deleteNotificationsForClone(clone.id)
        dao.deleteCloneById(clone.id)
    }

    suspend fun clearAllCaches(): Long = withContext(Dispatchers.IO) {
        val clones = dao.getAllClonesOnce()
        val activePaths = clones.mapNotNull { it.customIconPath }.toSet()
        CloneIconRenderer.clearOrphanIcons(context, activePaths)
        var freed = cloneEngine.clearStagedApkCache()
        // Cache de la app anfitriona (interna y externa).
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
            freed += dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            dir.listFiles()?.forEach { it.deleteRecursively() }
        }
        // Cache del motor virtual (nunca datos de instancias).
        val blackboxCache = java.io.File(context.filesDir, "blackbox/cache")
        if (blackboxCache.exists()) {
            freed += blackboxCache.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            blackboxCache.listFiles()?.forEach { it.deleteRecursively() }
        }
        freed
    }

    /** Tamaño del espacio virtual de cada instancia, por id de clon. */
    suspend fun instanceDataSizes(): Map<String, Long> = withContext(Dispatchers.IO) {
        dao.getAllClonesOnce().associate { entity ->
            entity.id to cloneEngine.instanceDataSizeBytes(
                entity.sourcePackageName,
                entity.virtualUserId,
            )
        }
    }

    /** Ids de instancias activas en segundo plano ahora mismo. */
    suspend fun runningInstanceIds(): Set<String> = withContext(Dispatchers.IO) {
        dao.getAllClonesOnce()
            .filter { cloneEngine.isInstanceRunning(it.sourcePackageName, it.virtualUserId) }
            .map { it.id }
            .toSet()
    }

    /** Cierra las instancias seleccionadas en el administrador. */
    suspend fun stopInstances(clones: List<CloneInstance>): Int =
        withContext(Dispatchers.IO) {
            val stopped = clones.count { clone ->
                cloneEngine.stopInstance(clone.sourcePackageName, clone.virtualUserId)
            }
            // Si se detuvieron todas, tampoco debe quedar ningun
            // servicio en primer plano manteniendo la app activa.
            if (clones.isNotEmpty() &&
                clones.size >= dao.getAllClonesOnce().size
            ) {
                stopForegroundServices()
            }
            stopped
        }

    /** Cierra las instancias abiertas en segundo plano. */
    suspend fun stopAllInstances(): Int = withContext(Dispatchers.IO) {
        val stopped = dao.getAllClonesOnce().count { entity ->
            cloneEngine.stopInstance(entity.sourcePackageName, entity.virtualUserId)
        }
        cloneEngine.clearRunningRegistry()
        // Sin instancias abiertas no debe quedar ningun servicio
        // en primer plano manteniendo la app activa 24/7.
        stopForegroundServices()
        stopped
    }

    private fun stopForegroundServices() {
        com.example.CloneKeepAliveService.stop(context)
        runCatching {
            context.stopService(
                android.content.Intent().setClassName(
                    context,
                    "top.niunaijun.blackbox.core.system.DaemonService",
                ),
            )
        }
    }

    suspend fun clearNotificationHistory() = withContext(Dispatchers.IO) {
        dao.clearAllNotifications()
    }

    suspend fun runDiagnostics(): List<VerificationCheckResult> {
        val res = verificationEngine.runFullVerificationSuite()
        preferences.setLastVerificationTimestamp(System.currentTimeMillis())
        return res
    }

    fun getPermissionReport(): PermissionStatusReport = verificationEngine.collectPermissionReport()

    fun getDeviceTelemetry(): DeviceTelemetry = verificationEngine.collectDeviceTelemetry()
}

private fun CloneNotificationEntity.toDomain(): CloneNotificationRecord =
    CloneNotificationRecord(
        id = id,
        cloneId = cloneId,
        clonedPackageName = clonedPackageName,
        cloneName = cloneName,
        badgeColorHex = badgeColorHex,
        title = title,
        body = body,
        postedAt = postedAt,
        isActive = isActive,
        sbnKey = sbnKey,
    )
