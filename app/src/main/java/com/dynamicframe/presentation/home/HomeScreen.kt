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

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun HomeScreen(
    isTV: Boolean,
    onOpenFullscreen: () -> Unit,
    slideshowViewModel: SlideshowViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    mediaPermissionDenied: Boolean = false,
    permissions: MediaPermissionState? = null
) {
    var destination by remember { mutableStateOf<MemoriaDestination>(MemoriaDestination.AlbumActive) }

    val device = LocalDeviceProfile.current
    val sidebarSelectedFocus = remember { FocusRequester() }
    // Foco del contenido: al pulsar DERECHA en el menú entra aquí y el focusGroup
    // del contenido reenvía al primer elemento focable de la sección.
    val contentFocus = remember { FocusRequester() }

    val slideshowState by slideshowViewModel.slideshowState.collectAsStateWithLifecycle()
    val config by slideshowViewModel.slideshowConfig.collectAsStateWithLifecycle()
    val musicState by slideshowViewModel.musicState.collectAsStateWithLifecycle()
    val albumPills by slideshowViewModel.albumPills.collectAsStateWithLifecycle()
    val selectedAlbumId by slideshowViewModel.selectedAlbumId.collectAsStateWithLifecycle()
    val settingsConfig by settingsViewModel.config.collectAsStateWithLifecycle()
    val albums by settingsViewModel.albums.collectAsStateWithLifecycle()

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pendingDeleteItem by remember { mutableStateOf<com.dynamicframe.domain.model.MediaItem?>(null) }
    val deleteFailure by slideshowViewModel.deleteFailure.collectAsStateWithLifecycle()
    val deleteConsentIntentSender by slideshowViewModel.deleteConsentIntentSender.collectAsStateWithLifecycle()

    val deleteConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        slideshowViewModel.onDeleteConsentResult(result.resultCode == android.app.Activity.RESULT_OK)
    }

    LaunchedEffect(deleteConsentIntentSender) {
        val sender = deleteConsentIntentSender ?: return@LaunchedEffect
        deleteConsentLauncher.launch(
            androidx.activity.result.IntentSenderRequest.Builder(sender).build(),
        )
        slideshowViewModel.clearDeleteConsentIntent()
    }

    val toastMessage by slideshowViewModel.toastMessage.collectAsStateWithLifecycle()

    val localPermissions = rememberMediaPermissions()
    val activePermissions = permissions ?: localPermissions

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            slideshowViewModel.clearToast()
        }
    }

    DeleteMediaFailureDialog(
        failure = deleteFailure,
        onDismiss = { slideshowViewModel.clearDeleteFailure() },
        onOpenContentSettings = { destination = MemoriaDestination.Settings },
    )

    val deleteGuard = rememberPinGuard("Confirma el borrado con el PIN")
    ConfirmDeleteDialog(
        visible = showDeleteConfirm,
        title = "¿Borrar esta foto o vídeo?",
        message = "Se eliminará del dispositivo. Esta acción no se puede deshacer.",
        thumbnailUri = pendingDeleteItem?.thumbnailUri ?: pendingDeleteItem?.uri,
        itemName = pendingDeleteItem?.name.orEmpty(),
        mediaType = pendingDeleteItem?.type,
        onConfirm = {
            deleteGuard.runProtected {
                pendingDeleteItem?.let { slideshowViewModel.confirmDelete(it) }
                pendingDeleteItem = null
                showDeleteConfirm = false
            }
        },
        onDismiss = {
            slideshowViewModel.cancelDelete()
            pendingDeleteItem = null
            showDeleteConfirm = false
        },
    )

    val albumLabel = albumPills.find { it.id == selectedAlbumId }?.label
        ?: albumPills.firstOrNull()?.label
        ?: "Álbum activo"

    val mainContent: @Composable () -> Unit = {
        when (val dest = destination) {
            MemoriaDestination.AlbumActive -> MemoriaDashboard(
                slideshowState = slideshowState,
                config = settingsConfig,
                musicState = musicState,
                albumLabel = albumLabel,
                showPermissionDenied = mediaPermissionDenied,
                onGrantAccess = { activePermissions.requestFor(MediaPermissionKind.PHOTOS_VIDEOS) },
                onOpenFullscreen = onOpenFullscreen,
                onIntervalChange = settingsViewModel::updateInterval,
                onTransitionChange = settingsViewModel::updateTransition,
                onPhotoShuffleChange = settingsViewModel::updatePhotoShuffle,
                onVideoShuffleChange = settingsViewModel::updateVideoShuffle,
                onMusicShuffleChange = settingsViewModel::updateMusicShuffle,
                onLoopChange = settingsViewModel::updateLoop,
                onVolumeChange = settingsViewModel::updateMusicVolume,
                onShowDateChange = settingsViewModel::updateShowDate
            )

            MemoriaDestination.Albums -> AlbumsPanel(
                albumPills = albumPills,
                albums = albums,
                selectedAlbumId = selectedAlbumId,
                config = settingsConfig,
                showPermissionDenied = mediaPermissionDenied,
                onSelectAlbum = slideshowViewModel::selectAlbum,
                onReload = slideshowViewModel::reloadMedia
            )

            MemoriaDestination.Music -> MusicPanel(
                config = settingsConfig,
                musicState = musicState,
                isPlaybackActive = musicState.isPlaying,
                permissions = activePermissions,
                settingsViewModel = settingsViewModel,
                onUpdateConfig = settingsViewModel::updateConfig,
                onUpdateVolume = settingsViewModel::updateMusicVolume,
                onToggleMusic = slideshowViewModel::toggleMusicPlayback,
                onSkipTrack = slideshowViewModel::skipNextTrack
            )

            MemoriaDestination.Settings -> SettingsPanel(
                settingsViewModel = settingsViewModel,
                permissions = activePermissions,
                showPermissionDenied = mediaPermissionDenied,
                onReloadMedia = slideshowViewModel::reloadMedia,
                onCancel = { destination = MemoriaDestination.AlbumActive }
            )

            MemoriaDestination.FeatureCatalog -> FeatureCatalogPanel()

            is MemoriaDestination.Roadmap -> ComingSoonPanel(dest.feature)
        }
    }

    if (device.useSidebarNav) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = com.dynamicframe.ui.theme.MemoriaBg
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                MemoriaSidebar(
                    selected = destination,
                    photoCount = slideshowState.totalItems,
                    onSelect = { destination = it },
                    selectedItemFocus = sidebarSelectedFocus,
                    contentFocus = contentFocus
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(
                            horizontal = device.contentPaddingH,
                            vertical = device.contentPaddingV
                        )
                        .then(
                            if (device.isTv) Modifier
                                // Requester para que el menú (flecha DERECHA) entre aquí; el
                                // focusGroup reenvía al primer elemento focable del contenido.
                                .focusRequester(contentFocus)
                                // Al salir del grupo por la IZQUIERDA, el foco vuelve SIEMPRE al
                                // item seleccionado del menú (la sección a la que pertenece el
                                // contenido). 'exit' es la API correcta para redirigir la salida
                                // de un focusGroup (no 'left', que solo aplica a un focusable).
                                .focusProperties {
                                    exit = { direction ->
                                        if (direction == FocusDirection.Left) sidebarSelectedFocus
                                        else FocusRequester.Default
                                    }
                                }
                                .focusGroup()
                            else Modifier
                        )
                ) {
                    mainContent()
                }
            }
        }
    } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = com.dynamicframe.ui.theme.MemoriaBg,
            bottomBar = {
                Column {
                    MemoriaPhoneBottomNav(selected = destination, onSelect = { destination = it })
                    AppVersionLabel(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(com.dynamicframe.ui.theme.MemoriaSurface)
                            .padding(bottom = 6.dp),
                        fontSize = 10.sp,
                        showBuildCode = true
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(
                        horizontal = device.contentPaddingH,
                        vertical = device.contentPaddingV
                    )
            ) {
                mainContent()
            }
        }
    }
}
