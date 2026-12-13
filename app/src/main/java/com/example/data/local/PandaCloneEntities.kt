package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "clone_instances")
data class CloneInstanceEntity(
    @PrimaryKey val id: String,
    val slotNumber: Int,
    val virtualUserId: Int = 0,
    val spaceId: Int = 1,
    val badgeText: String? = null,
    val sourcePackageName: String,
    val clonedPackageName: String,
    val originalAppName: String,
    val customName: String,
    val badgeColorHex: Long,
    val iconStyle: String,
    val customIconPath: String?,
    val isInstalled: Boolean,
    val launchCount: Int,
    val lastLaunchedAt: Long?,
    val createdAt: Long,
    val notificationsEnabled: Boolean,
    val mirrorNotifications: Boolean,
)

@Entity(tableName = "clone_notifications")
data class CloneNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cloneId: String,
    val clonedPackageName: String,
    val cloneName: String,
    val badgeColorHex: Long,
    val title: String,
    val body: String,
    val postedAt: Long,
    val isActive: Boolean,
    val sbnKey: String,
)
