package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CloneInstance
import com.example.ui.components.AppPackageIcon
import com.example.ui.components.DashedAddAppsIcon
import com.example.ui.components.GradientSquircleContainer
import com.example.ui.theme.HairlineGridBorder
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PandaAmberAccent
import com.example.ui.theme.PandaBlueAccent
import com.example.ui.theme.PureWhiteBg
import com.example.ui.theme.DividerSlate
import com.example.ui.theme.PandaThemeMode
import com.example.ui.theme.SlateNavyTopBar
import com.example.ui.theme.SoftGridSurface

private sealed interface GridCellItem {
    val key: String
    data class CloneCell(val clone: CloneInstance) : GridCellItem {
        override val key: String = clone.id
    }
    data object AddAppsCell : GridCellItem {
        override val key: String = "__add_apps__"
    }
    data class SpacerCell(val index: Int) : GridCellItem {
        override val key: String = "__spacer_$index"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClonesGridScreen(
    clones: List<CloneInstance>,
    space1Name: String = "PERSONAL",
    space2Name: String = "TRABAJO",
    activeSpaceId: Int = 1,
    themeMode: PandaThemeMode = PandaThemeMode.CLARO,
    onSelectSpace: (Int) -> Unit = {},
    onRenameSpace: (Int, String) -> Unit = { _, _ -> },
    onSelectThemeMode: (PandaThemeMode) -> Unit = {},
    onCloneTap: (CloneInstance) -> Unit,
    onCloneLongPress: (CloneInstance) -> Unit,
    onAddAppsClick: () -> Unit,
    onCleanCacheClick: () -> Unit,
    onOpenNotificationsClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onOpenInstanceManagerClick: () -> Unit = {},
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var themeDialogOpen by remember { mutableStateOf(false) }
    var renamingSpaceId by remember { mutableStateOf<Int?>(null) }
    var renameText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = PureWhiteBg,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Surface(
                color = SlateNavyTopBar,
                shadowElevation = 2.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(68.dp)
                        .padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Image(
                        painter = painterResource(R.drawable.panda_logo_text),
                        contentDescription = "Panda Clone",
                        modifier = Modifier.height(54.dp),
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onCleanCacheClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("topbar_clean_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CleaningServices,
                                contentDescription = stringResource(R.string.cd_clean_cache),
                                tint = Color.White,
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topbar_more_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                    tint = Color.White,
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                containerColor = PureWhiteBg,
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.menu_notifications)) },
                                    leadingIcon = { Icon(Icons.Rounded.Notifications, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenNotificationsClick()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Temas") },
                                    leadingIcon = { Icon(Icons.Rounded.Palette, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        themeDialogOpen = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Administrador de instancias") },
                                    leadingIcon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenInstanceManagerClick()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Ajustes") },
                                    leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenSettingsClick()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(PureWhiteBg),
        ) {
            val columnCount = if (maxWidth >= 600.dp) 4 else 3
            val cells = remember(clones, columnCount) {
                buildList<GridCellItem> {
                    clones.forEach { add(GridCellItem.CloneCell(it)) }
                    add(GridCellItem.AddAppsCell)
                    val rem = size % columnCount
                    if (rem != 0) {
                        repeat(columnCount - rem) { add(GridCellItem.SpacerCell(it)) }
                    }
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                // Espacios separados (renombrables con pulsacion larga)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SoftGridSurface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(1 to space1Name, 2 to space2Name).forEach { (spaceId, name) ->
                        val selected = spaceId == activeSpaceId
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) SlateNavyTopBar else PureWhiteBg)
                                .border(
                                    1.dp,
                                    if (selected) SlateNavyTopBar else DividerSlate,
                                    RoundedCornerShape(12.dp),
                                )
                                .combinedClickable(
                                    onClick = { onSelectSpace(spaceId) },
                                    onLongClick = {
                                        renamingSpaceId = spaceId
                                        renameText = name
                                    },
                                )
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selected) Color.White else InkPrimary,
                                    maxLines = 1,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Renombrar espacio",
                                    tint = if (selected) Color.White else InkSecondary,
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clickable {
                                            renamingSpaceId = spaceId
                                            renameText = name
                                        },
                                )
                            }
                        }
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columnCount),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(cells, key = { it.key }) { item ->
                        val cellModifier = Modifier
                            .fillMaxWidth()
                            .height(168.dp)
                            .drawBehind {
                                val stroke = 1.dp.toPx()
                                drawLine(
                                    color = HairlineGridBorder,
                                    start = Offset(size.width, 0f),
                                    end = Offset(size.width, size.height),
                                    strokeWidth = stroke,
                                )
                                drawLine(
                                    color = HairlineGridBorder,
                                    start = Offset(0f, size.height),
                                    end = Offset(size.width, size.height),
                                    strokeWidth = stroke,
                                )
                            }

                        when (item) {
                            is GridCellItem.CloneCell -> {
                                val clone = item.clone
                                Column(
                                    modifier = cellModifier
                                        .combinedClickable(
                                            onClick = { onCloneTap(clone) },
                                            onLongClick = { onCloneLongPress(clone) },
                                        )
                                        .padding(horizontal = 8.dp, vertical = 14.dp)
                                        .testTag("clone_grid_tile_${clone.clonedPackageName}"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Box {
                                        GradientSquircleContainer(
                                            accentColor = if (clone.isInstalled) {
                                                Color(clone.badgeColorHex)
                                            } else {
                                                PandaAmberAccent
                                            },
                                            size = 64.dp,
                                        ) {
                                            AppPackageIcon(
                                                packageName = clone.sourcePackageName,
                                                size = 48.dp,
                                                iconStyle = clone.iconStyle,
                                                customIconPath = clone.customIconPath,
                                            )
                                        }
                                        if (!clone.badgeText.isNullOrBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 8.dp, y = (-8).dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(Color(0xFFB400FF))
                                                    .border(2.dp, Color.White, RoundedCornerShape(50))
                                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = clone.badgeText,
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                    ),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Text(
                                        text = clone.customName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = InkPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Clip,
                                        softWrap = true,
                                        textAlign = TextAlign.Center,
                                    )

                                    Spacer(modifier = Modifier.height(5.dp))

                                    when {
                                        !clone.isInstalled -> {
                                            Text(
                                                text = "Tocar para instalar",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PandaAmberAccent,
                                                maxLines = 1,
                                            )
                                        }
                                        clone.unreadNotificationsCount > 0 -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(PandaBlueAccent),
                                            )
                                        }
                                        else -> {
                                            Spacer(modifier = Modifier.height(6.dp))
                                        }
                                    }
                                }
                            }

                            GridCellItem.AddAppsCell -> {
                                Column(
                                    modifier = cellModifier
                                        .combinedClickable(
                                            onClick = onAddAppsClick,
                                            onLongClick = onAddAppsClick,
                                        )
                                        .padding(horizontal = 8.dp, vertical = 14.dp)
                                        .testTag("add_apps_grid_tile"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    DashedAddAppsIcon(size = 64.dp)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = stringResource(R.string.action_add_apps),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = InkSecondary,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(modifier = Modifier.height(11.dp))
                                }
                            }

                            is GridCellItem.SpacerCell -> {
                                Box(modifier = cellModifier)
                            }
                        }
                    }
                }

                // Barra inferior sutil con tip de uso (mantener pulsado para editar/datos/eliminar)
                Surface(
                    color = SoftGridSurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (clones.isEmpty()) {
                            "Toca «Añadir Apps» para crear tu primera instancia"
                        } else {
                            "Mantén pulsada una instancia para renombrar, ver almacenamiento o eliminar"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    renamingSpaceId?.let { spaceId ->
        AlertDialog(
            onDismissRequest = { renamingSpaceId = null },
            containerColor = PureWhiteBg,
            title = { Text("Renombrar espacio", color = InkPrimary) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Nombre del espacio") },
                    singleLine = true,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        onRenameSpace(spaceId, renameText)
                        renamingSpaceId = null
                    }
                ) { Text("Guardar") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = { renamingSpaceId = null }
                ) { Text("Cancelar") }
            },
        )
    }

    if (themeDialogOpen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { themeDialogOpen = false },
            title = { Text("Temas") },
            text = {
                Column {
                    PandaThemeMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        themeDialogOpen = false
                                        onSelectThemeMode(mode)
                                    },
                                    onLongClick = {},
                                )
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = if (mode == themeMode) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    InkSecondary
                                },
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = InkPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            if (mode == themeMode) {
                                Text(
                                    text = "✓",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = { themeDialogOpen = false },
                ) { Text("Cerrar") }
            },
            containerColor = PureWhiteBg,
        )
    }
}
