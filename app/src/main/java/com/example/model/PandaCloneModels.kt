package com.example.model

enum class CloneIconStyle(val label: String) {
    GRADIENT_RING("Borde degradado"),
    ORIGINAL_BADGED("Icono + sello"),
    CUSTOM_PHOTO("Imagen personalizada"),
}

enum class AppCompatibilityTier(val label: String) {
    DIRECT_COMPATIBLE("Compatible"),
    SIGNATURE_WARNING("Aviso de firma"),
    SYSTEM_RESTRICTED("App del sistema"),
}

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdkVersion: Int,
    val isSystemApp: Boolean,
    val splitApkCount: Int,
    val apkSizeBytes: Long,
    val compatibilityTier: AppCompatibilityTier,
    val compatibilityNote: String,
    val existingClonesCount: Int,
)

data class CloneStorageBreakdown(
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val isExactFromSystemStats: Boolean,
) {
    val totalBytes: Long get() = appBytes + dataBytes + cacheBytes
}

data class CloneInstance(
    val id: String,
    val slotNumber: Int,
    val virtualUserId: Int = 0,
    val spaceId: Int = 1,
    val badgeText: String? = null,
    val sourcePackageName: String,
    val clonedPackageName: String,
    val originalAppName: String,
    val customName: String,
    val badgeColorHex: Long,
    val iconStyle: CloneIconStyle,
    val customIconPath: String?,
    val isInstalled: Boolean,
    val storage: CloneStorageBreakdown,
    val unreadNotificationsCount: Int,
    val lastNotificationPreview: String?,
    val launchCount: Int,
    val lastLaunchedAt: Long?,
    val createdAt: Long,
    val notificationsEnabled: Boolean,
    val mirrorNotifications: Boolean,
)

data class CloneNotificationRecord(
    val id: Long,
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

data class PermissionStatusReport(
    val canRequestPackageInstalls: Boolean,
    val postNotificationsGranted: Boolean,
    val notificationListenerEnabled: Boolean,
    val usageStatsGranted: Boolean,
    val cameraGranted: Boolean = false,
    val microphoneGranted: Boolean = false,
    val audioMediaGranted: Boolean = false,
    val phoneStateGranted: Boolean = false,
    val locationGranted: Boolean = false,
    val nearbyDevicesGranted: Boolean = false,
    val activityRecognitionGranted: Boolean = false,
    val calendarGranted: Boolean = false,
)

enum class VerificationStatus {
    PASS,
    WARNING,
    ACTION_REQUIRED,
}

data class VerificationCheckResult(
    val id: String,
    val title: String,
    val detail: String,
    val status: VerificationStatus,
    val durationMs: Long,
)

data class DeviceTelemetry(
    val manufacturer: String,
    val model: String,
    val deviceCodeName: String,
    val androidRelease: String,
    val sdkInt: Int,
    val supportedAbis: List<String>,
    val is64BitPrimary: Boolean,
    val totalRamMb: Long,
    val availableStorageMb: Long,
)

sealed interface CloningProgressState {
    data object Idle : CloningProgressState
    data class Building(val stepLabel: String, val progress: Float) : CloningProgressState
    data class AwaitingUserConfirm(val clonedPackage: String, val customName: String) : CloningProgressState
    data class Success(val message: String) : CloningProgressState
    data class Error(val message: String) : CloningProgressState
}

sealed interface UiActionFeedback {
    data object Idle : UiActionFeedback
    data class Success(val message: String) : UiActionFeedback
    data class Error(val message: String) : UiActionFeedback
}
