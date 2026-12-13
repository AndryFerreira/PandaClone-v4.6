package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.example.ui.MainViewModel
import com.example.ui.navigation.PandaCloneApp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.PandaCloneTheme
import com.example.ui.theme.PandaThemeMode
import com.example.ui.theme.applyPandaThemeMode

class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels {
        MainViewModel.Factory(applicationContext)
    }

    private val requestPostNotificationsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        mainViewModel.refreshAll()
    }

    private val installConfirmLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        mainViewModel.refreshAll()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Proceso anfitrion siempre vivo: si Android lo mata, las
        // instancias virtuales se cierran solas.

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.WHITE,
                android.graphics.Color.WHITE,
            ),
        )

        setContent {
            val settings by mainViewModel.settings.collectAsStateWithLifecycle()
            val themeMode = runCatching { PandaThemeMode.valueOf(settings.themeMode) }
                .getOrDefault(PandaThemeMode.CLARO)
            LaunchedEffect(themeMode) { applyPandaThemeMode(themeMode) }
            PandaCloneTheme(mode = themeMode) {
                PandaCloneApp(
                    viewModel = mainViewModel,
                    onRequestPostNotifications = ::requestPostNotificationsIfNeeded,
                    onLaunchInstallerConfirmation = ::launchInstallerConfirmation,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        mainViewModel.refreshAll()
    }

    private fun requestBatteryExemptionIfNeeded() {
        runCatching {
            val pm = getSystemService(android.os.PowerManager::class.java)
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(
                    Intent(
                        android.provider.Settings
                            .ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        android.net.Uri.parse("package:$packageName"),
                    )
                )
            }
        }
    }

    private fun launchInstallerConfirmation(confirmIntent: Intent) {
        runCatching {
            installConfirmLauncher.launch(confirmIntent)
        }.onFailure {
            runCatching {
                startActivity(confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    private fun requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestPostNotificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                mainViewModel.openAppNotificationSettings()
            }
        }
    }
}
