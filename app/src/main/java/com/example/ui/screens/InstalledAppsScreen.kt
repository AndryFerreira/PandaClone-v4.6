package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.StorageInspector
import com.example.model.AppCompatibilityTier
import com.example.model.InstalledAppInfo
import com.example.ui.AppFilterMode
import com.example.ui.AppsUiState
import com.example.ui.components.AppPackageIcon
import com.example.ui.theme.DividerSlate
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PandaBlueAccent
import com.example.ui.theme.PandaJadeAccent
import com.example.ui.theme.PureWhiteBg
import com.example.ui.theme.SlateNavyTopBar
import com.example.ui.theme.SoftGridSurface

@Composable
fun InstalledAppsScreen(
    uiState: AppsUiState,
    searchQuery: String,
    appFilter: AppFilterMode,
    canInstallPackages: Boolean,
    onBackClick: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (AppFilterMode) -> Unit,
    onRefreshApps: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onCloneAppSelected: (InstalledAppInfo) -> Unit,
) {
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
                                .testTag("apps_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = Color.White,
                            )
                        }
                        Text(
                            text = stringResource(R.string.action_add_apps),
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                        )
                    }
                    IconButton(
                        onClick = onRefreshApps,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_apps_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Actualizar aplicaciones",
                            tint = Color.White,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            if (!canInstallPackages) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Autoriza instalar clones",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = "Activa 'Instalar apps desconocidas' para crear instancias.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = onGrantInstallPermission) {
                            Text("Activar")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                placeholder = { Text("Buscar aplicación o paquete...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apps_search_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppFilterMode.entries.forEach { mode ->
                    FilterChip(
                        selected = appFilter == mode,
                        onClick = { onSelectFilter(mode) },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("apps_filter_${mode.name.lowercase()}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (uiState) {
                is AppsUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Escaneando aplicaciones instaladas...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary,
                            )
                        }
                    }
                }
                is AppsUiState.Ready -> {
                    if (uiState.apps.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No se encontraron aplicaciones para el filtro actual.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary,
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(uiState.apps, key = { it.packageName }) { app ->
                                InstalledAppRow(
                                    app = app,
                                    onCloneClick = { onCloneAppSelected(app) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledAppRow(
    app: InstalledAppInfo,
    onCloneClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("installed_app_row_${app.packageName}"),
        shape = MaterialTheme.shapes.medium,
        color = SoftGridSurface,
        border = BorderStroke(1.dp, DividerSlate),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppPackageIcon(packageName = app.packageName, size = 46.dp)

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (app.existingClonesCount > 0) {
                            "${app.existingClonesCount} instancia(s) creada(s)"
                        } else {
                            "Sin instancias todavía"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val badgeColor = when (app.compatibilityTier) {
                            AppCompatibilityTier.DIRECT_COMPATIBLE -> PandaJadeAccent
                            AppCompatibilityTier.SIGNATURE_WARNING -> MaterialTheme.colorScheme.tertiary
                            AppCompatibilityTier.SYSTEM_RESTRICTED -> InkSecondary
                        }
                        Surface(
                            color = badgeColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = "${app.compatibilityTier.label} • ${StorageInspector.formatBytes(app.apkSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        if (app.existingClonesCount > 0) {
                            Surface(
                                color = PandaBlueAccent.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = "${app.existingClonesCount} clon${if (app.existingClonesCount > 1) "es" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PandaBlueAccent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onCloneClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clone_app_button_${app.packageName}"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Clonar")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = app.compatibilityNote,
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary,
            )
        }
    }
}
