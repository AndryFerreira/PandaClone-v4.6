package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CloneInstance
import com.example.model.CloneNotificationRecord
import com.example.model.PermissionStatusReport
import com.example.ui.components.AppPackageIcon
import com.example.ui.theme.DividerSlate
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PureWhiteBg
import com.example.ui.theme.SlateNavyTopBar
import com.example.ui.theme.SoftGridSurface
import java.text.DateFormat
import java.util.Date

@Composable
fun NotificationsScreen(
    notifications: List<CloneNotificationRecord>,
    clones: List<CloneInstance>,
    permissionReport: PermissionStatusReport,
    onBackClick: () -> Unit,
    onRequestPostNotifications: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onOpenClone: (CloneInstance) -> Unit,
    onClearHistory: () -> Unit,
) {
    var selectedCloneId by remember { mutableStateOf<String?>(null) }
    val filteredNotifications = remember(notifications, selectedCloneId) {
        if (selectedCloneId == null) notifications else notifications.filter { it.cloneId == selectedCloneId }
    }
    val cloneById = remember(clones) { clones.associateBy { it.id } }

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
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBackClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("notifications_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = Color.White,
                            )
                        }
                        Text(
                            text = stringResource(R.string.menu_notifications),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                        )
                    }
                    if (notifications.isNotEmpty()) {
                        IconButton(
                            onClick = onClearHistory,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("clear_notifications_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Limpiar historial",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!permissionReport.notificationListenerEnabled || !permissionReport.postNotificationsGranted) {
                item {
                    Surface(
                        color = SoftGridSurface,
                        shape = MaterialTheme.shapes.large,
                        border = BorderStroke(1.dp, DividerSlate),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = SlateNavyTopBar,
                                )
                                Text(
                                    text = "Activa la separación de notificaciones",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary,
                                )
                            }
                            Text(
                                text = "Cada clon ya posee su propio paquete independiente. Activa NotificationListenerService para agrupar y etiquetar alertas en este panel.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!permissionReport.notificationListenerEnabled) {
                                    Button(
                                        onClick = onOpenListenerSettings,
                                        modifier = Modifier.testTag("enable_listener_button"),
                                    ) {
                                        Text("Activar acceso")
                                    }
                                }
                                if (!permissionReport.postNotificationsGranted) {
                                    OutlinedButton(
                                        onClick = onRequestPostNotifications,
                                        modifier = Modifier.testTag("request_post_notif_button"),
                                    ) {
                                        Text("Permitir avisos")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (clones.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedCloneId == null,
                            onClick = { selectedCloneId = null },
                            label = { Text("Todas (${notifications.size})") },
                        )
                        clones.forEach { clone ->
                            val count = notifications.count { it.cloneId == clone.id }
                            FilterChip(
                                selected = selectedCloneId == clone.id,
                                onClick = { selectedCloneId = clone.id },
                                label = { Text("${clone.customName} ($count)") },
                            )
                        }
                    }
                }
            }

            if (filteredNotifications.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = SoftGridSurface,
                        border = BorderStroke(1.dp, DividerSlate),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = InkSecondary,
                                modifier = Modifier.size(40.dp),
                            )
                            Text("Sin notificaciones registradas", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                            Text(
                                text = "Las notificaciones entrantes de tus clones aparecerán aquí identificadas por nombre y color.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                    }
                }
            } else {
                items(filteredNotifications, key = { it.id }) { item ->
                    val badgeColor = Color(item.badgeColorHex)
                    val targetClone = cloneById[item.cloneId]
                    Surface(
                        onClick = { targetClone?.let(onOpenClone) },
                        shape = MaterialTheme.shapes.medium,
                        color = SoftGridSurface,
                        border = BorderStroke(1.dp, if (item.isActive) badgeColor.copy(alpha = 0.45f) else DividerSlate),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppPackageIcon(packageName = targetClone?.sourcePackageName ?: "", size = 42.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (item.isActive) badgeColor else InkSecondary),
                                    )
                                    Text(
                                        text = item.cloneName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = badgeColor,
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(item.postedAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(text = item.title, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                Text(text = item.body, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
