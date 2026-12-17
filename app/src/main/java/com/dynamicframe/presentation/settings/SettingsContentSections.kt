package com.dynamicframe.presentation.settings

import com.dynamicframe.presentation.pairing.ReceiveFromPhoneSettingsItem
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

// Secciones de contenido de Ajustes: fotos, vídeos y música.

@Composable
internal fun PhotosSettingsSection(
    config: SlideshowConfig,
    albums: List<MediaAlbum>,
    viewModel: SettingsViewModel,
    useInAppBrowser: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAddFolder: () -> Unit,
    requestMediaAccess: ((onGranted: () -> Unit) -> Unit)?,
    onMediaChanged: () -> Unit,
) {
    val device = LocalDeviceProfile.current
    SettingsSectionCard(
        title = "Fotos", icon = Icons.Default.Photo, accent = SectionColorPhotos,
        expanded = expanded, onToggle = onToggle,
        intro = "Elige las carpetas con tus fotos. Deja vacío para usar la galería del dispositivo."
    ) {
        NostalgiaActionButton(
            text = if (useInAppBrowser) "Añadir carpeta de fotos" else "Elegir carpeta de fotos",
            icon = Icons.Default.Photo,
            onClick = { onAddFolder() }
        )
        ReceiveFromPhoneSettingsItem()
        config.photoFolderUris.forEach { uri ->
            FolderChip(
                label = viewModel.folderLabel(uri), uri = uri,
                enabled = uri !in config.disabledPhotoFolderUris,
                onToggleEnabled = { viewModel.togglePhotoFolderEnabled(uri); onMediaChanged() },
                onRemove = { viewModel.removePhotoFolder(uri); onMediaChanged() }
            )
        }
        // Atenuado: opción de respaldo cuando no hay carpetas propias
        Box(modifier = Modifier.alpha(0.55f)) {
            NostalgiaActionButton(
                text = if (device.isTv) "Usar galería del dispositivo" else "Galería del dispositivo",
                icon = Icons.Default.Collections,
                onClick = {
                    val grant = { onMediaChanged() }
                    if (requestMediaAccess != null) requestMediaAccess(grant) else grant()
                }
            )
        }
        if (albums.isNotEmpty() && !config.hasCustomMediaFolders()) {
            Spacer(Modifier.height(4.dp))
            Text("Álbumes seleccionados", fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 4.dp))
            Text("Vacío = todos los medios", fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
            if (device.isTv) {
                albums.forEach { album ->
                    val selected = config.selectedAlbumIds.contains(album.id)
                    SettingsAlbumSelectRow(
                        label = "${album.name} (${album.itemCount})",
                        selected = selected,
                        onClick = {
                            val newIds = if (selected) config.selectedAlbumIds - album.id
                            else config.selectedAlbumIds + album.id
                            viewModel.updateSelectedAlbums(newIds)
                        }
                    )
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(albums) { album ->
                        val selected = config.selectedAlbumIds.contains(album.id)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val newIds = if (selected) config.selectedAlbumIds - album.id
                                else config.selectedAlbumIds + album.id
                                viewModel.updateSelectedAlbums(newIds)
                            },
                            label = { Text("${album.name} (${album.itemCount})") },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp)) }
                            } else null
                        )
                    }
                }
            }
        }
        SettingsSwitchItem(
            title = "Fotos aleatorias",
            icon = ShuffleIcon,
            checked = config.photoShuffle,
            note = "Reproduce las fotos en orden aleatorio.",
            onCheckedChange = viewModel::updatePhotoShuffle
        )
    }
}

@Composable
internal fun VideosSettingsSection(
    config: SlideshowConfig,
    viewModel: SettingsViewModel,
    useInAppBrowser: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAddFolder: () -> Unit,
    onMediaChanged: () -> Unit,
) {
    SettingsSectionCard(
        title = "Videos", icon = Icons.Default.Videocam, accent = SectionColorVideos,
        expanded = expanded, onToggle = onToggle,
        intro = "Elige las carpetas con tus videos y configura su reproducción."
    ) {
        NostalgiaActionButton(
            text = if (useInAppBrowser) "Añadir carpeta de videos" else "Elegir carpeta de videos",
            icon = Icons.Default.Movie,
            onClick = { onAddFolder() }
        )
        config.videoFolderUris.forEach { uri ->
            FolderChip(
                label = viewModel.folderLabel(uri), uri = uri,
                enabled = uri !in config.disabledVideoFolderUris,
                onToggleEnabled = { viewModel.toggleVideoFolderEnabled(uri); onMediaChanged() },
                onRemove = { viewModel.removeVideoFolder(uri); onMediaChanged() }
            )
        }
        SettingsSwitchItem(
            title = "Videos aleatorios",
            icon = ShuffleIcon,
            checked = config.videoShuffle,
            note = "Reproduce los videos en orden aleatorio.",
            onCheckedChange = viewModel::updateVideoShuffle
        )
        SettingsSwitchItem(
            title = "Silenciar audio de videos",
            icon = Icons.Default.VolumeOff,
            checked = config.muteVideoAudio,
            note = "Silencia el audio original de los videos del slideshow.",
            onCheckedChange = { viewModel.updateConfig(config.copy(muteVideoAudio = it)) }
        )
        if (!config.muteVideoAudio) {
            SettingsSliderItem(
                title = "Volumen de video",
                value = config.mediaVolume,
                valueRange = 0f..1f,
                valueLabel = "${(config.mediaVolume * 100).toInt()}%",
                note = "Volumen del audio de los videos. Se sincroniza con el control de la reproducción.",
                onValueChange = { viewModel.updateMediaVolume(it) }
            )
        }
        SettingsSwitchItem(
            title = "Reproducir video completo",
            icon = Icons.Default.Fullscreen,
            checked = config.videoPlayFull,
            note = "Espera a que el video termine antes de pasar al siguiente medio.",
            onCheckedChange = { viewModel.updateConfig(config.copy(videoPlayFull = it)) }
        )
        if (config.playbackBackgroundType == PlaybackBackgroundType.DYNAMIC ||
            config.isParadiseActive()
        ) {
            SettingsDropdownItem(
                title = "Fondo en vídeos",
                icon = Icons.Default.Wallpaper,
                currentValue = config.videoDynamicBackdropMode.displayName(),
                options = VideoDynamicBackdropMode.entries.map { it.displayName() },
                note = "Fijo: miniatura difuminada (como las fotos). Animado: el fondo sigue el vídeo. Fijo evita conflictos de audio y consume menos recursos.",
                onSelect = { idx ->
                    viewModel.updateConfig(
                        config.copy(videoDynamicBackdropMode = VideoDynamicBackdropMode.entries[idx]),
                    )
                },
            )
        }
    }
}

@Composable
internal fun MusicSettingsSection(
    config: SlideshowConfig,
    viewModel: SettingsViewModel,
    useInAppBrowser: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onAddFolder: () -> Unit,
) {
    SettingsSectionCard(
        title = "Música de fondo", icon = Icons.Default.MusicNote, accent = SectionColorMusic,
        expanded = expanded, onToggle = onToggle
    ) {
        Text("Fuentes activas", fontWeight = FontWeight.Medium, fontSize = 14.sp,
            modifier = Modifier.padding(bottom = 4.dp))
        Text("Puedes combinar varias fuentes a la vez.",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            modifier = Modifier.padding(bottom = 8.dp))
        // Toggle por tipo de fuente (las implementadas)
        listOf(MusicSourceType.DEVICE_LIBRARY, MusicSourceType.LOCAL_FOLDER).forEach { type ->
            SettingsSwitchItem(
                title = type.displayName(),
                icon = Icons.Default.LibraryMusic,
                checked = type in config.musicSourceTypes,
                note = when (type) {
                    MusicSourceType.DEVICE_LIBRARY ->
                        "Usa la biblioteca de audio del dispositivo (MediaStore)."
                    MusicSourceType.LOCAL_FOLDER ->
                        "Reproduce música solo de las carpetas que añadas abajo."
                    else -> ""
                },
                onCheckedChange = { viewModel.toggleMusicSource(type) }
            )
        }
        // Placeholders futuras fuentes (deshabilitados/atenuados)
        listOf(MusicSourceType.THEME, MusicSourceType.SPOTIFY, MusicSourceType.YOUTUBE).forEach { type ->
            SettingsSwitchItem(
                title = "${type.displayName()} (próximamente)",
                icon = Icons.Default.LibraryMusic,
                checked = false,
                note = "No disponible aún; no afecta a la reproducción.",
                enabled = false,
                onCheckedChange = { }
            )
        }
        SettingsSliderItem(
            title = "Volumen de música",
            value = config.musicVolume,
            valueRange = 0f..1f,
            valueLabel = "${(config.musicVolume * 100).toInt()}%",
            note = "Volumen general de la música de fondo.",
            onValueChange = { viewModel.updateMusicVolume(it) }
        )
        SettingsSwitchItem(
            title = "Música aleatoria",
            icon = ShuffleIcon,
            checked = config.musicShuffle,
            note = "Reproduce las canciones en orden aleatorio.",
            onCheckedChange = viewModel::updateMusicShuffle
        )
        if (MusicSourceType.LOCAL_FOLDER in config.musicSourceTypes) {
            NostalgiaActionButton(
                text = if (useInAppBrowser) "Añadir carpeta de música" else "Elegir carpeta de música",
                icon = Icons.Default.FolderOpen,
                onClick = { onAddFolder() }
            )
            config.musicFolderUris.forEach { uri ->
                FolderChip(
                    label = viewModel.folderLabel(uri), uri = uri,
                    enabled = uri !in config.disabledMusicFolderUris,
                    onToggleEnabled = { viewModel.toggleMusicFolderEnabled(uri) },
                    onRemove = { viewModel.removeMusicFolder(uri) }
                )
            }
        }
        SettingsDropdownItem(
            title = "Música durante video",
            icon = Icons.Default.VolumeDown,
            currentValue = config.videoMusicBehavior.displayName(),
            options = VideoMusicBehavior.entries.map { it.displayName() },
            note = "Qué hace la música de fondo mientras se reproduce un video.",
            onSelect = { idx ->
                viewModel.updateConfig(config.copy(videoMusicBehavior = VideoMusicBehavior.entries[idx]))
            }
        )
        if (config.videoMusicBehavior == VideoMusicBehavior.DUCK) {
            SettingsSliderItem(
                title = "Volumen durante video",
                value = config.duckedMusicVolume,
                valueRange = 0f..0.5f,
                valueLabel = "${(config.duckedMusicVolume * 100).toInt()}%",
                note = "Volumen reducido de la música mientras el video está activo.",
                onValueChange = { viewModel.updateConfig(config.copy(duckedMusicVolume = it)) }
            )
        }
    }
}
