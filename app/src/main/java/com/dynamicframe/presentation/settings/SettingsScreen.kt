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

private enum class FolderTarget { PHOTO, VIDEO, MUSIC }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onBack: () -> Unit,
    embedded: Boolean = false,
    modifier: Modifier = Modifier,
    showPermissionDenied: Boolean = false,
    requestMediaAccess: ((onGranted: () -> Unit) -> Unit)? = null,
    requestMusicAccess: ((onGranted: () -> Unit) -> Unit)? = null,
    onMediaChanged: () -> Unit = {}
) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val debugModeEnabled by viewModel.debugModeEnabled.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val device = LocalDeviceProfile.current
    val context = LocalContext.current

    var folderBrowserTarget by remember { mutableStateOf<FolderTarget?>(null) }
    val useInAppBrowser = StoragePicker.shouldUseInAppBrowser(device.isTv, context)
    val systemPickerAvailable = StoragePicker.isSystemFolderPickerAvailable(context)

    var pendingFolderTarget by remember { mutableStateOf<FolderTarget?>(null) }

    val folderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            context.contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            when (pendingFolderTarget) {
                FolderTarget.PHOTO -> {
                    viewModel.addPhotoFolder(it.toString())
                    onMediaChanged()
                }
                FolderTarget.VIDEO -> {
                    viewModel.addVideoFolder(it.toString())
                    onMediaChanged()
                }
                FolderTarget.MUSIC -> viewModel.addMusicFolder(it.toString())
                null -> Unit
            }
            pendingFolderTarget = null
        }
    }

    val backgroundImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            context.contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            viewModel.updateConfig(
                config.copy(
                    playbackBackgroundType = PlaybackBackgroundType.CUSTOM_IMAGE,
                    playbackBackgroundImageUri = it.toString()
                )
            )
        }
    }

    fun openFolderPicker(target: FolderTarget, requestAccess: ((() -> Unit) -> Unit)? = null) {
        val action = {
            pendingFolderTarget = target
            if (useInAppBrowser) folderBrowserTarget = target
            else folderLauncher.launch(null)
        }
        if (requestAccess != null) requestAccess(action) else action()
    }

    FolderBrowserDialog(
        visible = folderBrowserTarget == FolderTarget.PHOTO,
        title = "Carpeta de fotos",
        onDismiss = { folderBrowserTarget = null },
        onSelectFolder = { uri ->
            viewModel.addPhotoFolder(uri)
            onMediaChanged()
            folderBrowserTarget = null
        },
        listRoots = viewModel::storageRoots,
        listSubfolders = viewModel::storageSubfolders
    )

    FolderBrowserDialog(
        visible = folderBrowserTarget == FolderTarget.VIDEO,
        title = "Carpeta de videos",
        onDismiss = { folderBrowserTarget = null },
        onSelectFolder = { uri ->
            viewModel.addVideoFolder(uri)
            onMediaChanged()
            folderBrowserTarget = null
        },
        listRoots = viewModel::storageRoots,
        listSubfolders = viewModel::storageSubfolders
    )

    FolderBrowserDialog(
        visible = folderBrowserTarget == FolderTarget.MUSIC,
        title = "Carpeta de música",
        onDismiss = { folderBrowserTarget = null },
        onSelectFolder = { uri ->
            viewModel.addMusicFolder(uri)
            folderBrowserTarget = null
        },
        listRoots = viewModel::storageRoots,
        listSubfolders = viewModel::storageSubfolders
    )

    Scaffold(
        modifier = modifier.then(if (embedded) Modifier.fillMaxSize() else Modifier),
        topBar = {
            if (!embedded) {
                TopAppBar(
                    title = { Text("Configuración") },
                    navigationIcon = {
                        Row(
                            modifier = Modifier
                                .safeClickable(onClick = onBack)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Volver")
                            if (device.isTv) {
                                Text("Volver", fontSize = 14.sp)
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        }
    ) { padding ->
        // Estado de expansión por sección (todas abiertas por defecto).
        val sectionExpandedState = remember { mutableStateMapOf<String, Boolean>() }
        fun sectionExpanded(key: String): Boolean = sectionExpandedState[key] ?: true
        fun toggleSection(key: String) {
            sectionExpandedState[key] = !(sectionExpandedState[key] ?: true)
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .then(if (device.isTv) Modifier.focusGroup() else Modifier),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp)
        ) {
            // Cabecera (solo en modo embebido)
            item { Spacer(Modifier.height(4.dp)) }

            if (embedded) {
                item {
                    Text("Ajustes", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 4.dp))
                    Text("Los permisos se solicitan al elegir carpetas o medios.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
                }
            }

            if (showPermissionDenied) {
                item {
                    MediaPermissionDeniedBanner(
                        message = "Activa el acceso a fotos, vídeos o música en los ajustes del sistema para elegir carpetas.",
                        onGrantAccess = requestMediaAccess?.let { req -> { req {} } }
                    )
                }
            }

            // ── FOTOS ─────────────────────────────────────────────────────────
            item {
                PhotosSettingsSection(
                    config = config, albums = albums, viewModel = viewModel, useInAppBrowser = useInAppBrowser,
                    expanded = sectionExpanded("Fotos"), onToggle = { toggleSection("Fotos") },
                    onAddFolder = { openFolderPicker(FolderTarget.PHOTO, requestMediaAccess) },
                    requestMediaAccess = requestMediaAccess, onMediaChanged = onMediaChanged,
                )
            }

            // ── VIDEOS ────────────────────────────────────────────────────────
            item {
                VideosSettingsSection(
                    config = config, viewModel = viewModel, useInAppBrowser = useInAppBrowser,
                    expanded = sectionExpanded("Videos"), onToggle = { toggleSection("Videos") },
                    onAddFolder = { openFolderPicker(FolderTarget.VIDEO, requestMediaAccess) },
                    onMediaChanged = onMediaChanged,
                )
            }

            // ── MÚSICA DE FONDO ───────────────────────────────────────────────
            item {
                MusicSettingsSection(
                    config = config, viewModel = viewModel, useInAppBrowser = useInAppBrowser,
                    expanded = sectionExpanded("Música"), onToggle = { toggleSection("Música") },
                    onAddFolder = { openFolderPicker(FolderTarget.MUSIC, requestMusicAccess) },
                )
            }

            // ── SLIDESHOW ─────────────────────────────────────────────────────
            item {
                SlideshowSettingsSection(
                    config = config, viewModel = viewModel,
                    expanded = sectionExpanded("Slideshow"), onToggle = { toggleSection("Slideshow") },
                    onMediaChanged = onMediaChanged,
                )
            }

            // ── VISUAL EN REPRODUCCIÓN ────────────────────────────────────────
            item {
                VisualSettingsSection(
                    config = config, viewModel = viewModel,
                    expanded = sectionExpanded("Visual"), onToggle = { toggleSection("Visual") },
                    onPickBackgroundImage = { backgroundImageLauncher.launch(arrayOf("image/*")) },
                )
            }

            // ── RELOJ Y FECHA ─────────────────────────────────────────────────
            item {
                ClockSettingsSection(
                    config = config, viewModel = viewModel,
                    expanded = sectionExpanded("Reloj"), onToggle = { toggleSection("Reloj") },
                )
            }

            // ── PANTALLA TV ───────────────────────────────────────────────────
            if (device.isTv) {
                item {
                    TvScreenSettingsSection(
                        config = config, viewModel = viewModel,
                        expanded = sectionExpanded("TV"), onToggle = { toggleSection("TV") },
                    )
                }
            }

            // ── SISTEMA ───────────────────────────────────────────────────────
            item {
                SystemSettingsSection(
                    config = config, viewModel = viewModel, debugModeEnabled = debugModeEnabled,
                    expanded = sectionExpanded("Sistema"), onToggle = { toggleSection("Sistema") },
                )
            }

            // Versión al final — no navigable, solo informativo
            item {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .focusProperties { canFocus = false }
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Info, null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            modifier = Modifier.size(16.dp))
                        Text("Versión", fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                    }
                    AppVersionLabel(showBuildCode = true, fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                }
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}
