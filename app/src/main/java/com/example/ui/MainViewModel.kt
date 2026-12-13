package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.PandaClonePreferences
import com.example.data.PandaCloneRepository
import com.example.data.PandaSettings
import com.example.data.local.PandaCloneDatabase
import com.example.engine.InstallSessionBus
import com.example.engine.InstallSessionEvent
import com.example.engine.InstalledAppScanner
import com.example.engine.VirtualCloneEngine
import com.example.engine.ShortcutHelper
import com.example.engine.StorageInspector
import com.example.engine.VerificationEngine
import com.example.model.CloneIconStyle
import com.example.model.CloneInstance
import com.example.model.CloneNotificationRecord
import com.example.model.CloningProgressState
import com.example.model.DeviceTelemetry
import com.example.model.InstalledAppInfo
import com.example.model.PermissionStatusReport
import com.example.model.UiActionFeedback
import com.example.model.VerificationCheckResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppFilterMode(val label: String) {
    USER_APPS("Usuario"),
    ALL("Todas"),
    CLONED("Con clones"),
    SYSTEM("Sistema"),
}

sealed interface AppsUiState {
    data object Loading : AppsUiState
    data class Ready(val apps: List<InstalledAppInfo>) : AppsUiState
}

class MainViewModel(
    private val appContext: Context,
    private val repository: PandaCloneRepository,
) : ViewModel() {

    val clones: StateFlow<List<CloneInstance>> = repository.observeClonesWithLiveStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<CloneNotificationRecord>> = repository.observeNotifications()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<PandaSettings> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PandaSettings())

    private val _allApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _isScanningApps = MutableStateFlow(true)
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _appFilter = MutableStateFlow(AppFilterMode.USER_APPS)
    val appFilter: StateFlow<AppFilterMode> = _appFilter.asStateFlow()

    val appsUiState: StateFlow<AppsUiState> = combine(
        _isScanningApps,
        _allApps,
        _searchQuery,
        _appFilter,
    ) { scanning, apps, query, filter ->
        if (scanning && apps.isEmpty()) {
            AppsUiState.Loading
        } else {
            val trimmed = query.trim().lowercase()
            val filtered = apps.filter { app ->
                val matchesQuery = trimmed.isEmpty() ||
                    app.label.lowercase().contains(trimmed) ||
                    app.packageName.lowercase().contains(trimmed)
                val matchesFilter = when (filter) {
                    AppFilterMode.USER_APPS -> !app.isSystemApp
                    AppFilterMode.ALL -> true
                    AppFilterMode.CLONED -> app.existingClonesCount > 0
                    AppFilterMode.SYSTEM -> app.isSystemApp
                }
                matchesQuery && matchesFilter
            }
            AppsUiState.Ready(apps = filtered)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppsUiState.Loading)

    private val _permissionReport = MutableStateFlow(repository.getPermissionReport())
    val permissionReport: StateFlow<PermissionStatusReport> = _permissionReport.asStateFlow()

    private val _telemetry = MutableStateFlow(repository.getDeviceTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _verificationResults = MutableStateFlow<List<VerificationCheckResult>>(emptyList())
    val verificationResults: StateFlow<List<VerificationCheckResult>> = _verificationResults.asStateFlow()

    private val _isRunningVerification = MutableStateFlow(false)
    val isRunningVerification: StateFlow<Boolean> = _isRunningVerification.asStateFlow()

    private val _cloningProgress = MutableStateFlow<CloningProgressState>(CloningProgressState.Idle)
    val cloningProgress: StateFlow<CloningProgressState> = _cloningProgress.asStateFlow()

    private val _pendingInstallConfirmIntent = MutableSharedFlow<Intent>(extraBufferCapacity = 4)
    val pendingInstallConfirmIntent: SharedFlow<Intent> = _pendingInstallConfirmIntent.asSharedFlow()

    private val _feedback = MutableStateFlow<UiActionFeedback>(UiActionFeedback.Idle)
    val feedback: StateFlow<UiActionFeedback> = _feedback.asStateFlow()

    init {
        refreshAll()
        observeInstallEvents()
    }

    private fun observeInstallEvents() {
        viewModelScope.launch {
            InstallSessionBus.events.collectLatest { event ->
                when (event) {
                    is InstallSessionEvent.PendingUserConfirmation -> {
                        _cloningProgress.value = CloningProgressState.AwaitingUserConfirm(
                            clonedPackage = event.clonedPackage,
                            customName = event.clonedPackage,
                        )
                        _pendingInstallConfirmIntent.tryEmit(event.confirmIntent)
                    }
                    is InstallSessionEvent.Installed -> {
                        repository.syncInstallStates()
                        refreshAll()
                        _cloningProgress.value = CloningProgressState.Success(
                            "Instancia instalada y lista."
                        )
                    }
                    is InstallSessionEvent.Failed -> {
                        _cloningProgress.value = CloningProgressState.Error(event.reason)
                    }
                }
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _permissionReport.value = repository.getPermissionReport()
            _telemetry.value = repository.getDeviceTelemetry()
            repository.syncInstallStates()
            _isScanningApps.value = true
            _allApps.value = repository.scanInstalledApps()
            _isScanningApps.value = false
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setAppFilter(filter: AppFilterMode) {
        _appFilter.value = filter
    }

    fun createAndInstallClone(
        app: InstalledAppInfo,
        customName: String,
        badgeColorHex: Long,
        iconStyle: CloneIconStyle,
        pickedImageUri: Uri?,
        notificationsEnabled: Boolean,
        mirrorNotifications: Boolean,
        badgeText: String? = null,
        spaceId: Int = 1,
    ) {
        viewModelScope.launch {
            _cloningProgress.value = CloningProgressState.Building("Preparando instancia virtual...", 0.05f)
            val result = repository.createAndInstallClone(
                app = app,
                customName = customName,
                badgeColorHex = badgeColorHex,
                iconStyle = iconStyle,
                pickedImageUri = pickedImageUri,
                notificationsEnabled = notificationsEnabled,
                mirrorNotifications = mirrorNotifications,
                badgeText = badgeText,
                spaceId = spaceId,
                onProgress = { label, progress ->
                    _cloningProgress.value = CloningProgressState.Building(label, progress)
                },
            )
            if (result.isFailure) {
                _cloningProgress.value = CloningProgressState.Error(
                    result.exceptionOrNull()?.message ?: "Error creando la instancia."
                )
            } else {
                // La instalacion virtual es sincrona: sin este Success
                // el dialogo se quedaba en "Creando instancia" para
                // siempre, esperando un evento del instalador del
                // sistema que ya no existe.
                _cloningProgress.value = CloningProgressState.Success(
                    "Instancia lista en su espacio separado. Tócala para abrirla."
                )
            }
            refreshAll()
        }
    }

    fun retryInstallClone(clone: CloneInstance) {
        viewModelScope.launch {
            _cloningProgress.value = CloningProgressState.Building("Reinstalando ${clone.customName} en su espacio virtual...", 0.1f)
            val res = repository.retryInstallPendingClone(clone) { label, progress ->
                _cloningProgress.value = CloningProgressState.Building(label, progress)
            }
            if (res.isFailure) {
                _cloningProgress.value = CloningProgressState.Error(
                    res.exceptionOrNull()?.message ?: "No se pudo reintentar la instalación."
                )
            } else {
                _cloningProgress.value = CloningProgressState.Success(
                    "Instancia lista en su espacio separado. Tócala para abrirla."
                )
                refreshAll()
            }
        }
    }

    fun updateCloneCustomization(
        clone: CloneInstance,
        customName: String,
        badgeColorHex: Long,
        iconStyle: CloneIconStyle,
        pickedImageUri: Uri?,
        notificationsEnabled: Boolean,
        mirrorNotifications: Boolean,
        badgeText: String? = null,
    ) {
        viewModelScope.launch {
            repository.updateCloneCustomization(
                clone = clone,
                customName = customName,
                badgeColorHex = badgeColorHex,
                iconStyle = iconStyle,
                pickedImageUri = pickedImageUri,
                notificationsEnabled = notificationsEnabled,
                mirrorNotifications = mirrorNotifications,
                badgeText = badgeText,
            )
            _feedback.value = UiActionFeedback.Success("Instancia actualizada.")
        }
    }

    fun launchOrInstallClone(clone: CloneInstance) {
        if (!clone.isInstalled) {
            retryInstallClone(clone)
            return
        }
        viewModelScope.launch {
            val res = repository.launchClone(clone)
            if (res.isFailure) {
                _feedback.value = UiActionFeedback.Error(
                    res.exceptionOrNull()?.message ?: "No se pudo abrir la instancia."
                )
            }
        }
    }

    fun openCloneSystemInfo(clone: CloneInstance) {
        val targetPkg = clone.sourcePackageName
        val res = repository.cloneEngine.openPackageAppDetails(targetPkg)
        if (res.isFailure) {
            _feedback.value = UiActionFeedback.Error("No se pudo abrir la ficha de la app.")
        }
    }

    fun pinShortcut(clone: CloneInstance) {
        val res = ShortcutHelper.pinCloneShortcut(appContext, clone)
        _feedback.value = if (res.isSuccess) {
            UiActionFeedback.Success("Acceso directo enviado al launcher.")
        } else {
            UiActionFeedback.Error(res.exceptionOrNull()?.message ?: "No se pudo fijar acceso directo.")
        }
    }

    fun deleteClone(clone: CloneInstance, alsoUninstallFromSystem: Boolean) {
        viewModelScope.launch {
            if (alsoUninstallFromSystem && clone.isInstalled) {
                repository.cloneEngine.uninstallInstance(
                    clone.sourcePackageName,
                    clone.virtualUserId,
                )
            }
            repository.deleteCloneRecordAndCleanup(clone)
            refreshAll()
            _feedback.value = UiActionFeedback.Success(
                if (alsoUninstallFromSystem) "Instancia y su espacio virtual eliminados."
                else "Instancia eliminada del panel."
            )
        }
    }

    /** Detiene todas las instancias antes de restaurar una copia. */
    suspend fun stopAllInstancesForRestore() {
        repository.stopAllInstances()
    }

    fun cleanCachesAndShowResult() {
        viewModelScope.launch {
            val freed = repository.clearAllCaches()
            val stopped = repository.stopAllInstances()
            _feedback.value = UiActionFeedback.Success(
                "Caché limpiada (${StorageInspector.formatBytes(freed)} liberados) " +
                    "e instancias en segundo plano cerradas ($stopped)."
            )
        }
    }

    private val _instanceSizes = MutableStateFlow<Map<String, Long>>(emptyMap())
    val instanceSizes: StateFlow<Map<String, Long>> = _instanceSizes.asStateFlow()

    private val _runningInstanceIds = MutableStateFlow<Set<String>>(emptySet())
    val runningInstanceIds: StateFlow<Set<String>> = _runningInstanceIds.asStateFlow()

    /** Recalcula tamaños y qué instancias están activas en segundo plano. */
    fun refreshInstanceSizes() {
        viewModelScope.launch {
            _runningInstanceIds.value = repository.runningInstanceIds()
            _instanceSizes.value = repository.instanceDataSizes()
        }
    }

    /** Detiene las instancias elegidas en el administrador. */
    fun stopInstances(selected: List<CloneInstance>) {
        if (selected.isEmpty()) return
        // Salen del listado de inmediato, sin esperar al motor.
        _runningInstanceIds.value = _runningInstanceIds.value - selected.map { it.id }.toSet()
        viewModelScope.launch {
            val stopped = repository.stopInstances(selected)
            _feedback.value = UiActionFeedback.Success(
                if (stopped == 1) {
                    "Instancia detenida."
                } else {
                    "Instancias detenidas ($stopped)."
                }
            )
            // Refresca activas/tamaños tras detener; las detenidas no
            // reaparecen aunque el motor tarde en reflejar el cierre.
            _runningInstanceIds.value =
                repository.runningInstanceIds() - selected.map { it.id }.toSet()
            _instanceSizes.value = repository.instanceDataSizes()
            repository.syncInstallStates()
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { repository.preferences.setThemeMode(mode) }
    }

    fun setActiveSpace(spaceId: Int) {
        viewModelScope.launch { repository.preferences.setActiveSpaceId(spaceId) }
    }

    fun renameSpace(spaceId: Int, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { repository.preferences.setSpaceName(spaceId, clean) }
    }

    fun openInstallUnknownSourcesSettings() {
        runCatching {
            appContext.startActivity(repository.cloneEngine.buildUnknownSourcesSettingsIntent())
        }
    }

    fun openUsageAccessSettings() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(intent) }
    }

    fun openNotificationListenerSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(intent) }
    }

    fun openAppNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, appContext.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(intent) }
    }

    fun setGlobalNotificationMirroring(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setGlobalNotificationMirroring(enabled)
        }
    }

    fun clearNotificationHistory() {
        viewModelScope.launch {
            repository.clearNotificationHistory()
            _feedback.value = UiActionFeedback.Success("Historial de notificaciones limpiado.")
        }
    }

    fun runVerificationSuite() {
        viewModelScope.launch {
            _isRunningVerification.value = true
            _verificationResults.value = repository.runDiagnostics()
            _permissionReport.value = repository.getPermissionReport()
            _telemetry.value = repository.getDeviceTelemetry()
            _isRunningVerification.value = false
        }
    }

    fun dismissCloningProgress() {
        _cloningProgress.value = CloningProgressState.Idle
    }

    fun clearFeedback() {
        _feedback.value = UiActionFeedback.Idle
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            val dao = PandaCloneDatabase.getInstance(appCtx).pandaCloneDao()
            val cloneEngine = VirtualCloneEngine(appCtx)
            val appScanner = InstalledAppScanner(appCtx)
            val storageInspector = StorageInspector(appCtx)
            val verificationEngine = VerificationEngine(
                context = appCtx,
                cloneEngine = cloneEngine,
                appScanner = appScanner,
                storageInspector = storageInspector,
                dao = dao,
            )
            val prefs = PandaClonePreferences(appCtx)
            val repo = PandaCloneRepository(
                context = appCtx,
                dao = dao,
                cloneEngine = cloneEngine,
                appScanner = appScanner,
                storageInspector = storageInspector,
                verificationEngine = verificationEngine,
                preferences = prefs,
            )
            return MainViewModel(appCtx, repo) as T
        }
    }
}
