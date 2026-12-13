package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.PandaSettings
import com.example.engine.BackupManager
import com.example.engine.StorageInspector
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import com.example.model.PermissionStatusReport
import com.example.ui.theme.DividerSlate
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PandaBlueAccent
import com.example.ui.theme.PandaThemeMode
import com.example.ui.theme.PureWhiteBg
import com.example.ui.theme.SlateNavyTopBar
import com.example.ui.theme.SoftGridSurface

/**
 * Ajustes minimalistas: solo lo que un usuario común necesita ver.
 */
@Composable
fun SettingsAndDiagnosticsScreen(
    permissionReport: PermissionStatusReport,
    settings: PandaSettings,
    themeMode: PandaThemeMode,
    onBackClick: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onToggleGlobalMirror: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onSelectThemeMode: (PandaThemeMode) -> Unit,
    onStopAllInstances: suspend () -> Unit = {},
) {
    val context = LocalContext.current
    val openInstagram = {
        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.instagram.com/andryferreira05"),
                )
            )
        }
        Unit
    }

    // Copia de seguridad local / restaurar
    val scope = rememberCoroutineScope()
    var backupBusy by remember { mutableStateOf<String?>(null) }
    var backupMessage by remember { mutableStateOf<String?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            backupBusy = "Cerrando instancias para copiar datos consistentes…"
            scope.launch {
                runCatching {
                    // Igual que la migración manual verificada: con las
                    // instancias abiertas, sus bases de datos pueden
                    // copiarse a mitad de escritura y la copia salir
                    // inconsistente sin avisar. Se cierran primero.
                    onStopAllInstances()
                    BackupManager.createBackup(context, uri) { count, _ ->
                        backupBusy = "Creando copia de seguridad… ($count archivos)"
                    }
                }.onSuccess { bytes ->
                    backupMessage = "Copia de seguridad creada correctamente " +
                        "(${StorageInspector.formatBytes(bytes)} de datos)."
                }.onFailure { e ->
                    backupMessage = "No se pudo crear la copia: " +
                        (e.message ?: "error desconocido")
                }
                backupBusy = null
            }
        }
    }
    val openBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingRestoreUri = uri
    }

    Scaffold(
        containerColor = PureWhiteBg,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Surface(color = SlateNavyTopBar, shadowElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(58.dp)
                        .padding(start = 6.dp, end = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver",
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = "Ajustes",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(PureWhiteBg)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // Tema
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Tema",
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PandaThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = mode == themeMode,
                            onClick = { onSelectThemeMode(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }

            HorizontalDivider(color = DividerSlate)

            // Notificaciones
            SettingRow(
                icon = Icons.Rounded.Notifications,
                title = "Notificaciones",
                subtitle = if (permissionReport.postNotificationsGranted) {
                    "Activadas"
                } else {
                    "Desactivadas. Toca para activarlas."
                },
                actionLabel = if (permissionReport.postNotificationsGranted) null else "Activar",
                onAction = onRequestPostNotifications,
            )

            SettingRow(
                icon = Icons.Rounded.Notifications,
                title = "Separar notificaciones por instancia",
                subtitle = if (permissionReport.notificationListenerEnabled) {
                    "Activado: cada instancia muestra sus avisos por separado."
                } else {
                    "Toca para permitir el acceso a notificaciones."
                },
                actionLabel = if (permissionReport.notificationListenerEnabled) null else "Activar",
                onAction = onOpenListenerSettings,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Alertas etiquetadas por instancia",
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary,
                    )
                    Text(
                        "Muestra el nombre de la instancia en cada aviso.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
                Switch(
                    checked = settings.globalNotificationMirroring,
                    onCheckedChange = onToggleGlobalMirror,
                )
            }

            HorizontalDivider(color = DividerSlate)

            // Fotos y videos
            SettingRow(
                icon = Icons.Rounded.PhotoLibrary,
                title = "Fotos y videos",
                subtitle = "Las instancias usan el selector de fotos de Android.",
                actionLabel = null,
                onAction = {},
            )

            // Limpiar cache
            OutlinedButton(
                onClick = onClearCache,
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Limpiar caché y cerrar instancias")
            }

            HorizontalDivider(color = DividerSlate)

            // Copia de seguridad
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Copia de seguridad",
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                )
                Text(
                    "Guarda tus instancias y sesiones en un archivo ZIP local " +
                        "y restáuralas cuando quieras, igual que una migración completa. " +
                        "Al crear la copia y al restaurarla, las instancias se cierran " +
                        "para que los datos se copien completos y consistentes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                )
                OutlinedButton(
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        createBackupLauncher.launch("panda-clone-copia-$stamp.zip")
                    },
                    enabled = backupBusy == null,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Crear copia de seguridad local")
                }
                OutlinedButton(
                    onClick = {
                        openBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                    },
                    enabled = backupBusy == null,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Restaurar copia de seguridad")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Credito
            Surface(
                color = SoftGridSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openInstagram() },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "CREADO POR",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "ANDRY FERREIRA",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = InkPrimary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                InstagramGlyphButton(onClick = openInstagram)
            }
        }
    }

    backupBusy?.let { busy ->
        AlertDialog(
            onDismissRequest = {},
            containerColor = PureWhiteBg,
            title = { Text("Copia de seguridad", color = InkPrimary) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(color = PandaBlueAccent)
                    Text(busy, color = InkSecondary)
                }
            },
            confirmButton = {},
        )
    }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            containerColor = PureWhiteBg,
            title = { Text("Restaurar copia de seguridad", color = InkPrimary) },
            text = {
                Text(
                    "Esto reemplaza tus instancias y sesiones actuales por las " +
                        "de la copia. Las instancias se cerrarán y la app se " +
                        "reiniciará al terminar. ¿Continuar?",
                    color = InkSecondary,
                )
            },
            confirmButton = {
                OutlinedButton(onClick = {
                    pendingRestoreUri = null
                    backupBusy = "Restaurando copia de seguridad…"
                    scope.launch {
                        runCatching {
                            onStopAllInstances()
                            BackupManager.restoreBackup(context, uri) { count, _ ->
                                backupBusy = "Restaurando copia de seguridad… ($count archivos)"
                            }
                        }.onSuccess {
                            backupBusy = null
                            // Reinicio programático para cargar los datos restaurados.
                            val restart = Intent(context, com.example.MainActivity::class.java).apply {
                                addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_CLEAR_TASK
                                )
                            }
                            context.startActivity(restart)
                            (context as? Activity)?.finishAffinity()
                            Runtime.getRuntime().exit(0)
                        }.onFailure { e ->
                            backupBusy = null
                            backupMessage = "No se pudo restaurar la copia: " +
                                (e.message ?: "error desconocido")
                        }
                    }
                }) { Text("Restaurar") }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingRestoreUri = null }) { Text("Cancelar") }
            },
        )
    }

    backupMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { backupMessage = null },
            containerColor = PureWhiteBg,
            title = { Text("Copia de seguridad", color = InkPrimary) },
            text = { Text(message, color = InkSecondary) },
            confirmButton = {
                OutlinedButton(onClick = { backupMessage = null }) { Text("Aceptar") }
            },
        )
    }
}

@Composable
private fun SettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = PandaBlueAccent)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
        }
        if (actionLabel != null) {
            OutlinedButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/** Glifo oficial de Instagram dibujado: degradado, circulo y punto. */
@Composable
private fun InstagramGlyphButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFEDA75),
                    Color(0xFFFA7E1E),
                    Color(0xFFD62976),
                    Color(0xFF962FBF),
                    Color(0xFF4F5BD5),
                ),
                start = Offset(0f, size.height),
                end = Offset(size.width, 0f),
            )
            drawRoundRect(brush = brush, cornerRadius = CornerRadius(size.width * 0.28f))
            val stroke = size.width * 0.07f
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(size.width * 0.22f, size.height * 0.22f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.56f, size.height * 0.56f),
                cornerRadius = CornerRadius(size.width * 0.16f),
                style = Stroke(width = stroke),
            )
            drawCircle(
                color = Color.White,
                radius = size.width * 0.14f,
                center = center,
                style = Stroke(width = stroke),
            )
            drawCircle(
                color = Color.White,
                radius = size.width * 0.045f,
                center = Offset(size.width * 0.70f, size.height * 0.30f),
            )
        }
    }
}
