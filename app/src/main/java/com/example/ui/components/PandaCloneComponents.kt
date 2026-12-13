package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.R
import com.example.engine.StorageInspector
import com.example.model.AppCompatibilityTier
import com.example.model.CloneIconStyle
import com.example.model.CloneInstance
import com.example.model.CloningProgressState
import com.example.model.InstalledAppInfo
import com.example.ui.theme.CloneBadgePalette
import com.example.ui.theme.DividerSlate
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.PandaAmberAccent
import com.example.ui.theme.PandaBlueAccent
import com.example.ui.theme.PandaCoralAccent
import com.example.ui.theme.PandaCyanAccent
import com.example.ui.theme.PureWhiteBg
import com.example.ui.theme.SoftGridSurface

@Composable
fun AppPackageIcon(
    packageName: String,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconStyle: CloneIconStyle = CloneIconStyle.GRADIENT_RING,
    customIconPath: String? = null,
    pickedPreviewUri: Uri? = null,
) {
    val context = LocalContext.current
    val appBitmap = remember(packageName) {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawableToSmallBitmap(drawable, 144)
        }.getOrNull()
    }
    val customBitmap = remember(customIconPath) {
        if (!customIconPath.isNullOrBlank()) {
            runCatching { BitmapFactory.decodeFile(customIconPath) }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            pickedPreviewUri != null -> {
                Image(
                    painter = rememberAsyncImagePainter(pickedPreviewUri),
                    contentDescription = stringResource(R.string.cd_clone_icon),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            iconStyle == CloneIconStyle.CUSTOM_PHOTO && customBitmap != null -> {
                Image(
                    bitmap = customBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_clone_icon),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            appBitmap != null -> {
                Image(
                    bitmap = appBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_app_icon),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
            else -> {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = stringResource(R.string.cd_app_icon),
                    tint = PandaBlueAccent,
                    modifier = Modifier.size(size * 0.65f),
                )
            }
        }
    }
}

/**
 * Marco cuadrado redondeado con borde degradado multicolor (estilo Parallel Space).
 */
@Composable
fun GradientSquircleContainer(
    accentColor: Color,
    isDashed: Boolean = false,
    size: Dp = 62.dp,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val strokePx = with(density) { 2.3.dp.toPx() }
    val cornerPx = with(density) { 16.dp.toPx() }
    val dashPx = with(density) { 5.dp.toPx() }
    val gapPx = with(density) { 4.dp.toPx() }

    val gradientColors = remember(accentColor) {
        listOf(PandaCyanAccent, PandaAmberAccent, accentColor)
    }

    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val brush = Brush.linearGradient(colors = gradientColors)
            drawRoundRect(
                brush = brush,
                cornerRadius = CornerRadius(cornerPx, cornerPx),
                style = Stroke(
                    width = strokePx,
                    pathEffect = if (isDashed) {
                        PathEffect.dashPathEffect(floatArrayOf(dashPx, gapPx), 0f)
                    } else {
                        null
                    },
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PureWhiteBg),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
fun DashedAddAppsIcon(size: Dp = 62.dp) {
    GradientSquircleContainer(
        accentColor = PandaCoralAccent,
        isDashed = true,
        size = size,
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = stringResource(R.string.cd_add_apps),
            tint = Color(0xFF94A3B8),
            modifier = Modifier.size(28.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloneOptionsSheet(
    clone: CloneInstance,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onPinShortcut: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PureWhiteBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GradientSquircleContainer(
                    accentColor = Color(clone.badgeColorHex),
                    size = 56.dp,
                ) {
                    AppPackageIcon(
                        packageName = clone.sourcePackageName,
                        size = 44.dp,
                        iconStyle = clone.iconStyle,
                        customIconPath = clone.customIconPath,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = clone.customName,
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary,
                    )
                    Text(
                        text = clone.originalAppName,
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Surface(
                color = SoftGridSurface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, DividerSlate),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Storage, contentDescription = null, tint = PandaBlueAccent)
                    Column {
                        val totalText = StorageInspector.formatBytes(clone.storage.totalBytes)
                        Text(
                            text = if (clone.isInstalled) "Almacenamiento: $totalText" else "Pendiente de confirmar instalación",
                            style = MaterialTheme.typography.titleSmall,
                            color = InkPrimary,
                        )
                        if (clone.isInstalled && clone.storage.isExactFromSystemStats) {
                            Text(
                                text = "App ${StorageInspector.formatBytes(clone.storage.appBytes)} • Datos ${StorageInspector.formatBytes(clone.storage.dataBytes)} • Caché ${StorageInspector.formatBytes(clone.storage.cacheBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = DividerSlate)

            SheetActionItem(
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                label = if (clone.isInstalled) "Abrir instancia" else "Instalar instancia",
                tint = PandaBlueAccent,
                testTag = "sheet_open_clone",
                onClick = {
                    onDismiss()
                    onOpen()
                },
            )
            SheetActionItem(
                icon = Icons.Rounded.Edit,
                label = "Renombrar y personalizar icono",
                tint = InkPrimary,
                testTag = "sheet_edit_clone",
                onClick = {
                    onDismiss()
                    onEdit()
                },
            )
            if (clone.isInstalled) {
                SheetActionItem(
                    icon = Icons.Rounded.PushPin,
                    label = "Crear acceso directo en pantalla de inicio",
                    tint = InkPrimary,
                    testTag = "sheet_pin_clone",
                    onClick = {
                        onDismiss()
                        onPinShortcut()
                    },
                )
                SheetActionItem(
                    icon = Icons.Rounded.Info,
                    label = "Administrar datos y permisos del sistema",
                    tint = InkPrimary,
                    testTag = "sheet_info_clone",
                    onClick = {
                        onDismiss()
                        onOpenAppInfo()
                    },
                )
            }
            SheetActionItem(
                icon = Icons.Rounded.DeleteOutline,
                label = "Eliminar instancia",
                tint = PandaCoralAccent,
                testTag = "sheet_delete_clone",
                onClick = {
                    onDismiss()
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun SheetActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloneConfigModalSheet(
    title: String,
    packageName: String,
    originalAppName: String,
    compatibilityTier: AppCompatibilityTier?,
    compatibilityNote: String?,
    initialCustomName: String,
    initialBadgeColorHex: Long,
    initialIconStyle: CloneIconStyle,
    initialCustomIconPath: String?,
    initialNotificationsEnabled: Boolean,
    initialMirrorNotifications: Boolean,
    initialBadgeText: String? = null,
    isEditingExisting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        customName: String,
        badgeColorHex: Long,
        iconStyle: CloneIconStyle,
        pickedUri: Uri?,
        notificationsEnabled: Boolean,
        mirrorNotifications: Boolean,
        badgeText: String?,
    ) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customName by remember(initialCustomName) { mutableStateOf(initialCustomName) }
    var badgeColorHex by remember(initialBadgeColorHex) { mutableLongStateOf(initialBadgeColorHex) }
    var iconStyle by remember(initialIconStyle) { mutableStateOf(initialIconStyle) }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }
    var notificationsEnabled by remember(initialNotificationsEnabled) {
        mutableStateOf(initialNotificationsEnabled)
    }
    var mirrorNotifications by remember(initialMirrorNotifications) {
        mutableStateOf(initialMirrorNotifications)
    }
    var badgeText by remember(initialBadgeText) {
        mutableStateOf(initialBadgeText.orEmpty())
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            pickedImageUri = uri
            iconStyle = CloneIconStyle.CUSTOM_PHOTO
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PureWhiteBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box {
                    GradientSquircleContainer(
                        accentColor = Color(badgeColorHex),
                        size = 58.dp,
                    ) {
                        AppPackageIcon(
                            packageName = packageName,
                            size = 46.dp,
                            iconStyle = iconStyle,
                            customIconPath = initialCustomIconPath,
                            pickedPreviewUri = pickedImageUri,
                        )
                    }
                    if (badgeText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 6.dp, y = (-6).dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFFB400FF))
                                .border(2.dp, Color.White, RoundedCornerShape(50))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = badgeText,
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, color = InkPrimary)
                    Text(
                        text = originalAppName,
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (compatibilityTier == AppCompatibilityTier.SIGNATURE_WARNING && !compatibilityNote.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        text = compatibilityNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it },
                label = { Text("Nombre de la instancia") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clone_name_input"),
            )

            OutlinedTextField(
                value = badgeText,
                onValueChange = { badgeText = it.take(4) },
                label = { Text("Badge personalizado (texto o emoji)") },
                placeholder = { Text("Ej.: 1, ⭐, 🔥, VIP") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clone_badge_input"),
            )

            Text("Color del marco", style = MaterialTheme.typography.titleSmall, color = InkPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CloneBadgePalette.forEach { hex ->
                    val selected = badgeColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) InkPrimary else DividerSlate,
                                shape = CircleShape,
                            )
                            .clickable { badgeColorHex = hex },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = PureWhiteBg,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CloneIconStyle.entries.forEach { style ->
                    FilterChip(
                        selected = iconStyle == style,
                        onClick = {
                            iconStyle = style
                            if (style == CloneIconStyle.CUSTOM_PHOTO && pickedImageUri == null && initialCustomIconPath == null) {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        label = { Text(style.label) },
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pick_custom_icon_button"),
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Elegir icono personalizado")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Notificaciones independientes", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Registra alertas separadas para esta instancia.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
                Switch(
                    checked = notificationsEnabled,
                    onCheckedChange = { notificationsEnabled = it },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Etiqueta Panda en alertas", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Antepone [${customName.ifBlank { originalAppName }}] en el aviso.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary,
                    )
                }
                Switch(
                    checked = mirrorNotifications,
                    onCheckedChange = { mirrorNotifications = it },
                    enabled = notificationsEnabled,
                )
            }

            Button(
                onClick = {
                    onConfirm(
                        customName,
                        badgeColorHex,
                        iconStyle,
                        pickedImageUri,
                        notificationsEnabled,
                        mirrorNotifications,
                        badgeText.trim().ifEmpty { null },
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("confirm_clone_config_button"),
            ) {
                Text(if (isEditingExisting) "Guardar cambios" else "Crear instancia")
            }
        }
    }
}

@Composable
fun CloningProgressDialog(
    state: CloningProgressState,
    onDismiss: () -> Unit,
) {
    if (state is CloningProgressState.Idle) return

    AlertDialog(
        onDismissRequest = {
            if (state is CloningProgressState.Success || state is CloningProgressState.Error) {
                onDismiss()
            }
        },
        containerColor = PureWhiteBg,
        title = {
            Text(
                when (state) {
                    is CloningProgressState.Building -> "Creando instancia independiente"
                    is CloningProgressState.AwaitingUserConfirm -> "Confirmar instalación"
                    is CloningProgressState.Success -> "Instancia lista"
                    is CloningProgressState.Error -> "No se pudo completar"
                    CloningProgressState.Idle -> ""
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (state) {
                    is CloningProgressState.Building -> {
                        Text(state.stepLabel, style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(
                            progress = { state.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is CloningProgressState.AwaitingUserConfirm -> {
                        Text(
                            "Acepta el diálogo de Android para terminar de instalar la instancia.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    is CloningProgressState.Success -> {
                        Text(state.message, style = MaterialTheme.typography.bodyMedium)
                    }
                    is CloningProgressState.Error -> {
                        Text(
                            state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PandaCoralAccent,
                        )
                    }
                    CloningProgressState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            if (state !is CloningProgressState.Building) {
                TextButton(onClick = onDismiss) {
                    Text("Aceptar")
                }
            }
        },
    )
}

@Composable
fun DeleteCloneDialog(
    clone: CloneInstance,
    onDismiss: () -> Unit,
    onDeleteCardOnly: () -> Unit,
    onDeleteAndUninstall: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PureWhiteBg,
        title = { Text("Eliminar '${clone.customName}'") },
        text = {
            Text(
                if (clone.isInstalled) {
                    """¿Deseas eliminar la instancia '${clone.customName}' y liberar ${StorageInspector.formatBytes(clone.storage.totalBytes)}?"""
                } else {
                    "¿Deseas quitar esta instancia del panel de Panda Clone?"
                }
            )
        },
        confirmButton = {
            if (clone.isInstalled) {
                Button(
                    onClick = onDeleteAndUninstall,
                    colors = ButtonDefaults.buttonColors(containerColor = PandaCoralAccent),
                ) {
                    Text("Desinstalar")
                }
            } else {
                Button(
                    onClick = onDeleteCardOnly,
                    colors = ButtonDefaults.buttonColors(containerColor = PandaCoralAccent),
                ) {
                    Text("Eliminar")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss) { Text("Cancelar") }
                if (clone.isInstalled) {
                    TextButton(onClick = onDeleteCardOnly) { Text("Solo quitar tarjeta") }
                }
            }
        },
    )
}

private fun drawableToSmallBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
    }
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp
}
