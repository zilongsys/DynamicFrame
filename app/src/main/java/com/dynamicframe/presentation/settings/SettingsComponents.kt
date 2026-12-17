package com.dynamicframe.presentation.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dynamicframe.presentation.device.LocalDeviceProfile
import com.dynamicframe.ui.theme.safeClickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dynamicframe.presentation.common.TvPickerChip
import com.dynamicframe.presentation.common.TvPickerChipStyle
import com.dynamicframe.domain.model.*
import com.dynamicframe.presentation.browser.FolderBrowserDialog
import com.dynamicframe.presentation.browser.StoragePicker
import com.dynamicframe.presentation.permissions.MediaPermissionDeniedBanner
import com.dynamicframe.presentation.security.ParentalPinSettingsItem
import com.dynamicframe.presentation.update.AppUpdateSettingsItem
import com.dynamicframe.ui.theme.NostalgiaActionButton
import com.dynamicframe.ui.theme.TvStepperChip
import com.dynamicframe.ui.theme.PlaybackLetterboxBackground
import com.dynamicframe.ui.theme.displayName as playbackBackgroundDisplayName
import com.dynamicframe.ui.theme.AppVersionLabel
import com.dynamicframe.ui.theme.MemoriaLine
import com.dynamicframe.ui.theme.MemoriaPurple
import com.dynamicframe.ui.theme.ShuffleIcon

// Componentes compartidos de la pantalla de Ajustes (tarjetas de sección, interruptores, deslizadores…).

// ── Componentes reutilizables ─────────────────────────────────────────────────

// Colores de acento por sección — ayudan a saber visualmente en qué sección estás.
val SectionColorPhotos = Color(0xFF2E7BE6)
val SectionColorVideos = Color(0xFFE8612C)
val SectionColorMusic = Color(0xFF2BA84A)
val SectionColorSlideshow = Color(0xFF7C4DFF)
val SectionColorVisual = Color(0xFF0E9AA7)
val SectionColorClock = Color(0xFFE0A106)
val SectionColorTv = Color(0xFF5C6BC0)
val SectionColorSystem = Color(0xFF6B7280)

/**
 * Tarjeta de sección de Ajustes: cabecera con acento + contenido envuelto en un
 * contenedor con fondo del color de la sección. La cabecera es pulsable para
 * colapsar/expandir todas las opciones de esa configuración.
 */
@Composable
fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    intro: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.07f))
            .border(1.dp, accent.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(accent.copy(alpha = 0.14f))
                .safeClickable(onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box(
                Modifier
                    .width(4.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            Text(
                title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = accent,
                modifier = Modifier.weight(1f)
            )
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Contraer" else "Expandir",
                tint = accent
            )
        }
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (intro != null) {
                    Text(
                        intro,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        fontSize = 12.sp
                    )
                }
                content()
            }
        }
    }
}

@Composable
fun SettingsSectionHeader(
    title: String,
    icon: ImageVector,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Icon(icon, contentDescription = null, tint = accent)
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
    HorizontalDivider(
        color = accent.copy(alpha = 0.35f),
        modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
    )
}

@Composable
fun SettingsSwitchItem(
    title: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    note: String = "",
    enabled: Boolean = true
) {
    val device = LocalDeviceProfile.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val contentAlpha = if (enabled) 1f else 0.4f
    Column(modifier = Modifier.fillMaxWidth().alpha(contentAlpha)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (enabled) Modifier.safeClickable(interactionSource = source) { onCheckedChange(!checked) }
                    else Modifier
                )
                .padding(vertical = if (device.isTv) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.size(if (device.isTv) 26.dp else 22.dp)
                )
                Text(text = title, fontSize = if (device.isTv) 16.sp else 14.sp)
            }
            if (device.isTv) {
                Icon(
                    imageVector = if (checked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                    contentDescription = if (checked) "Activado" else "Desactivado",
                    tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    modifier = Modifier.size(26.dp)
                )
            } else {
                Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
            }
        }
        if (note.isNotBlank() && (!device.isTv || focused)) {
            Text(
                text = note,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(start = 38.dp, bottom = 4.dp, end = 8.dp)
            )
        }
    }
}

@Composable
fun SettingsSliderItem(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit,
    steps: Int = 0,
    note: String = ""
) {
    val device = LocalDeviceProfile.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = title)
            Text(text = valueLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
        }
        if (device.isTv) {
            val step = if (steps > 0) (valueRange.endInclusive - valueRange.start) / (steps + 1)
            else (valueRange.endInclusive - valueRange.start) / 10f
            // focusGroup permite que el D-pad entre en este Row y navegue entre los dos botones
            Row(
                modifier = Modifier.focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TvStepperChip(icon = Icons.Default.Remove, desc = "Reducir",
                    onClick = { onValueChange((value - step).coerceIn(valueRange.start, valueRange.endInclusive)) })
                Text(valueLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium,
                    modifier = Modifier.widthIn(min = 56.dp))
                TvStepperChip(icon = Icons.Default.Add, desc = "Aumentar",
                    onClick = { onValueChange((value + step).coerceIn(valueRange.start, valueRange.endInclusive)) })
            }
        } else {
            Slider(value = value, onValueChange = onValueChange, valueRange = valueRange,
                steps = steps, modifier = Modifier.fillMaxWidth())
        }
        if (note.isNotBlank()) {
            Text(text = note, fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp))
        }
    }
}

@Composable
fun SettingsDropdownItem(
    title: String,
    icon: ImageVector,
    currentValue: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    note: String = ""
) {
    var expanded by remember { mutableStateOf(false) }
    val device = LocalDeviceProfile.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (device.isTv) {
            TvPickerChip(
                title = title,
                icon = icon,
                displayValue = currentValue,
                currentValue = currentValue,
                options = options,
                onSelect = onSelect,
                modifier = Modifier.fillMaxWidth(),
                style = TvPickerChipStyle.Full
            )
        } else {
            Box {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .safeClickable { expanded = true }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(icon, contentDescription = title,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            modifier = Modifier.size(22.dp))
                        Text(text = title, fontSize = 14.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = currentValue, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp)
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                    }
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEachIndexed { index, option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = { onSelect(index); expanded = false })
                    }
                }
            }
        }
        if (note.isNotBlank()) {
            Text(text = note, fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(start = if (device.isTv) 0.dp else 34.dp, bottom = 4.dp, end = 8.dp))
        }
    }
}

@Composable
fun FolderChip(
    label: String,
    uri: String = "",
    enabled: Boolean = true,
    onToggleEnabled: (() -> Unit)? = null,
    onRemove: () -> Unit
) {
    val device = LocalDeviceProfile.current
    val displayPath = remember(uri) { uriToDisplayPath(uri) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .then(if (device.isTv) Modifier.focusGroup() else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // ── Información de la carpeta ──────────────────────────────────────
        Column(
            Modifier
                .weight(1f)
                .padding(end = 8.dp)
                .alpha(if (enabled) 1f else 0.45f)
        ) {
            Text(text = label, fontSize = if (device.isTv) 15.sp else 14.sp, maxLines = 1)
            if (displayPath.isNotBlank() && displayPath != label) {
                Text(
                    text = displayPath,
                    fontSize = if (device.isTv) 11.sp else 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        }

        // ── Toggle activar/desactivar ───────────────────────────────────────
        if (onToggleEnabled != null) {
            Box(
                modifier = Modifier
                    .size(if (device.isTv) 44.dp else 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                    )
                    .safeClickable(onClick = onToggleEnabled),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (enabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = if (enabled) "Desactivar" else "Activar",
                    tint = if (enabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    modifier = Modifier.size(if (device.isTv) 22.dp else 18.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
        }

        // ── Botón eliminar (suelto, independiente) ─────────────────────────
        Box(
            modifier = Modifier
                .size(if (device.isTv) 44.dp else 36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f))
                .safeClickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Quitar carpeta",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(if (device.isTv) 22.dp else 18.dp)
            )
        }
    }
}

private fun uriToDisplayPath(uri: String): String {
    if (uri.isBlank()) return ""
    return try {
        val decoded = java.net.URLDecoder.decode(uri, "UTF-8")
        when {
            decoded.startsWith("file://") -> decoded.removePrefix("file://")
            decoded.startsWith("content://") -> {
                // Extrae la ruta legible de content URIs del tipo
                // content://com.android.externalstorage.documents/tree/...
                val afterTree = decoded.substringAfter("tree/", "")
                    .substringAfter("document/", decoded)
                if (afterTree.isNotBlank()) {
                    java.net.URLDecoder.decode(afterTree, "UTF-8")
                        .replace(":", "/")
                } else decoded
            }
            else -> decoded
        }
    } catch (e: Exception) {
        uri
    }
}

@Composable
fun SettingsAlbumSelectRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .safeClickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 15.sp)
        Icon(
            imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = if (selected) "Seleccionado" else "No seleccionado",
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun SettingsTextFieldItem(
    title: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit
) {
    val device = LocalDeviceProfile.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(text = title, modifier = Modifier.padding(bottom = 4.dp))
        if (device.isTv) {
            Text(
                text = value.ifBlank { placeholder },
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (value.isBlank()) 0.45f else 0.85f),
                fontSize = 14.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )
            Text(
                text = "Edición de URL: disponible en móvil.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
            )
        } else {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(placeholder) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
    }
}

@Composable
internal fun PlaybackBackgroundPreviewRow(
    selected: PlaybackBackgroundType,
    onSelect: (PlaybackBackgroundType) -> Unit
) {
    val demos = listOf(
        PlaybackBackgroundType.DYNAMIC to "Dinámico",
        PlaybackBackgroundType.DEMO_LAVENDER to "Lavanda",
        PlaybackBackgroundType.DEMO_SUNSET to "Atardecer",
        PlaybackBackgroundType.DEMO_MIDNIGHT to "Noche",
        PlaybackBackgroundType.BLACK to "Negro"
    )
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(
            "Vista previa",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            modifier = Modifier.padding(bottom = 8.dp)
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(demos) { (type, label) ->
                val isSelected = selected == type
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(width = 80.dp, height = 52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MemoriaPurple else MemoriaLine,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .safeClickable { onSelect(type) }
                    ) {
                        PlaybackLetterboxBackground(
                            type = type,
                            customImageUri = "",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
            item {
                val isSelected = selected == PlaybackBackgroundType.CUSTOM_IMAGE
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(width = 80.dp, height = 52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MemoriaPurple else MemoriaLine,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .safeClickable { onSelect(PlaybackBackgroundType.CUSTOM_IMAGE) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Image, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Mía", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        }
    }
}

/** Slider de horas (0..23) → hora entera. */
