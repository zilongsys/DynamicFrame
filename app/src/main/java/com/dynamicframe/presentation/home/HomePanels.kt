package com.dynamicframe.presentation.home

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import com.dynamicframe.domain.model.hasCustomMediaFolders
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dynamicframe.BuildConfig
import com.dynamicframe.domain.model.MediaAlbum
import com.dynamicframe.domain.model.MediaType
import com.dynamicframe.domain.model.SlideshowConfig
import com.dynamicframe.presentation.browser.FolderBrowserDialog
import com.dynamicframe.presentation.security.ParentalGate
import com.dynamicframe.presentation.security.rememberPinGuard
import com.dynamicframe.presentation.browser.StoragePicker
import com.dynamicframe.presentation.permissions.MediaPermissionKind
import com.dynamicframe.presentation.permissions.MediaPermissionDeniedBanner
import com.dynamicframe.presentation.permissions.MediaPermissionState
import com.dynamicframe.presentation.permissions.rememberMediaPermissions
import com.dynamicframe.presentation.settings.SettingsScreen
import com.dynamicframe.presentation.settings.SettingsViewModel
import com.dynamicframe.presentation.settings.SettingsSliderItem
import com.dynamicframe.presentation.settings.SettingsSwitchItem
import com.dynamicframe.presentation.settings.displayName
import com.dynamicframe.presentation.device.HomeSection
import com.dynamicframe.presentation.device.LocalDeviceProfile
import com.dynamicframe.presentation.device.navLabel
import com.dynamicframe.presentation.slideshow.AlbumPillOption
import com.dynamicframe.presentation.common.ConfirmDeleteDialog
import com.dynamicframe.presentation.common.DeleteMediaFailureDialog
import com.dynamicframe.presentation.slideshow.SlideshowViewModel
import com.dynamicframe.ui.components.AppAsyncImage
import com.dynamicframe.ui.theme.NostalgiaAccent
import com.dynamicframe.ui.theme.NostalgiaActionButton
import com.dynamicframe.ui.theme.AppVersionLabel
import com.dynamicframe.ui.theme.NostalgiaCard
import com.dynamicframe.ui.theme.PaperBackground
import com.dynamicframe.ui.theme.PaperInk
import com.dynamicframe.ui.theme.PaperLine
import com.dynamicframe.ui.theme.PaperMuted
import com.dynamicframe.ui.theme.PaperSelected
import com.dynamicframe.ui.theme.PaperSurface
import com.dynamicframe.ui.theme.requestFocusWhenReady
import com.dynamicframe.ui.theme.safeClickable
import com.dynamicframe.ui.theme.tvFocusRequester
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

// Paneles de Home: álbumes, música y ajustes embebidos.

@Composable
internal fun DeviceActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    compact: Boolean = false,
    destructive: Boolean = false
) {
    val device = LocalDeviceProfile.current
    val useTvButton = device.isTv && !compact
    val size = if (compact) 40.dp else device.actionButtonSize
    val borderColor = if (destructive) NostalgiaAccent.copy(alpha = 0.5f) else PaperLine
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    // Foco = relleno morado completo + contenido blanco.
    val iconTint = when {
        focused -> Color.White
        destructive -> NostalgiaAccent
        else -> PaperInk
    }
    val fillBg = when {
        focused -> com.dynamicframe.ui.theme.MemoriaPurple
        destructive -> PaperSelected
        else -> PaperSurface
    }

    if (useTvButton) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(fillBg)
                .then(if (focused) Modifier else Modifier.border(1.dp, borderColor, RoundedCornerShape(50)))
                .safeClickable(
                    interactionSource = interactionSource,
                    showFocusBorder = false,
                    focusScale = false,
                    onClick = onClick
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(22.dp))
            Text(label, color = iconTint, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    } else if (device.isTv) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(fillBg)
                .then(if (focused) Modifier else Modifier.border(1.dp, borderColor, CircleShape))
                .safeClickable(
                    interactionSource = interactionSource,
                    showFocusBorder = false,
                    focusScale = false,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(22.dp))
        }
    } else {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(size)
                .background(if (destructive) PaperSelected else PaperSurface, CircleShape)
                .border(1.dp, borderColor, CircleShape)
        ) {
            Icon(icon, contentDescription = label, tint = iconTint)
        }
    }
}

@Composable
internal fun AlbumsPanel(
    albumPills: List<AlbumPillOption>,
    albums: List<MediaAlbum>,
    selectedAlbumId: String?,
    config: SlideshowConfig,
    showPermissionDenied: Boolean,
    onSelectAlbum: (String?) -> Unit,
    onReload: () -> Unit
) {
    val device = LocalDeviceProfile.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (device.isTv) Modifier.focusGroup() else Modifier)
    ) {
        Text("Álbumes", style = MaterialTheme.typography.titleMedium, color = PaperInk)
        Spacer(Modifier.height(8.dp))
        Text(
            "Elige qué carpeta o álbum mostrar en el slideshow.",
            color = PaperMuted,
            fontSize = 14.sp
        )
        Spacer(Modifier.height(20.dp))

        if (showPermissionDenied) {
            MediaPermissionDeniedBanner(
                message = "Activa el acceso a fotos y vídeos en Ajustes del sistema para ver tus álbumes."
            )
            Spacer(Modifier.height(16.dp))
        }

        if (config.hasCustomMediaFolders()) {
            albumPills.forEach { pill ->
                AlbumSelectRow(
                    label = pill.label,
                    selected = pill.id == selectedAlbumId || (pill.id == null && selectedAlbumId == null),
                    onClick = { onSelectAlbum(pill.id) }
                )
            }
        } else if (albums.isNotEmpty()) {
            albums.forEach { album ->
                AlbumSelectRow(
                    label = "${album.name} (${album.itemCount})",
                    selected = config.selectedAlbumIds.contains(album.id),
                    onClick = {
                        val ids = if (config.selectedAlbumIds.contains(album.id)) emptyList()
                        else listOf(album.id)
                        onSelectAlbum(ids.singleOrNull())
                    }
                )
            }
        } else {
            Text(
                "No hay álbumes. Configura carpetas en Ajustes.",
                color = PaperMuted,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
private fun AlbumSelectRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) PaperSelected else Color.Transparent)
            .safeClickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = PaperInk)
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = PaperInk)
    }
    HorizontalDivider(color = PaperLine)
}

@Composable
internal fun MusicPanel(
    config: SlideshowConfig,
    musicState: com.dynamicframe.domain.model.MusicPlayerState,
    isPlaybackActive: Boolean,
    permissions: MediaPermissionState,
    settingsViewModel: SettingsViewModel,
    onUpdateConfig: (SlideshowConfig) -> Unit,
    onUpdateVolume: (Float) -> Unit,
    onToggleMusic: () -> Unit,
    onSkipTrack: () -> Unit
) {
    val context = LocalContext.current
    val device = LocalDeviceProfile.current
    var showMusicFolderBrowser by remember { mutableStateOf(false) }
    val useInAppBrowser = StoragePicker.shouldUseInAppBrowser(device.isTv, context)

    val musicFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            context.contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            val folders = config.musicFolderUris
            if (!folders.contains(it.toString())) {
                onUpdateConfig(config.copy(musicFolderUris = folders + it.toString()))
            }
        }
    }

    FolderBrowserDialog(
        visible = showMusicFolderBrowser,
        title = "Carpeta de música",
        onDismiss = { showMusicFolderBrowser = false },
        onSelectFolder = { uri ->
            if (!config.musicFolderUris.contains(uri)) {
                onUpdateConfig(config.copy(musicFolderUris = config.musicFolderUris + uri))
            }
            showMusicFolderBrowser = false
        },
        listRoots = settingsViewModel::storageRoots,
        listSubfolders = settingsViewModel::storageSubfolders
    )

    LazyColumn(
        modifier = if (device.isTv) Modifier.focusGroup() else Modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Text("Música", style = MaterialTheme.typography.titleMedium, color = PaperInk)
            Spacer(Modifier.height(16.dp))
        }

        item {
            SettingsSliderItem(
                title = "Volumen",
                value = config.musicVolume,
                valueRange = 0f..1f,
                valueLabel = "${(config.musicVolume * 100).toInt()}%",
                onValueChange = onUpdateVolume
            )
        }

        item {
            Column {
                Text("Fuentes activas (combinables)", color = PaperMuted, fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 4.dp))
                listOf(
                    com.dynamicframe.domain.model.MusicSourceType.DEVICE_LIBRARY,
                    com.dynamicframe.domain.model.MusicSourceType.LOCAL_FOLDER
                ).forEach { type ->
                    SettingsSwitchItem(
                        title = type.displayName(),
                        icon = Icons.Default.LibraryMusic,
                        checked = type in config.musicSourceTypes,
                        onCheckedChange = {
                            val cur = config.musicSourceTypes
                            val newSet = if (type in cur && cur.size > 1) cur - type else cur + type
                            onUpdateConfig(config.copy(musicSourceTypes = newSet))
                        }
                    )
                }
            }
        }

        if (com.dynamicframe.domain.model.MusicSourceType.LOCAL_FOLDER in config.musicSourceTypes) {
            item {
                NostalgiaActionButton(
                    text = if (useInAppBrowser) "Añadir carpeta de música"
                    else "Elegir carpeta de música",
                    icon = Icons.Default.FolderOpen,
                    onClick = {
                        permissions.requestFor(MediaPermissionKind.MUSIC) {
                            if (useInAppBrowser) showMusicFolderBrowser = true
                            else musicFolderLauncher.launch(null)
                        }
                    }
                )
            }
            items(config.musicFolderUris, key = { "music:$it" }) { uri ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PaperSurface)
                        .padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(settingsViewModel.folderLabel(uri), color = PaperInk, maxLines = 1, modifier = Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .safeClickable {
                                onUpdateConfig(config.copy(musicFolderUris = config.musicFolderUris - uri))
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Quitar", tint = PaperMuted)
                        if (device.isTv) {
                            Text("Quitar", color = PaperMuted, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DeviceActionButton(
                    icon = if (isPlaybackActive) Icons.Default.Pause else Icons.Default.PlayArrow,
                    label = if (isPlaybackActive) "Pausar" else "Reproducir",
                    onClick = onToggleMusic
                )
                DeviceActionButton(
                    icon = Icons.Default.SkipNext,
                    label = "Siguiente",
                    onClick = onSkipTrack
                )
            }
        }

        musicState.currentTrack?.let { track ->
            item {
                Text("${track.title} · ${track.artist}", color = PaperMuted, fontSize = 14.sp)
            }
        }
    }
}

@Composable
internal fun SettingsPanel(
    settingsViewModel: SettingsViewModel,
    permissions: MediaPermissionState,
    showPermissionDenied: Boolean,
    onReloadMedia: () -> Unit,
    onCancel: () -> Unit
) {
    ParentalGate(onCancel = onCancel) {
    SettingsScreen(
        viewModel = settingsViewModel,
        onBack = {},
        embedded = true,
        modifier = Modifier.fillMaxSize(),
        showPermissionDenied = showPermissionDenied,
        requestMediaAccess = { onGranted ->
            permissions.requestFor(MediaPermissionKind.PHOTOS_VIDEOS, onGranted)
        },
        requestMusicAccess = { onGranted ->
            permissions.requestFor(MediaPermissionKind.MUSIC, onGranted)
        },
        onMediaChanged = onReloadMedia
    )
    }
}
