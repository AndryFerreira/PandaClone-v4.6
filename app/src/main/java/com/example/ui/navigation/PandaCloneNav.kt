package com.example.ui.navigation

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.model.CloneIconStyle
import com.example.model.CloneInstance
import com.example.model.InstalledAppInfo
import com.example.model.UiActionFeedback
import com.example.ui.MainViewModel
import com.example.ui.components.CloneConfigModalSheet
import com.example.ui.components.CloneOptionsSheet
import com.example.ui.components.CloningProgressDialog
import com.example.ui.components.DeleteCloneDialog
import com.example.ui.screens.ClonesGridScreen
import com.example.ui.screens.InstanceManagerScreen
import com.example.ui.screens.InstalledAppsScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.SettingsAndDiagnosticsScreen
import com.example.ui.theme.CloneBadgePalette
import com.example.ui.theme.PandaThemeMode
import com.example.ui.theme.applyPandaThemeMode
import com.example.ui.theme.PureWhiteBg
import kotlinx.serialization.Serializable

@Serializable
sealed interface PandaRoute {
    @Serializable data object Grid : PandaRoute
    @Serializable data object Apps : PandaRoute
    @Serializable data object Notifications : PandaRoute
    @Serializable data object Settings : PandaRoute
    @Serializable data object InstanceManager : PandaRoute
}

@Composable
fun PandaCloneApp(
    viewModel: MainViewModel,
    onRequestPostNotifications: () -> Unit,
    onLaunchInstallerConfirmation: (Intent) -> Unit,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val clones by viewModel.clones.collectAsStateWithLifecycle()
    val appsUiState by viewModel.appsUiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val appFilter by viewModel.appFilter.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val permissionReport by viewModel.permissionReport.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val verificationResults by viewModel.verificationResults.collectAsStateWithLifecycle()
    val isRunningVerification by viewModel.isRunningVerification.collectAsStateWithLifecycle()
    val cloningProgress by viewModel.cloningProgress.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val instanceSizes by viewModel.instanceSizes.collectAsStateWithLifecycle()
    val runningInstanceIds by viewModel.runningInstanceIds.collectAsStateWithLifecycle()

    var pendingCloneApp by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var optionsClone by remember { mutableStateOf<CloneInstance?>(null) }
    var editingClone by remember { mutableStateOf<CloneInstance?>(null) }
    var deletingClone by remember { mutableStateOf<CloneInstance?>(null) }

    val themeMode = runCatching { PandaThemeMode.valueOf(settings.themeMode) }
        .getOrDefault(PandaThemeMode.CLARO)
    LaunchedEffect(themeMode) { applyPandaThemeMode(themeMode) }

    LaunchedEffect(Unit) {
        viewModel.pendingInstallConfirmIntent.collect { confirmIntent ->
            onLaunchInstallerConfirmation(confirmIntent)
        }
    }

    LaunchedEffect(feedback) {
        when (val f = feedback) {
            is UiActionFeedback.Success -> {
                snackbarHostState.showSnackbar(f.message)
                viewModel.clearFeedback()
            }
            is UiActionFeedback.Error -> {
                snackbarHostState.showSnackbar(f.message)
                viewModel.clearFeedback()
            }
            UiActionFeedback.Idle -> Unit
        }
    }

    Scaffold(
        containerColor = PureWhiteBg,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            NavHost(
                navController = navController,
                startDestination = PandaRoute.Grid,
            ) {
                composable<PandaRoute.Grid> {
                    ClonesGridScreen(
                        clones = clones.filter { it.spaceId == settings.activeSpaceId },
                        space1Name = settings.space1Name,
                        space2Name = settings.space2Name,
                        activeSpaceId = settings.activeSpaceId,
                        themeMode = themeMode,
                        onSelectSpace = viewModel::setActiveSpace,
                        onRenameSpace = viewModel::renameSpace,
                        onSelectThemeMode = { viewModel.setThemeMode(it.name) },
                        onCloneTap = viewModel::launchOrInstallClone,
                        onCloneLongPress = { optionsClone = it },
                        onAddAppsClick = { navController.navigate(PandaRoute.Apps) },
                        onCleanCacheClick = viewModel::cleanCachesAndShowResult,
                        onOpenNotificationsClick = { navController.navigate(PandaRoute.Notifications) },
                        onOpenSettingsClick = { navController.navigate(PandaRoute.Settings) },
                        onOpenInstanceManagerClick = { navController.navigate(PandaRoute.InstanceManager) },
                    )
                }

                composable<PandaRoute.Apps> {
                    InstalledAppsScreen(
                        uiState = appsUiState,
                        searchQuery = searchQuery,
                        appFilter = appFilter,
                        canInstallPackages = permissionReport.canRequestPackageInstalls,
                        onBackClick = { navController.popBackStack() },
                        onSearchQueryChange = viewModel::setSearchQuery,
                        onSelectFilter = viewModel::setAppFilter,
                        onRefreshApps = viewModel::refreshAll,
                        onGrantInstallPermission = viewModel::openInstallUnknownSourcesSettings,
                        onCloneAppSelected = { pendingCloneApp = it },
                    )
                }

                composable<PandaRoute.Notifications> {
                    NotificationsScreen(
                        notifications = notifications,
                        clones = clones,
                        permissionReport = permissionReport,
                        onBackClick = { navController.popBackStack() },
                        onRequestPostNotifications = onRequestPostNotifications,
                        onOpenListenerSettings = viewModel::openNotificationListenerSettings,
                        onOpenClone = viewModel::launchOrInstallClone,
                        onClearHistory = viewModel::clearNotificationHistory,
                    )
                }

                composable<PandaRoute.InstanceManager> {
                    InstanceManagerScreen(
                        clones = clones,
                        instanceSizes = instanceSizes,
                        runningInstanceIds = runningInstanceIds,
                        space1Name = settings.space1Name,
                        space2Name = settings.space2Name,
                        onBackClick = { navController.popBackStack() },
                        onRefreshSizes = viewModel::refreshInstanceSizes,
                        onStopInstances = viewModel::stopInstances,
                    )
                }

                composable<PandaRoute.Settings> {
                    SettingsAndDiagnosticsScreen(
                        permissionReport = permissionReport,
                        settings = settings,
                        themeMode = themeMode,
                        onBackClick = { navController.popBackStack() },
                        onRequestPostNotifications = onRequestPostNotifications,
                        onOpenListenerSettings = viewModel::openNotificationListenerSettings,
                        onToggleGlobalMirror = viewModel::setGlobalNotificationMirroring,
                        onClearCache = viewModel::cleanCachesAndShowResult,
                        onStopAllInstances = viewModel::stopAllInstancesForRestore,
                        onSelectThemeMode = { viewModel.setThemeMode(it.name) },
                    )
                }
            }
        }
    }

    pendingCloneApp?.let { app ->
        val nextNum = app.existingClonesCount + 1
        val colorHex = CloneBadgePalette[(nextNum - 1) % CloneBadgePalette.size]
        CloneConfigModalSheet(
            title = "Crear instancia",
            packageName = app.packageName,
            originalAppName = app.label,
            compatibilityTier = app.compatibilityTier,
            compatibilityNote = app.compatibilityNote,
            initialCustomName = "${app.label}$nextNum",
            initialBadgeColorHex = colorHex,
            initialIconStyle = CloneIconStyle.GRADIENT_RING,
            initialCustomIconPath = null,
            initialNotificationsEnabled = true,
            initialMirrorNotifications = true,
            initialBadgeText = null,
            isEditingExisting = false,
            onDismiss = { pendingCloneApp = null },
            onConfirm = { customName, badgeColor, iconStyle, pickedUri, notifEnabled, mirrorNotif, badgeText ->
                pendingCloneApp = null
                navController.popBackStack(PandaRoute.Grid, inclusive = false)
                viewModel.createAndInstallClone(
                    app = app,
                    customName = customName,
                    badgeColorHex = badgeColor,
                    iconStyle = iconStyle,
                    pickedImageUri = pickedUri,
                    notificationsEnabled = notifEnabled,
                    mirrorNotifications = mirrorNotif,
                    badgeText = badgeText,
                    spaceId = settings.activeSpaceId,
                )
            },
        )
    }

    optionsClone?.let { clone ->
        CloneOptionsSheet(
            clone = clone,
            onDismiss = { optionsClone = null },
            onOpen = { viewModel.launchOrInstallClone(clone) },
            onEdit = { editingClone = clone },
            onPinShortcut = { viewModel.pinShortcut(clone) },
            onOpenAppInfo = { viewModel.openCloneSystemInfo(clone) },
            onDelete = { deletingClone = clone },
        )
    }

    editingClone?.let { clone ->
        CloneConfigModalSheet(
            title = "Personalizar instancia",
            packageName = clone.sourcePackageName,
            originalAppName = clone.originalAppName,
            compatibilityTier = null,
            compatibilityNote = null,
            initialCustomName = clone.customName,
            initialBadgeColorHex = clone.badgeColorHex,
            initialIconStyle = clone.iconStyle,
            initialCustomIconPath = clone.customIconPath,
            initialNotificationsEnabled = clone.notificationsEnabled,
            initialMirrorNotifications = clone.mirrorNotifications,
            initialBadgeText = clone.badgeText,
            isEditingExisting = true,
            onDismiss = { editingClone = null },
            onConfirm = { customName, badgeColor, iconStyle, pickedUri, notifEnabled, mirrorNotif, badgeText ->
                viewModel.updateCloneCustomization(
                    clone = clone,
                    customName = customName,
                    badgeColorHex = badgeColor,
                    iconStyle = iconStyle,
                    pickedImageUri = pickedUri,
                    notificationsEnabled = notifEnabled,
                    mirrorNotifications = mirrorNotif,
                    badgeText = badgeText,
                )
                editingClone = null
            },
        )
    }

    deletingClone?.let { clone ->
        DeleteCloneDialog(
            clone = clone,
            onDismiss = { deletingClone = null },
            onDeleteCardOnly = {
                viewModel.deleteClone(clone, alsoUninstallFromSystem = false)
                deletingClone = null
            },
            onDeleteAndUninstall = {
                viewModel.deleteClone(clone, alsoUninstallFromSystem = true)
                deletingClone = null
            },
        )
    }

    CloningProgressDialog(
        state = cloningProgress,
        onDismiss = {
            viewModel.dismissCloningProgress()
            viewModel.refreshAll()
        },
    )
}
