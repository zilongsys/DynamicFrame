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

// Secciones de reproducción y sistema de Ajustes.

@Composable
internal fun SlideshowSettingsSection(
    config: SlideshowConfig,
    viewModel: SettingsViewModel,
    expanded: Boolean,
    onToggle: () -> Unit,
    onMediaChanged: () -> Unit,
) {
    SettingsSectionCard(
        title = "Slideshow", icon = Icons.Default.Slideshow, accent = SectionColorSlideshow,
        expanded = expanded, onToggle = onToggle
    ) {
        SettingsSliderItem(
            title = "Tiempo por foto",
            value = config.intervalSeconds.toFloat(),
            valueRange = 3f..60f, steps = 56,
            valueLabel = "${config.intervalSeconds}s",
            note = "Segundos que se muestra cada foto antes de pasar a la siguiente.",
            onValueChange = { viewModel.updateInterval(it.toInt()) }
        )
        SettingsDropdownItem(
            title = "Transición",
            icon = Icons.Default.Animation,
            currentValue = config.transition.displayName(),
            options = TransitionType.entries.map { it.displayName() },
            note = config.transition.effectDescription(),
            onSelect = { idx -> viewModel.updateTransition(TransitionType.entries[idx]) }
        )
        SlideshowTransitionPreview(
            transitionType = config.transition,
            durationMs = config.transitionDurationMs,
        )
        SettingsSliderItem(
            title = "Duración de transición",
            value = config.transitionDurationMs.toFloat(),
            valueRange = 800f..2800f, steps = 19,
            valueLabel = "${config.transitionDurationMs} ms",
            note = "Duración del efecto de transición en milisegundos.",
            onValueChange = { viewModel.updateConfig(config.copy(transitionDurationMs = it.toInt())) }
        )
        SettingsDropdownItem(
            title = "Mostrar",
            icon = Icons.Default.Filter,
            currentValue = config.mediaContentFilter.displayName(),
            options = MediaContentFilter.entries.map { it.displayName() },
            note = "Filtra si el slideshow muestra fotos, videos o ambos.",
            onSelect = { idx ->
                viewModel.updateConfig(config.copy(mediaContentFilter = MediaContentFilter.entries[idx]))
                onMediaChanged()
            }
        )
        SettingsSwitchItem(
            title = "Recuerdos de esta semana primero",
            icon = Icons.Default.History,
            checked = config.memoriesFirst,
            note = "Al empezar, muestra antes las fotos tomadas estos días en años anteriores («Hace 5 años»).",
            onCheckedChange = { viewModel.updateConfig(config.copy(memoriesFirst = it)) }
        )
        DayProfilesSettings(
            config = config,
            onConfigChange = { viewModel.updateConfig(it) },
            onMediaChanged = onMediaChanged,
        )
        SettingsSwitchItem(
            title = "Reproducir en bucle",
            icon = Icons.Default.Repeat,
            checked = config.loop,
            note = "Vuelve al inicio cuando se terminen todos los medios.",
            onCheckedChange = viewModel::updateLoop
        )
    }
}

@Composable
internal fun VisualSettingsSection(
    config: SlideshowConfig,
    viewModel: SettingsViewModel,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPickBackgroundImage: () -> Unit,
) {
    SettingsSectionCard(
        title = "Visual en reproducción", icon = Icons.Default.Fullscreen, accent = SectionColorVisual,
        expanded = expanded, onToggle = onToggle,
        intro = "Toca/OK en pantalla completa para pausar. Los controles se ocultan solos."
    ) {
        SettingsDropdownItem(
            title = "Tema de la aplicación",
            icon = Icons.Default.Palette,
            currentValue = config.appTheme.appThemeDisplayName(),
            options = AppTheme.entries.map { it.appThemeDisplayName() },
            note = "Paradise: visualizador con fondo blur, viñetas y capas inmersivas (en construcción). Memoria: apariencia clásica de la app.",
            onSelect = { idx ->
                val theme = AppTheme.entries[idx]
                viewModel.updateConfig(
                    config.copy(
                        appTheme = theme,
                        playbackTheme = if (theme == AppTheme.PARADISE) {
                            PlaybackTheme.PARADISE
                        } else {
                            config.playbackTheme
                        }
                    )
                )
            }
        )
        SettingsDropdownItem(
            title = "Tema de la interfaz",
            icon = Icons.Default.Style,
            currentValue = config.playbackTheme.playbackThemeDisplayName(),
            options = PlaybackTheme.entries.map { it.playbackThemeDisplayName() },
            note = "Paradise: fondo blur que rellena las barras negras + capas inmersivas. Aurora Glass, Ambiente o Galería: estilo de controles (con Paradise activo, el fondo blur sigue aplicándose).",
            onSelect = { idx ->
                val theme = PlaybackTheme.entries[idx]
                viewModel.updateConfig(
                    config.copy(
                        playbackTheme = theme,
                        appTheme = when (theme) {
                            PlaybackTheme.PARADISE -> AppTheme.PARADISE
                            else -> if (config.appTheme == AppTheme.PARADISE) {
                                AppTheme.DEFAULT
                            } else {
                                config.appTheme
                            }
                        }
                    )
                )
            }
        )
        SettingsSwitchItem(
            title = "Marco dorado (estilo cuadro)",
            icon = Icons.Default.FilterFrames,
            checked = config.showPictureFrame,
            note = "Solo en tema Aurora Glass. Marco dorado decorativo alrededor de cada foto.",
            onCheckedChange = { viewModel.updateConfig(config.copy(showPictureFrame = it)) }
        )
        SettingsSliderItem(
            title = "Grosor del marco",
            value = config.playbackPictureFrameScale,
            valueRange = 0.5f..1.5f,
            valueLabel = "${(config.playbackPictureFrameScale * 100).toInt()}%",
            note = "Ajusta el grosor del borde decorativo (marco dorado o paspartú de Galería).",
            onValueChange = { viewModel.updateConfig(config.copy(playbackPictureFrameScale = it)) },
            steps = 9
        )
        SettingsSliderItem(
            title = "Zoom en pantalla completa",
            value = config.playbackContentZoom,
            valueRange = 0.75f..1f,
            valueLabel = "${(config.playbackContentZoom * 100).toInt()}%",
            note = "Zoom aplicado a cada foto o video durante la reproducción.",
            onValueChange = { viewModel.updateConfig(config.copy(playbackContentZoom = it)) },
            steps = 4
        )
        SettingsDropdownItem(
            title = "Fondo letterbox",
            icon = Icons.Default.Wallpaper,
            currentValue = config.playbackBackgroundType.playbackBackgroundDisplayName(),
            options = PlaybackBackgroundType.entries.map { it.playbackBackgroundDisplayName() },
            note = "Rellena el espacio alrededor de fotos y vídeos. «Dinámico» usa los colores predominantes y un blur de la propia imagen. Ignorado con el tema Paradise (capa blur propia).",
            onSelect = { idx ->
                viewModel.updateConfig(config.copy(playbackBackgroundType = PlaybackBackgroundType.entries[idx]))
            }
        )
        PlaybackBackgroundPreviewRow(
            selected = config.playbackBackgroundType,
            onSelect = { viewModel.updateConfig(config.copy(playbackBackgroundType = it)) }
        )
        if (config.playbackBackgroundType == PlaybackBackgroundType.CUSTOM_IMAGE) {
            NostalgiaActionButton(text = "Elegir mi imagen de fondo",
                icon = Icons.Default.Image,
                onClick = { onPickBackgroundImage() })
            if (config.playbackBackgroundImageUri.isNotBlank()) {
                Text("Imagen seleccionada", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
            }
        }
        SettingsSwitchItem(
            title = "Borde zona segura",
            icon = Icons.Default.CropFree,
            checked = config.playbackShowSafeBorder,
            note = "Muestra un borde visual para comprobar que la imagen no queda recortada.",
            onCheckedChange = { viewModel.updateConfig(config.copy(playbackShowSafeBorder = it)) }
        )
        SettingsSwitchItem(
            title = "Solo imagen (inmersivo)",
            icon = Icons.Default.Fullscreen,
            checked = config.playbackImmersiveMode,
            note = "Oculta barras del sistema y reduce overlays; OK/toque muestra controles.",
            onCheckedChange = { viewModel.updateConfig(config.copy(playbackImmersiveMode = it)) }
        )
        SettingsSwitchItem(
            title = "Mostrar reloj al reproducir",
            icon = Icons.Default.Schedule,
            checked = config.playbackShowClock,
            note = "Superpone el reloj encima de las fotos durante el slideshow.",
            onCheckedChange = { viewModel.updateConfig(config.copy(playbackShowClock = it)) }
        )
        SettingsSwitchItem(
            title = "Mostrar controles y música",
            icon = Icons.Default.Tune,
            checked = config.playbackShowOverlay,
            note = "Muestra el título de la canción y los controles de reproducción.",
            onCheckedChange = { viewModel.updateConfig(config.copy(playbackShowOverlay = it)) }
        )
        SettingsSwitchItem(
            title = "Pie de foto",
            icon = Icons.Default.Subtitles,
            checked = config.showPhotoCaption,
            note = "Muestra la fecha de la foto, el álbum y «Hace X años» en una esquina libre.",
            onCheckedChange = { viewModel.updateConfig(config.copy(showPhotoCaption = it)) }
        )
        SettingsSwitchItem(
            title = "Fotos verticales en pareja",
            icon = Icons.Default.ViewColumn,
            checked = config.pairPortraits,
            note = "En pantallas horizontales, dos fotos verticales seguidas se muestran juntas en lugar de una sola con bandas a los lados.",
            onCheckedChange = { viewModel.updateConfig(config.copy(pairPortraits = it)) }
        )
        SettingsSwitchItem(
            title = "Desplazamiento anti burn-in",
            icon = Icons.Default.OpenWith,
            checked = config.antiBurnInShift,
            note = "Mueve la imagen 3 px cada pocos minutos para que el reloj y los controles no marquen pantallas OLED.",
            onCheckedChange = { viewModel.updateConfig(config.copy(antiBurnInShift = it)) }
        )
        SettingsSwitchItem(
            title = "Modo noche",
            icon = Icons.Default.Bedtime,
            checked = config.nightModeEnabled,
            note = "En el horario elegido oscurece la pantalla, pausa fotos, vídeos y música y deja solo un reloj tenue que cambia de sitio.",
            onCheckedChange = { viewModel.updateConfig(config.copy(nightModeEnabled = it)) }
        )
        if (config.nightModeEnabled) {
            SettingsSliderItem(
                title = "Empieza a las",
                value = config.nightStartHour.toFloat(),
                valueRange = 0f..23f,
                valueLabel = "%02d:00".format(config.nightStartHour),
                note = "Hora a la que el marco entra en modo noche.",
                onValueChange = { viewModel.updateConfig(config.copy(nightStartHour = it.roundToHour())) },
                steps = 22
            )
            SettingsSliderItem(
                title = "Termina a las",
                value = config.nightEndHour.toFloat(),
                valueRange = 0f..23f,
                valueLabel = "%02d:00".format(config.nightEndHour),
                note = "Hora a la que vuelven las fotos y la música.",
                onValueChange = { viewModel.updateConfig(config.copy(nightEndHour = it.roundToHour())) },
                steps = 22
            )
            SettingsSliderItem(
                title = "Oscurecimiento nocturno",
                value = config.nightDimLevel,
                valueRange = 0.5f..0.95f,
                valueLabel = "${(config.nightDimLevel * 100).toInt()}%",
                note = "Cuánto se oscurece la pantalla de noche (95 % = casi apagada).",
                onValueChange = { viewModel.updateConfig(config.copy(nightDimLevel = it)) },
                steps = 8
            )
        }
    }
}

@Composable
internal fun ClockSettingsSection(
    config: SlideshowConfig,
    viewModel: SettingsViewModel,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    SettingsSectionCard(
        title = "Reloj y fecha", icon = Icons.Default.AccessTime, accent = SectionColorClock,
        expanded = expanded, onToggle = onToggle
    ) {
        SettingsSwitchItem(
            title = "Mostrar reloj",
            icon = Icons.Default.Schedule,
            checked = config.showClock,
            note = "Muestra el reloj en el panel principal de la app.",
            onCheckedChange = { viewModel.toggleClock(it) }
        )
        if (config.showClock) {
            SettingsSwitchItem(
                title = "Mostrar fecha",
                icon = Icons.Default.CalendarToday,
                checked = config.showDate,
                note = "Añade la fecha junto al reloj.",
                onCheckedChange = { viewModel.updateConfig(config.copy(showDate = it)) }
            )
            SettingsDropdownItem(
                title = "Posición del reloj",
                icon = Icons.Default.MyLocation,
                currentValue = config.clockPosition.displayName(),
                options = ClockPosition.entries.map { it.displayName() },
                note = "Esquina donde aparece el reloj en pantalla.",
                onSelect = { idx -> viewModel.updateConfig(config.copy(clockPosition = ClockPosition.entries[idx])) }
            )
        }
    }
}

@Composable
internal fun TvScreenSettingsSection(
    config: SlideshowConfig,
    viewModel: SettingsViewModel,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    SettingsSectionCard(
        title = "Pantalla TV", icon = Icons.Default.Tv, accent = SectionColorTv,
        expanded = expanded, onToggle = onToggle,
        intro = "El borde de pantalla muestra los límites reales de tu TV para ajustar el recorte."
    ) {
        SettingsSwitchItem(
            title = "Mostrar borde de pantalla",
            icon = Icons.Default.CropFree,
            checked = config.showScreenBorder,
            note = "Activa para ver el límite exacto de la imagen en tu TV.",
            onCheckedChange = { viewModel.updateConfig(config.copy(showScreenBorder = it)) }
        )
        SettingsSliderItem(
            title = "Zoom de interfaz",
            value = config.uiScale,
            valueRange = 0.75f..1.25f,
            valueLabel = "${(config.uiScale * 100).toInt()}%",
            note = "Escala todos los elementos de la interfaz para adaptarlos a tu TV.",
            onValueChange = { viewModel.updateConfig(config.copy(uiScale = it)) },
            steps = 9
        )
    }
}

@Composable
internal fun SystemSettingsSection(
    config: SlideshowConfig,
    viewModel: SettingsViewModel,
    debugModeEnabled: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    SettingsSectionCard(
        title = "Sistema", icon = Icons.Default.Settings, accent = SectionColorSystem,
        expanded = expanded, onToggle = onToggle
    ) {
        SettingsSwitchItem(
            title = "Modo depuración",
            icon = Icons.Default.BugReport,
            checked = debugModeEnabled,
            note = if (debugModeEnabled) "Consola flotante DBG activa. Toca el botón morado para ver el log."
            else "Registra acciones, errores y navegación (útil al reportar fallos).",
            onCheckedChange = { viewModel.updateDebugMode(it) }
        )
        SettingsSwitchItem(
            title = "Iniciar automáticamente al arrancar",
            icon = Icons.Default.PowerSettingsNew,
            checked = config.autoStartOnBoot,
            note = "Arranca el slideshow automáticamente al encender el dispositivo (TV).",
            onCheckedChange = { viewModel.updateConfig(config.copy(autoStartOnBoot = it)) }
        )
        SettingsSwitchItem(
            title = "Iniciar en reproducción",
            icon = Icons.Default.PlayCircle,
            checked = config.screenSaverMode,
            note = "Al abrir la app va directo a pantalla completa (modo marco / screensaver).",
            onCheckedChange = { viewModel.updateConfig(config.copy(screenSaverMode = it)) }
        )
        ParentalPinSettingsItem()
        AppUpdateSettingsItem()
    }
}

private fun Float.roundToHour(): Int = kotlin.math.round(this).toInt().coerceIn(0, 23)
