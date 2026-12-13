package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.StorageInspector
import com.example.model.CloneInstance
import com.example.ui.components.AppPackageIcon
import com.example.ui.theme.DividerSlate
import com.example.ui.theme.HairlineGridBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PandaBlueAccent
import com.example.ui.theme.PureWhiteBg
import com.example.ui.theme.SlateNavyTopBar
import com.example.ui.theme.SoftGridSurface

private enum class InstanceSortOrder(val label: String) {
    SIZE_DESC("Ordenado por tamaño"),
    NAME_ASC("Ordenado por nombre"),
    SIZE_ASC("Ordenado por tamaño (menor a mayor)"),
}

/**
 * Administrador de instancias (estilo DualSpace): lista SOLO las
 * instancias activas en segundo plano, con filtro por espacio y
 * orden elegible; al detenerlas salen del listado de inmediato.
 */
@Composable
fun InstanceManagerScreen(
    clones: List<CloneInstance>,
    instanceSizes: Map<String, Long>,
    runningInstanceIds: Set<String>,
    space1Name: String,
    space2Name: String,
    onBackClick: () -> Unit,
    onRefreshSizes: () -> Unit,
    onStopInstances: (List<CloneInstance>) -> Unit,
) {
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sortOrder by remember { mutableStateOf(InstanceSortOrder.SIZE_DESC) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    // 0 = Todas, 1/2 = espacio correspondiente.
    var spaceFilter by remember { mutableStateOf(0) }
    // Detenidas en esta visita: fuera del listado aunque el motor
    // tarde en reflejar el cierre.
    var excludedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Al entrar se recalculan activas y tamaños reales.
    LaunchedEffect(Unit) { onRefreshSizes() }

    val visibleClones = remember(
        clones, instanceSizes, runningInstanceIds, excludedIds, spaceFilter, sortOrder,
    ) {
        val active = clones.filter { clone ->
            clone.id in runningInstanceIds &&
                clone.id !in excludedIds &&
                (spaceFilter == 0 || clone.spaceId == spaceFilter)
        }
        when (sortOrder) {
            InstanceSortOrder.SIZE_DESC ->
                active.sortedByDescending { instanceSizes[it.id] ?: 0L }
            InstanceSortOrder.SIZE_ASC ->
                active.sortedBy { instanceSizes[it.id] ?: 0L }
            InstanceSortOrder.NAME_ASC ->
                active.sortedBy { it.customName.lowercase() }
        }
    }
    val visibleIds = remember(visibleClones) { visibleClones.map { it.id }.toSet() }
    LaunchedEffect(visibleIds) {
        selectedIds = selectedIds.intersect(visibleIds)
    }
    val allSelected = visibleClones.isNotEmpty() &&
        selectedIds.containsAll(visibleIds)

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
                ) {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("instance_manager_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Atrás",
                            tint = Color.White,
                        )
                    }
                    Text(
                        text = "Administrador de instancias",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            excludedIds = emptySet()
                            onRefreshSizes()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("instance_manager_refresh_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Actualizar instancias activas",
                            tint = Color.White,
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(color = PureWhiteBg) {
                Button(
                    onClick = {
                        val selected = visibleClones.filter { it.id in selectedIds }
                        excludedIds = excludedIds + selected.map { it.id }
                        selectedIds = emptySet()
                        onStopInstances(selected)
                    },
                    enabled = selectedIds.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .height(56.dp)
                        .testTag("instance_manager_stop_button"),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PandaBlueAccent,
                        contentColor = Color.White,
                        disabledContainerColor = DividerSlate,
                        disabledContentColor = InkSecondary,
                    ),
                ) {
                    Text(
                        text = "DETENER",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(PureWhiteBg),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SoftGridSurface)
                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { sortMenuExpanded = true }
                            .padding(vertical = 8.dp)
                            .testTag("instance_manager_sort_button"),
                    ) {
                        Text(
                            text = sortOrder.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkPrimary,
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Cambiar orden",
                            tint = InkSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                        containerColor = PureWhiteBg,
                    ) {
                        val options = listOf(
                            InstanceSortOrder.SIZE_DESC to "Por tamaño (mayor a menor)",
                            InstanceSortOrder.NAME_ASC to "Por nombre (A-Z)",
                            InstanceSortOrder.SIZE_ASC to "Por tamaño (menor a mayor)",
                        )
                        options.forEach { (order, label) ->
                            DropdownMenuItem(
                                text = { Text(label, color = InkPrimary) },
                                leadingIcon = {
                                    if (order == sortOrder) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = PandaBlueAccent,
                                        )
                                    }
                                },
                                onClick = {
                                    sortOrder = order
                                    sortMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable(enabled = visibleClones.isNotEmpty()) {
                            selectedIds = if (allSelected) emptySet() else visibleIds
                        }
                        .padding(start = 8.dp),
                ) {
                    Text(
                        text = "Seleccionar todo",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkPrimary,
                    )
                    Checkbox(
                        checked = allSelected,
                        onCheckedChange = { checked ->
                            selectedIds = if (checked) visibleIds else emptySet()
                        },
                        enabled = visibleClones.isNotEmpty(),
                        colors = CheckboxDefaults.colors(
                            checkedColor = PandaBlueAccent,
                            uncheckedColor = InkSecondary,
                            checkmarkColor = Color.White,
                        ),
                        modifier = Modifier.testTag("instance_manager_select_all"),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SoftGridSurface)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0 to "Todas", 1 to space1Name, 2 to space2Name)
                    .forEach { (spaceId, label) ->
                        FilterChip(
                            selected = spaceFilter == spaceId,
                            onClick = { spaceFilter = spaceId },
                            label = { Text(label, maxLines = 1) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PandaBlueAccent,
                                selectedLabelColor = Color.White,
                                labelColor = InkPrimary,
                            ),
                            modifier = Modifier.testTag(
                                "instance_manager_filter_$spaceId",
                            ),
                        )
                    }
            }

            if (visibleClones.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No hay instancias activas en segundo plano.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = InkSecondary,
                    )
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(visibleClones, key = { it.id }) { clone ->
                        val selected = clone.id in selectedIds
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (selected) SoftGridSurface else PureWhiteBg,
                                    )
                                    .clickable {
                                        selectedIds = if (selected) {
                                            selectedIds - clone.id
                                        } else {
                                            selectedIds + clone.id
                                        }
                                    }
                                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
                                    .testTag("instance_manager_row_${clone.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppPackageIcon(
                                    packageName = clone.sourcePackageName,
                                    size = 48.dp,
                                    iconStyle = clone.iconStyle,
                                    customIconPath = clone.customIconPath,
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = clone.customName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = InkPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = instanceSizes[clone.id]
                                        ?.let { StorageInspector.formatBytes(it) }
                                        ?: "…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkSecondary,
                                )
                                Checkbox(
                                    checked = selected,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) {
                                            selectedIds + clone.id
                                        } else {
                                            selectedIds - clone.id
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = PandaBlueAccent,
                                        uncheckedColor = InkSecondary,
                                        checkmarkColor = Color.White,
                                    ),
                                )
                            }
                            HorizontalDivider(color = HairlineGridBorder)
                        }
                    }
                }
            }
        }
    }
}
