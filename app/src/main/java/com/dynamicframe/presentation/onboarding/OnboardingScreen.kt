package com.dynamicframe.presentation.onboarding

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dynamicframe.domain.model.PlaybackTheme
import com.dynamicframe.presentation.browser.FolderBrowserDialog
import com.dynamicframe.presentation.browser.StoragePicker
import com.dynamicframe.presentation.device.LocalDeviceProfile
import com.dynamicframe.presentation.permissions.MediaPermissionKind
import com.dynamicframe.presentation.permissions.MediaPermissionState
import com.dynamicframe.presentation.permissions.hasMissingMediaPermissions
import com.dynamicframe.presentation.settings.SettingsSwitchItem
import com.dynamicframe.presentation.settings.SettingsViewModel
import com.dynamicframe.ui.theme.MemoriaPurple
import com.dynamicframe.ui.theme.NostalgiaActionButton
import com.dynamicframe.ui.theme.requestFocusWhenReady
import com.dynamicframe.ui.theme.safeClickable

private const val STEP_COUNT = 3

/**
 * Primer arranque: 1) de dónde salen las fotos, 2) cómo se ven, 3) modo marco.
 * Cada elección se guarda al momento; «Saltar» deja los valores por defecto.
 */
@Composable
fun OnboardingScreen(
    settingsViewModel: SettingsViewModel,
    permissions: MediaPermissionState,
    onFinish: (startPlayback: Boolean) -> Unit,
) {
    val config by settingsViewModel.config.collectAsStateWithLifecycle()
    val device = LocalDeviceProfile.current
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var galleryGranted by remember { mutableStateOf(!hasMissingMediaPermissions(context)) }
    var showFolderBrowser by remember { mutableStateOf(false) }
    val primaryFocus = remember { FocusRequester() }

    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            settingsViewModel.addPhotoFolder(it.toString())
        }
    }

    FolderBrowserDialog(
        visible = showFolderBrowser,
        title = "Carpeta de fotos",
        onDismiss = { showFolderBrowser = false },
        onSelectFolder = { uri ->
            settingsViewModel.addPhotoFolder(uri)
            showFolderBrowser = false
        },
        listRoots = settingsViewModel::storageRoots,
        listSubfolders = settingsViewModel::storageSubfolders,
    )

    BackHandler(enabled = step > 0) { step-- }
    LaunchedEffect(step) { if (device.isTv) primaryFocus.requestFocusWhenReady() }

    fun finish(startPlayback: Boolean) {
        settingsViewModel.completeOnboarding()
        onFinish(startPlayback)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp, vertical = if (device.isTv) 40.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StepIndicator(step)
            when (step) {
                0 -> {
                    StepHeader(
                        "¿De dónde salen tus fotos?",
                        "Puedes cambiarlo y añadir más carpetas después en Ajustes › Contenido.",
                    )
                    ChoiceCard(
                        icon = Icons.Default.PhotoLibrary,
                        title = "Fotos y vídeos del dispositivo",
                        subtitle = if (galleryGranted) "Acceso concedido" else "Pide permiso para leer la galería",
                        selected = galleryGranted && config.photoFolderUris.isEmpty(),
                        modifier = Modifier.focusRequester(primaryFocus),
                        onClick = {
                            permissions.requestFor(
                                MediaPermissionKind.PHOTOS_VIDEOS,
                                onGranted = { galleryGranted = true },
                            )
                        },
                    )
                    ChoiceCard(
                        icon = Icons.Default.CreateNewFolder,
                        title = "Elegir una carpeta",
                        subtitle = when (val n = config.photoFolderUris.size) {
                            0 -> "USB, tarjeta SD o una carpeta concreta"
                            1 -> "1 carpeta elegida · pulsa para añadir otra"
                            else -> "$n carpetas elegidas · pulsa para añadir otra"
                        },
                        selected = config.photoFolderUris.isNotEmpty(),
                        onClick = {
                            if (StoragePicker.shouldUseInAppBrowser(device.isTv, context)) {
                                showFolderBrowser = true
                            } else {
                                folderLauncher.launch(null)
                            }
                        },
                    )
                }

                1 -> {
                    StepHeader("¿Cómo quieres verlas?", "Lo puedes probar y cambiar en Ajustes › Visual en reproducción.")
                    val themes = listOf(
                        PlaybackTheme.PARADISE to ("Paradise" to "Fondo difuminado, reloj y tiempo"),
                        PlaybackTheme.AURORA_GLASS to ("Aurora Glass" to "Marco y controles de cristal"),
                        PlaybackTheme.GALLERY to ("Galería" to "Paspartú blanco, como un cuadro"),
                        PlaybackTheme.AMBIENT to ("Ambiente" to "Foto a pantalla completa, sin marco"),
                    )
                    themes.chunked(2).forEachIndexed { rowIndex, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEachIndexed { colIndex, (theme, labels) ->
                                ChoiceCard(
                                    icon = Icons.Default.AutoAwesome,
                                    title = labels.first,
                                    subtitle = labels.second,
                                    selected = config.playbackTheme == theme,
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (rowIndex == 0 && colIndex == 0) Modifier.focusRequester(primaryFocus)
                                            else Modifier,
                                        ),
                                    onClick = { settingsViewModel.updateConfig(config.copy(playbackTheme = theme)) },
                                )
                            }
                        }
                    }
                    Text("Tiempo por foto", fontWeight = FontWeight.Medium, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(5, 8, 15, 30).forEach { seconds ->
                            ChoiceCard(
                                title = "$seconds s",
                                selected = config.intervalSeconds == seconds,
                                modifier = Modifier.weight(1f),
                                onClick = { settingsViewModel.updateConfig(config.copy(intervalSeconds = seconds)) },
                            )
                        }
                    }
                }

                else -> {
                    StepHeader("Modo marco", "Para dejar la pantalla mostrando fotos todo el día.")
                    Box(Modifier.focusRequester(primaryFocus).focusGroup()) {
                        SettingsSwitchItem(
                            title = "Iniciar en reproducción",
                            icon = Icons.Default.PlayCircle,
                            checked = config.screenSaverMode,
                            note = "Al abrir la app va directo a las fotos a pantalla completa.",
                            onCheckedChange = { settingsViewModel.updateConfig(config.copy(screenSaverMode = it)) },
                        )
                    }
                    if (device.isTv) {
                        SettingsSwitchItem(
                            title = "Abrir al encender la TV",
                            icon = Icons.Default.PowerSettingsNew,
                            checked = config.autoStartOnBoot,
                            note = "Arranca DynamicFrame automáticamente cuando se enciende el dispositivo.",
                            onCheckedChange = { settingsViewModel.updateConfig(config.copy(autoStartOnBoot = it)) },
                        )
                    }
                    SettingsSwitchItem(
                        title = "Modo noche (23:00–07:00)",
                        icon = Icons.Default.Bedtime,
                        checked = config.nightModeEnabled,
                        note = "Oscurece la pantalla y pausa todo por la noche; deja un reloj tenue. El horario se cambia en Ajustes.",
                        onCheckedChange = { settingsViewModel.updateConfig(config.copy(nightModeEnabled = it)) },
                    )
                    SettingsSwitchItem(
                        title = "Pie de foto",
                        icon = Icons.Default.Subtitles,
                        checked = config.showPhotoCaption,
                        note = "Fecha, álbum y «Hace X años» en una esquina.",
                        onCheckedChange = { settingsViewModel.updateConfig(config.copy(showPhotoCaption = it)) },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) {
                    NostalgiaActionButton(text = "Atrás", modifier = Modifier.weight(1f), onClick = { step-- })
                } else {
                    NostalgiaActionButton(text = "Saltar", modifier = Modifier.weight(1f), onClick = { finish(false) })
                }
                NostalgiaActionButton(
                    text = if (step < STEP_COUNT - 1) "Siguiente" else "Empezar",
                    modifier = Modifier.weight(1f),
                    onClick = { if (step < STEP_COUNT - 1) step++ else finish(true) },
                )
            }
        }
    }
}

@Composable
private fun StepIndicator(step: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Bienvenido · Paso ${step + 1} de $STEP_COUNT",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(STEP_COUNT) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (i <= step) MemoriaPurple else MemoriaPurple.copy(alpha = 0.2f)),
                )
            }
        }
    }
}

@Composable
private fun StepHeader(title: String, subtitle: String) {
    val isTv = LocalDeviceProfile.current.isTv
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = if (isTv) 28.sp else 24.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Tarjeta seleccionable: foco = relleno morado; seleccionada = borde morado y marca. */
@Composable
private fun ChoiceCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    val fg = if (focused) Color.White else MaterialTheme.colorScheme.onSurface
    val sub = if (focused) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) MemoriaPurple else MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MemoriaPurple else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .safeClickable(
                interactionSource = source,
                showFocusBorder = false,
                focusScale = false,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(26.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = fg, fontWeight = FontWeight.Medium, fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, color = sub, fontSize = 13.sp)
        }
        if (selected) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = "Seleccionado",
                tint = if (focused) Color.White else MemoriaPurple,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
