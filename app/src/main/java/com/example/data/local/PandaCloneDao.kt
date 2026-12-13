package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PandaCloneDao {

    @Query("SELECT * FROM clone_instances ORDER BY createdAt ASC")
    fun observeAllClones(): Flow<List<CloneInstanceEntity>>

    @Query("SELECT * FROM clone_instances ORDER BY createdAt ASC")
    suspend fun getAllClonesOnce(): List<CloneInstanceEntity>

    @Query("SELECT * FROM clone_instances WHERE id = :id LIMIT 1")
    suspend fun getCloneById(id: String): CloneInstanceEntity?

    @Query("SELECT * FROM clone_instances WHERE clonedPackageName = :clonedPkg LIMIT 1")
    suspend fun findCloneByClonedPackage(clonedPkg: String): CloneInstanceEntity?

    @Query("SELECT MAX(slotNumber) FROM clone_instances WHERE sourcePackageName = :sourcePkg")
    suspend fun getMaxSlotForSource(sourcePkg: String): Int?

    @Query("SELECT MAX(virtualUserId) FROM clone_instances")
    suspend fun getMaxVirtualUserId(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClone(entity: CloneInstanceEntity)

    @Query(
        "UPDATE clone_instances SET customName = :customName, badgeColorHex = :badgeColorHex, " +
            "iconStyle = :iconStyle, customIconPath = :customIconPath, " +
            "notificationsEnabled = :notificationsEnabled, mirrorNotifications = :mirrorNotifications, " +
            "badgeText = :badgeText " +
            "WHERE id = :id"
    )
    suspend fun updateCustomization(
        id: String,
        customName: String,
        badgeColorHex: Long,
        iconStyle: String,
        customIconPath: String?,
        notificationsEnabled: Boolean,
        mirrorNotifications: Boolean,
        badgeText: String?,
    )

    @Query("UPDATE clone_instances SET isInstalled = :installed WHERE clonedPackageName = :clonedPkg")
    suspend fun markInstalledByClonedPkg(clonedPkg: String, installed: Boolean)

    @Query("UPDATE clone_instances SET launchCount = launchCount + 1, lastLaunchedAt = :timestamp WHERE id = :id")
    suspend fun recordLaunch(id: String, timestamp: Long)

    @Query("DELETE FROM clone_instances WHERE id = :id")
    suspend fun deleteCloneById(id: String)

    @Query("SELECT * FROM clone_notifications ORDER BY postedAt DESC LIMIT 120")
    fun observeRecentNotifications(): Flow<List<CloneNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(entity: CloneNotificationEntity)

    @Query("UPDATE clone_notifications SET isActive = 0 WHERE sbnKey = :sbnKey")
    suspend fun markNotificationRemoved(sbnKey: String)

    @Query("UPDATE clone_notifications SET isActive = 0 WHERE cloneId = :cloneId")
    suspend fun clearActiveForClone(cloneId: String)

    @Query("DELETE FROM clone_notifications WHERE cloneId = :cloneId")
    suspend fun deleteNotificationsForClone(cloneId: String)

    @Query("DELETE FROM clone_notifications")
    suspend fun clearAllNotifications()
}
